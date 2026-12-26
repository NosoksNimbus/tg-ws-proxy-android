package org.flowseal.tgwsproxy

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The log shown on the log screen and shared as a report. */
internal class LogController(ctx: Application, private val scope: CoroutineScope) : Controller(ctx) {
    var text by mutableStateOf("")

    /** Last line shown before the user pressed "Clear"; older lines stay hidden. */
    @Volatile private var logClearedAt: String? = null

    fun trimLog(lines: List<String>): String {
        val mark = logClearedAt
        val from = if (mark == null) 0 else lines.lastIndexOf(mark) + 1
        return lines.drop(from).joinToString("\n")
    }

    fun clearLog() {
        logClearedAt = text.lines().lastOrNull { it.isNotBlank() } ?: logClearedAt
        text = ""
    }

    /** "Send report": fetch the freshest log (even if the log screen was never opened) and share it. */
    fun shareReport() {
        scope.launch(Dispatchers.IO) {
            val t = try {
                Engine.peek()?.logs()?.lines()?.takeLast(80)?.let { trimLog(it) }
            } catch (_: Throwable) {
                null
            }
            withContext(Dispatchers.Main) {
                if (!t.isNullOrBlank()) text = t
                shareLog()
            }
        }
    }

    fun copyLog() {
        if (text.isBlank()) return toast(R.string.logs_empty)
        ctx.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("tg-ws-proxy log", text))
        toast(R.string.link_copied)
    }

    fun shareLog() {
        if (text.isBlank()) return toast(R.string.logs_empty)
        val head = buildString {
            append("TG WS Proxy ${BuildConfig.VERSION_NAME} (core ${BuildConfig.CORE_VERSION})\n")
            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ")
            append("${Build.MANUFACTURER} ${Build.MODEL}\n")
            append("Network: ${Net.current(ctx)}, pool ${Settings.effectivePool(ctx)}\n\n")
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, str(R.string.share_title))
            .putExtra(Intent.EXTRA_TEXT, head + text)
        ctx.startActivity(
            Intent.createChooser(send, str(R.string.share_title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
