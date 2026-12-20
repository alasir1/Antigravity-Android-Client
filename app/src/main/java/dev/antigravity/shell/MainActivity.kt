package dev.antigravity.shell

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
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
import androidx.appcompat.app.AppCompatDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        private const val START_HOST = "antigravity.google.com"
        private const val START_URL = "https://$START_HOST/"
        private const val ACTION_RELOAD_FRESH = "dev.antigravity.shell.ACTION_RELOAD_FRESH"
        private const val ACTION_OPEN_SETTINGS = "dev.antigravity.shell.ACTION_OPEN_SETTINGS"
        private const val ACTION_SHARE_PAGE = "dev.antigravity.shell.ACTION_SHARE_PAGE"
        private const val ACTION_OPEN_EXTERNAL_PAGE = "dev.antigravity.shell.ACTION_OPEN_EXTERNAL_PAGE"
        private const val KEY_LAST_URL = "antigravity.last_url"
        private const val PREFS_NAME = "antigravity_shell"
        private const val PREF_DESKTOP_SITE = "desktop_site"
        private const val PREF_KEEP_SCREEN_ON = "keep_screen_on"
        private const val PREF_BIOMETRIC_LOCK = "biometric_lock"
        private const val PREF_LOCK_GRACE = "lock_grace_ms"
        private const val PREF_TEXT_ZOOM = "text_zoom"
        private const val PREF_AMOLED = "amoled_black"
        private const val PREF_HIDE_WEB_HEADER = "hide_web_header"
        private const val PREF_UPDATE_LAST_SUCCESS = "update_last_success_ms"
        private const val PREF_UPDATE_LAST_ATTEMPT = "update_last_attempt_ms"
        private const val PREF_UPDATE_LATEST_TAG = "update_latest_tag"
        private const val PREF_UPDATE_LATEST_URL = "update_latest_url"
        private const val PREF_UPDATE_LATEST_APK_URL = "update_latest_apk_url"
        private const val PREF_UPDATE_LATEST_SHA_URL = "update_latest_sha_url"
        private const val PREF_UPDATE_DISMISSED_TAG = "update_dismissed_tag"
        private const val PREF_WEBVIEW_DISMISSED_MAJOR = "webview_dismissed_major"
        private const val SCROLL_BRIDGE_NAME = "__agShellScrollBridge"

        private const val DEFAULT_LOCK_GRACE_MS = 30_000L
        private const val MIN_TEXT_ZOOM = 75
        private const val MAX_TEXT_ZOOM = 150
        private const val TEXT_ZOOM_STEP = 5
        private const val DEFAULT_TEXT_ZOOM = 100
        private const val UPDATE_CHECKSUM_MAX_CHARS = 4096

        private val LOCK_GRACE_OPTIONS_MS = longArrayOf(0L, 30_000L, 120_000L, 300_000L)

        private const val UPDATE_CHECK_URL =
            "https://api.github.com/repos/alasir1/Antigravity-Android-Client/releases/latest"
        private const val RELEASES_PAGE_URL =
            "https://github.com/alasir1/Antigravity-Android-Client/releases"
        private const val UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        private const val UPDATE_RETRY_INTERVAL_MS = 60 * 60 * 1000L
        private const val HTTP_CONNECT_TIMEOUT_MS = 5_000
        private const val HTTP_READ_TIMEOUT_MS = 6_000
        private const val MAX_RELEASE_RESPONSE_CHARS = 512 * 1024
        private const val MIN_WEBVIEW_MAJOR = 100
        private const val CAMERA_CAPTURE_TTL_MS = 24 * 60 * 60 * 1000L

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

    private enum class CredentialAction { Unlock, EnableLock, ClearData }

    private data class ReleaseInfo(
        val tag: String,
        val pageUrl: String,
        val apkUrl: String?,
        val sha256Url: String?
    )

    private sealed interface UpdateOutcome {
        data class Available(
            val tag: String,
            val url: String,
            val apkUrl: String? = null,
            val sha256Url: String? = null
        ) : UpdateOutcome

        data class UpToDate(val tag: String) : UpdateOutcome
        data object Failed : UpdateOutcome
    }

    private data class PendingAudioPermission(val request: PermissionRequest, val origin: String)

    private data class PendingMicConsent(val request: PermissionRequest, val origin: String)

    private data class PendingUpdateInstall(
        val tag: String,
        val downloadId: Long,
        val expectedSha256: String,
        val file: File,
        val releaseUrl: String
    )

    private sealed interface UpdateVerifyResult {
        data class Ready(val file: File) : UpdateVerifyResult
        data object ChecksumMismatch : UpdateVerifyResult
        data object SignatureMismatch : UpdateVerifyResult
        data object InvalidPackage : UpdateVerifyResult
        data object IoError : UpdateVerifyResult
    }

    private data class Notice(
        val message: String,
        val actionLabel: String? = null,
        val action: (() -> Unit)? = null,
        val onDismiss: (() -> Unit)? = null,
        val secondaryActionLabel: String? = null,
        val secondaryAction: (() -> Unit)? = null
    )

    private data class ActionRow(val row: View, val summary: TextView)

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
        val mime: String get() = mimeType
        val shareUri: Uri? get() = contentUri
        val shareFile: File? get() = legacyFile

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
    private lateinit var noticeBanner: View
    private lateinit var noticeText: TextView
    private lateinit var noticeAction: TextView
    private lateinit var noticeSecondaryAction: TextView
    private lateinit var noticeClose: TextView
    private var lockOverlay: View? = null
    private var findBar: View? = null
    private var findInput: EditText? = null
    private var findStatus: TextView? = null

    private val scrollStateBridge = ScrollStateBridge()

    // True while any vertical scroll container in the page (window or an inner SPA pane such as
    // Antigravity's .ga-content) is scrolled away from the top. Reported by the injected tracker
    // script so pull-to-refresh only arms at the real top of the page instead of hijacking every
    // downward drag used to scroll back up.
    @Volatile
    private var webCanScrollUp = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val activePopups = mutableSetOf<ComponentDialog>()
    private val trackedAlertDialogs = mutableSetOf<AlertDialog>()
    private val configuredPopups = mutableSetOf<WebView>()
    private val sessionMicOrigins = mutableSetOf<String>()
    private val noticeQueue = ArrayDeque<Notice>()
    private val prefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingAudioPermission: PendingAudioPermission? = null
    private var pendingAudioConsent: PendingMicConsent? = null
    private var pendingDownload: PendingDownload? = null
    private var blobTransfer: BlobTransfer? = null
    private var lastLoadedUrl: String = START_URL
    private var mainFrameLoadFailed = false
    private var showingSslError = false
    private var offlineShown = false
    private var progressBarTargetVisible = false
    private var firstContentReady = false
    private var spoofedUa: String = ""
    private var baseUserAgent: String = ""
    private var baseUseWideViewPort: Boolean? = null
    private var baseLoadWithOverviewMode: Boolean? = null
    private var baseSupportZoom: Boolean? = null
    private var baseBuiltInZoomControls: Boolean? = null
    private var baseDisplayZoomControls: Boolean? = null

    private var desktopSiteEnabled = false
    private var keepScreenOnEnabled = false
    private var biometricLockEnabled = false
    private var appUnlocked = true
    private var autoUnlockPromptPending = false
    private var biometricPromptBusy = false
    private var pendingCredentialAction: CredentialAction? = null
    private var settingsDialog: AppCompatDialog? = null
    private var settingsSheetRoot: View? = null
    private var settingsLockSwitch: SwitchCompat? = null
    private var settingsLockGraceSummary: TextView? = null
    private var settingsMicSummary: TextView? = null
    private var updatingSettingsSwitch = false
    private var pendingOpenSettingsAfterUnlock = false
    private var pendingShortcutActionAfterUnlock: String? = null

    private var lockGraceMs = DEFAULT_LOCK_GRACE_MS
    private var backgroundedAt = 0L
    private var ignoreNextStopForLock = false
    private var screenReceiverRegistered = false
    private var textZoomPercent = DEFAULT_TEXT_ZOOM
    private var amoledEnabled = false
    private var hideWebHeaderEnabled = false

    private var pendingCameraCaptureUri: Uri? = null
    private var pendingCameraCaptureFile: File? = null

    private var currentNotice: Notice? = null
    private val updateCallbacks = mutableListOf<(UpdateOutcome) -> Unit>()
    private var updateCheckInFlight = false
    private var latestReleaseTag: String? = null
    private var latestReleaseUrl: String? = null
    private var latestReleaseApkUrl: String? = null
    private var latestReleaseShaUrl: String? = null
    private var pendingUpdateInstall: PendingUpdateInstall? = null
    private var awaitingInstallPermission: UpdateOutcome.Available? = null
    private var installStarting = false
    private var customTabsWarmupConnection: CustomTabsServiceConnection? = null
    private var customTabsWarmupBound = false
    private var customTabsWarmupStarted = false
    private var lastShortcutSignature: String? = null

    private val appVersionName: String by lazy {
        runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "?"
    }

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            ignoreNextStopForLock = false
            val callback = filePathCallback
            filePathCallback = null
            val captureUri = pendingCameraCaptureUri
            val captureFile = pendingCameraCaptureFile
            pendingCameraCaptureUri = null
            pendingCameraCaptureFile = null
            val data = result.data
            val pickedFromPicker = data != null &&
                (data.clipData != null || (data.data != null && data.data != captureUri))
            val uris: Array<Uri>? = when {
                result.resultCode != RESULT_OK -> null
                pickedFromPicker -> {
                    runCatching { captureFile?.delete() }
                    WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
                }
                captureUri != null -> arrayOf(captureUri)
                else -> WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
            }
            if ((result.resultCode != RESULT_OK || pickedFromPicker) && captureFile != null) {
                runCatching { captureFile.delete() }
            }
            callback?.onReceiveValue(uris)
        }

    private val deviceCredentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            ignoreNextStopForLock = false
            val action = pendingCredentialAction
            pendingCredentialAction = null
            if (result.resultCode == RESULT_OK) {
                when (action) {
                    CredentialAction.Unlock -> completeUnlock()
                    CredentialAction.EnableLock -> {
                        setBiometricLockPreference(true)
                        appUnlocked = true
                        settingsLockSwitch?.isChecked = true
                        toast(R.string.msg_app_lock_enabled)
                    }
                    CredentialAction.ClearData -> showClearSiteDataConfirm()
                    null -> Unit
                }
            } else if (action == CredentialAction.EnableLock) {
                resetLockSwitch()
            }
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingAudioPermission
            pendingAudioPermission = null
            if (pending == null) return@registerForActivityResult
            if (granted) {
                handleTrustedAudioRequest(pending.request, pending.origin)
            } else {
                ShellApplication.recordEvent(this, "mic denied by OS for ${pending.origin}")
                pending.request.deny()
            }
        }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            if (biometricLockEnabled) {
                ShellApplication.recordEvent(this@MainActivity, "screen off: locking")
                lockNow(promptNow = false)
            }
        }
    }

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            val pending = pendingUpdateInstall ?: return
            if (pending.downloadId != id) return
            handleUpdateDownloadComplete(pending)
        }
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
        loadPreferences()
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
            setBackgroundColor(surfaceColor())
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
            setBackgroundColor(surfaceColor())
            setColorSchemeColors(ACCENT, TEXT_PRIMARY)
            setProgressBackgroundColorSchemeColor(CARD_SURFACE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnChildScrollUpCallback { _, child ->
                webCanScrollUp || (child?.canScrollVertically(-1) == true)
            }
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

        // Notice banner, lock overlay, and find bar are created lazily on first use
        rootContainer.addView(swipeRefreshLayout)
        rootContainer.addView(offlineView)
        rootContainer.addView(progressBar)
        rootContainer.addView(fullscreenContainer)
        setContentView(rootContainer)
        reportShortcutUsage(intent)
        applySecurityState()
        registerScreenOffReceiverIfNeeded()
        runCatching {
            ContextCompat.registerReceiver(
                this,
                downloadCompleteReceiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        // Toggle callback dynamically so Android 13–17 predictive back-to-home works at root
        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (biometricLockEnabled && !appUnlocked) {
                    moveTaskToBack(true)
                } else if (findBar?.visibility == View.VISIBLE) {
                    closeFindBar()
                } else if (customView != null) {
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

        when (intent?.action) {
            ACTION_OPEN_SETTINGS -> mainHandler.post { openSettingsSheet() }
            ACTION_SHARE_PAGE -> mainHandler.post { performSharePageAction() }
            ACTION_OPEN_EXTERNAL_PAGE -> mainHandler.post { performOpenExternalPageAction() }
        }
        mainHandler.post { maybeCheckWebViewFloor() }
        mainHandler.postDelayed({ maybeCheckForUpdatesOnLaunch() }, 1_500L)
        mainHandler.postDelayed({ warmupCustomTabs() }, 2_500L)
    }

    override fun onStart() {
        super.onStart()
        val connectivity = getSystemService(ConnectivityManager::class.java)
        if (connectivity != null) {
            runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) }
        }
        if (biometricLockEnabled) {
            val elapsed = if (backgroundedAt > 0L) SystemClock.elapsedRealtime() - backgroundedAt else 0L
            if (appUnlocked && backgroundedAt > 0L && elapsed >= lockGraceMs) {
                appUnlocked = false
                autoUnlockPromptPending = true
                ShellApplication.recordEvent(this, "lock grace expired after ${elapsed}ms")
            }
            backgroundedAt = 0L
        }
        if (biometricLockEnabled && !appUnlocked) {
            dismissSettingsSheet()
            dismissActivePopups()
            dismissTrackedAlertDialogs()
            showLockOverlay()
            if (pendingCredentialAction != null) {
                autoUnlockPromptPending = false
            } else if (autoUnlockPromptPending) {
                autoUnlockPromptPending = false
                mainHandler.post {
                    if (!isFinishing && !isDestroyed && biometricLockEnabled && !appUnlocked && pendingCredentialAction == null) {
                        attemptUnlock()
                    }
                }
            }
        }
    }

    override fun onStop() {
        mainHandler.removeCallbacks(autoRetryRunnable)
        if (biometricLockEnabled) {
            if (ignoreNextStopForLock) {
                ignoreNextStopForLock = false
            } else if (!biometricPromptBusy && pendingCredentialAction == null) {
                backgroundedAt = SystemClock.elapsedRealtime()
            }
        }
        val connectivity = getSystemService(ConnectivityManager::class.java)
        if (connectivity != null) {
            runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        reportShortcutUsage(intent)
        when (intent.action) {
            ACTION_RELOAD_FRESH -> {
                reloadFresh()
                return
            }
            ACTION_OPEN_SETTINGS -> {
                openSettingsSheet()
                return
            }
            ACTION_SHARE_PAGE -> {
                performSharePageAction()
                return
            }
            ACTION_OPEN_EXTERNAL_PAGE -> {
                performOpenExternalPageAction()
                return
            }
        }
        extractAllowedDeepLink(intent)?.let { url ->
            hideOfflineOverlay()
            lastLoadedUrl = url
            webView.loadUrl(url)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && ::webView.isInitialized && customView == null) {
            val locked = biometricLockEnabled && !appUnlocked
            val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
            if (locked) return super.dispatchKeyEvent(event)
            when {
                event.keyCode == KeyEvent.KEYCODE_ESCAPE && findBar?.visibility == View.VISIBLE -> {
                    closeFindBar()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_F && ctrlOrMeta -> {
                    openFindBar()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_F5 -> {
                    reloadCurrentPage()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_R && ctrlOrMeta -> {
                    if (event.isShiftPressed) reloadFresh() else reloadCurrentPage()
                    return true
                }
                event.keyCode == KeyEvent.KEYCODE_COMMA && ctrlOrMeta -> {
                    openSettingsSheet()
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
            setBackgroundColor(surfaceColor())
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
        clearPendingCameraCapture()
        closeFindBar(hideKeyboard = true)
        dismissTrackedAlertDialogs()
        pendingAudioPermission?.let { pending -> runCatching { pending.request.deny() } }
        pendingAudioPermission = null
        pendingAudioConsent = null

        ShellApplication.recordEvent(this, "recreating WebView after renderer loss")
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
            setBackgroundColor(surfaceColor())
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
            backCallback.isEnabled = customView != null ||
                webView.canGoBack() ||
                findBar?.visibility == View.VISIBLE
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
        closeFindBar(hideKeyboard = true)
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
        updateKeepScreenOn()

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
        updateKeepScreenOn()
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

    private fun openExternal(uri: Uri, source: String = "action", sourceView: WebView? = null) {
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        when (scheme) {
            "intent" -> {
                openSafeIntentUri(uri.toString(), sourceView)
                return
            }
            "javascript", "file", "content", "about", "blob", "data", "" -> {
                toast(R.string.msg_unsupported_link)
                return
            }
        }
        if ((scheme == "https" || scheme == "http") && openInCustomTab(uri, source)) return
        openExternalWithView(uri)
    }

    /** Routes outbound web links through dark-themed Chrome Custom Tabs while preserving browser security. */
    private fun openInCustomTab(uri: Uri, source: String): Boolean {
        return try {
            val darkColors = CustomTabColorSchemeParams.Builder()
                .setToolbarColor(SURFACE_DARK)
                .setSecondaryToolbarColor(CARD_SURFACE)
                .setNavigationBarColor(SURFACE_DARK)
                .build()
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
                .setDefaultColorSchemeParams(darkColors)
                .setStartAnimations(this, R.anim.popup_enter, R.anim.popup_exit)
                .setExitAnimations(this, R.anim.popup_enter, R.anim.popup_exit)
                .build()
            customTabsIntent.launchUrl(this, uri)
            ShellApplication.recordEvent(
                this,
                "custom tab opened [$source] ${sanitizedUrlForLog(uri.toString())}"
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun openExternalWithView(uri: Uri) {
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

    private fun openSafeIntentUri(rawUri: String, sourceView: WebView? = null) {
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
            // The fallback URL belongs to the page that raised the intent: keep it in the same
            // WebView (like a browser would) instead of popping Chrome Custom Tabs over the app.
            val target = sourceView ?: if (::webView.isInitialized && !isDestroyed) webView else null
            if (target != null) {
                ShellApplication.recordEvent(
                    this,
                    "intent fallback kept in WebView ${sanitizedUrlForLog(fallbackUri.toString())}"
                )
                target.loadUrl(fallbackUri.toString())
            } else {
                openExternalWithView(fallbackUri)
            }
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
        if (!isPopup) {
            runCatching { target.addJavascriptInterface(scrollStateBridge, SCROLL_BRIDGE_NAME) }
        }

        runCatching { target.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true) }
        if (!isPopup) {
            target.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                if (isDoneCounting) updateFindStatus(numberOfMatches, activeMatchOrdinal)
            }
        }

        target.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                val route = ShellHelpers.decideNavigation(
                    scheme = uri.scheme,
                    host = uri.host,
                    isForMainFrame = request.isForMainFrame,
                    hasGesture = request.hasGesture(),
                    isPopup = isPopup
                )
                when (route) {
                    ShellHelpers.NavigationRoute.WEBVIEW_ONLY -> {
                        val inApp = if (isPopup) {
                            ShellHelpers.isInAppUri(uri.scheme, uri.host)
                        } else {
                            ShellHelpers.isMainFrameInAppUri(uri.scheme, uri.host)
                        }
                        if (request.isForMainFrame && !inApp && (scheme == "https" || scheme == "http")) {
                            ShellApplication.recordEvent(
                                this@MainActivity,
                                "auto external nav kept in WebView${if (isPopup) " (popup)" else ""} " +
                                    sanitizedUrlForLog(uri.toString())
                            )
                        }
                        return false
                    }
                    ShellHelpers.NavigationRoute.BLOCK -> {
                        ShellApplication.recordEvent(
                            this@MainActivity,
                            "blocked automatic ${scheme.ifEmpty { "unknown" }} navigation${if (isPopup) " (popup)" else ""}"
                        )
                        return true
                    }
                    ShellHelpers.NavigationRoute.EXTERNAL -> {
                        // Only a user-tapped main-frame navigation reaches this branch.
                        // Popups keep OAuth hosts (including GitHub) in-app; main-frame GitHub links open in Custom Tabs.
                        openExternal(
                            uri,
                            source = if (isPopup) "popup link" else "page link",
                            sourceView = view
                        )
                        // A fresh popup whose very first navigation leaves the app (target=_blank to an external site)
                        // would otherwise stay open as a blank full-screen window; close it once handed off.
                        if (isPopup && (view.url.isNullOrBlank() || view.url == "about:blank")) {
                            mainHandler.post { onClose?.invoke() }
                        }
                        return true
                    }
                }
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (!isPopup) {
                    mainFrameLoadFailed = false
                    webCanScrollUp = false
                    if (url != null && url.startsWith("https://")) {
                        lastLoadedUrl = url
                    }
                    if (findBar?.visibility == View.VISIBLE) {
                        closeFindBar(hideKeyboard = true)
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
                    applyHeaderHider(view, url)
                    applyScrollTracker(view, url)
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
                    updateDynamicShortcuts()
                    applyHeaderHider(view, url)
                    applyScrollTracker(view, url)
                    kickWebViewDraw()
                } else {
                    onBackStateChanged?.invoke()
                }
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                if (!isPopup) {
                    updateBackCallbackState()
                    updateDynamicShortcuts()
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
                    ShellApplication.recordEvent(
                        this@MainActivity,
                        "main-frame error ${error.errorCode} ${error.description} @ ${sanitizedUrlForLog(view.url ?: lastLoadedUrl)}"
                    )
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
                    ShellApplication.recordEvent(
                        this@MainActivity,
                        "ssl error ${error.primaryError} @ ${sanitizedUrlForLog(error.url)}"
                    )
                    showOfflineOverlay(OfflineKind.Ssl)
                }
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                ShellApplication.recordEvent(
                    this@MainActivity,
                    "renderer gone (popup=$isPopup, crashed=${detail.didCrash()})"
                )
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
                clearPendingCameraCapture()
                cleanupStaleCameraCaptures()
                return try {
                    val contentIntent = params.createIntent().apply {
                        if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        }
                    }
                    // Strictly opt-in: only offer capture when the page explicitly accepts images/videos
                    val allowCapture = params.mode != FileChooserParams.MODE_OPEN_MULTIPLE
                    val wantsImage = allowCapture &&
                        ShellHelpers.acceptsExplicitImages(params.acceptTypes) &&
                        canLaunchCameraCapture(MediaStore.ACTION_IMAGE_CAPTURE)
                    val wantsVideo = !wantsImage && allowCapture &&
                        ShellHelpers.acceptsExplicitVideos(params.acceptTypes) &&
                        canLaunchCameraCapture(MediaStore.ACTION_VIDEO_CAPTURE)
                    val launchIntent = if (wantsImage || wantsVideo) {
                        val captureUri = createCameraCaptureTarget(if (wantsVideo) "mp4" else "jpg")
                        if (captureUri != null) {
                            pendingCameraCaptureUri = captureUri
                            val captureAction = if (wantsVideo) {
                                MediaStore.ACTION_VIDEO_CAPTURE
                            } else {
                                MediaStore.ACTION_IMAGE_CAPTURE
                            }
                            val captureIntent = Intent(captureAction).apply {
                                putExtra(MediaStore.EXTRA_OUTPUT, captureUri)
                                clipData = ClipData.newRawUri(
                                    getString(if (wantsVideo) R.string.cd_video_capture else R.string.cd_camera_capture),
                                    captureUri
                                )
                                addFlags(
                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                            val chooserTitle = getString(
                                if (wantsVideo) R.string.chooser_video_source else R.string.chooser_image_source
                            )
                            Intent.createChooser(contentIntent, chooserTitle).apply {
                                putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(captureIntent))
                            }
                        } else {
                            contentIntent
                        }
                    } else {
                        contentIntent
                    }
                    ignoreNextStopForLock = true
                    fileChooserLauncher.launch(launchIntent)
                    true
                } catch (_: Exception) {
                    ignoreNextStopForLock = false
                    filePathCallback = null
                    clearPendingCameraCapture()
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val wantsAudio = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                // Only the app's own origin may use the microphone; popups (OAuth etc.) and third-party frames never can
                val trustedOrigin = !isPopup &&
                    ShellHelpers.isTrustedMediaOrigin(request.origin?.scheme, request.origin?.host)
                if (!wantsAudio || !trustedOrigin) {
                    ShellApplication.recordEvent(
                        this@MainActivity,
                        "mic request denied (untrusted or unsupported) origin=${request.origin}"
                    )
                    request.deny()
                    return
                }
                val origin = request.origin?.toString()?.takeIf { it.isNotBlank() }
                    ?: "https://$START_HOST"
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    handleTrustedAudioRequest(request, origin)
                } else {
                    pendingAudioPermission = PendingAudioPermission(request, origin)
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
                    setBackgroundColor(surfaceColor())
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
                    setBackgroundColor(surfaceColor())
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
                configuredPopups.add(popupWebView)
                popupDialog.setContentView(popupRoot)
                popupDialog.setOnShowListener {
                    popupDialog.window?.setLayout(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                popupDialog.setOnDismissListener {
                    activePopups.remove(popupDialog)
                    configuredPopups.remove(popupWebView)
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
        val builder = alertDialogBuilder()
            .setTitle(host?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name))
        configure(builder)
        runCatching { showTrackedAlertDialog(builder) }.onFailure { onCancel() }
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
            val fileName = ShellHelpers.pickRemoteFileName(
                download.contentDisposition,
                guessedName,
                ShellHelpers.defaultExportName(download.mimeType, System.currentTimeMillis())
            )
            val cookies = CookieManager.getInstance().getCookie(download.url).orEmpty()
            val request = DownloadManager.Request(download.url.toUri()).apply {
                setMimeType(download.mimeType)
                if (cookies.isNotEmpty()) {
                    addRequestHeader("Cookie", cookies)
                }
                if (lastLoadedUrl.startsWith("https://")) {
                    addRequestHeader("Referer", lastLoadedUrl)
                }
                addRequestHeader("User-Agent", spoofedUa.ifBlank { download.userAgent.orEmpty() })
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            getSystemService(DownloadManager::class.java)?.enqueue(request)
            ShellApplication.recordEvent(this, "remote download started: $fileName")
            toast(getString(R.string.msg_downloading, fileName))
        } catch (error: Exception) {
            ShellApplication.recordEvent(this, "remote download failed: ${error.javaClass.simpleName}")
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
                if (ok) showExportSavedNotice(sink) else toast(R.string.msg_export_failed)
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
                if (ok) showExportSavedNotice(sink) else toast(R.string.msg_export_failed)
            }
        }
    }

    private fun showExportSavedNotice(sink: ExportSink) {
        enqueueNotice(
            Notice(
                message = getString(R.string.msg_saved_to_downloads, sink.fileName),
                actionLabel = getString(R.string.notice_action_open),
                action = { openSavedExport(sink) },
                secondaryActionLabel = getString(R.string.notice_action_share),
                secondaryAction = { shareSavedExport(sink) }
            )
        )
    }

    private fun exportShareUri(sink: ExportSink): Uri? {
        sink.shareUri?.let { return it }
        val file = sink.shareFile ?: return null
        return runCatching {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull()
    }

    private fun openSavedExport(sink: ExportSink) {
        val uri = exportShareUri(sink) ?: run {
            toast(R.string.msg_no_app_for_link)
            return
        }
        val mime = sink.mime.ifBlank { "application/octet-stream" }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }.onFailure { toast(R.string.msg_no_app_for_link) }
    }

    private fun shareSavedExport(sink: ExportSink) {
        val uri = exportShareUri(sink) ?: run {
            toast(R.string.msg_no_app_for_link)
            return
        }
        val mime = sink.mime.ifBlank { "application/octet-stream" }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, sink.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.share_file_chooser))) }
            .onFailure { toast(R.string.msg_no_app_for_link) }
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

    // ---------------------------------------------------------------------
    // Preferences, site profile, and screen-on state
    // ---------------------------------------------------------------------

    private fun loadPreferences() {
        desktopSiteEnabled = prefs.getBoolean(PREF_DESKTOP_SITE, false)
        keepScreenOnEnabled = prefs.getBoolean(PREF_KEEP_SCREEN_ON, false)
        biometricLockEnabled = prefs.getBoolean(PREF_BIOMETRIC_LOCK, false)
        lockGraceMs = prefs.getLong(PREF_LOCK_GRACE, DEFAULT_LOCK_GRACE_MS).let { saved ->
            if (saved in LOCK_GRACE_OPTIONS_MS) saved else DEFAULT_LOCK_GRACE_MS
        }
        textZoomPercent = prefs.getInt(PREF_TEXT_ZOOM, DEFAULT_TEXT_ZOOM)
            .coerceIn(MIN_TEXT_ZOOM, MAX_TEXT_ZOOM)
        amoledEnabled = prefs.getBoolean(PREF_AMOLED, false)
        hideWebHeaderEnabled = prefs.getBoolean(PREF_HIDE_WEB_HEADER, false)
        latestReleaseTag = prefs.getString(PREF_UPDATE_LATEST_TAG, null)
        latestReleaseUrl = prefs.getString(PREF_UPDATE_LATEST_URL, null)
        latestReleaseApkUrl = prefs.getString(PREF_UPDATE_LATEST_APK_URL, null)
        latestReleaseShaUrl = prefs.getString(PREF_UPDATE_LATEST_SHA_URL, null)
        appUnlocked = !biometricLockEnabled
        autoUnlockPromptPending = biometricLockEnabled
        if (biometricLockEnabled) {
            // Show the lock screen immediately instead of holding the splash behind it
            firstContentReady = true
        }
    }

    private fun surfaceColor(): Int = if (amoledEnabled) Color.BLACK else SURFACE_DARK

    private fun applySecurityState() {
        updateKeepScreenOn()
        if (biometricLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (biometricLockEnabled && !appUnlocked) {
            ensureLockOverlay().visibility = View.VISIBLE
        } else {
            lockOverlay?.visibility = View.GONE
        }
    }

    private fun setAmoledEnabled(enabled: Boolean) {
        if (amoledEnabled == enabled) return
        amoledEnabled = enabled
        prefs.edit { putBoolean(PREF_AMOLED, enabled) }
        applyAmoledSurfaces()
    }

    private fun setHideWebHeaderEnabled(enabled: Boolean) {
        if (hideWebHeaderEnabled == enabled) return
        hideWebHeaderEnabled = enabled
        prefs.edit { putBoolean(PREF_HIDE_WEB_HEADER, enabled) }
        applyHeaderHiderToAllWebViews()
    }

    /**
     * Best-effort DOM styling that hides the Antigravity web app's own top workspace bar
     * (`.app-brand` / header ancestor). Re-applies through a MutationObserver so SPA re-renders
     * stay hidden; disabling restores the original page immediately.
     */
    private fun applyHeaderHider(target: WebView, pageUrl: String? = target.url) {
        // When enabling, only inject into Antigravity's own HTTPS origin — never into Google/GitHub OAuth pages.
        val enabledHere = if (hideWebHeaderEnabled) {
            val uri = pageUrl?.let { runCatching { it.toUri() }.getOrNull() }
            uri != null && ShellHelpers.isTrustedMediaOrigin(uri.scheme, uri.host)
        } else {
            false
        }
        runCatching { target.evaluateJavascript(buildHeaderHiderScript(enabledHere), null) }
    }

    private fun applyHeaderHiderToAllWebViews() {
        if (::webView.isInitialized) applyHeaderHider(webView)
        configuredPopups.forEach { popup -> applyHeaderHider(popup) }
    }

    private fun buildHeaderHiderScript(enabled: Boolean): String {
        val flag = if (enabled) "true" else "false"
        return """
            (function() {
              var STYLE_ID = '__ag_shell_hide_header_style';
              var ATTR = 'data-ag-shell-hidden-header';
              var MARK = '__agShellHeaderHider';
              var enabled = $flag;
              function unhide() {
                try {
                  var hidden = document.querySelectorAll('[' + ATTR + ']');
                  for (var i = 0; i < hidden.length; i++) {
                    hidden[i].style.removeProperty('display');
                    hidden[i].removeAttribute(ATTR);
                  }
                  var style = document.getElementById(STYLE_ID);
                  if (style) style.remove();
                } catch (e) {}
                var state = window[MARK];
                if (state) {
                  if (state.observer) state.observer.disconnect();
                  if (state.timer) clearTimeout(state.timer);
                  window[MARK] = null;
                }
              }
              function apply() {
                var state = window[MARK];
                if (!state || !state.enabled) return;
                try {
                  var style = document.getElementById(STYLE_ID);
                  if (!style) {
                    style = document.createElement('style');
                    style.id = STYLE_ID;
                    (document.head || document.documentElement).appendChild(style);
                  }
                  style.textContent = 'ga-root .app-brand, .app-brand { display: none !important; }';
                  var brand = document.querySelector('.app-brand, .app-brand-content, img.app-brand-logo, img[alt="Google Antigravity"]');
                  if (!brand) return;
                  var target = brand;
                  var el = brand;
                  for (var depth = 0; depth < 6 && el && el.parentElement; depth++) {
                    var parent = el.parentElement;
                    if (parent === document.body || parent === document.documentElement) break;
                    var tag = parent.tagName;
                    if (tag === 'GA-ROOT' || tag === 'MAIN' || parent.id === 'main-content') break;
                    var rect = parent.getBoundingClientRect();
                    if (rect.height > 0 && rect.height <= 140 &&
                        rect.width >= Math.min(window.innerWidth * 0.75, 280) && rect.top <= 96) {
                      target = parent;
                      el = parent;
                    } else {
                      break;
                    }
                  }
                  if (target && !target.hasAttribute(ATTR)) {
                    target.setAttribute(ATTR, '1');
                    target.style.setProperty('display', 'none', 'important');
                  }
                } catch (e) {}
              }
              function schedule() {
                var state = window[MARK];
                if (!state || !state.enabled || state.timer) return;
                state.timer = setTimeout(function() {
                  state.timer = 0;
                  apply();
                }, 80);
              }
              if (!enabled) {
                unhide();
                return;
              }
              var state = window[MARK];
              if (!state) {
                state = { enabled: true, observer: null, timer: 0 };
                window[MARK] = state;
              }
              state.enabled = true;
              if (!state.observer) {
                try {
                  state.observer = new MutationObserver(schedule);
                  state.observer.observe(document.documentElement || document, { childList: true, subtree: true });
                } catch (e) {}
              }
              apply();
              if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', apply, { once: true });
              }
            })()
        """.trimIndent()
    }

    private fun applyScrollTracker(target: WebView, pageUrl: String? = target.url) {
        // Only run the DOM scroll scanner on in-app hosts so redirected external pages aren't touched.
        val uri = pageUrl?.let { runCatching { it.toUri() }.getOrNull() }
        if (uri == null || !ShellHelpers.isInAppUri(uri.scheme, uri.host)) {
            webCanScrollUp = false
            return
        }
        runCatching { target.evaluateJavascript(buildScrollTrackerScript(), null) }
    }

    /**
     * Tracks whether the page (window or any inner scroll container such as Antigravity's
     * `.ga-content`) is scrolled away from the top and reports changes through the
     * [SCROLL_BRIDGE_NAME] bridge. Pull-to-refresh consults this flag via
     * [SwipeRefreshLayout.setOnChildScrollUpCallback] so a downward drag used to scroll back up
     * never arms or triggers a reload.
     */
    private fun buildScrollTrackerScript(): String {
        val bridge = SCROLL_BRIDGE_NAME
        return """
            (function() {
              var BRIDGE = window['$bridge'];
              if (!BRIDGE || typeof BRIDGE.setCanScrollUp !== 'function') return;
              var existing = window.__agShellScrollTracker;
              if (existing && typeof existing.refresh === 'function') {
                try { existing.refresh(); } catch (e) {}
                return;
              }
              var scrolled = [];
              var last = null;
              function indexOfEl(el) {
                for (var i = 0; i < scrolled.length; i++) {
                  if (scrolled[i] === el) return i;
                }
                return -1;
              }
              function addEl(el) {
                if (!el || el.nodeType !== 1) return;
                if (el === document.documentElement || el === document.body) return;
                if (indexOfEl(el) === -1) scrolled.push(el);
              }
              function anyScrolled() {
                var root = document.scrollingElement || document.documentElement;
                if ((window.scrollY || window.pageYOffset || 0) > 0) return true;
                if (root && root.scrollTop > 0) return true;
                if (document.body && document.body.scrollTop > 0) return true;
                for (var i = scrolled.length - 1; i >= 0; i--) {
                  var el = scrolled[i];
                  if (!el || !el.isConnected) { scrolled.splice(i, 1); continue; }
                  if (el.scrollTop > 0) return true;
                  scrolled.splice(i, 1);
                }
                return false;
              }
              function report() {
                var can = anyScrolled();
                if (can === last) return;
                last = can;
                try { BRIDGE.setCanScrollUp(can); } catch (e) {}
              }
              function onScroll(ev) {
                var target = ev && ev.target;
                if (target && target.nodeType === 1 && target.scrollTop > 0) addEl(target);
                report();
              }
              function scan() {
                try {
                  var nodes = document.querySelectorAll('*');
                  for (var i = 0; i < nodes.length; i++) {
                    if (nodes[i].scrollTop > 0) addEl(nodes[i]);
                  }
                } catch (e) {}
              }
              window.__agShellScrollTracker = { refresh: report };
              document.addEventListener('scroll', onScroll, true);
              window.addEventListener('scroll', report, { passive: true });
              document.addEventListener('touchstart', report, { passive: true, capture: true });
              document.addEventListener('touchend', report, { passive: true, capture: true });
              scan();
              report();
            })()
        """.trimIndent()
    }

    private inner class ScrollStateBridge {
        @JavascriptInterface
        fun setCanScrollUp(canScrollUp: Boolean) {
            mainHandler.post { webCanScrollUp = canScrollUp }
        }
    }

    private fun applyAmoledSurfaces() {
        val surface = surfaceColor()
        if (::rootContainer.isInitialized) rootContainer.setBackgroundColor(surface)
        if (::swipeRefreshLayout.isInitialized) swipeRefreshLayout.setBackgroundColor(surface)
        if (::webView.isInitialized) webView.setBackgroundColor(surface)
        if (::offlineView.isInitialized) offlineView.setBackgroundColor(surface)
        lockOverlay?.setBackgroundColor(surface)
        configuredPopups.forEach { view -> runCatching { view.setBackgroundColor(surface) } }
        settingsSheetRoot?.background = ContextCompat.getDrawable(
            this,
            if (amoledEnabled) R.drawable.bg_sheet_amoled else R.drawable.bg_sheet
        )
    }

    private fun alertDialogBuilder(): AlertDialog.Builder =
        AlertDialog.Builder(
            this,
            if (amoledEnabled) R.style.Theme_AntigravityShell_Dialog_Amoled else R.style.Theme_AntigravityShell_Dialog
        )

    private fun setTextZoomPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_TEXT_ZOOM, MAX_TEXT_ZOOM)
        if (textZoomPercent == clamped) return
        textZoomPercent = clamped
        prefs.edit { putInt(PREF_TEXT_ZOOM, clamped) }
        applyTextZoomToAllWebViews()
    }

    private fun applyTextZoomToAllWebViews() {
        if (::webView.isInitialized) runCatching { webView.settings.textZoom = textZoomPercent }
        configuredPopups.forEach { view -> runCatching { view.settings.textZoom = textZoomPercent } }
    }

    private fun updateKeepScreenOn() {
        if (keepScreenOnEnabled || customView != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun setDesktopSiteEnabled(enabled: Boolean) {
        if (desktopSiteEnabled == enabled) return
        desktopSiteEnabled = enabled
        prefs.edit { putBoolean(PREF_DESKTOP_SITE, enabled) }
        applySiteProfileToAllWebViews(reload = true)
    }

    private fun applySiteProfileToAllWebViews(reload: Boolean) {
        val targets = buildList {
            if (::webView.isInitialized) add(webView)
            addAll(configuredPopups.toList())
        }
        targets.forEach { view ->
            runCatching {
                applyChromeIdentitySpoof(view.settings)
                if (reload) view.reload()
            }
        }
    }

    private fun setKeepScreenOnEnabled(enabled: Boolean) {
        keepScreenOnEnabled = enabled
        prefs.edit { putBoolean(PREF_KEEP_SCREEN_ON, enabled) }
        updateKeepScreenOn()
    }

    // ---------------------------------------------------------------------
    // Camera capture (strictly opt-in via image accept types)
    // ---------------------------------------------------------------------

    private fun canLaunchCameraCapture(action: String = MediaStore.ACTION_IMAGE_CAPTURE): Boolean = runCatching {
        Intent(action).resolveActivity(packageManager) != null
    }.getOrDefault(false)

    private fun createCameraCaptureTarget(extension: String = "jpg"): Uri? {
        return try {
            val dir = File(cacheDir, "captures").apply { if (!exists()) mkdirs() }
            val file = File(dir, "capture-${System.currentTimeMillis()}.$extension")
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            pendingCameraCaptureFile = file
            uri
        } catch (_: Exception) {
            pendingCameraCaptureFile = null
            null
        }
    }

    private fun cleanupStaleCameraCaptures() {
        runCatching {
            val dir = File(cacheDir, "captures")
            val cutoff = System.currentTimeMillis() - CAMERA_CAPTURE_TTL_MS
            dir.listFiles()?.forEach { file -> if (file.lastModified() < cutoff) file.delete() }
        }
    }

    private fun clearPendingCameraCapture() {
        pendingCameraCaptureUri = null
        pendingCameraCaptureFile?.let { file -> runCatching { if (file.exists()) file.delete() } }
        pendingCameraCaptureFile = null
    }

    // ---------------------------------------------------------------------
    // Notices (dismissible, queued, non-blocking)
    // ---------------------------------------------------------------------

    private fun createNoticeBanner(): View {
        val density = resources.displayMetrics.density
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_notice_banner)
            setPadding((14 * density).toInt(), (6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt())
            elevation = 6 * density
            visibility = View.GONE
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                marginStart = (12 * density).toInt()
                marginEnd = (12 * density).toInt()
                bottomMargin = (12 * density).toInt()
            }
        }
        noticeText = TextView(this).apply {
            textSize = 13f
            setTextColor(TEXT_PRIMARY)
            setLineSpacing(0f, 1.15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        noticeAction = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ACCENT)
            gravity = Gravity.CENTER
            minHeight = (40 * density).toInt()
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            background = resolveSelectableBackground(borderless = true)
            isClickable = true
            isFocusable = true
            setOnClickListener { dismissCurrentNotice(primary = true) }
        }
        noticeSecondaryAction = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ACCENT)
            gravity = Gravity.CENTER
            minHeight = (40 * density).toInt()
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            background = resolveSelectableBackground(borderless = true)
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            setOnClickListener { dismissCurrentNotice(secondary = true) }
        }
        noticeClose = TextView(this).apply {
            text = getString(R.string.notice_dismiss_symbol)
            textSize = 20f
            setTextColor(TEXT_SECONDARY)
            gravity = Gravity.CENTER
            minWidth = (40 * density).toInt()
            minHeight = (40 * density).toInt()
            contentDescription = getString(R.string.notice_dismiss)
            background = resolveSelectableBackground(borderless = true)
            isClickable = true
            isFocusable = true
            setOnClickListener { dismissCurrentNotice() }
        }
        noticeClose.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        banner.addView(noticeText)
        banner.addView(noticeSecondaryAction)
        banner.addView(noticeAction)
        banner.addView(noticeClose)
        return banner
    }

    private fun ensureNoticeBanner(): View {
        if (!::noticeBanner.isInitialized) {
            noticeBanner = createNoticeBanner()
            if (::rootContainer.isInitialized) {
                rootContainer.addView(noticeBanner, minOf(1, rootContainer.childCount))
            }
        }
        return noticeBanner
    }

    private fun enqueueNotice(notice: Notice) {
        noticeQueue.addLast(notice)
        if (currentNotice != null || !::rootContainer.isInitialized) return
        ensureNoticeBanner()
        showNextNotice()
    }

    private fun showNextNotice() {
        if (currentNotice != null) return
        val notice = noticeQueue.removeFirstOrNull() ?: return
        if (!::noticeBanner.isInitialized) ensureNoticeBanner()
        currentNotice = notice
        noticeText.text = notice.message
        val hasAction = notice.action != null && !notice.actionLabel.isNullOrBlank()
        val hasSecondary = notice.secondaryAction != null && !notice.secondaryActionLabel.isNullOrBlank()
        noticeAction.visibility = if (hasAction) View.VISIBLE else View.GONE
        if (hasAction) noticeAction.text = notice.actionLabel
        noticeSecondaryAction.visibility = if (hasSecondary) View.VISIBLE else View.GONE
        if (hasSecondary) noticeSecondaryAction.text = notice.secondaryActionLabel
        noticeBanner.animate().cancel()
        noticeBanner.alpha = 0f
        noticeBanner.translationY = 12f * resources.displayMetrics.density
        noticeBanner.visibility = View.VISIBLE
        noticeBanner.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(200L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun dismissCurrentNotice(primary: Boolean = false, secondary: Boolean = false) {
        val notice = currentNotice ?: return
        currentNotice = null
        runCatching { notice.onDismiss?.invoke() }
        if (primary) runCatching { notice.action?.invoke() }
        if (secondary) runCatching { notice.secondaryAction?.invoke() }
        if (!::noticeBanner.isInitialized) return
        noticeBanner.animate().cancel()
        noticeBanner.animate()
            .alpha(0f)
            .translationY(12f * resources.displayMetrics.density)
            .setDuration(150L)
            .withEndAction {
                if (currentNotice == null) {
                    noticeBanner.visibility = View.GONE
                    noticeBanner.alpha = 1f
                    noticeBanner.translationY = 0f
                    showNextNotice()
                }
            }
            .start()
    }

    // ---------------------------------------------------------------------
    // In-app update check (GitHub Releases, non-blocking)
    // ---------------------------------------------------------------------

    private fun maybeCheckForUpdatesOnLaunch() {
        if (biometricLockEnabled && !appUnlocked) return
        val now = System.currentTimeMillis()
        val lastSuccess = prefs.getLong(PREF_UPDATE_LAST_SUCCESS, 0L)
        val lastAttempt = prefs.getLong(PREF_UPDATE_LAST_ATTEMPT, 0L)
        if (now - lastSuccess < UPDATE_CHECK_INTERVAL_MS) return
        if (now - lastAttempt < UPDATE_RETRY_INTERVAL_MS) return
        checkForUpdates(silent = true)
    }

    private fun checkForUpdates(silent: Boolean, callback: ((UpdateOutcome) -> Unit)? = null) {
        if (callback != null) updateCallbacks.add(callback)
        if (updateCheckInFlight) return
        if (!hasInternetNetwork()) {
            val pending = updateCallbacks.toList()
            updateCallbacks.clear()
            pending.forEach { it(UpdateOutcome.Failed) }
            return
        }
        updateCheckInFlight = true
        prefs.edit { putLong(PREF_UPDATE_LAST_ATTEMPT, System.currentTimeMillis()) }
        val currentVersion = appVersionName
        networkExecutor.execute {
            val release = fetchLatestRelease()
            val outcome = if (release == null) {
                UpdateOutcome.Failed
            } else {
                prefs.edit {
                    putLong(PREF_UPDATE_LAST_SUCCESS, System.currentTimeMillis())
                    putString(PREF_UPDATE_LATEST_TAG, release.tag)
                    putString(PREF_UPDATE_LATEST_URL, release.pageUrl)
                    if (release.apkUrl != null) putString(PREF_UPDATE_LATEST_APK_URL, release.apkUrl) else remove(PREF_UPDATE_LATEST_APK_URL)
                    if (release.sha256Url != null) putString(PREF_UPDATE_LATEST_SHA_URL, release.sha256Url) else remove(PREF_UPDATE_LATEST_SHA_URL)
                }
                if (ShellHelpers.isNewerVersion(currentVersion, release.tag)) {
                    UpdateOutcome.Available(release.tag, release.pageUrl, release.apkUrl, release.sha256Url)
                } else {
                    UpdateOutcome.UpToDate(release.tag)
                }
            }
            mainHandler.post {
                updateCheckInFlight = false
                val pending = updateCallbacks.toList()
                updateCallbacks.clear()
                if (isDestroyed) return@post
                when (outcome) {
                    is UpdateOutcome.Available -> {
                        latestReleaseTag = outcome.tag
                        latestReleaseUrl = outcome.url
                        latestReleaseApkUrl = outcome.apkUrl
                        latestReleaseShaUrl = outcome.sha256Url
                        ShellApplication.recordEvent(this, "update available ${outcome.tag}")
                        if (silent) showUpdateNoticeIfNeeded(outcome)
                    }
                    is UpdateOutcome.UpToDate -> {
                        latestReleaseTag = outcome.tag
                        latestReleaseUrl = null
                        latestReleaseApkUrl = null
                        latestReleaseShaUrl = null
                    }
                    UpdateOutcome.Failed -> {
                        ShellApplication.recordEvent(this, "update check failed")
                    }
                }
                pending.forEach { it(outcome) }
            }
        }
    }

    private fun fetchLatestRelease(): ReleaseInfo? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(UPDATE_CHECK_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = HTTP_CONNECT_TIMEOUT_MS
                readTimeout = HTTP_READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "AntigravityAndroidClient/$appVersionName")
            }
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val builder = StringBuilder()
                val buffer = CharArray(4096)
                var total = 0
                while (total < MAX_RELEASE_RESPONSE_CHARS) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    builder.append(buffer, 0, read)
                    total += read
                }
                builder.toString()
            }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty()) return null
            val htmlUrl = json.optString("html_url").trim()
            val pageUrl = if (isGitHubHttpsUrl(htmlUrl)) {
                htmlUrl
            } else {
                "$RELEASES_PAGE_URL/tag/${Uri.encode(tag)}"
            }
            var apkUrl: String? = null
            var shaUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    val name = asset.optString("name").lowercase(Locale.US)
                    val assetUrl = asset.optString("browser_download_url").trim()
                    if (!isGitHubHttpsUrl(assetUrl)) continue
                    if (name.endsWith(".apk.sha256")) {
                        shaUrl = assetUrl
                    } else if (name.endsWith(".apk")) {
                        apkUrl = assetUrl
                    }
                }
            }
            ReleaseInfo(tag, pageUrl, apkUrl, shaUrl)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun availableUpdate(): UpdateOutcome.Available? {
        val tag = latestReleaseTag ?: return null
        val pageUrl = latestReleaseUrl ?: return null
        if (!ShellHelpers.isNewerVersion(appVersionName, tag)) return null
        return UpdateOutcome.Available(tag, pageUrl, latestReleaseApkUrl, latestReleaseShaUrl)
    }

    private fun showUpdateNoticeIfNeeded(outcome: UpdateOutcome.Available) {
        val dismissedTag = prefs.getString(PREF_UPDATE_DISMISSED_TAG, null)
        if (dismissedTag == outcome.tag) return
        val canInstall = !outcome.apkUrl.isNullOrBlank() && !outcome.sha256Url.isNullOrBlank()
        enqueueNotice(
            Notice(
                message = getString(R.string.notice_update_available, outcome.tag),
                actionLabel = getString(if (canInstall) R.string.notice_action_install else R.string.notice_action_view),
                action = {
                    if (canInstall) promptInstallUpdate(outcome) else openExternal(outcome.url.toUri())
                },
                onDismiss = { prefs.edit { putString(PREF_UPDATE_DISMISSED_TAG, outcome.tag) } }
            )
        )
    }

    // ---------------------------------------------------------------------
    // Verified in-app update install (DownloadManager + SHA-256 + signer check)
    // ---------------------------------------------------------------------

    private fun promptInstallUpdate(update: UpdateOutcome.Available) {
        if (pendingUpdateInstall != null || installStarting) {
            toast(R.string.update_download_in_progress)
            return
        }
        val installable = !update.apkUrl.isNullOrBlank() && !update.sha256Url.isNullOrBlank()
        showTrackedAlertDialog(
            alertDialogBuilder()
                .setTitle(getString(R.string.update_install_title, update.tag))
                .setMessage(if (installable) R.string.update_install_message else R.string.update_install_manual_message)
                .setPositiveButton(if (installable) R.string.update_install_confirm else R.string.update_release_button) { _, _ ->
                    if (installable) ensureInstallPermissionAndDownload(update) else openExternal(update.url.toUri())
                }
                .setNeutralButton(R.string.update_install_release_page) { _, _ -> openExternal(update.url.toUri()) }
                .setNegativeButton(android.R.string.cancel, null)
        )
    }

    private fun ensureInstallPermissionAndDownload(update: UpdateOutcome.Available) {
        if (!packageManager.canRequestPackageInstalls()) {
            awaitingInstallPermission = update
            showTrackedAlertDialog(
                alertDialogBuilder()
                    .setTitle(R.string.update_permission_title)
                    .setMessage(R.string.update_permission_message)
                    .setPositiveButton(R.string.update_permission_open) { _, _ -> openInstallPermissionSettings() }
                    .setNegativeButton(android.R.string.cancel) { _, _ -> awaitingInstallPermission = null }
                    .setOnCancelListener { awaitingInstallPermission = null }
                    .setCancelable(true)
            )
            return
        }
        startVerifiedUpdateDownload(update)
    }

    private fun openInstallPermissionSettings() {
        ignoreNextStopForLock = true
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())
        if (runCatching { startActivity(intent) }.isFailure) {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS)
            if (runCatching { startActivity(fallback) }.isFailure) {
                ignoreNextStopForLock = false
                toast(R.string.msg_no_app_for_link)
            }
        }
    }

    private fun startVerifiedUpdateDownload(update: UpdateOutcome.Available) {
        val apkUrl = update.apkUrl
        val shaUrl = update.sha256Url
        if (apkUrl.isNullOrBlank() || shaUrl.isNullOrBlank()) {
            openExternal(update.url.toUri())
            return
        }
        if (pendingUpdateInstall != null || installStarting) {
            toast(R.string.update_download_in_progress)
            return
        }
        if (!isGitHubHttpsUrl(apkUrl) || !isGitHubHttpsUrl(shaUrl)) {
            toast(R.string.update_verify_failed)
            return
        }
        installStarting = true
        networkExecutor.execute {
            val checksum = fetchRemoteText(shaUrl, UPDATE_CHECKSUM_MAX_CHARS)
                ?.let { ShellHelpers.parseSha256Checksum(it) }
            mainHandler.post {
                installStarting = false
                if (isDestroyed || isFinishing) return@post
                if (checksum == null) {
                    ShellApplication.recordEvent(this, "update checksum fetch failed for ${update.tag}")
                    toast(R.string.update_checksum_failed)
                    return@post
                }
                enqueueUpdateDownload(update, apkUrl, checksum)
            }
        }
    }

    private fun fetchRemoteText(rawUrl: String, maxChars: Int): String? {
        if (!isGitHubHttpsUrl(rawUrl)) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = HTTP_CONNECT_TIMEOUT_MS
                readTimeout = HTTP_READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AntigravityAndroidClient/$appVersionName")
                setRequestProperty("Accept", "text/plain, application/octet-stream")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(1024)
                val builder = StringBuilder()
                var total = 0
                while (total < maxChars) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    val allowed = minOf(read, maxChars - total)
                    builder.append(buffer, 0, allowed)
                    total += allowed
                }
                builder.toString()
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun isGitHubHttpsUrl(raw: String?): Boolean {
        val uri = runCatching { raw?.toUri() }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("github.com", ignoreCase = true)
    }

    private fun enqueueUpdateDownload(
        update: UpdateOutcome.Available,
        apkUrl: String,
        expectedSha256: String
    ) {
        try {
            val dm = getSystemService(DownloadManager::class.java)
            val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (dm == null || dir == null) {
                toast(R.string.update_download_failed)
                return
            }
            if (!dir.exists()) dir.mkdirs()
            val safeTag = ShellHelpers.sanitizeFileName(update.tag, "update")
            val target = File(dir, "antigravity-update-$safeTag.apk")
            runCatching { if (target.exists()) target.delete() }
            val request = DownloadManager.Request(apkUrl.toUri()).apply {
                setTitle(getString(R.string.app_name))
                setMimeType("application/vnd.android.package-archive")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalFilesDir(this@MainActivity, Environment.DIRECTORY_DOWNLOADS, target.name)
            }
            val id = dm.enqueue(request)
            pendingUpdateInstall = PendingUpdateInstall(update.tag, id, expectedSha256, target, update.url)
            ShellApplication.recordEvent(this, "update download started ${update.tag}")
            toast(R.string.update_download_started)
        } catch (_: Exception) {
            ShellApplication.recordEvent(this, "update download failed to start")
            toast(R.string.update_download_failed)
        }
    }

    private fun handleUpdateDownloadComplete(pending: PendingUpdateInstall) {
        val dm = getSystemService(DownloadManager::class.java)
        val status = runCatching {
            dm?.query(DownloadManager.Query().setFilterById(pending.downloadId))?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                } else {
                    -1
                }
            } ?: -1
        }.getOrDefault(-1)
        if (status != DownloadManager.STATUS_SUCCESSFUL) {
            pendingUpdateInstall = null
            ShellApplication.recordEvent(this, "update download failed status=$status")
            toast(R.string.update_download_failed)
            return
        }
        ioExecutor.execute {
            val result = verifyDownloadedUpdate(pending)
            mainHandler.post {
                pendingUpdateInstall = null
                if (isDestroyed || isFinishing) return@post
                when (result) {
                    is UpdateVerifyResult.Ready -> launchVerifiedInstaller(result.file, pending.releaseUrl)
                    UpdateVerifyResult.ChecksumMismatch -> {
                        runCatching { pending.file.delete() }
                        ShellApplication.recordEvent(this, "update checksum mismatch ${pending.tag}")
                        showUpdateInstallError(R.string.update_checksum_failed, pending.releaseUrl)
                    }
                    UpdateVerifyResult.SignatureMismatch -> {
                        runCatching { pending.file.delete() }
                        ShellApplication.recordEvent(this, "update signature mismatch ${pending.tag}")
                        showUpdateInstallError(R.string.update_signature_failed, pending.releaseUrl)
                    }
                    UpdateVerifyResult.InvalidPackage -> {
                        runCatching { pending.file.delete() }
                        ShellApplication.recordEvent(this, "update invalid package ${pending.tag}")
                        showUpdateInstallError(R.string.update_invalid_package, pending.releaseUrl)
                    }
                    UpdateVerifyResult.IoError -> {
                        ShellApplication.recordEvent(this, "update verify io error ${pending.tag}")
                        showUpdateInstallError(R.string.update_verify_failed, pending.releaseUrl)
                    }
                }
            }
        }
    }

    private fun verifyDownloadedUpdate(pending: PendingUpdateInstall): UpdateVerifyResult {
        return try {
            if (!pending.file.exists()) return UpdateVerifyResult.IoError
            val actual = MessageDigest.getInstance("SHA-256").let { digest ->
                pending.file.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                    }
                }
                ShellHelpers.bytesToHex(digest.digest())
            }
            if (!actual.equals(pending.expectedSha256, ignoreCase = true)) {
                return UpdateVerifyResult.ChecksumMismatch
            }
            @Suppress("DEPRECATION")
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val archive = packageManager.getPackageArchiveInfo(pending.file.absolutePath, flags)
                ?: return UpdateVerifyResult.InvalidPackage
            if (archive.packageName != packageName) return UpdateVerifyResult.InvalidPackage
            if (packageVersionCode(archive) <= appVersionCode()) return UpdateVerifyResult.InvalidPackage
            val archiveDigest = signingCertSha256(archive) ?: return UpdateVerifyResult.SignatureMismatch
            val currentDigest = signingCertSha256(packageManager.getPackageInfo(packageName, flags))
                ?: return UpdateVerifyResult.SignatureMismatch
            if (!archiveDigest.equals(currentDigest, ignoreCase = true)) {
                return UpdateVerifyResult.SignatureMismatch
            }
            UpdateVerifyResult.Ready(pending.file)
        } catch (_: Exception) {
            UpdateVerifyResult.IoError
        }
    }

    @Suppress("DEPRECATION")
    private fun signingCertSha256(info: PackageInfo): String? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return null
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures
        }
        val first = signatures?.firstOrNull() ?: return null
        return ShellHelpers.sha256Hex(first.toByteArray())
    }

    @Suppress("DEPRECATION")
    private fun packageVersionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    private fun launchVerifiedInstaller(file: File, releaseUrl: String) {
        try {
            val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ignoreNextStopForLock = true
            startActivity(intent)
            ShellApplication.recordEvent(this, "update installer launched")
        } catch (_: Exception) {
            ignoreNextStopForLock = false
            ShellApplication.recordEvent(this, "update installer unavailable")
            showUpdateInstallError(R.string.update_install_unavailable, releaseUrl)
        }
    }

    private fun showUpdateInstallError(@StringRes messageRes: Int, releaseUrl: String) {
        if (isFinishing || isDestroyed) return
        showTrackedAlertDialog(
            alertDialogBuilder()
                .setTitle(R.string.update_error_title)
                .setMessage(messageRes)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.update_release_button) { _, _ -> openExternal(releaseUrl.toUri()) }
        )
    }

    // ---------------------------------------------------------------------
    // WebView version floor warning
    // ---------------------------------------------------------------------

    private fun maybeCheckWebViewFloor() {
        val info = runCatching { WebViewCompat.getCurrentWebViewPackage(this) }.getOrNull() ?: return
        val versionName = info.versionName ?: return
        val major = ShellHelpers.parseMajorVersion(versionName)
        if (major <= 0 || major >= MIN_WEBVIEW_MAJOR) return
        if (prefs.getInt(PREF_WEBVIEW_DISMISSED_MAJOR, -1) == major) return
        enqueueNotice(
            Notice(
                message = getString(R.string.notice_webview_outdated, versionName),
                actionLabel = getString(R.string.notice_webview_action),
                action = { openWebViewUpdate(info.packageName) },
                onDismiss = { prefs.edit { putInt(PREF_WEBVIEW_DISMISSED_MAJOR, major) } }
            )
        )
    }

    private fun openWebViewUpdate(webViewPackage: String) {
        val market = Intent(Intent.ACTION_VIEW, "market://details?id=$webViewPackage".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
        if (runCatching { startActivity(market) }.isSuccess) return
        openExternal("https://play.google.com/store/apps/details?id=$webViewPackage".toUri())
    }

    // ---------------------------------------------------------------------
    // Find in page, page actions, dynamic shortcuts, Custom Tabs warmup
    // ---------------------------------------------------------------------

    private fun openFindBar() {
        if (biometricLockEnabled && !appUnlocked) return
        if (customView != null || offlineShown || isFinishing || isDestroyed) return
        val bar = ensureFindBar()
        if (bar.visibility != View.VISIBLE) {
            bar.animate().cancel()
            bar.alpha = 0f
            bar.translationY = -8f * resources.displayMetrics.density
            bar.visibility = View.VISIBLE
            bar.animate().alpha(1f).translationY(0f).setDuration(160L).start()
            updateBackCallbackState()
        }
        val input = findInput
        if (input != null) {
            input.requestFocus()
            input.selectAll()
            mainHandler.post {
                getSystemService(InputMethodManager::class.java)
                    ?.showSoftInput(input, 0)
            }
        }
    }

    private fun ensureFindBar(): View {
        val existing = findBar
        if (existing != null) return existing
        val density = resources.displayMetrics.density
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_notice_banner)
            elevation = 8 * density
            setPadding((14 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
            visibility = View.GONE
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply {
                marginStart = (10 * density).toInt()
                marginEnd = (10 * density).toInt()
                topMargin = (8 * density).toInt()
            }
        }
        val input = EditText(this).apply {
            hint = getString(R.string.find_hint)
            setHintTextColor(TEXT_TERTIARY)
            setTextColor(TEXT_PRIMARY)
            textSize = 15f
            isSingleLine = true
            background = null
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    webView.findNext(true)
                    true
                } else {
                    false
                }
            }
            doAfterTextChanged { text ->
                val query = text?.toString().orEmpty()
                if (query.isEmpty()) {
                    webView.clearMatches()
                    findStatus?.text = ""
                } else {
                    webView.findAllAsync(query)
                }
            }
        }
        val status = TextView(this).apply {
            textSize = 12f
            setTextColor(TEXT_SECONDARY)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = (6 * density).toInt()
                marginEnd = (4 * density).toInt()
            }
        }
        val prev = createFindButton(R.string.find_prev_symbol, R.string.find_prev) { webView.findNext(false) }
        val next = createFindButton(R.string.find_next_symbol, R.string.find_next) { webView.findNext(true) }
        val close = createFindButton(R.string.find_close_symbol, R.string.find_close) { closeFindBar() }
        bar.addView(input)
        bar.addView(status)
        bar.addView(prev)
        bar.addView(next)
        bar.addView(close)
        findBar = bar
        findInput = input
        findStatus = status
        if (::rootContainer.isInitialized) {
            rootContainer.addView(bar, minOf(1, rootContainer.childCount))
        }
        return bar
    }

    private fun createFindButton(
        @StringRes labelRes: Int,
        @StringRes descriptionRes: Int,
        onClick: () -> Unit
    ): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = getString(labelRes)
            textSize = 20f
            setTextColor(TEXT_PRIMARY)
            gravity = Gravity.CENTER
            minWidth = (40 * density).toInt()
            minHeight = (40 * density).toInt()
            contentDescription = getString(descriptionRes)
            background = resolveSelectableBackground(borderless = true)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun updateFindStatus(totalMatches: Int, activeMatchOrdinal: Int) {
        val status = findStatus ?: return
        status.text = when {
            totalMatches > 0 -> getString(R.string.find_match_status, activeMatchOrdinal + 1, totalMatches)
            findInput?.text?.isNotEmpty() == true -> getString(R.string.find_no_matches)
            else -> ""
        }
    }

    private fun closeFindBar(hideKeyboard: Boolean = false) {
        val bar = findBar ?: return
        if (findInput?.text?.isNotEmpty() == true) {
            webView.clearMatches()
        }
        val input = findInput
        val imm = getSystemService(InputMethodManager::class.java)
        if (input != null) {
            imm?.hideSoftInputFromWindow(input.windowToken, 0)
            input.setText("")
            input.clearFocus()
        }
        if (hideKeyboard) {
            imm?.hideSoftInputFromWindow(bar.windowToken, 0)
        }
        findStatus?.text = ""
        bar.animate().cancel()
        bar.visibility = View.GONE
        bar.alpha = 0f
        updateBackCallbackState()
    }

    private fun currentPageUrl(): String {
        val current = if (::webView.isInitialized) webView.url else null
        return current?.takeIf { it.startsWith("https://") } ?: lastLoadedUrl
    }

    private fun shareCurrentPage() {
        if (biometricLockEnabled && !appUnlocked) {
            pendingShortcutActionAfterUnlock = ACTION_SHARE_PAGE
            return
        }
        val url = currentPageUrl()
        if (url.isBlank()) {
            toast(R.string.msg_unsupported_link)
            return
        }
        val title = (if (::webView.isInitialized) webView.title else null)
            ?.takeIf { it.isNotBlank() }
            ?: getString(R.string.app_name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title\n$url")
        }
        runCatching { startActivity(Intent.createChooser(send, getString(R.string.share_page_chooser))) }
            .onFailure { toast(R.string.msg_no_app_for_link) }
    }

    private fun copyCurrentPageLink() {
        if (biometricLockEnabled && !appUnlocked) return
        val url = currentPageUrl()
        if (!url.startsWith("https://")) {
            toast(R.string.msg_unsupported_link)
            return
        }
        val clipboard = getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            toast(R.string.msg_unsupported_link)
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), url))
        toast(R.string.msg_link_copied)
    }

    private fun printCurrentPage() {
        if (biometricLockEnabled && !appUnlocked) return
        if (!::webView.isInitialized) return
        val printManager = getSystemService(PrintManager::class.java)
        if (printManager == null) {
            toast(R.string.msg_print_unavailable)
            return
        }
        dismissSettingsSheet()
        val rawTitle = webView.title?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name)
        val jobName = ShellHelpers.sanitizeFileName(rawTitle, getString(R.string.app_name))
        runCatching {
            val adapter = webView.createPrintDocumentAdapter(jobName)
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            ShellApplication.recordEvent(this, "print/pdf started")
        }.onFailure {
            toast(R.string.msg_print_unavailable)
        }
    }

    private fun openCurrentPageInBrowser() {
        if (biometricLockEnabled && !appUnlocked) {
            pendingShortcutActionAfterUnlock = ACTION_OPEN_EXTERNAL_PAGE
            return
        }
        val url = currentPageUrl()
        if (!url.startsWith("https://")) {
            toast(R.string.msg_unsupported_link)
            return
        }
        openInBrowserExternally(url.toUri())
    }

    private fun performSharePageAction() {
        shareCurrentPage()
    }

    private fun performOpenExternalPageAction() {
        openCurrentPageInBrowser()
    }

    private fun updateDynamicShortcuts() {
        if (!::webView.isInitialized) return
        val url = webView.url?.takeIf { it.startsWith("https://") } ?: lastLoadedUrl
        val title = webView.title?.trim().orEmpty()
        val signature = "$url|$title"
        if (signature == lastShortcutSignature) return
        lastShortcutSignature = signature
        runCatching {
            val shareLong = if (title.isNotBlank()) {
                getString(R.string.shortcut_share_titled, title.take(28))
            } else {
                getString(R.string.shortcut_share_long)
            }
            val shortcuts = listOf(
                ShortcutInfoCompat.Builder(this, "share_page")
                    .setShortLabel(getString(R.string.shortcut_share_short))
                    .setLongLabel(shareLong)
                    .setIcon(IconCompat.createWithResource(this, R.drawable.ic_share_shortcut))
                    .setIntent(shortcutIntent(ACTION_SHARE_PAGE))
                    .build(),
                ShortcutInfoCompat.Builder(this, "open_browser")
                    .setShortLabel(getString(R.string.shortcut_open_short))
                    .setLongLabel(getString(R.string.shortcut_open_long))
                    .setIcon(IconCompat.createWithResource(this, R.drawable.ic_open_browser_shortcut))
                    .setIntent(shortcutIntent(ACTION_OPEN_EXTERNAL_PAGE))
                    .build(),
                ShortcutInfoCompat.Builder(this, "reload_fresh")
                    .setShortLabel(getString(R.string.shortcut_reload_short))
                    .setLongLabel(getString(R.string.shortcut_reload_long))
                    .setIcon(IconCompat.createWithResource(this, R.drawable.ic_launcher_foreground))
                    .setIntent(shortcutIntent(ACTION_RELOAD_FRESH))
                    .build(),
                ShortcutInfoCompat.Builder(this, "settings")
                    .setShortLabel(getString(R.string.shortcut_settings_short))
                    .setLongLabel(getString(R.string.shortcut_settings_long))
                    .setIcon(IconCompat.createWithResource(this, R.drawable.ic_settings_shortcut))
                    .setIntent(shortcutIntent(ACTION_OPEN_SETTINGS))
                    .build()
            )
            val limit = ShortcutManagerCompat.getMaxShortcutCountPerActivity(this)
            ShortcutManagerCompat.setDynamicShortcuts(
                this,
                if (limit > 0) shortcuts.take(limit) else shortcuts
            )
        }
    }

    private fun shortcutIntent(action: String): Intent =
        Intent(this, MainActivity::class.java).apply {
            this.action = action
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

    private fun reportShortcutUsage(intent: Intent?) {
        val id = when (intent?.action) {
            ACTION_RELOAD_FRESH -> "reload_fresh"
            ACTION_OPEN_SETTINGS -> "settings"
            ACTION_SHARE_PAGE -> "share_page"
            ACTION_OPEN_EXTERNAL_PAGE -> "open_browser"
            else -> null
        } ?: return
        runCatching { ShortcutManagerCompat.reportShortcutUsed(this, id) }
    }

    private fun warmupCustomTabs() {
        if (customTabsWarmupStarted || isFinishing || isDestroyed) return
        if (biometricLockEnabled && !appUnlocked) return
        customTabsWarmupStarted = true
        val browserPackage = runCatching { CustomTabsClient.getPackageName(this, null) }.getOrNull() ?: return
        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
                runCatching { client.warmup(0L) }
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        customTabsWarmupConnection = connection
        customTabsWarmupBound = runCatching {
            CustomTabsClient.bindCustomTabsService(this, browserPackage, connection)
        }.getOrDefault(false)
        if (!customTabsWarmupBound) customTabsWarmupConnection = null
    }

    private fun unbindCustomTabsWarmup() {
        val connection = customTabsWarmupConnection
        customTabsWarmupConnection = null
        if (customTabsWarmupBound && connection != null) {
            runCatching { unbindService(connection) }
        }
        customTabsWarmupBound = false
    }

    // ---------------------------------------------------------------------
    // Per-origin microphone consent
    // ---------------------------------------------------------------------

    private fun handleTrustedAudioRequest(request: PermissionRequest, origin: String) {
        if (origin in sessionMicOrigins) {
            ShellApplication.recordEvent(this, "mic granted for session $origin")
            request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
            return
        }
        if (pendingAudioConsent != null) {
            request.deny()
            return
        }
        if (isFinishing || isDestroyed) {
            request.deny()
            return
        }
        pendingAudioConsent = PendingMicConsent(request, origin)
        val host = runCatching { origin.toUri().host }.getOrNull()?.takeIf { it.isNotBlank() } ?: origin
        val builder = alertDialogBuilder()
            .setTitle(getString(R.string.mic_prompt_title, host))
            .setMessage(R.string.mic_prompt_message)
            .setPositiveButton(R.string.mic_allow_once) { _, _ ->
                val pending = pendingAudioConsent
                pendingAudioConsent = null
                if (pending != null) {
                    ShellApplication.recordEvent(this, "mic allowed once for ${pending.origin}")
                    pending.request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                }
            }
            .setNeutralButton(R.string.mic_allow_session) { _, _ ->
                val pending = pendingAudioConsent
                pendingAudioConsent = null
                if (pending != null) {
                    sessionMicOrigins.add(pending.origin)
                    settingsMicSummary?.text = micResetSummary()
                    ShellApplication.recordEvent(this, "mic allowed for session ${pending.origin}")
                    pending.request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                }
            }
            .setNegativeButton(R.string.mic_deny) { _, _ ->
                val pending = pendingAudioConsent
                pendingAudioConsent = null
                if (pending != null) {
                    ShellApplication.recordEvent(this, "mic denied for ${pending.origin}")
                    pending.request.deny()
                }
            }
            .setOnCancelListener {
                val pending = pendingAudioConsent
                pendingAudioConsent = null
                if (pending != null) {
                    ShellApplication.recordEvent(this, "mic prompt dismissed for ${pending.origin}")
                    pending.request.deny()
                }
            }
            .setCancelable(true)
        runCatching { showTrackedAlertDialog(builder) }.onFailure {
            val pending = pendingAudioConsent
            pendingAudioConsent = null
            pending?.request?.deny()
        }
    }

    private fun sanitizedUrlForLog(raw: String?): String {
        if (raw.isNullOrBlank()) return "unknown"
        val uri = runCatching { raw.toUri() }.getOrNull() ?: return "unknown"
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https" && scheme != "http") return "unknown"
        return runCatching {
            uri.buildUpon().clearQuery().fragment(null).build().toString().take(120)
        }.getOrDefault("unknown")
    }

    // ---------------------------------------------------------------------
    // Optional app lock (BiometricPrompt + device credential fallback)
    // ---------------------------------------------------------------------

    private fun createLockOverlay(): View {
        val density = resources.displayMetrics.density
        val verticalPad = (32 * density).toInt()
        val minHorizontalPad = (24 * density).toInt()
        val horizontalPad = maxOf(
            minHorizontalPad,
            (resources.displayMetrics.widthPixels - (360 * density).toInt()) / 2
        )
        val scroll = ScrollView(this).apply {
            setBackgroundColor(surfaceColor())
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isClickable = true
            isFocusable = true
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(horizontalPad, verticalPad, horizontalPad, verticalPad)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val emblem = FrameLayout(this).apply {
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_emblem_circle)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams((76 * density).toInt(), (76 * density).toInt())
        }
        emblem.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_lock)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = FrameLayout.LayoutParams(
                (34 * density).toInt(),
                (34 * density).toInt(),
                Gravity.CENTER
            )
        })
        val title = TextView(this).apply {
            text = getString(R.string.lock_title)
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
            gravity = Gravity.CENTER
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (22 * density).toInt() }
        }
        val detail = TextView(this).apply {
            text = getString(R.string.lock_message)
            textSize = 15f
            setTextColor(TEXT_SECONDARY)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.25f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * density).toInt() }
        }
        val buttonHPad = (24 * density).toInt()
        val buttonVPad = (14 * density).toInt()
        val buttonHeight = (52 * density).toInt()
        val unlockButton = Button(this).apply {
            text = getString(R.string.action_unlock)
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
            setOnClickListener { attemptUnlock() }
        }
        val credentialButton = Button(this).apply {
            text = getString(R.string.action_use_screen_lock)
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
            setOnClickListener { launchDeviceCredential(CredentialAction.Unlock) }
        }
        content.addView(emblem)
        content.addView(title)
        content.addView(detail)
        content.addView(unlockButton)
        content.addView(credentialButton)
        scroll.addView(content)
        return scroll
    }

    private fun registerScreenOffReceiverIfNeeded() {
        if (!biometricLockEnabled || screenReceiverRegistered || isDestroyed) return
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiverRegistered = true
        }
    }

    private fun ensureLockOverlay(): View {
        val existing = lockOverlay
        if (existing != null) return existing
        val created = createLockOverlay()
        lockOverlay = created
        if (::rootContainer.isInitialized) rootContainer.addView(created)
        return created
    }

    private fun showLockOverlay() {
        ensureLockOverlay().visibility = View.VISIBLE
    }

    private fun hideLockOverlay() {
        lockOverlay?.let { if (it.visibility != View.GONE) it.visibility = View.GONE }
    }

    private fun lockNow(promptNow: Boolean) {
        if (!biometricLockEnabled) return
        backgroundedAt = 0L
        appUnlocked = false
        autoUnlockPromptPending = true
        closeFindBar(hideKeyboard = true)
        dismissSettingsSheet()
        dismissActivePopups()
        dismissTrackedAlertDialogs()
        showLockOverlay()
        if (promptNow) {
            autoUnlockPromptPending = false
            mainHandler.post {
                if (!isFinishing && !isDestroyed && biometricLockEnabled && !appUnlocked && pendingCredentialAction == null) {
                    attemptUnlock()
                }
            }
        }
    }

    private fun completeUnlock() {
        appUnlocked = true
        autoUnlockPromptPending = false
        hideLockOverlay()
        kickWebViewDraw()
        if (pendingOpenSettingsAfterUnlock) {
            pendingOpenSettingsAfterUnlock = false
            mainHandler.post { openSettingsSheet() }
        }
        pendingShortcutActionAfterUnlock?.let { action ->
            pendingShortcutActionAfterUnlock = null
            mainHandler.post {
                when (action) {
                    ACTION_SHARE_PAGE -> shareCurrentPage()
                    ACTION_OPEN_EXTERNAL_PAGE -> openCurrentPageInBrowser()
                }
            }
        }
        maybeCheckForUpdatesOnLaunch()
    }

    private fun biometricAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

    private fun canUseBiometrics(): Boolean = runCatching {
        BiometricManager.from(this).canAuthenticate(biometricAuthenticators()) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    private fun isDeviceSecure(): Boolean = runCatching {
        getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    }.getOrDefault(false)

    private fun isUserCancelError(errorCode: Int): Boolean =
        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
            errorCode == BiometricPrompt.ERROR_CANCELED

    private fun authenticateWithBiometrics(
        @StringRes titleRes: Int,
        @StringRes subtitleRes: Int,
        onSuccess: () -> Unit,
        onError: (Int, CharSequence) -> Unit
    ) {
        if (biometricPromptBusy) {
            onError(BiometricPrompt.ERROR_HW_UNAVAILABLE, "")
            return
        }
        if (!canUseBiometrics()) {
            onError(BiometricPrompt.ERROR_HW_UNAVAILABLE, "")
            return
        }
        if (isFinishing || isDestroyed) return
        biometricPromptBusy = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    biometricPromptBusy = false
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    biometricPromptBusy = false
                    onError(errorCode, errString)
                }
            }
        )
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(titleRes))
            .setSubtitle(getString(subtitleRes))
            .setAllowedAuthenticators(biometricAuthenticators())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            infoBuilder.setNegativeButtonText(getString(android.R.string.cancel))
        }
        runCatching { prompt.authenticate(infoBuilder.build()) }.onFailure {
            biometricPromptBusy = false
            onError(BiometricPrompt.ERROR_HW_UNAVAILABLE, it.message.orEmpty())
        }
    }

    private fun attemptUnlock() {
        if (!biometricLockEnabled || appUnlocked) return
        if (canUseBiometrics()) {
            authenticateWithBiometrics(
                R.string.lock_prompt_title,
                R.string.lock_prompt_subtitle,
                onSuccess = { completeUnlock() },
                onError = { code, _ ->
                    if (isUserCancelError(code)) return@authenticateWithBiometrics
                    if (isDeviceSecure()) {
                        launchDeviceCredential(CredentialAction.Unlock)
                    } else {
                        setBiometricLockPreference(false)
                        completeUnlock()
                    }
                }
            )
        } else if (isDeviceSecure()) {
            launchDeviceCredential(CredentialAction.Unlock)
        } else {
            // Screen lock was removed after enabling app lock: don't strand the user
            setBiometricLockPreference(false)
            completeUnlock()
        }
    }

    @Suppress("DEPRECATION")
    private fun launchDeviceCredential(action: CredentialAction) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        val intent = runCatching {
            keyguard?.createConfirmDeviceCredentialIntent(
                getString(R.string.lock_prompt_title),
                getString(R.string.lock_prompt_subtitle)
            )
        }.getOrNull()
        if (intent == null) {
            handleCredentialUnavailable(action)
            return
        }
        ignoreNextStopForLock = true
        pendingCredentialAction = action
        autoUnlockPromptPending = false
        runCatching { deviceCredentialLauncher.launch(intent) }.onFailure {
            ignoreNextStopForLock = false
            pendingCredentialAction = null
            handleCredentialUnavailable(action)
        }
    }

    private fun handleCredentialUnavailable(action: CredentialAction) {
        when (action) {
            CredentialAction.EnableLock -> {
                toast(R.string.msg_set_screen_lock_first)
                resetLockSwitch()
            }
            CredentialAction.ClearData -> showClearSiteDataConfirm()
            CredentialAction.Unlock -> {
                setBiometricLockPreference(false)
                completeUnlock()
            }
        }
    }

    private fun requestEnableBiometricLock() {
        if (biometricLockEnabled) return
        if (!isDeviceSecure()) {
            toast(R.string.msg_set_screen_lock_first)
            resetLockSwitch()
            return
        }
        if (canUseBiometrics()) {
            authenticateWithBiometrics(
                R.string.lock_enable_title,
                R.string.lock_enable_subtitle,
                onSuccess = {
                    setBiometricLockPreference(true)
                    appUnlocked = true
                    toast(R.string.msg_app_lock_enabled)
                },
                onError = { code, _ ->
                    if (isUserCancelError(code)) {
                        resetLockSwitch()
                    } else if (isDeviceSecure()) {
                        launchDeviceCredential(CredentialAction.EnableLock)
                    } else {
                        toast(R.string.msg_set_screen_lock_first)
                        resetLockSwitch()
                    }
                }
            )
        } else {
            launchDeviceCredential(CredentialAction.EnableLock)
        }
    }

    private fun setBiometricLockPreference(enabled: Boolean) {
        val changed = biometricLockEnabled != enabled
        biometricLockEnabled = enabled
        prefs.edit { putBoolean(PREF_BIOMETRIC_LOCK, enabled) }
        if (enabled) {
            appUnlocked = true
            autoUnlockPromptPending = false
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            registerScreenOffReceiverIfNeeded()
        } else {
            appUnlocked = true
            autoUnlockPromptPending = false
            backgroundedAt = 0L
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            hideLockOverlay()
            if (screenReceiverRegistered) {
                runCatching { unregisterReceiver(screenOffReceiver) }
                screenReceiverRegistered = false
            }
        }
        if (changed) {
            ShellApplication.recordEvent(this, if (enabled) "app lock enabled" else "app lock disabled")
        }
    }

    private fun disableBiometricLock() {
        if (!biometricLockEnabled) return
        setBiometricLockPreference(false)
        toast(R.string.msg_app_lock_disabled)
    }

    private fun resetLockSwitch() {
        val toggle = settingsLockSwitch ?: return
        if (!toggle.isChecked) return
        updatingSettingsSwitch = true
        toggle.isChecked = false
        updatingSettingsSwitch = false
    }

    // ---------------------------------------------------------------------
    // Settings bottom sheet (chrome-free: launcher shortcut or Ctrl/Cmd+,)
    // ---------------------------------------------------------------------

    private fun dismissActivePopups() {
        activePopups.toList().forEach { dialog -> runCatching { if (dialog.isShowing) dialog.dismiss() } }
    }

    private fun dismissTrackedAlertDialogs() {
        trackedAlertDialogs.toList().forEach { dialog ->
            // cancel() (not dismiss()) ensures JS dialog OnCancelListeners resolve pending page callbacks
            runCatching { if (dialog.isShowing) dialog.cancel() }
        }
        trackedAlertDialogs.clear()
    }

    private fun showTrackedAlertDialog(builder: AlertDialog.Builder): AlertDialog {
        val dialog = builder.show()
        trackedAlertDialogs.add(dialog)
        dialog.setOnDismissListener { trackedAlertDialogs.remove(dialog) }
        return dialog
    }

    private fun dismissSettingsSheet() {
        val dialog = settingsDialog ?: return
        settingsDialog = null
        settingsSheetRoot = null
        settingsLockSwitch = null
        settingsLockGraceSummary = null
        settingsMicSummary = null
        runCatching { if (dialog.isShowing) dialog.dismiss() }
    }

    private fun resolveSelectableBackground(borderless: Boolean = false): Drawable? {
        val attr = if (borderless) {
            android.R.attr.selectableItemBackgroundBorderless
        } else {
            android.R.attr.selectableItemBackground
        }
        val value = TypedValue()
        return if (theme.resolveAttribute(attr, value, true)) {
            ContextCompat.getDrawable(this, value.resourceId)
        } else {
            null
        }
    }

    private fun addSectionHeader(container: LinearLayout, @StringRes titleRes: Int) {
        val density = resources.displayMetrics.density
        val header = TextView(this).apply {
            text = getString(titleRes).uppercase(Locale.US)
            textSize = 12f
            letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(TEXT_TERTIARY)
            includeFontPadding = false
            setPadding((14 * density).toInt(), (18 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                isAccessibilityHeading = true
            }
        }
        container.addView(header)
    }

    private fun addDivider(container: LinearLayout) {
        val divider = View(this).apply {
            setBackgroundColor(0xFF1E2A3D.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxOf(1, resources.displayMetrics.density.toInt())
            )
        }
        container.addView(divider)
    }

    private fun createSwitchRow(
        @StringRes titleRes: Int,
        @StringRes summaryRes: Int,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit
    ): Pair<View, SwitchCompat> {
        val density = resources.displayMetrics.density
        val title = TextView(this).apply {
            setText(titleRes)
            textSize = 16f
            setTextColor(TEXT_PRIMARY)
            includeFontPadding = false
        }
        val summary = TextView(this).apply {
            setText(summaryRes)
            textSize = 13f
            setTextColor(TEXT_SECONDARY)
            setLineSpacing(0f, 1.15f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (3 * density).toInt() }
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(title)
            addView(summary)
        }
        val toggle = SwitchCompat(this).apply {
            isChecked = checked
            contentDescription = getString(titleRes)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (12 * density).toInt() }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * density).toInt(), (10 * density).toInt(), (10 * density).toInt(), (10 * density).toInt())
            isClickable = true
            background = resolveSelectableBackground()
            addView(texts)
            addView(toggle)
            setOnClickListener { toggle.toggle() }
        }
        toggle.setOnCheckedChangeListener { _, isChecked -> onCheckedChange(isChecked) }
        return row to toggle
    }

    private fun createActionRow(
        @StringRes titleRes: Int,
        @StringRes summaryRes: Int,
        onClick: () -> Unit
    ): ActionRow {
        val density = resources.displayMetrics.density
        val title = TextView(this).apply {
            setText(titleRes)
            textSize = 16f
            setTextColor(TEXT_PRIMARY)
            includeFontPadding = false
        }
        val summary = TextView(this).apply {
            setText(summaryRes)
            textSize = 13f
            setTextColor(TEXT_SECONDARY)
            setLineSpacing(0f, 1.15f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (3 * density).toInt() }
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(title)
            addView(summary)
        }
        val isRtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val chevron = TextView(this).apply {
            text = getString(if (isRtl) R.string.settings_row_chevron_rtl else R.string.settings_row_chevron)
            textSize = 22f
            setTextColor(TEXT_TERTIARY)
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (8 * density).toInt() }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * density).toInt(), (12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt())
            isClickable = true
            background = resolveSelectableBackground()
            addView(texts)
            addView(chevron)
            setOnClickListener { onClick() }
        }
        return ActionRow(row, summary)
    }

    private fun createTextZoomRow(): View {
        val density = resources.displayMetrics.density
        val title = TextView(this).apply {
            setText(R.string.settings_text_zoom_title)
            textSize = 16f
            setTextColor(TEXT_PRIMARY)
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueLabel = TextView(this).apply {
            text = getString(R.string.settings_text_zoom_value, textZoomPercent)
            textSize = 14f
            setTextColor(ACCENT)
            gravity = Gravity.END
            includeFontPadding = false
            minHeight = (32 * density).toInt()
            minWidth = (48 * density).toInt()
            setPadding((8 * density).toInt(), (4 * density).toInt(), 0, (4 * density).toInt())
            background = resolveSelectableBackground(borderless = true)
            contentDescription = getString(R.string.settings_text_zoom_reset_cd)
            isClickable = true
            isFocusable = true
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title)
            addView(valueLabel)
        }
        val steps = (MAX_TEXT_ZOOM - MIN_TEXT_ZOOM) / TEXT_ZOOM_STEP
        val seekBar = SeekBar(this).apply {
            max = steps
            progress = (textZoomPercent - MIN_TEXT_ZOOM) / TEXT_ZOOM_STEP
            contentDescription = getString(R.string.settings_text_zoom_title)
            progressTintList = ColorStateList.valueOf(ACCENT)
            thumbTintList = ColorStateList.valueOf(ACCENT)
            splitTrack = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * density).toInt() }
        }
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val percent = MIN_TEXT_ZOOM + progress * TEXT_ZOOM_STEP
                valueLabel.text = getString(R.string.settings_text_zoom_value, percent)
                if (fromUser) setTextZoomPercent(percent)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        valueLabel.setOnClickListener {
            val defaultProgress = (DEFAULT_TEXT_ZOOM - MIN_TEXT_ZOOM) / TEXT_ZOOM_STEP
            if (seekBar.progress != defaultProgress) {
                seekBar.progress = defaultProgress
                setTextZoomPercent(DEFAULT_TEXT_ZOOM)
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * density).toInt(), (10 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
            addView(heading)
            addView(seekBar)
        }
        return column
    }

    private fun lockGraceLabel(ms: Long): String = when (ms) {
        0L -> getString(R.string.settings_lock_grace_immediate)
        30_000L -> getString(R.string.settings_lock_grace_30s)
        120_000L -> getString(R.string.settings_lock_grace_2m)
        else -> getString(R.string.settings_lock_grace_5m)
    }

    private fun showLockGracePicker() {
        val labels = arrayOf(
            getString(R.string.settings_lock_grace_immediate),
            getString(R.string.settings_lock_grace_30s),
            getString(R.string.settings_lock_grace_2m),
            getString(R.string.settings_lock_grace_5m)
        )
        val currentIndex = LOCK_GRACE_OPTIONS_MS.indexOf(lockGraceMs).takeIf { it >= 0 } ?: 1
        showTrackedAlertDialog(
            alertDialogBuilder()
                .setTitle(R.string.lock_grace_dialog_title)
                .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                    val value = LOCK_GRACE_OPTIONS_MS.getOrElse(which) { DEFAULT_LOCK_GRACE_MS }
                    lockGraceMs = value
                    prefs.edit { putLong(PREF_LOCK_GRACE, value) }
                    settingsLockGraceSummary?.text = getString(
                        R.string.settings_lock_grace_summary,
                        lockGraceLabel(value)
                    )
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
        )
    }

    private fun micResetSummary(): String =
        if (sessionMicOrigins.isEmpty()) {
            getString(R.string.settings_mic_reset_summary_none)
        } else {
            getString(R.string.settings_mic_reset_summary_session)
        }

    private fun createMicResetRow(): ActionRow = createActionRow(
        R.string.settings_mic_reset_title,
        R.string.settings_mic_reset_summary_none
    ) {
        sessionMicOrigins.clear()
        settingsMicSummary?.text = micResetSummary()
        ShellApplication.recordEvent(this, "mic session access reset")
        toast(R.string.msg_mic_access_reset)
    }

    private fun formatUpdateSummary(outcome: UpdateOutcome): String = when (outcome) {
        is UpdateOutcome.Available -> {
            if (!outcome.apkUrl.isNullOrBlank() && !outcome.sha256Url.isNullOrBlank()) {
                getString(R.string.settings_update_install_available, outcome.tag)
            } else {
                getString(R.string.settings_update_available, outcome.tag)
            }
        }
        is UpdateOutcome.UpToDate -> formatUpToDateSummary(outcome.tag)
        UpdateOutcome.Failed -> getString(R.string.settings_update_failed)
    }

    private fun formatUpToDateSummary(latestTag: String): String =
        if (ShellHelpers.isPrereleaseVersion(appVersionName) && !ShellHelpers.isNewerVersion(appVersionName, latestTag)) {
            getString(R.string.settings_prerelease_latest_stable, latestTag)
        } else {
            getString(R.string.settings_up_to_date, latestTag)
        }

    private fun openSettingsSheet() {
        if (biometricLockEnabled && !appUnlocked) {
            pendingOpenSettingsAfterUnlock = true
            return
        }
        if (settingsDialog?.isShowing == true) return
        val density = resources.displayMetrics.density
        val dialog = AppCompatDialog(this, R.style.Theme_AntigravityShell_Sheet)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(
                this@MainActivity,
                if (amoledEnabled) R.drawable.bg_sheet_amoled else R.drawable.bg_sheet
            )
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        settingsSheetRoot = root
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        root.addView(View(this).apply {
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_sheet_handle)
            layoutParams = LinearLayout.LayoutParams(
                (36 * density).toInt(),
                (4 * density).toInt()
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (10 * density).toInt()
            }
        })

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((22 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
        }
        val headerText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerText.addView(TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(TEXT_PRIMARY)
            includeFontPadding = false
        })
        headerText.addView(TextView(this).apply {
            text = getString(R.string.settings_version_subtitle, appVersionName)
            textSize = 12f
            setTextColor(TEXT_TERTIARY)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * density).toInt() }
        })
        val doneButton = TextView(this).apply {
            text = getString(R.string.settings_done)
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ACCENT)
            gravity = Gravity.CENTER
            minHeight = (40 * density).toInt()
            minWidth = (56 * density).toInt()
            setPadding((14 * density).toInt(), (8 * density).toInt(), (14 * density).toInt(), (8 * density).toInt())
            background = resolveSelectableBackground(borderless = true)
            isClickable = true
            isFocusable = true
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(headerText)
        header.addView(doneButton)
        root.addView(header)
        addDivider(root)

        val scroll = MaxHeightScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            maxHeight = maxOf(
                (180 * density).toInt(),
                resources.displayMetrics.heightPixels - (160 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), (18 * density).toInt())
        }
        scroll.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        addSectionHeader(content, R.string.settings_section_browsing)
        val (desktopRow, _) = createSwitchRow(
            R.string.settings_desktop_title,
            R.string.settings_desktop_summary,
            desktopSiteEnabled
        ) { checked -> setDesktopSiteEnabled(checked) }
        content.addView(desktopRow)
        addDivider(content)
        val (keepScreenRow, _) = createSwitchRow(
            R.string.settings_keep_screen_title,
            R.string.settings_keep_screen_summary,
            keepScreenOnEnabled
        ) { checked -> setKeepScreenOnEnabled(checked) }
        content.addView(keepScreenRow)

        addSectionHeader(content, R.string.settings_section_appearance)
        val (amoledRow, _) = createSwitchRow(
            R.string.settings_amoled_title,
            R.string.settings_amoled_summary,
            amoledEnabled
        ) { checked -> setAmoledEnabled(checked) }
        content.addView(amoledRow)
        addDivider(content)
        content.addView(createTextZoomRow())
        addDivider(content)
        val (hideHeaderRow, _) = createSwitchRow(
            R.string.settings_hide_header_title,
            R.string.settings_hide_header_summary,
            hideWebHeaderEnabled
        ) { checked -> setHideWebHeaderEnabled(checked) }
        content.addView(hideHeaderRow)

        addSectionHeader(content, R.string.settings_section_page)
        val shareRow = createActionRow(
            R.string.settings_share_page_title,
            R.string.settings_share_page_summary
        ) { shareCurrentPage() }
        content.addView(shareRow.row)
        addDivider(content)
        val copyLinkRow = createActionRow(
            R.string.settings_copy_link_title,
            R.string.settings_copy_link_summary
        ) { copyCurrentPageLink() }
        content.addView(copyLinkRow.row)
        addDivider(content)
        val printRow = createActionRow(
            R.string.settings_print_page_title,
            R.string.settings_print_page_summary
        ) { printCurrentPage() }
        content.addView(printRow.row)
        addDivider(content)
        val openPageRow = createActionRow(
            R.string.settings_open_page_title,
            R.string.settings_open_page_summary
        ) { openCurrentPageInBrowser() }
        content.addView(openPageRow.row)

        addSectionHeader(content, R.string.settings_section_privacy)
        val (lockRow, lockSwitch) = createSwitchRow(
            R.string.settings_biometric_title,
            R.string.settings_biometric_summary,
            biometricLockEnabled
        ) { checked ->
            if (updatingSettingsSwitch) return@createSwitchRow
            if (checked) requestEnableBiometricLock() else disableBiometricLock()
        }
        settingsLockSwitch = lockSwitch
        content.addView(lockRow)
        addDivider(content)
        if (biometricLockEnabled) {
            val graceRow = createActionRow(
                R.string.settings_lock_grace_title,
                R.string.settings_lock_grace_summary
            ) { showLockGracePicker() }
            graceRow.summary.text = getString(
                R.string.settings_lock_grace_summary,
                lockGraceLabel(lockGraceMs)
            )
            settingsLockGraceSummary = graceRow.summary
            content.addView(graceRow.row)
            addDivider(content)
            val lockNowRow = createActionRow(
                R.string.settings_lock_now_title,
                R.string.settings_lock_now_summary
            ) {
                dismissSettingsSheet()
                lockNow(promptNow = true)
            }
            content.addView(lockNowRow.row)
            addDivider(content)
        }
        val micRow = createMicResetRow()
        micRow.summary.text = micResetSummary()
        settingsMicSummary = micRow.summary
        content.addView(micRow.row)
        addDivider(content)
        val clearRow = createActionRow(
            R.string.settings_clear_data_title,
            R.string.settings_clear_data_summary
        ) { requestClearSiteData() }
        content.addView(clearRow.row)
        addDivider(content)
        val diagnosticsRow = createActionRow(
            R.string.settings_diagnostics_title,
            R.string.settings_diagnostics_summary
        ) { showDiagnosticsDialog() }
        content.addView(diagnosticsRow.row)
        addDivider(content)
        val clearLogsRow = createActionRow(
            R.string.settings_clear_logs_title,
            R.string.settings_clear_logs_summary
        ) {
            ShellApplication.clearHistory(this)
            toast(R.string.msg_diag_logs_cleared)
        }
        content.addView(clearLogsRow.row)

        addSectionHeader(content, R.string.settings_section_about)
        val updateRow = createActionRow(
            R.string.settings_check_updates_title,
            R.string.settings_check_updates_summary
        ) { }
        updateRow.summary.text = availableUpdate()?.let { formatUpdateSummary(it) }
            ?: latestReleaseTag?.let { formatUpToDateSummary(it) }
            ?: getString(R.string.settings_check_updates_summary)
        updateRow.row.setOnClickListener {
            val available = availableUpdate()
            if (available != null) {
                promptInstallUpdate(available)
                return@setOnClickListener
            }
            updateRow.summary.text = getString(R.string.settings_checking_updates)
            checkForUpdates(silent = false) { outcome ->
                updateRow.summary.text = formatUpdateSummary(outcome)
            }
        }
        content.addView(updateRow.row)
        root.addView(scroll)

        dialog.setContentView(root)
        dialog.setOnDismissListener {
            if (settingsDialog === dialog) {
                settingsDialog = null
                settingsSheetRoot = null
                settingsLockSwitch = null
                settingsLockGraceSummary = null
                settingsMicSummary = null
            }
        }
        dialog.window?.let { win ->
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            win.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            // Set width before show() so the first frame never flashes at intrinsic wrap width
            win.setLayout(
                minOf(resources.displayMetrics.widthPixels, (640 * density).toInt()),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            runCatching { win.setDimAmount(0.62f) }
            WindowInsetsControllerCompat(win, win.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        settingsDialog = dialog
        dialog.show()
    }

    // ---------------------------------------------------------------------
    // Site data & diagnostics
    // ---------------------------------------------------------------------

    private fun requestClearSiteData() {
        if (!biometricLockEnabled) {
            showClearSiteDataConfirm()
            return
        }
        if (canUseBiometrics()) {
            authenticateWithBiometrics(
                R.string.clear_data_auth_title,
                R.string.clear_data_auth_subtitle,
                onSuccess = { showClearSiteDataConfirm() },
                onError = { code, _ ->
                    if (isUserCancelError(code)) return@authenticateWithBiometrics
                    if (isDeviceSecure()) {
                        launchDeviceCredential(CredentialAction.ClearData)
                    } else {
                        showClearSiteDataConfirm()
                    }
                }
            )
        } else if (isDeviceSecure()) {
            launchDeviceCredential(CredentialAction.ClearData)
        } else {
            showClearSiteDataConfirm()
        }
    }

    private fun showClearSiteDataConfirm() {
        showTrackedAlertDialog(
            alertDialogBuilder()
                .setTitle(R.string.clear_data_confirm_title)
                .setMessage(R.string.clear_data_confirm_message)
                .setPositiveButton(R.string.action_clear) { _, _ -> clearSiteData() }
                .setNegativeButton(android.R.string.cancel, null)
        )
    }

    private fun clearSiteData() {
        dismissActivePopups()
        sessionMicOrigins.clear()
        settingsMicSummary?.text = micResetSummary()
        webCanScrollUp = false
        ShellApplication.recordEvent(this, "site data cleared")
        runCatching { WebStorage.getInstance().deleteAllData() }
        runCatching { WebViewDatabase.getInstance(this).clearHttpAuthUsernamePassword() }
        runCatching { webView.clearCache(true) }
        runCatching { webView.clearHistory() }
        lastLoadedUrl = START_URL
        mainFrameLoadFailed = false
        hideOfflineOverlay()
        stopPullToRefresh()
        toast(R.string.msg_site_data_cleared)
        val cookieManager = CookieManager.getInstance()
        val reloadLanding = {
            mainHandler.post {
                if (!isDestroyed && ::webView.isInitialized) {
                    webView.loadUrl(START_URL)
                }
            }
        }
        runCatching {
            cookieManager.removeAllCookies {
                cookieManager.flush()
                reloadLanding()
            }
        }.onFailure {
            cookieManager.flush()
            reloadLanding()
        }
    }

    private fun appVersionCode(): Long = runCatching {
        packageVersionCode(packageManager.getPackageInfo(packageName, 0))
    }.getOrDefault(0L)

    private fun sanitizedCurrentUrl(): String {
        val raw = (if (::webView.isInitialized) webView.url else null)
            ?.takeIf { it.isNotBlank() }
            ?: lastLoadedUrl
        val uri = runCatching { raw.toUri() }.getOrNull() ?: return ""
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https" && scheme != "http") return ""
        return runCatching {
            uri.buildUpon().clearQuery().fragment(null).build().toString().take(200)
        }.getOrDefault("")
    }

    private fun buildDiagnosticsText(): String = buildString {
        val webViewPackage = runCatching { WebViewCompat.getCurrentWebViewPackage(this@MainActivity) }.getOrNull()
        val webViewLabel = if (webViewPackage != null) {
            val version = webViewPackage.versionName?.takeIf { it.isNotBlank() } ?: "?"
            "${webViewPackage.packageName} $version"
        } else {
            getString(R.string.diag_not_available)
        }
        val features = listOf(
            "USER_AGENT_METADATA" to WebViewFeature.USER_AGENT_METADATA,
            "BACK_FORWARD_CACHE" to WebViewFeature.BACK_FORWARD_CACHE,
            "HYPERLINK_CONTEXT_MENU_ITEMS" to WebViewFeature.HYPERLINK_CONTEXT_MENU_ITEMS,
            "SAFE_BROWSING_ENABLE" to WebViewFeature.SAFE_BROWSING_ENABLE
        ).mapNotNull { (label, feature) ->
            if (runCatching { WebViewFeature.isFeatureSupported(feature) }.getOrDefault(false)) label else null
        }.ifEmpty { listOf(getString(R.string.diag_none)) }.joinToString(", ")
        appendLine(
            getString(
                R.string.diag_app,
                "${getString(R.string.app_name)} $appVersionName",
                appVersionCode()
            )
        )
        appendLine(getString(R.string.diag_android, Build.VERSION.RELEASE ?: "?", Build.VERSION.SDK_INT))
        appendLine(getString(R.string.diag_device, Build.MANUFACTURER, Build.MODEL))
        appendLine(getString(R.string.diag_webview, webViewLabel))
        append(getString(R.string.diag_features, features))
        val settingsSnapshot = "desktop=${if (desktopSiteEnabled) "on" else "off"}, " +
            "amoled=${if (amoledEnabled) "on" else "off"}, " +
            "zoom=$textZoomPercent%, " +
            "header=${if (hideWebHeaderEnabled) "hidden" else "shown"}, " +
            "lock=${if (biometricLockEnabled) "on" else "off"}"
        appendLine()
        append(getString(R.string.diag_settings, settingsSnapshot))
        val page = sanitizedCurrentUrl()
        if (page.isNotEmpty()) {
            appendLine()
            append(getString(R.string.diag_page, page))
        }
        appendLine()
        appendLine()
        appendLine(getString(R.string.diag_events_header))
        val events = ShellApplication.readEvents(this@MainActivity)
        if (events.isEmpty()) {
            appendLine(getString(R.string.diag_no_events))
        } else {
            appendLine(events.joinToString("\n"))
        }
        appendLine()
        appendLine(getString(R.string.diag_crash_header))
        val crash = ShellApplication.readLastCrash(this@MainActivity)
        append(if (crash.isNullOrBlank()) getString(R.string.diag_no_crash) else crash.take(4000))
    }

    private fun showDiagnosticsDialog() {
        val text = buildDiagnosticsText()
        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val body = TextView(this).apply {
            setText(text)
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(TEXT_PRIMARY)
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.25f)
            setPadding(pad, pad / 2, pad, 0)
        }
        val scroll = MaxHeightScrollView(this).apply {
            maxHeight = (resources.displayMetrics.heightPixels * 0.55f).toInt()
            isVerticalScrollBarEnabled = false
            addView(
                body,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        showTrackedAlertDialog(
            alertDialogBuilder()
                .setTitle(R.string.diagnostics_title)
                .setView(scroll)
                .setPositiveButton(R.string.action_copy) { _, _ -> copyDiagnostics(text) }
                .setNeutralButton(R.string.action_share) { _, _ -> shareDiagnostics(text) }
                .setNegativeButton(R.string.action_close, null)
        )
    }

    private fun copyDiagnostics(text: String) {
        runCatching {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText(getString(R.string.diagnostics_title), text))
            toast(R.string.diagnostics_copied)
        }
    }

    private fun shareDiagnostics(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.diagnostics_title))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            startActivity(Intent.createChooser(send, getString(R.string.diagnostics_share_title)))
        }.onFailure { toast(R.string.msg_no_app_for_link) }
    }

    private fun applyChromeIdentitySpoof(settings: WebSettings) {
        if (baseUserAgent.isEmpty()) {
            baseUserAgent = settings.userAgentString.orEmpty()
            baseUseWideViewPort = settings.useWideViewPort
            baseLoadWithOverviewMode = settings.loadWithOverviewMode
            baseSupportZoom = settings.supportZoom()
            baseBuiltInZoomControls = settings.builtInZoomControls
            baseDisplayZoomControls = settings.displayZoomControls
        }
        val rawUa = baseUserAgent.ifEmpty { settings.userAgentString.orEmpty() }
        val chromeMatch = CHROME_VERSION_REGEX.find(rawUa)
        val major = chromeMatch?.groupValues?.get(1) ?: "134"
        val full = chromeMatch?.let { "${it.groupValues[1]}.${it.groupValues[2]}" } ?: "134.0.0.0"
        val desktop = desktopSiteEnabled

        spoofedUa = if (desktop) ShellHelpers.desktopUserAgent(full) else ShellHelpers.spoofUserAgent(rawUa)
        settings.userAgentString = spoofedUa
        settings.textZoom = textZoomPercent
        settings.useWideViewPort = if (desktop) true else (baseUseWideViewPort ?: true)
        settings.loadWithOverviewMode = if (desktop) true else (baseLoadWithOverviewMode ?: false)
        settings.setSupportZoom(if (desktop) true else (baseSupportZoom ?: true))
        settings.builtInZoomControls = if (desktop) true else (baseBuiltInZoomControls ?: false)
        settings.displayZoomControls = if (desktop) false else (baseDisplayZoomControls ?: false)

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
                val builder = UserAgentMetadata.Builder()
                    .setBrandVersionList(brands)
                    .setMobile(!desktop)
                    .setFullVersion(full)
                if (desktop) {
                    builder.setPlatform("Linux")
                } else {
                    builder.setPlatform("Android")
                    builder.setPlatformVersion(Build.VERSION.RELEASE)
                    builder.setModel(Build.MODEL)
                }
                WebSettingsCompat.setUserAgentMetadata(settings, builder.build())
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
        awaitingInstallPermission?.let { pending ->
            awaitingInstallPermission = null
            if (!isFinishing && !isDestroyed) {
                if (packageManager.canRequestPackageInstalls()) {
                    startVerifiedUpdateDownload(pending)
                } else {
                    toast(R.string.update_permission_denied)
                }
            }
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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Redraw so live system Light/Dark changes repaint WebView content immediately without Activity recreation
        kickWebViewDraw()
    }

    override fun onPause() {
        // Deliberately keep the WebView running while paused so session heartbeats survive brief screen-off;
        // persist cookies before the process can be frozen.
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        dismissSettingsSheet()
        dismissActivePopups()
        dismissTrackedAlertDialogs()
        runCatching { unregisterReceiver(downloadCompleteReceiver) }
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenReceiverRegistered = false
        }
        unbindCustomTabsWarmup()
        activePopups.clear()
        configuredPopups.clear()
        sessionMicOrigins.clear()
        noticeQueue.clear()
        currentNotice = null
        updateCallbacks.clear()
        awaitingInstallPermission = null
        pendingUpdateInstall = null
        clearPendingCameraCapture()
        if (::noticeBanner.isInitialized) noticeBanner.animate().cancel()
        findBar?.animate()?.cancel()
        blobTransfer?.let { transfer -> abortBlobTransfer(transfer, null) }
        if (customView != null) {
            customViewCallback?.onCustomViewHidden()
            customView = null
            customViewCallback = null
        }
        filePathCallback?.let { runCatching { it.onReceiveValue(null) } }
        filePathCallback = null
        pendingAudioPermission?.let { pending -> runCatching { pending.request.deny() } }
        pendingAudioPermission = null
        pendingAudioConsent?.let { pending -> runCatching { pending.request.deny() } }
        pendingAudioConsent = null
        if (::webView.isInitialized) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            runCatching { webView.destroy() }
        }
        mainHandler.removeCallbacksAndMessages(null)
        ioExecutor.shutdown()
        networkExecutor.shutdownNow()
        super.onDestroy()
    }
}
