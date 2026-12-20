package dev.antigravity.shell

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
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
    private val LEADING_MAJOR_REGEX = Regex("^(\\d+)")
    private val LEADING_VERSION_REGEX = Regex("^(\\d+(?:\\.\\d+)*)")
    private val IMAGE_FILE_EXTENSIONS = setOf(
        ".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp", ".heic", ".heif", ".svg"
    )
    private val VIDEO_FILE_EXTENSIONS = setOf(
        ".mp4", ".webm", ".mkv", ".mov", ".3gp", ".m4v"
    )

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
     * Main-frame variant of [isInAppUri]: GitHub links open in Custom Tabs for a real browser
     * context, while OAuth popups still keep GitHub sign-in inside the app.
     */
    fun isMainFrameInAppUri(scheme: String?, host: String?): Boolean {
        if (!isInAppUri(scheme, host)) return false
        val normalizedHost = host?.lowercase(Locale.US).orEmpty()
        return normalizedHost != "github.com" && !normalizedHost.endsWith(".github.com")
    }

    /** How the shell should handle a navigation raised by a WebView. */
    enum class NavigationRoute {
        /** Load inside the WebView that raised the request (in-app pages, frames, document schemes). */
        WEBVIEW_ONLY,
        /** Hand off to Chrome Custom Tabs / the system handler (only for real user taps). */
        EXTERNAL,
        /** Ignore an automatic non-web scheme launch with no user gesture. */
        BLOCK
    }

    /**
     * Navigation policy for [android.webkit.WebViewClient.shouldOverrideUrlLoading].
     *
     * `shouldOverrideUrlLoading` can fire for iframes and for redirects/script navigations that the
     * user never asked for. Handing those to Custom Tabs throws Chrome's toolbar over the app at
     * random, so only a user-tapped main-frame link may leave the WebView. Subframes always stay in
     * the WebView; automatic http(s) navigations (OAuth redirects, preview redirects, etc.) load in
     * the WebView so the flow stays in the app's own cookie jar; automatic non-web schemes are blocked.
     */
    fun decideNavigation(
        scheme: String?,
        host: String?,
        isForMainFrame: Boolean,
        hasGesture: Boolean,
        isPopup: Boolean
    ): NavigationRoute {
        if (!isForMainFrame) return NavigationRoute.WEBVIEW_ONLY
        val normalizedScheme = scheme?.lowercase(Locale.US).orEmpty()
        if (normalizedScheme == "blob" || normalizedScheme == "data" || normalizedScheme == "about") {
            return NavigationRoute.WEBVIEW_ONLY
        }
        val keepInApp = if (isPopup) {
            isInAppUri(normalizedScheme, host)
        } else {
            isMainFrameInAppUri(normalizedScheme, host)
        }
        if (keepInApp) return NavigationRoute.WEBVIEW_ONLY
        return when (normalizedScheme) {
            "https", "http" -> if (hasGesture) NavigationRoute.EXTERNAL else NavigationRoute.WEBVIEW_ONLY
            else -> if (hasGesture) NavigationRoute.EXTERNAL else NavigationRoute.BLOCK
        }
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

    /** Desktop-mode Chrome UA keeping the live Chromium version from the WebView. */
    fun desktopUserAgent(fullVersion: String): String =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$fullVersion Safari/537.36"

    /** Extracts the leading major version from a WebView/Chromium versionName, or -1 if unknown. */
    fun parseMajorVersion(versionName: String?): Int {
        val trimmed = versionName?.trim().orEmpty()
        if (trimmed.isEmpty()) return -1
        val match = LEADING_MAJOR_REGEX.find(trimmed) ?: return -1
        return match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: -1
    }

    /**
     * True only when a file input explicitly opts into images (e.g. an image wildcard or `image/png`).
     * Catch-all accept lists and empty accept lists do not opt in.
     */
    fun acceptsExplicitImages(acceptTypes: Array<String>?): Boolean =
        acceptsExplicitMedia(acceptTypes, "image/", IMAGE_FILE_EXTENSIONS)

    /** True only when a file input explicitly opts into videos (e.g. a video wildcard or `.mp4`). */
    fun acceptsExplicitVideos(acceptTypes: Array<String>?): Boolean =
        acceptsExplicitMedia(acceptTypes, "video/", VIDEO_FILE_EXTENSIONS)

    private fun acceptsExplicitMedia(
        acceptTypes: Array<String>?,
        typePrefix: String,
        extensions: Set<String>
    ): Boolean {
        if (acceptTypes.isNullOrEmpty()) return false
        return acceptTypes.asSequence()
            .flatMap { it.split(',').asSequence() }
            .map { it.trim().lowercase(Locale.US) }
            .any { token ->
                token == "${typePrefix}*" ||
                    (token.startsWith(typePrefix) && token.length > typePrefix.length) ||
                    token in extensions ||
                    (token.startsWith("*.") && ".${token.substring(2)}" in extensions)
            }
    }

    /**
     * Semver-style version comparison for update checks. Handles prerelease tags so RC/beta builds
     * are notified about newer prereleases and the final stable release (e.g. `1.5.0-rc.1 < 1.5.0-rc.2 < 1.5.0`).
     */
    fun isNewerVersion(current: String?, latestTag: String?): Boolean {
        val currentVer = parseSemver(current) ?: return false
        val latestVer = parseSemver(latestTag) ?: return false

        val coreLen = maxOf(currentVer.core.size, latestVer.core.size)
        for (index in 0 until coreLen) {
            val existing = currentVer.core.getOrElse(index) { 0 }
            val candidate = latestVer.core.getOrElse(index) { 0 }
            if (candidate != existing) return candidate > existing
        }

        // Same core version: stable > prerelease
        val curPre = currentVer.prerelease
        val latPre = latestVer.prerelease
        if (curPre.isEmpty() && latPre.isEmpty()) return false
        if (curPre.isEmpty()) return false
        if (latPre.isEmpty()) return true

        val preLen = maxOf(curPre.size, latPre.size)
        for (index in 0 until preLen) {
            val a = curPre.getOrNull(index) ?: return true
            val b = latPre.getOrNull(index) ?: return false
            val aNum = a.toIntOrNull()
            val bNum = b.toIntOrNull()
            val cmp = when {
                aNum != null && bNum != null -> bNum.compareTo(aNum)
                aNum != null -> 1   // numeric identifiers have lower precedence than non-numeric
                bNum != null -> -1
                else -> b.compareTo(a)
            }
            if (cmp != 0) return cmp > 0
        }
        return false
    }

    /** Returns true when a version string is a prerelease (e.g. `1.5.0-rc.5`, `v2.0.0-beta.1`). */
    fun isPrereleaseVersion(raw: String?): Boolean =
        parseSemver(raw)?.prerelease?.isNotEmpty() == true

    /**
     * Picks the best filename for a remote download, preferring RFC 5987 `filename*=` from
     * `Content-Disposition` (which Android's `URLUtil.guessFileName` mishandles) over [guessedName].
     */
    fun pickRemoteFileName(
        contentDisposition: String?,
        guessedName: String?,
        fallback: String
    ): String {
        val fromHeader = fileNameFromContentDisposition(contentDisposition)
        return sanitizeFileName(fromHeader ?: guessedName, fallback)
    }

    private data class Semver(val core: List<Int>, val prerelease: List<String>)

    private fun parseSemver(raw: String?): Semver? {
        val cleaned = raw?.trim()?.trimStart('v', 'V')?.substringBefore('+') ?: return null
        val match = LEADING_VERSION_REGEX.find(cleaned) ?: return null
        val core = match.groupValues[1].split('.').map { it.toIntOrNull() ?: return null }
        if (core.isEmpty()) return null
        val rest = cleaned.substring(match.range.last + 1)
        val prerelease = if (rest.startsWith('-')) {
            rest.substring(1).lowercase(Locale.US).split('.').filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        return Semver(core, prerelease)
    }

    /** Lowercase hex encoding for hashes and signing-certificate digests. */
    fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (byte in bytes) {
            val value = byte.toInt() and 0xFF
            append(HEX_CHARS[value ushr 4])
            append(HEX_CHARS[value and 0x0F])
        }
    }

    fun sha256Hex(bytes: ByteArray): String =
        bytesToHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    /** Parses a `<64-hex>  <filename>` checksum file (e.g. sha256sum output). */
    fun parseSha256Checksum(text: String?): String? {
        val token = text?.trim()?.split(Regex("\\s+"))?.firstOrNull() ?: return null
        if (token.length != 64) return null
        if (!token.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return token.lowercase(Locale.US)
    }

    private const val HEX_CHARS = "0123456789abcdef"

    private fun hexValue(char: Char): Int = when (char) {
        in '0'..'9' -> char - '0'
        in 'a'..'f' -> char - 'a' + 10
        in 'A'..'F' -> char - 'A' + 10
        else -> -1
    }
}
