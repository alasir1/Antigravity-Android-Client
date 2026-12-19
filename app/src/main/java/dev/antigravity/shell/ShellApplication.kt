package dev.antigravity.shell

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Application shell that keeps a local-only crash report and a small ring buffer of diagnostic
 * events in app-private storage. Nothing is ever uploaded; Diagnostics lets users copy/share it.
 */
class ShellApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
        recordEvent(this, "app start ${versionLabel()}")
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val report = buildString {
                    appendLine("Time: ${timestamp()}")
                    appendLine("App: ${versionLabel()}")
                    appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine("Thread: ${thread.name}")
                    appendLine(Log.getStackTraceString(error))
                }
                File(filesDir, LAST_CRASH_FILE).writeText(report)
                recordEvent(this, "uncaught exception: ${error.javaClass.simpleName}")
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun versionLabel(): String = runCatching {
        val info = packageManager.getPackageInfo(packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
        "${info.versionName ?: "?"} ($code)"
    }.getOrDefault("?")

    companion object {
        private const val EVENTS_FILE = "diagnostics_events.log"
        private const val LAST_CRASH_FILE = "last_crash.txt"
        private const val MAX_EVENTS = 40

        @Synchronized
        fun recordEvent(context: Context, message: String) {
            runCatching {
                val file = File(context.filesDir, EVENTS_FILE)
                val lines = (if (file.exists()) file.readLines() else emptyList()) + "${timestamp()} $message"
                file.writeText(lines.takeLast(MAX_EVENTS).joinToString("\n"))
            }
        }

        fun readEvents(context: Context): List<String> = runCatching {
            val file = File(context.filesDir, EVENTS_FILE)
            if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()
        }.getOrDefault(emptyList())

        fun readLastCrash(context: Context): String? = runCatching {
            val file = File(context.filesDir, LAST_CRASH_FILE)
            if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
        }.getOrNull()

        @Synchronized
        fun clearHistory(context: Context) {
            runCatching { File(context.filesDir, EVENTS_FILE).delete() }
            runCatching { File(context.filesDir, LAST_CRASH_FILE).delete() }
        }

        private fun timestamp(): String =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    }
}
