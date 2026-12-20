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
    fun isMainFrameInAppUri_routesGitHubLinksOutWhileKeepingOAuthPopupsInApp() {
        assertTrue(ShellHelpers.isMainFrameInAppUri("https", "antigravity.google.com"))
        assertTrue(ShellHelpers.isMainFrameInAppUri("https", "accounts.google.com"))
        assertTrue(ShellHelpers.isMainFrameInAppUri("https", "foo.googleusercontent.com"))

        assertFalse(ShellHelpers.isMainFrameInAppUri("https", "github.com"))
        assertFalse(ShellHelpers.isMainFrameInAppUri("https", "docs.github.com"))
        assertFalse(ShellHelpers.isMainFrameInAppUri("https", "gist.github.com"))

        // Popups still keep GitHub sign-in inside the app
        assertTrue(ShellHelpers.isInAppUri("https", "github.com"))
        assertTrue(ShellHelpers.isInAppUri("https", "docs.github.com"))
    }

    @Test
    fun decideNavigation_neverHandsIframesOrAutomaticRedirectsToCustomTabs() {
        // Iframes never leave the WebView, even when the URL is external or the subframe was tapped
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("https", "example.com", isForMainFrame = false, hasGesture = true, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("intent", null, isForMainFrame = false, hasGesture = true, isPopup = true)
        )

        // Automatic main-frame redirects/script navigations stay in the WebView instead of popping Custom Tabs
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("https", "github.com", isForMainFrame = true, hasGesture = false, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("https", "antigravity.google", isForMainFrame = true, hasGesture = false, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("https", "example.com", isForMainFrame = true, hasGesture = false, isPopup = true)
        )

        // Real user taps on external links still open Custom Tabs / external apps
        assertEquals(
            ShellHelpers.NavigationRoute.EXTERNAL,
            ShellHelpers.decideNavigation("https", "example.com", isForMainFrame = true, hasGesture = true, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.EXTERNAL,
            ShellHelpers.decideNavigation("https", "example.com", isForMainFrame = true, hasGesture = true, isPopup = true)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.EXTERNAL,
            ShellHelpers.decideNavigation("https", "github.com", isForMainFrame = true, hasGesture = true, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.EXTERNAL,
            ShellHelpers.decideNavigation("mailto", null, isForMainFrame = true, hasGesture = true, isPopup = false)
        )

        // In-app hosts, GitHub popups, and WebView-native document schemes always stay inside
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("https", "antigravity.google.com", isForMainFrame = true, hasGesture = true, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("https", "github.com", isForMainFrame = true, hasGesture = true, isPopup = true)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("blob", null, isForMainFrame = true, hasGesture = false, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("data", null, isForMainFrame = true, hasGesture = false, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.WEBVIEW_ONLY,
            ShellHelpers.decideNavigation("about", null, isForMainFrame = true, hasGesture = false, isPopup = true)
        )

        // Automatic custom-scheme launches are blocked unless the user tapped them
        assertEquals(
            ShellHelpers.NavigationRoute.BLOCK,
            ShellHelpers.decideNavigation("intent", null, isForMainFrame = true, hasGesture = false, isPopup = false)
        )
        assertEquals(
            ShellHelpers.NavigationRoute.BLOCK,
            ShellHelpers.decideNavigation("mailto", null, isForMainFrame = true, hasGesture = false, isPopup = false)
        )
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

    @Test
    fun desktopUserAgent_usesDesktopChromeFormattingWithLiveVersion() {
        val ua = ShellHelpers.desktopUserAgent("134.0.6998.135")

        assertTrue(ua.startsWith("Mozilla/5.0 (X11; Linux x86_64)"))
        assertTrue(ua.contains("Chrome/134.0.6998.135"))
        assertTrue(ua.contains("Safari/537.36"))
        assertFalse(ua.contains("Mobile"))
        assertFalse(ua.contains("Android"))
    }

    @Test
    fun parseMajorVersion_handlesChromiumAndMalformedStrings() {
        assertEquals(134, ShellHelpers.parseMajorVersion("134.0.6998.135"))
        assertEquals(80, ShellHelpers.parseMajorVersion(" 80.0.3987.132 "))
        assertEquals(4, ShellHelpers.parseMajorVersion("4.0.0.0"))
        assertEquals(-1, ShellHelpers.parseMajorVersion("not-a-version"))
        assertEquals(-1, ShellHelpers.parseMajorVersion("0.0.0.0"))
        assertEquals(-1, ShellHelpers.parseMajorVersion(""))
        assertEquals(-1, ShellHelpers.parseMajorVersion(null))
    }

    @Test
    fun acceptsExplicitImages_onlyOptsInForImageMimeTypes() {
        assertTrue(ShellHelpers.acceptsExplicitImages(arrayOf("image/*")))
        assertTrue(ShellHelpers.acceptsExplicitImages(arrayOf("image/png")))
        assertTrue(ShellHelpers.acceptsExplicitImages(arrayOf("image/jpeg,image/webp")))
        assertTrue(ShellHelpers.acceptsExplicitImages(arrayOf("application/pdf", " IMAGE/PNG ")))
        assertTrue(ShellHelpers.acceptsExplicitImages(arrayOf(".jpg", ".png")))
        assertTrue(ShellHelpers.acceptsExplicitImages(arrayOf("*.webp")))

        assertFalse(ShellHelpers.acceptsExplicitImages(null))
        assertFalse(ShellHelpers.acceptsExplicitImages(emptyArray()))
        assertFalse(ShellHelpers.acceptsExplicitImages(arrayOf("*/*")))
        assertFalse(ShellHelpers.acceptsExplicitImages(arrayOf("")))
        assertFalse(ShellHelpers.acceptsExplicitImages(arrayOf("image/")))
        assertFalse(ShellHelpers.acceptsExplicitImages(arrayOf("text/html", "application/pdf")))
    }

    @Test
    fun acceptsExplicitVideos_onlyOptsInForVideoMimeTypes() {
        assertTrue(ShellHelpers.acceptsExplicitVideos(arrayOf("video/*")))
        assertTrue(ShellHelpers.acceptsExplicitVideos(arrayOf("video/mp4")))
        assertTrue(ShellHelpers.acceptsExplicitVideos(arrayOf(".mp4", "*.webm")))
        assertTrue(ShellHelpers.acceptsExplicitVideos(arrayOf("image/png", " VIDEO/MP4 ")))

        assertFalse(ShellHelpers.acceptsExplicitVideos(null))
        assertFalse(ShellHelpers.acceptsExplicitVideos(emptyArray()))
        assertFalse(ShellHelpers.acceptsExplicitVideos(arrayOf("*/*")))
        assertFalse(ShellHelpers.acceptsExplicitVideos(arrayOf("video/")))
        assertFalse(ShellHelpers.acceptsExplicitVideos(arrayOf("image/png", "audio/mpeg")))
    }

    @Test
    fun isNewerVersion_comparesNumericAndPrereleaseParts() {
        assertTrue(ShellHelpers.isNewerVersion("1.5.0", "v1.5.1"))
        assertTrue(ShellHelpers.isNewerVersion("1.5.0", "1.6.0"))
        assertTrue(ShellHelpers.isNewerVersion("1.5.0", "v1.10.0"))
        assertTrue(ShellHelpers.isNewerVersion("1.5", "v1.5.0.1"))
        assertTrue(ShellHelpers.isNewerVersion("1.5.0", "V2.0.0-beta.2"))
        assertTrue(ShellHelpers.isNewerVersion("1.4.1", "v1.5.0-rc.1"))
        assertTrue(ShellHelpers.isNewerVersion("1.5.0-rc.1", "v1.5.0-rc.2"))
        assertTrue(ShellHelpers.isNewerVersion("1.5.0-rc.1", "v1.5.0"))
        assertTrue(ShellHelpers.isNewerVersion("1.5.0-beta.1", "v1.5.0-rc.1"))

        assertFalse(ShellHelpers.isNewerVersion("1.5.0", "v1.5.0"))
        assertFalse(ShellHelpers.isNewerVersion("1.5.0-rc.1", "v1.5.0-rc.1"))
        assertFalse(ShellHelpers.isNewerVersion("1.5.0-rc.2", "v1.5.0-rc.1"))
        assertFalse(ShellHelpers.isNewerVersion("1.5.0", "v1.4.1"))
        assertFalse(ShellHelpers.isNewerVersion("1.5.0", "v1.5.0-rc1"))
        assertFalse(ShellHelpers.isNewerVersion("1.5.0", "nightly"))
        assertFalse(ShellHelpers.isNewerVersion(null, "v2.0.0"))
        assertFalse(ShellHelpers.isNewerVersion("1.5.0", null))
    }

    @Test
    fun sha256Hex_matchesKnownVectors() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ShellHelpers.sha256Hex(ByteArray(0))
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ShellHelpers.sha256Hex("abc".toByteArray(Charsets.UTF_8))
        )
        assertEquals("00ff7f", ShellHelpers.bytesToHex(byteArrayOf(0x00, 0xFF.toByte(), 0x7F)))
    }

    @Test
    fun parseSha256Checksum_acceptsStandardFormatsAndRejectsJunk() {
        val hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(hash, ShellHelpers.parseSha256Checksum("$hash  app.apk"))
        assertEquals(hash, ShellHelpers.parseSha256Checksum("  ${hash.uppercase()}  \n app.apk\n"))

        assertNull(ShellHelpers.parseSha256Checksum(null))
        assertNull(ShellHelpers.parseSha256Checksum(""))
        assertNull(ShellHelpers.parseSha256Checksum("abc  app.apk"))
        assertNull(ShellHelpers.parseSha256Checksum("z".repeat(64) + "  app.apk"))
        assertNull(ShellHelpers.parseSha256Checksum("${hash}0  app.apk"))
    }

    @Test
    fun isPrereleaseVersion_detectsHyphenatedSuffixes() {
        assertTrue(ShellHelpers.isPrereleaseVersion("1.5.0-rc.5"))
        assertTrue(ShellHelpers.isPrereleaseVersion("v2.0.0-beta.1"))
        assertTrue(ShellHelpers.isPrereleaseVersion("1.0.0-alpha"))

        assertFalse(ShellHelpers.isPrereleaseVersion("1.5.0"))
        assertFalse(ShellHelpers.isPrereleaseVersion("v1.4.1"))
        assertFalse(ShellHelpers.isPrereleaseVersion("nightly"))
        assertFalse(ShellHelpers.isPrereleaseVersion(null))
    }

    @Test
    fun pickRemoteFileName_prefersRfc5987HeaderOverGuessedName() {
        assertEquals(
            "quarterly summary.pdf",
            ShellHelpers.pickRemoteFileName(
                "attachment; filename*=UTF-8''quarterly%20summary.pdf",
                "downloadfile.bin",
                "fallback.pdf"
            )
        )
        assertEquals(
            "report.csv",
            ShellHelpers.pickRemoteFileName(null, "report.csv", "fallback.csv")
        )
        assertEquals(
            "fallback.bin",
            ShellHelpers.pickRemoteFileName(null, "   ", "fallback.bin")
        )
    }
}
