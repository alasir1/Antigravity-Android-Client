package dev.antigravity.shell

import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure JVM helpers shared by the shell activity and host unit tests.
 * Keep Android framework types out of this file so it stays testable on the JVM.
 */
internal object ShellHelpers {

    private const val MAX_FILENAME_BYTES = 200
    private const val TRUSTED_MEDIA_HOST = "antigravity.google.com"

    private val IN_APP_HOSTS = setOf(
        "antigravity.google.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "gds.google.com",
        "myaccount.google.com",
        "github.com"
    )
    private val IN_APP_HOST_SUFFIXES = listOf(
        ".google.com",
        ".googleusercontent.com",
        ".github.com"
    )

    private val VERSION_TOKEN_REGEX = Regex("\\s*Version/\\d+(?:\\.\\d+)*", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex(" {2,}")
    private val CONTROL_CHARS_REGEX = Regex("[\\u0000-\\u001F\\u007F]")
    private val INVALID_FILENAME_CHARS_REGEX = Regex("[\\\\/:*?\"<>|]")
    private val FILENAME_STAR_REGEX = Regex("filename\\*\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE)
    private val FILENAME_QUOTED_REGEX = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val FILENAME_PLAIN_REGEX = Regex("filename\\s*=\\s*([^;\\s]+)", RegexOption.IGNORE_CASE)

    private val MIME_EXTENSIONS = mapOf(
        "application/pdf" to "pdf",
        "application/json" to "json",
        "application/ld+json" to "json",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "application/gzip" to "gz",
        "application/x-tar" to "tar",
        "application/xml" to "xml",
        "application/javascript" to "js",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.ms-powerpoint" to "ppt",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/jpg" to "jpg",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "image/svg+xml" to "svg",
        "image/bmp" to "bmp",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "text/plain" to "txt",
        "text/csv" to "csv",
        "text/html" to "html",
        "text/css" to "css",
        "text/markdown" to "md",
        "text/xml" to "xml",
        "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a",
        "audio/wav" to "wav",
        "audio/x-wav" to "wav",
        "audio/ogg" to "ogg",
        "audio/webm" to "weba",
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "video/quicktime" to "mov",
        "video/x-matroska" to "mkv"
    )

    data class DataUrlPayload(val mimeType: String, val bytes: ByteArray)

    /** Strips WebView markers so sites see a regular Chrome for Android user agent. */
    fun spoofUserAgent(rawUserAgent: String): String =
        rawUserAgent
            .replace("; wv", "")
            .replace(VERSION_TOKEN_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    /** Returns true when a URL should stay inside the shell instead of leaving to another app. */
    fun isInAppUri(scheme: String?, host: String?): Boolean {
        val normalizedScheme = scheme?.lowercase(Locale.US).orEmpty()
        if (normalizedScheme != "https" && normalizedScheme != "http") return false
        val normalizedHost = host?.lowercase(Locale.US).orEmpty()
        if (normalizedHost.isEmpty()) return false
        return normalizedHost in IN_APP_HOSTS || IN_APP_HOST_SUFFIXES.any { normalizedHost.endsWith(it) }
    }

    /**
     * Returns true when a page origin may use sensitive device capabilities such as the microphone.
     * Deliberately narrower than [isInAppUri]: only the app's own HTTPS origin and its subdomains,
     * never the OAuth providers or other Google/GitHub properties that are merely allowed to render.
     */
    fun isTrustedMediaOrigin(scheme: String?, host: String?): Boolean {
        if (!scheme.equals("https", ignoreCase = true)) return false
        val normalizedHost = host?.lowercase(Locale.US).orEmpty()
        return normalizedHost == TRUSTED_MEDIA_HOST || normalizedHost.endsWith(".$TRUSTED_MEDIA_HOST")
    }

    /** Normalizes a server supplied filename or returns [fallback] when nothing usable remains. */
    fun sanitizeFileName(raw: String?, fallback: String): String {
        val cleaned = raw.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(CONTROL_CHARS_REGEX, "")
            .replace(INVALID_FILENAME_CHARS_REGEX, "_")
            .trim()
            .trim('.')
            .trim()
        val safe = truncateUtf8(cleaned, MAX_FILENAME_BYTES)
        return safe.ifBlank { fallback }
    }

    private fun truncateUtf8(value: String, maxBytes: Int): String {
        if (value.isEmpty() || value.toByteArray(Charsets.UTF_8).size <= maxBytes) return value
        val dot = value.lastIndexOf('.')
        val suffix = if (dot > 0 && dot < value.length - 1) value.substring(dot) else ""
        val ext = suffix.takeIf { it.toByteArray(Charsets.UTF_8).size <= 16 }.orEmpty()
        val base = if (ext.isEmpty()) value else value.dropLast(ext.length)
        val budget = (maxBytes - ext.toByteArray(Charsets.UTF_8).size).coerceAtLeast(1)
        val builder = StringBuilder()
        var usedBytes = 0
        var index = 0
        while (index < base.length) {
            val codePoint = base.codePointAt(index)
            val chunk = String(Character.toChars(codePoint))
            val size = chunk.toByteArray(Charsets.UTF_8).size
            if (usedBytes + size > budget) break
            builder.append(chunk)
            usedBytes += size
            index += Character.charCount(codePoint)
        }
        if (builder.isEmpty()) return ""
        return builder.toString().trimEnd('.', ' ') + ext
    }

    /** Extracts a filename from a Content-Disposition header, preferring RFC 5987 filename*. */
    fun fileNameFromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        FILENAME_STAR_REGEX.find(header)?.groupValues?.getOrNull(1)?.trim()?.trim('"')?.let { raw ->
            val encoded = raw.substringAfter("''", raw)
            val decoded = percentDecodeToBytes(encoded).toString(Charsets.UTF_8)
            if (decoded.isNotBlank()) return decoded
        }
        FILENAME_QUOTED_REGEX.find(header)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        return FILENAME_PLAIN_REGEX.find(header)?.groupValues?.getOrNull(1)?.trim('"')?.takeIf { it.isNotBlank() }
    }

    fun extensionForMimeType(mimeType: String?): String {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalized.isEmpty()) return "bin"
        MIME_EXTENSIONS[normalized]?.let { return it }
        return when (normalized.substringBefore('/')) {
            "image" -> "img"
            "audio" -> "audio"
            "video" -> "video"
            "text" -> "txt"
            else -> "bin"
        }
    }

    fun defaultExportName(mimeType: String?, timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val stamp = formatter.format(Date(timestampMillis))
        return "antigravity-$stamp.${extensionForMimeType(mimeType)}"
    }

    /** Decodes a data: URL into its MIME type and payload. Returns null when malformed. */
    fun parseDataUrl(url: String): DataUrlPayload? {
        if (!url.startsWith("data:", ignoreCase = true)) return null
        val comma = url.indexOf(',')
        if (comma < 0) return null
        val header = url.substring(5, comma)
        val data = url.substring(comma + 1)
        val parts = header.split(';').filter { it.isNotBlank() }
        val isBase64 = parts.any { it.equals("base64", ignoreCase = true) }
        val mime = parts.firstOrNull { it.contains('/') }?.lowercase(Locale.US) ?: "text/plain"
        val bytes = try {
            if (isBase64) Base64.getDecoder().decode(data) else percentDecodeToBytes(data)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return DataUrlPayload(mime, bytes)
    }

    private fun percentDecodeToBytes(input: String): ByteArray {
        val out = ByteArrayOutputStream(input.length)
        var index = 0
        while (index < input.length) {
            val current = input[index]
            if (current == '%' && index + 2 < input.length) {
                val high = hexValue(input[index + 1])
                val low = hexValue(input[index + 2])
                if (high >= 0 && low >= 0) {
                    out.write((high shl 4) or low)
                    index += 3
                    continue
                }
            }
            val codePoint = input.codePointAt(index)
            out.write(String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8))
            index += Character.charCount(codePoint)
        }
        return out.toByteArray()
    }

    private fun hexValue(char: Char): Int = when (char) {
        in '0'..'9' -> char - '0'
        in 'a'..'f' -> char - 'a' + 10
        in 'A'..'F' -> char - 'A' + 10
        else -> -1
    }
}
