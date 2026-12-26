package org.flowseal.tgwsproxy

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** In-app updates: check, download, install. */
internal class UpdateController(ctx: Application, private val scope: CoroutineScope) : Controller(ctx) {
    var status by mutableStateOf(""); private set
    var info by mutableStateOf<Updater.Info?>(null); private set
    var installLabel by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var progress by mutableStateOf(-1); private set

    private fun currentUpdate(): Updater.Info? =
        Settings.updateInfo(ctx)?.let { Updater.Info.fromJson(it) }
            ?.takeIf { Updater.isNewer(it.version, BuildConfig.VERSION_NAME) }

    fun renderUpdate() {
        val info = currentUpdate()
        this.info = info
        val last = Settings.lastUpdateCheck(ctx)
        val checked = if (last == 0L) str(R.string.update_checked_never)
        else str(
            R.string.update_checked_at,
            DateUtils.getRelativeTimeSpanString(
                last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
        if (info == null) {
            status = if (last == 0L) checked else str(R.string.update_up_to_date) + " · " + checked
            installLabel = ""
        } else {
            status = str(R.string.update_available, info.version)
            installLabel = str(
                if (Updater.isDownloaded(ctx, info)) R.string.update_install
                else R.string.update_download_install, info.version)
        }
    }

    /** Checks at most every 6 hours when the app opens, if automatic updates are on. */
    fun autoCheckOnOpen() {
        if (Settings.autoUpdate(ctx) &&
            System.currentTimeMillis() - Settings.lastUpdateCheck(ctx) > 6 * 3600_000L
        ) checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        if (busy) return
        busy = true
        if (manual) status = str(R.string.update_checking)
        scope.launch(Dispatchers.IO) {
            var failed = false
            try {
                val info = Updater.check(ctx)
                Settings.setLastUpdateCheck(ctx, System.currentTimeMillis())
                Settings.setUpdateInfo(ctx, info?.toJson())
            } catch (_: Exception) {
                failed = true
            }
            withContext(Dispatchers.Main) {
                busy = false
                renderUpdate()
                if (failed && manual) toast(R.string.update_check_failed)
                val info = currentUpdate()
                if (!failed && info != null && !manual && Settings.autoUpdate(ctx) &&
                    (!Settings.updateWifiOnly(ctx) || Updater.isUnmetered(ctx))
                ) downloadAndInstall(info, prepareOnly = true)
            }
        }
    }

    /** Downloads (if needed) and then installs; with [prepareOnly] stops after the download. */
    fun downloadAndInstall(info: Updater.Info, prepareOnly: Boolean = false) {
        if (busy) return
        if (!prepareOnly && !Updater.canInstall(ctx)) {
            Toast.makeText(ctx, str(R.string.update_allow_install), Toast.LENGTH_LONG).show()
            ctx.startActivity(
                Intent(
                    AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        busy = true
        progress = 0
        scope.launch(Dispatchers.IO) {
            var error: String? = null
            var apk: java.io.File? = null
            try {
                apk = Updater.download(ctx, info) { p ->
                    progress = p
                    status = str(R.string.update_downloading, p)
                }
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            }
            withContext(Dispatchers.Main) {
                busy = false
                progress = -1
                renderUpdate()
                if (error != null) {
                    Toast.makeText(ctx, str(R.string.update_failed, error), Toast.LENGTH_LONG).show()
                } else if (!prepareOnly && apk != null) {
                    try {
                        Updater.install(ctx, apk)
                    } catch (e: Exception) {
                        Toast.makeText(
                            ctx, str(R.string.update_failed, e.message ?: e.toString()),
                            Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    fun installPending() {
        val info = currentUpdate() ?: return
        renderUpdate()
        if (Updater.isDownloaded(ctx, info)) downloadAndInstall(info)
    }
}
