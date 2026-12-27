package org.flowseal.tgwsproxy

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Application get() = getApplication()

    val form = FormState()

    // The parts must be declared above the init block, which already uses them.
    private val settings = SettingsController(app, viewModelScope, form)
    private val live = LiveStats(app)
    private val logs = LogController(app, viewModelScope)
    private val checks = CheckController(app, viewModelScope) { settings.saveForm() }
    private val updates = UpdateController(app, viewModelScope)

    // ---- live state shown on the home tab ------------------------------------------
    // The getters read Compose state inside the parts, so the UI still recomposes on change.
    var runState by mutableStateOf(RunState.OFF); private set
    var statusHint by mutableStateOf(""); private set
    val downRate get() = live.downRate
    val upRate get() = live.upRate
    val history get() = live.history
    val upHistory get() = live.upHistory
    val lastSession get() = live.lastSession
    val poolHits get() = live.poolHits
    val poolTotal get() = live.poolTotal
    /** Idle upstream sockets ready right now / how many the pool aims for; 0 / 0 while stopped. */
    val poolReady get() = live.poolReady
    val poolTarget get() = live.poolTarget
    val routesActive get() = live.routesActive
    val dcRoutes get() = live.dcRoutes
    val batteryMode get() = settings.batteryMode
    val quietCheck get() = settings.quietCheck
    val logText get() = logs.text
    /** Bumped when the traffic counters should be read again. */
    val totalsVersion get() = live.totalsVersion

    /** True while the "More" tab is on screen, so the poller only fetches logs then. */
    @Volatile var logVisible = false

    // ---- connectivity check -----------------------------------------------------------
    val checkRunning get() = checks.running
    val checkLines get() = checks.lines
    val checkHistory get() = checks.history
    var vpnActive by mutableStateOf(false); private set
    val checkVerdict get() = checks.verdict

    // ---- updates -------------------------------------------------------------------------
    val updStatus get() = updates.status
    val updInfo get() = updates.info
    val updInstallLabel get() = updates.installLabel
    val updBusy get() = updates.busy
    val updProgress get() = updates.progress

    private var pollJob: Job? = null
    private var startingSince = 0L
    private var stoppingSince = 0L
    private val MIN_TRANSITION_MS = 450L
    private var transitionJob: Job? = null

    init {
        live.loadLastSession()
        settings.loadForm() // also reads quietCheck
        updates.renderUpdate()
        live.refreshTotals()
        checks.history = CheckStore.list(ctx)
    }

    private fun str(id: Int, vararg a: Any): String = ctx.getString(id, *a)
    private fun toast(id: Int, vararg a: Any) =
        Toast.makeText(ctx, str(id, *a), Toast.LENGTH_SHORT).show()

    // ================================ form =================================================

    fun loadForm() = settings.loadForm()
    fun setQuietCheck(v: Boolean) = settings.applyQuietCheck(v)
    /** Battery saving mode: "auto", "on" or "off"; applied immediately (no restart needed). */
    fun setBatteryMode(mode: String) = settings.applyBatteryMode(mode)
    fun newSecret() = settings.newSecret()
    fun saveForm(toastErrors: Boolean = true): Boolean = settings.saveForm(toastErrors)

    fun saveQuiet() {
        saveForm(toastErrors = false)
    }

    // ============================ proxy control ===========================================

    fun toggle() {
        // a second tap while the first one is still being carried out does nothing
        if (runState == RunState.STARTING || runState == RunState.STOPPING) return
        if (ProxyService.running) stop() else start()
    }

    fun start() {
        if (!saveForm()) return
        ProxyService.lastError = ""
        stoppingSince = 0
        startingSince = System.currentTimeMillis()
        ContextCompat.startForegroundService(
            ctx, Intent(ctx, ProxyService::class.java).setAction(ProxyService.ACTION_START))
        followTransition()
    }

    fun stop() {
        startingSince = 0
        stoppingSince = System.currentTimeMillis()
        ctx.startService(Intent(ctx, ProxyService::class.java).setAction(ProxyService.ACTION_STOP))
        followTransition()
    }

    /** Shows "starting" / "stopping" at once and polls quickly until it is over, not once a second. */
    private fun followTransition() {
        refreshState()
        transitionJob?.cancel()
        transitionJob = viewModelScope.launch {
            var ticks = 0
            while ((runState == RunState.STARTING || runState == RunState.STOPPING) && ticks++ < 200) {
                delay(100)
                refreshState()
            }
        }
    }

    fun openInTelegram() {
        if (!saveForm()) return
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(Settings.link(ctx)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            toast(R.string.no_telegram)
        }
    }

    fun copyLink() {
        if (!saveForm()) return
        ctx.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("tg-proxy", Settings.link(ctx)))
        toast(R.string.link_copied)
    }

    // ============================== log and report =========================================

    fun clearLog() = logs.clearLog()
    fun shareReport() = logs.shareReport()
    fun copyLog() = logs.copyLog()
    fun shareLog() = logs.shareLog()

    fun requestIgnoreBattery() {
        val pm = ctx.getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) return
        ctx.startActivity(
            Intent(
                AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${ctx.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // =============================== backup ================================================

    fun exportTo(uri: Uri) = settings.exportTo(uri)
    fun importFrom(uri: Uri) = settings.importFrom(uri)

    // ============================= connectivity check =====================================

    fun runCheck() = checks.runCheck()
    fun clearCheckHistory() = checks.clearCheckHistory()

    // ================================ traffic ================================================

    fun refreshTotals() = live.refreshTotals()
    fun resetTraffic() = live.resetTraffic()

    // ================================ polling ================================================

    /** Called from onResume/onPause. All core calls stay off the UI thread. */
    fun setActive(active: Boolean) {
        if (!active) {
            pollJob?.cancel()
            pollJob = null
            live.pause()
            return
        }
        if (pollJob != null) return
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                var stats: CoreStats? = null
                var log: String? = null
                val eng = Engine.peek()
                if (eng != null) {
                    try {
                        if (ProxyService.running) stats = CoreStats.parse(eng.stats())
                        if (logVisible) {
                            log = logs.trimLog(eng.logs().lines().takeLast(80))
                        }
                    } catch (_: Throwable) {
                    }
                }
                val vpn = Net.isVpn(ctx)
                // A quiet background check (service) may have added a newer result.
                val runs = if (Settings.quietCheck(ctx)) CheckStore.list(ctx) else null
                withContext(Dispatchers.Main) {
                    if (runs != null && !checks.running && runs.lastOrNull()?.time != checks.history.lastOrNull()?.time) {
                        checks.history = runs
                    }
                    vpnActive = vpn
                    refreshState()
                    live.applyStats(stats)
                    log?.let { logs.text = it }
                }
                // Battery saving: poll less often (the loop is already cancelled while the app is hidden).
                delay(if (Settings.batterySaving(ctx)) 3000L else 1000L)
            }
        }
    }

    private fun refreshState() {
        val err = ProxyService.lastError
        val now = System.currentTimeMillis()
        val running = ProxyService.running
        // A transition stays on screen for at least MIN_TRANSITION_MS so that it can be seen.
        val state = when {
            stoppingSince > 0 && now - stoppingSince < (if (running) 10_000L else MIN_TRANSITION_MS) ->
                RunState.STOPPING
            startingSince > 0 && err.isEmpty() &&
                now - startingSince < (if (running) MIN_TRANSITION_MS else 20_000L) -> RunState.STARTING
            running -> RunState.ON
            err.isNotEmpty() -> RunState.ERROR
            else -> RunState.OFF
        }
        if (state == RunState.ON) startingSince = 0
        if (state != RunState.STOPPING) stoppingSince = 0
        runState = state
        statusHint = when (state) {
            RunState.ON -> str(R.string.state_on_hint, Settings.port(ctx))
            RunState.STARTING, RunState.STOPPING -> ""
            RunState.ERROR -> err
            RunState.OFF -> str(R.string.state_off_hint)
        }
    }

    // ================================ updates ================================================

    fun renderUpdate() = updates.renderUpdate()
    fun autoCheckOnOpen() = updates.autoCheckOnOpen()
    fun checkForUpdates(manual: Boolean) = updates.checkForUpdates(manual)
    fun downloadAndInstall(info: Updater.Info, prepareOnly: Boolean = false) =
        updates.downloadAndInstall(info, prepareOnly)
    fun installPending() = updates.installPending()
}
