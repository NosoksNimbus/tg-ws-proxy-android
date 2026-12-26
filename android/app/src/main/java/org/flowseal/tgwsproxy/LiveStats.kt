package org.flowseal.tgwsproxy

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.flowseal.tgwsproxy.ui.PowerSave

/** Speed, pool, route and traffic figures derived from successive [CoreStats] snapshots. */
internal class LiveStats(ctx: Application) : Controller(ctx) {
    var downRate by mutableStateOf<String?>(null); private set
    var upRate by mutableStateOf<String?>(null); private set
    val history = mutableStateListOf<Float>()
    val upHistory = mutableStateListOf<Float>()
    var lastSession by mutableStateOf<LastSession?>(null); private set
    var poolHits by mutableStateOf(0L); private set
    var poolTotal by mutableStateOf(0L); private set
    var poolReady by mutableStateOf(0); private set
    var poolTarget by mutableStateOf(0); private set
    var routesActive by mutableStateOf(RouteCounts.EMPTY); private set
    var dcRoutes by mutableStateOf<List<DcRoute>>(emptyList()); private set
    /** Bumped when the traffic counters should be read again. */
    var totalsVersion by mutableStateOf(0); private set

    private var lastDown = -1L
    private var lastUp = -1L
    private var lastT = 0L
    private var sessionStart = 0L
    private var sessionBytes = 0L
    private var sessionErrors = 0

    fun loadLastSession() {
        lastSession = Settings.lastSession(ctx)
    }

    /** Polling stopped: the next snapshot must not be compared with an old one. */
    fun pause() {
        lastT = 0L
    }

    fun refreshTotals() {
        totalsVersion++
    }

    fun resetTraffic() {
        TrafficStore.reset(ctx)
        refreshTotals()
        toast(R.string.traffic_reset_done)
    }

    fun applyStats(st: CoreStats?) {
        if (st == null) {
            if (lastT != 0L) { history.clear(); upHistory.clear() }
            lastT = 0L
            if (sessionStart > 0L) {
                // The proxy just stopped: remember how the run went.
                val s = LastSession(System.currentTimeMillis() - sessionStart, sessionBytes, sessionErrors)
                Settings.setLastSession(ctx, s)
                lastSession = s
                sessionStart = 0L
            }
            downRate = null
            upRate = null
            poolReady = 0
            poolTarget = 0
            routesActive = RouteCounts.EMPTY
            dcRoutes = emptyList()
            return
        }
        routesActive = st.routesActive
        dcRoutes = st.dcRoutes
        val now = System.nanoTime()
        val down = st.down
        val up = st.up
        if (sessionStart == 0L) sessionStart = System.currentTimeMillis()
        sessionBytes = down + up
        sessionErrors = st.errors
        if (lastT != 0L) {
            val dt = (now - lastT) / 1e9
            if (dt > 0.2) {
                val dRate = maxOf(0L, down - lastDown) / dt
                val uRate = maxOf(0L, up - lastUp) / dt
                downRate = fmtRate(dRate)
                upRate = fmtRate(uRate)
                // The sparkline only needs a point when something changed (idle stays flat).
                if (!(PowerSave.active && dRate == 0.0 && history.isNotEmpty() && history.last() == 0f)) {
                    history.add(dRate.toFloat())
                }
                while (history.size > 60) history.removeAt(0)
                upHistory.add(uRate.toFloat())
                while (upHistory.size > 60) upHistory.removeAt(0)
            }
        }
        lastT = now
        lastDown = down
        lastUp = up
        poolHits = st.poolHits
        poolTotal = st.poolTotal
        poolReady = st.poolReady
        poolTarget = st.poolTarget
    }

    private fun fmtRate(bps: Double): String = when {
        bps >= 1_048_576 -> str(R.string.rate_mb, bps / 1_048_576)
        bps >= 1024 -> str(R.string.rate_kb, bps / 1024)
        else -> str(R.string.rate_b, bps)
    }
}
