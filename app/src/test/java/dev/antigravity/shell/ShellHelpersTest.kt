package dev.antigravity.shell

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellHelpersTest {

    @Test
    fun spoofUserAgent_removesWebViewMarkers() {
        val raw = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Build/AP3A.241105.007; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/134.0.6998.135 Mobile Safari/537.36"

        val spoofed = ShellHelpers.spoofUserAgent(raw)

        assertFalse(spoofed.contains("; wv"))
        assertFalse(spoofed.contains("Version/"))
        assertTrue(spoofed.contains("(Linux; Android 15; Pixel 9 Build/AP3A.241105.007)"))
        assertTrue(spoofed.contains("Chrome/134.0.6998.135"))
        assertFalse(spoofed.contains("  "))
    }

    @Test
    fun spoofUserAgent_leavesRegularChromeUaUntouched() {
        val chrome = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

        assertEquals(chrome, ShellHelpers.spoofUserAgent(chrome))
    }

    @Test
    fun isInAppUri_matchesKnownHostsAndSchemes() {
        assertTrue(ShellHelpers.isInAppUri("https", "antigravity.google.com"))
        assertTrue(ShellHelpers.isInAppUri("HTTPS", "ANTIGRAVITY.GOOGLE.COM"))
        assertTrue(ShellHelpers.isInAppUri("http", "accounts.google.com"))
        assertTrue(ShellHelpers.isInAppUri("https", "foo.googleusercontent.com"))
        assertTrue(ShellHelpers.isInAppUri("https", "github.com"))
        assertTrue(ShellHelpers.isInAppUri("https", "docs.github.com"))

        assertFalse(ShellHelpers.isInAppUri("https", "evilgoogle.com"))
        assertFalse(ShellHelpers.isInAppUri("https", "google.com.evil.example"))
        assertFalse(ShellHelpers.isInAppUri("https", "notgithub.com"))
        assertFalse(ShellHelpers.isInAppUri("ftp", "antigravity.google.com"))
        assertFalse(ShellHelpers.isInAppUri("javascript", "antigravity.google.com"))
        assertFalse(ShellHelpers.isInAppUri("https", null))
        assertFalse(ShellHelpers.isInAppUri(null, "antigravity.google.com"))
    }

    @Test
    fun isTrustedMediaOrigin_allowsOnlyTheAppOrigin() {
        assertTrue(ShellHelpers.isTrustedMediaOrigin("https", "antigravity.google.com"))
        assertTrue(ShellHelpers.isTrustedMediaOrigin("HTTPS", "Antigravity.Google.com"))
        assertTrue(ShellHelpers.isTrustedMediaOrigin("https", "app.antigravity.google.com"))

        // Allowed to render in-app, but must never receive the microphone
        assertFalse(ShellHelpers.isTrustedMediaOrigin("https", "accounts.google.com"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin("https", "sites.google.com"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin("https", "github.com"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin("https", "evilantigravity.google.com"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin("https", "antigravity.google.com.evil.example"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin("http", "antigravity.google.com"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin(null, "antigravity.google.com"))
        assertFalse(ShellHelpers.isTrustedMediaOrigin("https", null))
    }

    @Test
    fun sanitizeFileName_stripsPathsAndInvalidCharacters() {
        assertEquals("passwd", ShellHelpers.sanitizeFileName("../../etc/passwd", "fallback.bin"))
        assertEquals("evil.txt", ShellHelpers.sanitizeFileName("..\\..\\evil.txt", "fallback.bin"))
        assertEquals("bad_name_.txt", ShellHelpers.sanitizeFileName("bad:name?.txt", "fallback.bin"))
        assertEquals("fallback.bin", ShellHelpers.sanitizeFileName("...", "fallback.bin"))
        assertEquals("fallback.bin", ShellHelpers.sanitizeFileName("   ", "fallback.bin"))
        assertEquals("fallback.bin", ShellHelpers.sanitizeFileName(null, "fallback.bin"))
    }

    @Test
    fun sanitizeFileName_boundsUtf8ByteLengthAndKeepsExtension() {
        val longName = "a".repeat(400) + ".pdf"

        val sanitized = ShellHelpers.sanitizeFileName(longName, "fallback.pdf")

        assertTrue(sanitized.endsWith(".pdf"))
        assertTrue(sanitized.toByteArray(Charsets.UTF_8).size <= 200)
        assertTrue(sanitized.length < longName.length)

        val cjkName = "报告".repeat(100) + ".csv"
        val cjkSanitized = ShellHelpers.sanitizeFileName(cjkName, "fallback.csv")
        assertTrue(cjkSanitized.endsWith(".csv"))
        assertTrue(cjkSanitized.toByteArray(Charsets.UTF_8).size <= 200)
    }

    @Test
    fun contentDisposition_parsesEncodedQuotedAndPlainFilenames() {
        assertEquals(
            "report final.pdf",
            ShellHelpers.fileNameFromContentDisposition("attachment; filename*=UTF-8''report%20final.pdf")
        )
        assertEquals(
            "quarterly report.csv",
            ShellHelpers.fileNameFromContentDisposition("attachment; filename=\"quarterly report.csv\"; size=42")
        )
        assertEquals(
            "file.txt",
            ShellHelpers.fileNameFromContentDisposition("attachment; filename=file.txt")
        )
        assertEquals(
            "fallback name.txt",
            ShellHelpers.fileNameFromContentDisposition("attachment; filename=\"fallback name.txt\"; filename*=UTF-8''fallback%20name.txt")
        )
        assertNull(ShellHelpers.fileNameFromContentDisposition(null))
        assertNull(ShellHelpers.fileNameFromContentDisposition("inline"))
    }

    @Test
    fun extensionForMimeType_mapsCommonTypes() {
        assertEquals("pdf", ShellHelpers.extensionForMimeType("application/pdf"))
        assertEquals("csv", ShellHelpers.extensionForMimeType("text/csv; charset=utf-8"))
        assertEquals("csv", ShellHelpers.extensionForMimeType(" TEXT/CSV "))
        assertEquals("png", ShellHelpers.extensionForMimeType("image/png"))
        assertEquals("docx", ShellHelpers.extensionForMimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        assertEquals("txt", ShellHelpers.extensionForMimeType("text/unknown"))
        assertEquals("img", ShellHelpers.extensionForMimeType("image/unknown"))
        assertEquals("bin", ShellHelpers.extensionForMimeType(null))
        assertEquals("bin", ShellHelpers.extensionForMimeType("application/x-unknown"))
    }

    @Test
    fun defaultExportName_isDeterministicUtcName() {
        assertEquals(
            "antigravity-19700101-000000.png",
            ShellHelpers.defaultExportName("image/png", 0L)
        )
        assertEquals(
            "antigravity-20010203-040506.json",
            ShellHelpers.defaultExportName("application/json", 981173106000L)
        )
    }

    @Test
    fun parseDataUrl_decodesBase64Payload() {
        val payload = ShellHelpers.parseDataUrl("data:text/plain;base64,SGVsbG8=")

        assertNotNull(payload)
        assertEquals("text/plain", payload!!.mimeType)
        assertArrayEquals("Hello".toByteArray(Charsets.UTF_8), payload.bytes)
    }

    @Test
    fun parseDataUrl_decodesPercentEncodedTextAndKeepsPlus() {
        val payload = ShellHelpers.parseDataUrl("data:text/plain;charset=utf-8,a+b%20c%21")

        assertNotNull(payload)
        assertEquals("text/plain", payload!!.mimeType)
        assertEquals("a+b c!", payload.bytes.toString(Charsets.UTF_8))
    }

    @Test
    fun parseDataUrl_decodesPercentEncodedUnicode() {
        val payload = ShellHelpers.parseDataUrl("data:text/plain;charset=utf-8,%E4%BD%A0%E5%A5%BD")

        assertNotNull(payload)
        assertEquals("你好", payload!!.bytes.toString(Charsets.UTF_8))
    }

    @Test
    fun parseDataUrl_handlesDefaultsAndRejectsInvalidInput() {
        val defaults = ShellHelpers.parseDataUrl("data:;base64,SGVsbG8=")
        assertNotNull(defaults)
        assertEquals("text/plain", defaults!!.mimeType)
        assertEquals("Hello", defaults.bytes.toString(Charsets.UTF_8))

        assertNull(ShellHelpers.parseDataUrl("data:no-comma"))
        assertNull(ShellHelpers.parseDataUrl("data:text/plain;base64,!!!not-base64!!!"))
        assertNull(ShellHelpers.parseDataUrl("https://example.com/file.txt"))
    }
}
