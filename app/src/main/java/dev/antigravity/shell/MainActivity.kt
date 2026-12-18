package dev.antigravity.shell

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Parcelable
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Base64
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        private const val START_HOST = "antigravity.google.com"
        private const val START_URL = "https://$START_HOST/"
        private const val ACTION_RELOAD_FRESH = "dev.antigravity.shell.ACTION_RELOAD_FRESH"
        private const val KEY_LAST_URL = "antigravity.last_url"
        private const val SURFACE_DARK = 0xFF0B0D12.toInt()
        private const val CARD_SURFACE = 0xFF141C29.toInt()
        private const val ACCENT = 0xFF6EA8FE.toInt()
        private const val TEXT_PRIMARY = 0xFFE8ECF4.toInt()
        private const val TEXT_SECONDARY = 0xFF9AA5B8.toInt()
        private const val TEXT_TERTIARY = 0xFF7D8AA0.toInt()

        private const val MAX_BLOB_BYTES = 256L * 1024 * 1024
        private const val MAX_DATA_URL_CHARS = 32 * 1024 * 1024
        private const val BLOB_POLL_INTERVAL_MS = 50L
        private const val BLOB_READY_TIMEOUT_MS = 60_000L
        private const val BLOB_CHUNK_TIMEOUT_MS = 15_000L
        private const val BLOB_JS_CHUNK_BYTES = 147_456
        private const val MAX_BASE64_CHUNK_CHARS = 262_144
        private const val MAX_BLOB_POLL_ATTEMPTS = 1_200

        private val CHROME_VERSION_REGEX = Regex("Chrome/(\\d+)\\.(\\d+\\.\\d+\\.\\d+)")
    }

    private enum class OfflineKind { Network, Generic, Ssl }

    private sealed interface PendingDownload {
        data class Remote(
            val url: String,
            val userAgent: String?,
            val contentDisposition: String?,
            val mimeType: String?
        ) : PendingDownload

        data class DataUrl(
            val url: String,
            val contentDisposition: String?,
            val mimeType: String?
        ) : PendingDownload

        data class Blob(
            val url: String,
            val contentDisposition: String?,
            val mimeType: String?,
            val source: WebView
        ) : PendingDownload
    }

    private class BlobTransfer(
        val source: WebView,
        val contentDisposition: String?,
        val mimeHint: String?
    ) {
        var sink: ExportSink? = null
        @Volatile
        var stream: OutputStream? = null
        var expectedBytes: Long = 0
        var bytesWritten: Long = 0
        var requestId: Int = 0
        var awaitingChunk: Boolean = false
        var watchdog: Runnable? = null
    }

    /**
     * Writes an exported file into public Downloads: MediaStore on Android 10+ (no permission),
     * or the legacy Downloads directory on Android 8.0–9.0 (after WRITE_EXTERNAL_STORAGE).
     */
    private inner class ExportSink(
        val fileName: String,
        private val mimeType: String,
        private val legacyFile: File?,
        private val contentUri: Uri?
    ) {
        fun open(): OutputStream {
            return if (contentUri != null) {
                contentResolver.openOutputStream(contentUri)
                    ?: throw IOException("Unable to open download destination")
            } else {
                FileOutputStream(legacyFile ?: throw IOException("Missing download destination"))
            }
        }

        fun abort() {
            val uri = contentUri
            if (uri != null) {
                runCatching { contentResolver.delete(uri, null, null) }
            } else {
                val file = legacyFile
                runCatching { file?.delete() }
            }
        }

        fun finish() {
            val uri = contentUri
            if (uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                runCatching { contentResolver.update(uri, values, null, null) }
            } else {
                val file = legacyFile
                if (file != null) {
                    runCatching {
                        MediaScannerConnection.scanFile(
                            this@MainActivity,
                            arrayOf(file.absolutePath),
                            arrayOf(mimeType),
                            null
                        )
                    }
                }
            }
        }
    }

    private lateinit var rootContainer: FrameLayout
    private lateinit var swipeRefreshLayout: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var offlineView: View
    private lateinit var offlineContent: View
    private lateinit var offlineIcon: ImageView
    private lateinit var offlineTitle: TextView
    private lateinit var offlineDetail: TextView
    private lateinit var offlineCode: TextView
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var backCallback: OnBackPressedCallback

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val activePopups = mutableSetOf<ComponentDialog>()

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingAudioPermission: PermissionRequest? = null
    private var pendingDownload: PendingDownload? = null
    private var blobTransfer: BlobTransfer? = null
    private var lastLoadedUrl: String = START_URL
    private var mainFrameLoadFailed = false
    private var showingSslError = false
    private var offlineShown = false
    private var progressBarTargetVisible = false
    private var firstContentReady = false
    private var spoofedUa: String = ""

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback
            filePathCallback = null
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            callback?.onReceiveValue(uris)
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingAudioPermission?.let { req ->
                if (granted) {
                    req.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else {
                    req.deny()
                }
            }
            pendingAudioPermission = null
        }

    // Only invoked on Android 8.0–9.0 (API 26–28) before public Downloads writes
    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val download = pendingDownload
            pendingDownload = null
            if (granted && download != null) {
                dispatchDownload(download)
            } else if (!granted) {
                toast(R.string.msg_storage_permission_required)
            }
        }

    private val autoRetryRunnable = Runnable {
        if (!isFinishing && !isDestroyed && offlineShown && !showingSslError && customView == null && hasInternetNetwork()) {
            retryMainFrame()
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.removeCallbacks(autoRetryRunnable)
            // Short settle delay so DNS is ready after Wi-Fi/cellular comes up
            mainHandler.postDelayed(autoRetryRunnable, 800L)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashDeadline = SystemClock.uptimeMillis() + 1_200L
        splashScreen.setKeepOnScreenCondition {
            !firstContentReady && SystemClock.uptimeMillis() < splashDeadline
        }
        splashScreen.setOnExitAnimationListener { provider ->
            val splashView = provider.view
            splashView.animate()
                .alpha(0f)
                .scaleX(1.05f)
                .scaleY(1.05f)
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    provider.remove()
                    kickWebViewDraw()
                }
                .start()
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        // Draw into display cutout areas on every orientation, then clear them via inset padding
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        // Keep dark navigation bar clean on Android 10+ (API 29+) with no translucent scrim
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val density = resources.displayMetrics.density

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(SURFACE_DARK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Respect system bars, display cutouts (landscape notches/punch-holes), and IME
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, insets ->
            if (customView != null) {
                view.updatePadding(0, 0, 0, 0)
            } else {
                val bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()
                )
                view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            }
            WindowInsetsCompat.CONSUMED
        }

        webView = createMainWebView()

        // Pull-to-refresh gives users a way to reconnect after a host machine wakes/unlocks
        swipeRefreshLayout = SwipeRefreshLayout(this).apply {
            setBackgroundColor(SURFACE_DARK)
            setColorSchemeColors(ACCENT, TEXT_PRIMARY)
            setProgressBackgroundColorSchemeColor(CARD_SURFACE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnRefreshListener {
                setProgressBarVisible(false)
                mainFrameLoadFailed = false
                val current = webView.url
                if (!current.isNullOrBlank() && current != "about:blank") {
                    webView.reload()
                } else {
                    webView.loadUrl(lastLoadedUrl)
                }
            }
        }
        swipeRefreshLayout.addView(webView)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressDrawable = ContextCompat.getDrawable(this@MainActivity, R.drawable.progress_bar_accent)
            contentDescription = getString(R.string.cd_page_loading)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (3 * density).toInt(),
                Gravity.TOP
            )
        }

        offlineView = createOfflineOverlay()

        fullscreenContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        rootContainer.addView(swipeRefreshLayout)
        rootContainer.addView(offlineView)
        rootContainer.addView(progressBar)
        rootContainer.addView(fullscreenContainer)
        setContentView(rootContainer)

        // Toggle callback dynamically so Android 13–17 predictive back-to-home works at root
        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    exitFullscreen()
                } else if (webView.canGoBack()) {
                    if (offlineShown) hideOfflineOverlay()
                    webView.goBack()
                    updateBackCallbackState()
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, backCallback)

        if (savedInstanceState != null) {
            // Renderer may have died with no saved history; recover to the last secure page
            val savedUrl = savedInstanceState.getString(KEY_LAST_URL)
                ?.takeIf { it.startsWith("https://") }
                ?: START_URL
            lastLoadedUrl = savedUrl
            val restored = webView.restoreState(savedInstanceState)
            if (restored != null) {
                webView.url?.takeIf { it.startsWith("https://") }?.let { lastLoadedUrl = it }
                updateBackCallbackState()
            } else {
                webView.loadUrl(savedUrl)
            }
        } else if (intent?.action == ACTION_RELOAD_FRESH) {
            reloadFresh()
        } else {
            val initialUrl = extractAllowedDeepLink(intent) ?: START_URL
            lastLoadedUrl = initialUrl
            webView.loadUrl(initialUrl)
        }
    }

    override fun onStart() {
        super.onStart()
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) }
    }

    override fun onStop() {
        mainHandler.removeCallbacks(autoRetryRunnable)
        val connectivity = getSystemService(ConnectivityManager::class.java)
        if (connectivity != null) {
            runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_RELOAD_FRESH) {
            reloadFresh()
            return
        }
        extractAllowedDeepLink(intent)?.let { url ->
            hideOfflineOverlay()
            lastLoadedUrl = url
            webView.loadUrl(url)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && ::webView.isInitialized && customView == null) {
            val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
            when {
                event.keyCode == KeyEvent.KEYCODE_F5 -> {
                    reloadCurrentPage()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_R && ctrlOrMeta -> {
                    if (event.isShiftPressed) reloadFresh() else reloadCurrentPage()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && event.isAltPressed && webView.canGoBack() -> {
                    webView.goBack()
                    updateBackCallbackState()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && event.isAltPressed && webView.canGoForward() -> {
                    webView.goForward()
                    updateBackCallbackState()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun createMainWebView(): WebView {
        return WebView(this).apply {
            setBackgroundColor(SURFACE_DARK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            configureWebView(this, isPopup = false)
        }
    }

    private fun recreateMainWebViewAfterCrash() {
        blobTransfer?.let { transfer ->
            if (transfer.source === webView) abortBlobTransfer(transfer, null)
        }
        filePathCallback?.let { runCatching { it.onReceiveValue(null) } }
        filePathCallback = null
        pendingAudioPermission?.let { runCatching { it.deny() } }
        pendingAudioPermission = null

        toast(R.string.msg_renderer_recovered)
        if (customView != null) {
            exitFullscreen()
        }
        stopPullToRefresh()
        swipeRefreshLayout.removeView(webView)
        runCatching { webView.destroy() }

        webView = createMainWebView()
        swipeRefreshLayout.addView(webView)
        hideOfflineOverlay()
        webView.loadUrl(lastLoadedUrl)
        updateBackCallbackState()
    }

    private fun reloadCurrentPage() {
        if (customView != null) return
        hideOfflineOverlay()
        mainFrameLoadFailed = false
        val current = webView.url
        if (!current.isNullOrBlank() && current != "about:blank") {
            webView.reload()
        } else {
            webView.loadUrl(lastLoadedUrl)
        }
    }

    private fun retryMainFrame() {
        if (!offlineShown) return
        // Keep the dark recovery overlay up until the real page actually renders so Chromium's
        // built-in error page never flashes underneath during retry.
        mainFrameLoadFailed = false
        setProgressBarVisible(true)
        val current = webView.url
        if (!current.isNullOrBlank() && current != "about:blank" && !current.startsWith("chrome-error://")) {
            webView.reload()
        } else {
            webView.loadUrl(lastLoadedUrl)
        }
    }

    private fun reloadFresh() {
        stopPullToRefresh()
        hideOfflineOverlay()
        if (!::webView.isInitialized) return
        webView.clearCache(true)
        val target = webView.url?.takeIf { it.startsWith("https://") } ?: lastLoadedUrl
        mainFrameLoadFailed = false
        webView.loadUrl(target)
    }

    private fun stopPullToRefresh() {
        if (::swipeRefreshLayout.isInitialized && swipeRefreshLayout.isRefreshing) {
            swipeRefreshLayout.isRefreshing = false
        }
    }

    private fun setProgressBarVisible(visible: Boolean) {
        if (!::progressBar.isInitialized) return
        progressBarTargetVisible = visible
        progressBar.animate().cancel()
        if (visible) {
            if (progressBar.visibility != View.VISIBLE) {
                progressBar.alpha = 0f
                progressBar.visibility = View.VISIBLE
            }
            progressBar.animate().alpha(1f).setDuration(140L).start()
        } else if (progressBar.isVisible) {
            progressBar.animate().alpha(0f).setDuration(220L).withEndAction {
                if (!progressBarTargetVisible) {
                    progressBar.visibility = View.GONE
                    progressBar.alpha = 1f
                }
            }.start()
        }
    }

    private fun createOfflineOverlay(): View {
        val density = resources.displayMetrics.density
        val verticalPad = (32 * density).toInt()
        val minHorizontalPad = (24 * density).toInt()
        val maxContentWidth = (360 * density).toInt()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(SURFACE_DARK)
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isClickable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }

        val initialPad = maxOf(minHorizontalPad, (resources.displayMetrics.widthPixels - maxContentWidth) / 2)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(initialPad, verticalPad, initialPad, verticalPad)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Recompute centered max-width column on rotation, split-screen, or foldable resize
        scroll.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            val width = right - left
            val oldWidth = oldRight - oldLeft
            if (width > 0 && width != oldWidth) {
                val pad = maxOf(minHorizontalPad, (width - maxContentWidth) / 2)
                if (content.paddingLeft != pad || content.paddingRight != pad) {
                    content.setPadding(pad, verticalPad, pad, verticalPad)
                }
            }
        }

        val emblem = FrameLayout(this).apply {
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_emblem_circle)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(
                (76 * density).toInt(),
                (76 * density).toInt()
            )
        }

        offlineIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_cloud_off)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = FrameLayout.LayoutParams(
                (34 * density).toInt(),
                (34 * density).toInt(),
                Gravity.CENTER
            )
        }
        emblem.addView(offlineIcon)

        offlineTitle = TextView(this).apply {
            setTextColor(TEXT_PRIMARY)
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (22 * density).toInt() }
        }

        offlineDetail = TextView(this).apply {
            setTextColor(TEXT_SECONDARY)
            textSize = 15f
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.25f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * density).toInt() }
        }

        offlineCode = TextView(this).apply {
            setTextColor(TEXT_TERTIARY)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * density).toInt() }
        }

        val buttonHPad = (24 * density).toInt()
        val buttonVPad = (14 * density).toInt()
        val buttonHeight = (52 * density).toInt()

        val retryButton = Button(this).apply {
            text = getString(R.string.action_retry)
            isAllCaps = false
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(SURFACE_DARK)
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_button_primary)
            backgroundTintList = null
            minHeight = buttonHeight
            minimumHeight = buttonHeight
            setPadding(buttonHPad, buttonVPad, buttonHPad, buttonVPad)
            stateListAnimator = null
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (28 * density).toInt() }
            setOnClickListener { retryMainFrame() }
        }

        val openBrowserButton = Button(this).apply {
            text = getString(R.string.action_open_in_browser)
            isAllCaps = false
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(TEXT_PRIMARY)
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_button_secondary)
            backgroundTintList = null
            minHeight = buttonHeight
            minimumHeight = buttonHeight
            setPadding(buttonHPad, buttonVPad, buttonHPad, buttonVPad)
            stateListAnimator = null
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * density).toInt() }
            setOnClickListener {
                val target = webView.url?.takeIf { it.startsWith("https://") } ?: lastLoadedUrl
                openInBrowserExternally(target.toUri())
            }
        }

        content.addView(emblem)
        content.addView(offlineTitle)
        content.addView(offlineDetail)
        content.addView(offlineCode)
        content.addView(retryButton)
        content.addView(openBrowserButton)

        scroll.addView(content)
        offlineContent = content
        return scroll
    }

    private fun showOfflineOverlay(kind: OfflineKind, description: CharSequence? = null) {
        showingSslError = kind == OfflineKind.Ssl
        when (kind) {
            OfflineKind.Network -> {
                offlineIcon.setImageResource(R.drawable.ic_cloud_off)
                offlineTitle.setText(R.string.offline_title)
                offlineDetail.setText(R.string.offline_message)
            }
            OfflineKind.Generic -> {
                offlineIcon.setImageResource(R.drawable.ic_cloud_off)
                offlineTitle.setText(R.string.offline_title_generic)
                offlineDetail.setText(R.string.offline_message_generic)
            }
            OfflineKind.Ssl -> {
                offlineIcon.setImageResource(R.drawable.ic_lock)
                offlineTitle.setText(R.string.offline_ssl_title)
                offlineDetail.setText(R.string.offline_ssl_message)
            }
        }
        val code = description?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() && kind != OfflineKind.Ssl }
            ?.take(120)
        offlineCode.text = code.orEmpty()
        offlineCode.visibility = if (code != null) View.VISIBLE else View.GONE
        revealOfflineOverlay()
    }

    private fun isConnectivityError(errorCode: Int): Boolean = when (errorCode) {
        WebViewClient.ERROR_HOST_LOOKUP,
        WebViewClient.ERROR_CONNECT,
        WebViewClient.ERROR_TIMEOUT,
        WebViewClient.ERROR_IO -> true
        else -> false
    }

    private fun revealOfflineOverlay() {
        val wasShown = offlineShown
        offlineShown = true
        firstContentReady = true
        offlineView.animate().cancel()
        offlineContent.animate().cancel()
        offlineView.alpha = 1f
        offlineView.visibility = View.VISIBLE
        setProgressBarVisible(false)
        if (!wasShown) {
            offlineContent.alpha = 0f
            offlineContent.translationY = 12f * resources.displayMetrics.density
            offlineContent.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            offlineContent.alpha = 1f
            offlineContent.translationY = 0f
        }
    }

    private fun kickWebViewDraw() {
        if (!::webView.isInitialized) return
        webView.post {
            if (isDestroyed || !::webView.isInitialized) return@post
            webView.requestLayout()
            webView.postInvalidateOnAnimation()
        }
    }

    private fun hideOfflineOverlay() {
        showingSslError = false
        offlineShown = false
        if (!::offlineView.isInitialized || offlineView.visibility != View.VISIBLE) return
        offlineView.animate().cancel()
        offlineContent.animate().cancel()
        offlineView.animate()
            .alpha(0f)
            .setDuration(160L)
            .withEndAction {
                if (!offlineShown) {
                    offlineView.visibility = View.GONE
                    offlineView.alpha = 1f
                    offlineContent.alpha = 1f
                    offlineContent.translationY = 0f
                }
            }
            .start()
    }

    private fun updateBackCallbackState() {
        if (::backCallback.isInitialized && ::webView.isInitialized) {
            backCallback.isEnabled = customView != null || webView.canGoBack()
        }
    }

    private fun enterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customViewCallback = callback
        stopPullToRefresh()
        swipeRefreshLayout.visibility = View.GONE
        setProgressBarVisible(false)
        fullscreenContainer.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        fullscreenContainer.animate().cancel()
        fullscreenContainer.alpha = 0f
        fullscreenContainer.visibility = View.VISIBLE
        fullscreenContainer.animate().alpha(1f).setDuration(180L).start()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        WindowCompat.getInsetsController(window, rootContainer).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        ViewCompat.requestApplyInsets(rootContainer)
        updateBackCallbackState()
    }

    private fun exitFullscreen() {
        val view = customView ?: return
        customView = null
        fullscreenContainer.animate().cancel()
        fullscreenContainer.removeView(view)
        fullscreenContainer.visibility = View.GONE
        fullscreenContainer.alpha = 1f
        swipeRefreshLayout.visibility = View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null

        WindowCompat.getInsetsController(window, rootContainer)
            .show(WindowInsetsCompat.Type.systemBars())
        ViewCompat.requestApplyInsets(rootContainer)
        updateBackCallbackState()
    }

    private fun extractAllowedDeepLink(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        val isAllowedScheme = uri.scheme.equals("https", ignoreCase = true)
        val isAllowedHost = uri.host.equals(START_HOST, ignoreCase = true)
        val isAllowedPort = uri.port == -1 || uri.port == 443
        return if (isAllowedScheme && isAllowedHost && isAllowedPort) uri.toString() else null
    }

    private fun isInAppUri(uri: Uri): Boolean =
        ShellHelpers.isInAppUri(uri.scheme, uri.host)

    private fun openExternal(uri: Uri) {
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        when (scheme) {
            "intent" -> {
                openSafeIntentUri(uri.toString())
                return
            }
            "javascript", "file", "content", "about", "blob", "data", "" -> {
                toast(R.string.msg_unsupported_link)
                return
            }
        }
        try {
            // CATEGORY_BROWSABLE keeps launches limited to activities that are safe to open from the web
            val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast(R.string.msg_no_app_for_link)
        } catch (_: SecurityException) {
            toast(R.string.msg_no_app_for_link)
        } catch (_: Exception) {
            toast(R.string.msg_no_app_for_link)
        }
    }

    private fun openInBrowserExternally(uri: Uri) {
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        val handlers = runCatching {
            packageManager.queryIntentActivities(viewIntent, 0)
        }.getOrDefault(emptyList())
        val ownPackage = packageName
        if (handlers.none { it.activityInfo.packageName != ownPackage }) {
            toast(R.string.msg_no_browser_available)
            return
        }
        val excluded = handlers
            .filter { it.activityInfo.packageName == ownPackage }
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) as Parcelable }
            .toTypedArray()
        try {
            val chooser = Intent.createChooser(viewIntent, null).apply {
                if (excluded.isNotEmpty()) {
                    putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, excluded)
                }
            }
            startActivity(chooser)
        } catch (_: Exception) {
            toast(R.string.msg_no_browser_available)
        }
    }

    private fun openSafeIntentUri(rawUri: String) {
        val parsed = runCatching { Intent.parseUri(rawUri, Intent.URI_INTENT_SCHEME) }.getOrNull()
        if (parsed == null) {
            toast(R.string.msg_no_app_for_link)
            return
        }
        // Prevent intent redirection attacks targeting non-exported or arbitrary components
        parsed.addCategory(Intent.CATEGORY_BROWSABLE)
        parsed.component = null
        parsed.selector = null

        if (runCatching { startActivity(parsed) }.isSuccess) return

        val fallbackUri = parsed.getStringExtra("browser_fallback_url")
            ?.let { runCatching { it.toUri() }.getOrNull() }
        val fallbackScheme = fallbackUri?.scheme?.lowercase(Locale.US)
        if (fallbackUri != null && (fallbackScheme == "https" || fallbackScheme == "http")) {
            openExternal(fallbackUri)
        } else {
            toast(R.string.msg_no_app_for_link)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(
        target: WebView,
        isPopup: Boolean,
        onBackStateChanged: (() -> Unit)? = null,
        onClose: (() -> Unit)? = null
    ) {
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(target, true)
        }

        target.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            applyChromeIdentitySpoof(this)
            applyModernWebKitEnhancements(this)
        }

        target.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                // Keep WebView-native document schemes inside the engine (rendered exports/previews)
                if (scheme == "blob" || scheme == "data") return false
                if (isInAppUri(uri)) {
                    return false
                }
                openExternal(uri)
                // A fresh popup whose very first navigation leaves the app (target=_blank to an external site)
                // would otherwise stay open as a blank full-screen window; close it once handed off.
                if (isPopup && (view.url.isNullOrBlank() || view.url == "about:blank")) {
                    mainHandler.post { onClose?.invoke() }
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (!isPopup) {
                    mainFrameLoadFailed = false
                    if (url != null && url.startsWith("https://")) {
                        lastLoadedUrl = url
                    }
                    if (customView == null && !swipeRefreshLayout.isRefreshing) {
                        setProgressBarVisible(true)
                    }
                }
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                if (!isPopup) {
                    firstContentReady = true
                    if (!mainFrameLoadFailed && url != null && url.startsWith("https://")) {
                        hideOfflineOverlay()
                    }
                    kickWebViewDraw()
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!isPopup) {
                    firstContentReady = true
                    stopPullToRefresh()
                    if (!mainFrameLoadFailed) {
                        hideOfflineOverlay()
                    }
                    setProgressBarVisible(false)
                    updateBackCallbackState()
                    kickWebViewDraw()
                } else {
                    onBackStateChanged?.invoke()
                }
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                if (!isPopup) {
                    updateBackCallbackState()
                } else {
                    onBackStateChanged?.invoke()
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (!isPopup && request.isForMainFrame) {
                    mainFrameLoadFailed = true
                    stopPullToRefresh()
                    val kind = if (isConnectivityError(error.errorCode)) {
                        OfflineKind.Network
                    } else {
                        OfflineKind.Generic
                    }
                    showOfflineOverlay(kind, error.description)
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError
            ) {
                handler.cancel()
                if (!isPopup && error.url == view.url) {
                    mainFrameLoadFailed = true
                    stopPullToRefresh()
                    showOfflineOverlay(OfflineKind.Ssl)
                }
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                if (isPopup) {
                    onClose?.invoke()
                } else if (view === webView) {
                    recreateMainWebViewAfterCrash()
                }
                return true
            }
        }

        target.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (!isPopup && customView == null) {
                    progressBar.setProgress(newProgress, true)
                    setProgressBarVisible(
                        newProgress in 1..99 && !swipeRefreshLayout.isRefreshing
                    )
                }
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (!isPopup) {
                    enterFullscreen(view, callback)
                } else {
                    callback.onCustomViewHidden()
                }
            }

            override fun onHideCustomView() {
                if (!isPopup) {
                    exitFullscreen()
                }
            }

            override fun onJsAlert(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult
            ): Boolean {
                showJsDialog(url, result::cancel) { builder ->
                    builder.setMessage(message.orEmpty())
                        .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                        .setOnCancelListener { result.cancel() }
                        .setCancelable(false)
                }
                return true
            }

            override fun onJsConfirm(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult
            ): Boolean {
                showJsDialog(url, result::cancel) { builder ->
                    builder.setMessage(message.orEmpty())
                        .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                        .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
                        .setOnCancelListener { result.cancel() }
                        .setCancelable(true)
                }
                return true
            }

            override fun onJsPrompt(
                view: WebView,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult
            ): Boolean {
                val density = resources.displayMetrics.density
                val pad = (20 * density).toInt()
                val input = EditText(this@MainActivity).apply {
                    setText(defaultValue.orEmpty())
                    setSelection(text.length)
                    isSingleLine = true
                }
                val wrapper = FrameLayout(this@MainActivity).apply {
                    setPadding(pad, pad / 2, pad, 0)
                    addView(
                        input,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT
                        )
                    )
                }
                showJsDialog(url, result::cancel) { builder ->
                    if (!message.isNullOrBlank()) {
                        builder.setMessage(message)
                    }
                    builder.setView(wrapper)
                        .setPositiveButton(android.R.string.ok) { _, _ ->
                            result.confirm(input.text?.toString().orEmpty())
                        }
                        .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
                        .setOnCancelListener { result.cancel() }
                        .setCancelable(true)
                }
                return true
            }

            override fun onJsBeforeUnload(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult
            ): Boolean {
                showJsDialog(url, result::cancel) { builder ->
                    builder.setMessage(message?.takeIf { it.isNotBlank() } ?: getString(R.string.dialog_leave_page))
                        .setPositiveButton(R.string.action_leave) { _, _ -> result.confirm() }
                        .setNegativeButton(R.string.action_stay) { _, _ -> result.cancel() }
                        .setOnCancelListener { result.cancel() }
                        .setCancelable(true)
                }
                return true
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    val intent = params.createIntent().apply {
                        if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        }
                    }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    filePathCallback = null
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val wantsAudio = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                // Only the app's own origin may use the microphone; popups (OAuth etc.) and third-party frames never can
                val trustedOrigin = !isPopup &&
                    ShellHelpers.isTrustedMediaOrigin(request.origin?.scheme, request.origin?.host)
                if (!wantsAudio || !trustedOrigin) {
                    request.deny()
                    return
                }
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else {
                    pendingAudioPermission = request
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (isPopup) return false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

                // ComponentDialog supports predictive back & OnBackPressedDispatcher on API 33–37
                val popupDialog = ComponentDialog(this@MainActivity, R.style.Theme_AntigravityShell)
                popupDialog.setCanceledOnTouchOutside(false)
                popupDialog.window?.let { win -> stylePopupWindow(win) }

                val popupRoot = FrameLayout(this@MainActivity).apply {
                    setBackgroundColor(SURFACE_DARK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }

                ViewCompat.setOnApplyWindowInsetsListener(popupRoot) { v, insets ->
                    val bars = insets.getInsets(
                        WindowInsetsCompat.Type.systemBars() or
                            WindowInsetsCompat.Type.displayCutout() or
                            WindowInsetsCompat.Type.ime()
                    )
                    v.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
                    WindowInsetsCompat.CONSUMED
                }

                var popupDestroyed = false
                lateinit var popupWebView: WebView
                val popupBackCallback = object : OnBackPressedCallback(false) {
                    override fun handleOnBackPressed() {
                        if (!popupDestroyed && popupWebView.canGoBack()) {
                            popupWebView.goBack()
                            isEnabled = popupWebView.canGoBack()
                        }
                    }
                }
                popupDialog.onBackPressedDispatcher.addCallback(popupDialog, popupBackCallback)

                popupWebView = WebView(this@MainActivity).apply {
                    setBackgroundColor(SURFACE_DARK)
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    configureWebView(
                        target = this,
                        isPopup = true,
                        onBackStateChanged = {
                            if (!popupDestroyed) {
                                popupBackCallback.isEnabled = canGoBack()
                            }
                        },
                        onClose = { popupDialog.dismiss() }
                    )
                }

                popupRoot.addView(popupWebView)
                popupDialog.setContentView(popupRoot)
                popupDialog.setOnShowListener {
                    popupDialog.window?.setLayout(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                popupDialog.setOnDismissListener {
                    activePopups.remove(popupDialog)
                    if (!popupDestroyed) {
                        popupDestroyed = true
                        popupRoot.removeView(popupWebView)
                        blobTransfer?.let { transfer ->
                            if (transfer.source === popupWebView) abortBlobTransfer(transfer, null)
                        }
                        runCatching { popupWebView.destroy() }
                    }
                    CookieManager.getInstance().flush()
                }
                activePopups.add(popupDialog)
                popupDialog.show()

                transport.webView = popupWebView
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                onClose?.invoke()
            }
        }

        target.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            val request: PendingDownload = when {
                url.startsWith("blob:", ignoreCase = true) ->
                    PendingDownload.Blob(url, contentDisposition, mimeType, target)
                url.startsWith("data:", ignoreCase = true) ->
                    PendingDownload.DataUrl(url, contentDisposition, mimeType)
                url.startsWith("http://", ignoreCase = true) ||
                    url.startsWith("https://", ignoreCase = true) ->
                    PendingDownload.Remote(url, userAgent, contentDisposition, mimeType)
                else -> {
                    toast(R.string.msg_download_unsupported)
                    return@setDownloadListener
                }
            }
            if (needsLegacyStoragePermission()) {
                pendingDownload = request
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                dispatchDownload(request)
            }
        }
    }

    private fun stylePopupWindow(win: Window) {
        WindowCompat.setDecorFitsSystemWindows(win, false)
        win.setWindowAnimations(R.style.Animation_AntigravityShell_Popup)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        win.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        win.navigationBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(win, win.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    private fun showJsDialog(
        url: String?,
        onCancel: () -> Unit,
        configure: (AlertDialog.Builder) -> Unit
    ) {
        if (isFinishing || isDestroyed) {
            onCancel()
            return
        }
        val host = url?.let { runCatching { it.toUri().host }.getOrNull() }
        val builder = AlertDialog.Builder(this@MainActivity)
            .setTitle(host?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name))
        configure(builder)
        runCatching { builder.show() }.onFailure { onCancel() }
    }

    private fun needsLegacyStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED

    private fun dispatchDownload(download: PendingDownload) {
        when (download) {
            is PendingDownload.Remote -> enqueueRemoteDownload(download)
            is PendingDownload.DataUrl -> exportDataUrl(download)
            is PendingDownload.Blob -> startBlobExport(download)
        }
    }

    private fun enqueueRemoteDownload(download: PendingDownload.Remote) {
        try {
            val guessedName = URLUtil.guessFileName(
                download.url,
                download.contentDisposition,
                download.mimeType
            )
            val fileName = ShellHelpers.sanitizeFileName(
                guessedName,
                ShellHelpers.defaultExportName(download.mimeType, System.currentTimeMillis())
            )
            val cookies = CookieManager.getInstance().getCookie(download.url).orEmpty()
            val request = DownloadManager.Request(download.url.toUri()).apply {
                setMimeType(download.mimeType)
                if (cookies.isNotEmpty()) {
                    addRequestHeader("Cookie", cookies)
                }
                addRequestHeader("User-Agent", spoofedUa.ifBlank { download.userAgent.orEmpty() })
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            getSystemService(DownloadManager::class.java)?.enqueue(request)
            toast(getString(R.string.msg_downloading, fileName))
        } catch (_: Exception) {
            toast(R.string.msg_download_failed)
        }
    }

    private fun exportDataUrl(download: PendingDownload.DataUrl) {
        if (download.url.length > MAX_DATA_URL_CHARS) {
            toast(R.string.msg_export_too_large)
            return
        }
        val payload = ShellHelpers.parseDataUrl(download.url)
        if (payload == null) {
            toast(R.string.msg_export_failed)
            return
        }
        val mime = payload.mimeType.ifBlank { download.mimeType.orEmpty() }.ifBlank { "application/octet-stream" }
        val fileName = chooseExportFileName(download.contentDisposition, mime)
        val sink = createExportSink(fileName, mime)
        if (sink == null) {
            toast(R.string.msg_export_failed)
            return
        }
        ioExecutor.execute {
            val ok = runCatching {
                sink.open().use { it.write(payload.bytes) }
                sink.finish()
            }.isSuccess
            if (!ok) runCatching { sink.abort() }
            mainHandler.post {
                if (isDestroyed) return@post
                toast(
                    if (ok) getString(R.string.msg_saved_to_downloads, sink.fileName)
                    else getString(R.string.msg_export_failed)
                )
            }
        }
    }

    private fun startBlobExport(download: PendingDownload.Blob) {
        if (blobTransfer != null) {
            toast(R.string.msg_export_in_progress)
            return
        }
        if (isFinishing || isDestroyed) return

        val transfer = BlobTransfer(download.source, download.contentDisposition, download.mimeType)
        val watchdog = Runnable {
            if (blobTransfer === transfer) {
                abortBlobTransfer(transfer, R.string.msg_export_failed)
            }
        }
        transfer.watchdog = watchdog
        blobTransfer = transfer
        mainHandler.postDelayed(watchdog, BLOB_READY_TIMEOUT_MS)

        val script = buildBlobFetchScript(download.url)
        val dispatched = evaluateJs(download.source, script) { raw ->
            if (blobTransfer !== transfer) return@evaluateJs
            when (decodeJsString(raw)) {
                "started" -> pollBlobReady(transfer, 0)
                "busy" -> abortBlobTransfer(transfer, R.string.msg_export_in_progress)
                else -> abortBlobTransfer(transfer, R.string.msg_export_failed)
            }
        }
        if (!dispatched) {
            abortBlobTransfer(transfer, R.string.msg_export_failed)
        }
    }

    private fun evaluateJs(target: WebView, script: String, onResult: (String?) -> Unit): Boolean =
        runCatching { target.evaluateJavascript(script) { value -> onResult(value) } }.isSuccess

    private fun buildBlobFetchScript(url: String): String {
        val jsUrl = JSONObject.quote(url)
        return """
            (function() {
              if (window.__agShellBlobBusy) { return 'busy'; }
              window.__agShellBlobBusy = true;
              window.__agShellBlobResult = null;
              window.__agShellBlob = null;
              window.__agShellBlobNext = null;
              var url = $jsUrl;
              (async function() {
                try {
                  var response = await fetch(url);
                  if (!response.ok) { throw new Error('HTTP ' + response.status); }
                  var blob = await response.blob();
                  if (blob.size > $MAX_BLOB_BYTES) {
                    window.__agShellBlobResult = { ok: false, tooLarge: true, size: blob.size };
                    return;
                  }
                  var bytes = new Uint8Array(await blob.arrayBuffer());
                  var pos = 0;
                  var CHUNK = $BLOB_JS_CHUNK_BYTES;
                  window.__agShellBlob = bytes;
                  window.__agShellBlobNext = function() {
                    if (!window.__agShellBlob || pos >= bytes.length) { return ''; }
                    var end = Math.min(pos + CHUNK, bytes.length);
                    var binary = '';
                    for (var i = pos; i < end; i += 0x8000) {
                      binary += String.fromCharCode.apply(null, bytes.subarray(i, Math.min(i + 0x8000, end)));
                    }
                    pos = end;
                    return btoa(binary);
                  };
                  window.__agShellBlobResult = { ok: true, size: bytes.length, mime: blob.type || '' };
                } catch (error) {
                  window.__agShellBlobResult = { ok: false, error: String((error && error.message) || error) };
                } finally {
                  window.__agShellBlobBusy = false;
                }
              })();
              return 'started';
            })()
        """.trimIndent()
    }

    private fun pollBlobReady(transfer: BlobTransfer, attempt: Int) {
        if (blobTransfer !== transfer) return
        if (attempt > MAX_BLOB_POLL_ATTEMPTS) {
            abortBlobTransfer(transfer, R.string.msg_export_failed)
            return
        }
        val dispatched = evaluateJs(
            transfer.source,
            "(function(){return window.__agShellBlobResult || null;})()"
        ) { raw ->
            if (blobTransfer !== transfer) return@evaluateJs
            val text = raw?.trim().orEmpty()
            if (text.isEmpty() || text == "null") {
                mainHandler.postDelayed(
                    { pollBlobReady(transfer, attempt + 1) },
                    BLOB_POLL_INTERVAL_MS
                )
                return@evaluateJs
            }
            handleBlobReady(transfer, text)
        }
        if (!dispatched) {
            abortBlobTransfer(transfer, R.string.msg_export_failed)
        }
    }

    private fun handleBlobReady(transfer: BlobTransfer, jsonText: String) {
        val info = runCatching { JSONObject(jsonText) }.getOrNull()
        if (info == null || !info.optBoolean("ok", false)) {
            val errorRes = if (info?.optBoolean("tooLarge", false) == true) {
                R.string.msg_export_too_large
            } else {
                R.string.msg_export_failed
            }
            abortBlobTransfer(transfer, errorRes)
            return
        }
        val size = info.optLong("size", -1L)
        if (size < 0L || size > MAX_BLOB_BYTES) {
            abortBlobTransfer(transfer, R.string.msg_export_too_large)
            return
        }
        val mime = info.optString("mime").ifBlank { transfer.mimeHint.orEmpty() }
            .ifBlank { "application/octet-stream" }
        val fileName = chooseExportFileName(transfer.contentDisposition, mime)
        val sink = createExportSink(fileName, mime)
        if (sink == null) {
            abortBlobTransfer(transfer, R.string.msg_export_failed)
            return
        }
        transfer.sink = sink
        transfer.expectedBytes = size
        transfer.watchdog?.let { mainHandler.removeCallbacks(it) }
        transfer.watchdog = null
        if (size == 0L) {
            completeBlobTransfer(transfer)
            return
        }
        toast(getString(R.string.msg_saving_file, sink.fileName))
        requestNextBlobChunk(transfer)
    }

    private fun requestNextBlobChunk(transfer: BlobTransfer) {
        if (blobTransfer !== transfer) return
        val requestId = ++transfer.requestId
        transfer.awaitingChunk = true
        val timeout = Runnable {
            if (blobTransfer === transfer && transfer.requestId == requestId && transfer.awaitingChunk) {
                abortBlobTransfer(transfer, R.string.msg_export_failed)
            }
        }
        mainHandler.postDelayed(timeout, BLOB_CHUNK_TIMEOUT_MS)
        val script = "(function(){try{return (window.__agShellBlobNext&&window.__agShellBlobNext())||'';}catch(e){return '';}})()"
        val dispatched = evaluateJs(transfer.source, script) { raw ->
            if (blobTransfer !== transfer || transfer.requestId != requestId) return@evaluateJs
            mainHandler.removeCallbacks(timeout)
            transfer.awaitingChunk = false
            val chunk = decodeJsString(raw)
            if (chunk.isEmpty()) {
                completeBlobTransfer(transfer)
                return@evaluateJs
            }
            if (chunk.length > MAX_BASE64_CHUNK_CHARS) {
                abortBlobTransfer(transfer, R.string.msg_export_failed)
                return@evaluateJs
            }
            val sink = transfer.sink
            if (sink == null) {
                abortBlobTransfer(transfer, R.string.msg_export_failed)
                return@evaluateJs
            }
            ioExecutor.execute {
                val result = runCatching {
                    val bytes = Base64.getDecoder().decode(chunk)
                    if (transfer.bytesWritten + bytes.size > transfer.expectedBytes) {
                        throw IOException("Export exceeded expected size")
                    }
                    val stream = transfer.stream ?: sink.open().also { transfer.stream = it }
                    stream.write(bytes)
                    transfer.bytesWritten += bytes.size
                }
                mainHandler.post {
                    if (blobTransfer !== transfer || transfer.requestId != requestId) return@post
                    if (result.isSuccess) {
                        requestNextBlobChunk(transfer)
                    } else {
                        abortBlobTransfer(transfer, R.string.msg_export_failed)
                    }
                }
            }
        }
        if (!dispatched) {
            mainHandler.removeCallbacks(timeout)
            abortBlobTransfer(transfer, R.string.msg_export_failed)
        }
    }

    private fun completeBlobTransfer(transfer: BlobTransfer) {
        if (blobTransfer === transfer) blobTransfer = null
        transfer.requestId++
        transfer.awaitingChunk = false
        transfer.watchdog?.let { mainHandler.removeCallbacks(it) }
        val sink = transfer.sink
        val stream = transfer.stream
        transfer.stream = null
        clearBlobJs(transfer.source)
        if (sink == null) return
        ioExecutor.execute {
            val ok = runCatching {
                val output = stream
                if (output != null) {
                    output.close()
                } else if (transfer.expectedBytes == 0L) {
                    sink.open().use { }
                }
                if (transfer.bytesWritten != transfer.expectedBytes) {
                    throw IOException("Incomplete export")
                }
                sink.finish()
            }.isSuccess
            if (!ok) runCatching { sink.abort() }
            mainHandler.post {
                if (isDestroyed) return@post
                toast(
                    if (ok) getString(R.string.msg_saved_to_downloads, sink.fileName)
                    else getString(R.string.msg_export_failed)
                )
            }
        }
    }

    private fun abortBlobTransfer(transfer: BlobTransfer, @StringRes errorRes: Int?) {
        if (blobTransfer === transfer) blobTransfer = null
        transfer.requestId++
        transfer.awaitingChunk = false
        transfer.watchdog?.let { mainHandler.removeCallbacks(it) }
        val sink = transfer.sink
        val stream = transfer.stream
        transfer.stream = null
        transfer.sink = null
        clearBlobJs(transfer.source)
        if (sink != null || stream != null) {
            runCatching {
                ioExecutor.execute {
                    runCatching { transfer.stream?.close() }
                    transfer.stream = null
                    runCatching { stream?.close() }
                    runCatching { sink?.abort() }
                }
            }
        }
        if (errorRes != null && !isFinishing && !isDestroyed) {
            toast(errorRes)
        }
    }

    private fun clearBlobJs(source: WebView) {
        runCatching {
            source.evaluateJavascript(
                "(function(){window.__agShellBlob=null;window.__agShellBlobNext=null;window.__agShellBlobResult=null;})()",
                null
            )
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrEmpty() || raw == "null") return ""
        val trimmed = raw.trim()
        if (!trimmed.startsWith("\"")) return trimmed
        return runCatching {
            JSONTokener(trimmed).nextValue() as? String
        }.getOrNull().orEmpty()
    }

    private fun chooseExportFileName(contentDisposition: String?, mimeType: String?): String {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val fallback = ShellHelpers.defaultExportName(mime, System.currentTimeMillis())
        return ShellHelpers.sanitizeFileName(
            ShellHelpers.fileNameFromContentDisposition(contentDisposition),
            fallback
        )
    }

    private fun createExportSink(rawName: String, mimeType: String?): ExportSink? {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            .ifBlank { "application/octet-stream" }
        val requestedName = ShellHelpers.sanitizeFileName(
            rawName,
            ShellHelpers.defaultExportName(mime, System.currentTimeMillis())
        )
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uniqueName = uniqueMediaStoreName(requestedName)
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                ExportSink(uniqueName, mime, null, uri)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists() && !dir.mkdirs()) return null
                val uniqueName = uniqueLegacyName(dir, requestedName)
                ExportSink(uniqueName, mime, File(dir, uniqueName), null)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun splitNameExtension(name: String): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
    }

    private fun uniqueLegacyName(dir: File, name: String): String {
        if (!File(dir, name).exists()) return name
        val (base, ext) = splitNameExtension(name)
        for (index in 1..999) {
            val candidate = "$base ($index)$ext"
            if (!File(dir, candidate).exists()) return candidate
        }
        return "$base-${System.currentTimeMillis()}$ext"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun uniqueMediaStoreName(name: String): String {
        if (!mediaStoreNameExists(name)) return name
        val (base, ext) = splitNameExtension(name)
        for (index in 1..999) {
            val candidate = "$base ($index)$ext"
            if (!mediaStoreNameExists(candidate)) return candidate
        }
        return "$base-${System.currentTimeMillis()}$ext"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun mediaStoreNameExists(name: String): Boolean {
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
        return runCatching {
            contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(name),
                null
            )?.use { cursor -> cursor.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    private fun toast(@StringRes resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()
    }

    private fun toast(text: CharSequence) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    private fun applyChromeIdentitySpoof(settings: WebSettings) {
        val rawUa = settings.userAgentString.orEmpty()
        val chromeMatch = CHROME_VERSION_REGEX.find(rawUa)
        val major = chromeMatch?.groupValues?.get(1) ?: "134"
        val full = chromeMatch?.let { "${it.groupValues[1]}.${it.groupValues[2]}" } ?: "134.0.0.0"

        spoofedUa = ShellHelpers.spoofUserAgent(rawUa)
        settings.userAgentString = spoofedUa

        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            runCatching {
                val brands = listOf(
                    UserAgentMetadata.BrandVersion.Builder()
                        .setBrand("Google Chrome")
                        .setMajorVersion(major)
                        .setFullVersion(full)
                        .build(),
                    UserAgentMetadata.BrandVersion.Builder()
                        .setBrand("Chromium")
                        .setMajorVersion(major)
                        .setFullVersion(full)
                        .build(),
                    UserAgentMetadata.BrandVersion.Builder()
                        .setBrand("Not?A_Brand")
                        .setMajorVersion("99")
                        .setFullVersion("99.0.0.0")
                        .build()
                )
                val metadata = UserAgentMetadata.Builder()
                    .setBrandVersionList(brands)
                    .setPlatform("Android")
                    .setPlatformVersion(Build.VERSION.RELEASE)
                    .setMobile(true)
                    .setModel(Build.MODEL)
                    .setFullVersion(full)
                    .build()
                WebSettingsCompat.setUserAgentMetadata(settings, metadata)
            }
        }
    }

    // Opt into battle-tested Chromium/AndroidX WebKit features when supported, degrading cleanly on older OS/WebView.
    // Intentionally excludes OFF_SCREEN_PRERASTER and experimental SPECULATIVE_LOADING, which can leave
    // WebView's initial hardware compositor tiles blank on cold launch until resized/rotated.
    private fun applyModernWebKitEnhancements(settings: WebSettings) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)) {
            runCatching { WebSettingsCompat.setBackForwardCacheEnabled(settings, true) }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.HYPERLINK_CONTEXT_MENU_ITEMS)) {
            runCatching {
                WebSettingsCompat.setHyperlinkContextMenuItems(
                    settings,
                    WebSettingsCompat.HYPERLINK_CONTEXT_MENU_ITEM_COPY_LINK_ADDRESS or
                        WebSettingsCompat.HYPERLINK_CONTEXT_MENU_ITEM_COPY_LINK_TEXT or
                        WebSettingsCompat.HYPERLINK_CONTEXT_MENU_ITEM_OPEN_LINK
                )
            }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            runCatching { WebSettingsCompat.setSafeBrowsingEnabled(settings, true) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_LAST_URL, lastLoadedUrl)
        if (::webView.isInitialized) {
            webView.saveState(outState)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.onResume()
            kickWebViewDraw()
        }
        // Returning to the app after waking a host or restoring connectivity: retry the error screen once
        if (offlineShown && !showingSslError) {
            mainHandler.postDelayed({
                if (!isFinishing && !isDestroyed && offlineShown && !showingSslError && hasInternetNetwork()) {
                    retryMainFrame()
                }
            }, 300L)
        }
    }

    private fun hasInternetNetwork(): Boolean {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return false
        return runCatching {
            val network = connectivity.activeNetwork ?: return@runCatching false
            val capabilities = connectivity.getNetworkCapabilities(network) ?: return@runCatching false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    override fun onPause() {
        // Deliberately keep the WebView running while paused so session heartbeats survive brief screen-off;
        // persist cookies before the process can be frozen.
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        activePopups.toList().forEach { dialog -> runCatching { dialog.dismiss() } }
        activePopups.clear()
        blobTransfer?.let { transfer -> abortBlobTransfer(transfer, null) }
        if (customView != null) {
            customViewCallback?.onCustomViewHidden()
            customView = null
            customViewCallback = null
        }
        filePathCallback?.let { runCatching { it.onReceiveValue(null) } }
        filePathCallback = null
        pendingAudioPermission?.let { runCatching { it.deny() } }
        pendingAudioPermission = null
        if (::webView.isInitialized) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            runCatching { webView.destroy() }
        }
        mainHandler.removeCallbacksAndMessages(null)
        ioExecutor.shutdown()
        super.onDestroy()
    }
}
