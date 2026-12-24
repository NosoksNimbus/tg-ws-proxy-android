package org.flowseal.tgwsproxy

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.io.File

/**
 * Keeps the last crash so it can be shown (and copied) on the next launch.
 * Java/Kotlin crashes are caught by an uncaught-exception handler; native ones
 * (the Rust core or the WARP library) are read from the system on Android 11+.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"
    private const val PREFS = "crash"
    private const val KEY_SEEN = "native_seen"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                File(app.filesDir, FILE).writeText(report(t.name, e.stackTraceToString()))
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(t, e)
        }
        try {
            checkNative(app)
        } catch (_: Throwable) {
        }
        // Don't restart into the same crash: the user has to press the button again.
        if (File(app.filesDir, FILE).exists()) Settings.setWantRunning(app, false)
    }

    private fun checkNative(app: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val am = app.getSystemService(ActivityManager::class.java)
        val exit = am.getHistoricalProcessExitReasons(app.packageName, 0, 5)
            .firstOrNull { it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE } ?: return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (exit.timestamp <= prefs.getLong(KEY_SEEN, 0L)) return
        prefs.edit().putLong(KEY_SEEN, exit.timestamp).apply()
        // The trace is a binary tombstone: keep only its readable fragments.
        val trace = exit.traceInputStream?.use { it.readBytes() }?.let { bytes ->
            Regex("[ -~]{6,}").findAll(String(bytes, Charsets.ISO_8859_1))
                .map { it.value }.distinct().take(80).joinToString("\n")
        } ?: ""
        File(app.filesDir, FILE).writeText(
            report("native", "${exit.description ?: ""} (signal ${exit.status})\n$trace"))
    }

    private fun report(thread: String, body: String): String =
        "TG WS Proxy ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE} " +
            "(API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}, " +
            "${Build.SUPPORTED_ABIS.firstOrNull()}\nThread: $thread\n\n" +
            // Never let a proxy secret end up in a report.
            body.replace(Regex("[0-9a-fA-F]{32,}"), "***").take(8000)

    /** Shows the saved crash once, if there is one. */
    fun showIfAny(activity: Activity) {
        val file = File(activity.filesDir, FILE)
        if (!file.exists()) return
        val text = try {
            file.readText()
        } catch (_: Exception) {
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.crash_title)
            .setMessage(text)
            .setPositiveButton(R.string.crash_copy) { _, _ ->
                activity.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("crash", text))
                file.delete()
            }
            .setNegativeButton(R.string.crash_close) { _, _ -> file.delete() }
            .show()
    }
}
