package org.flowseal.tgwsproxy

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

internal fun warpPrefs(ctx: Context) = ctx.getSharedPreferences("warp", Context.MODE_PRIVATE)

/**
 * Built-in WARP (AmneziaWG) tunnel that switches itself on while the phone is on mobile data
 * and off again on Wi-Fi.
 *
 * - The tunnel config is a normal AmneziaWG/WireGuard ".conf" that the user pastes in Settings.
 * - Only Telegram clients and this app are routed into the tunnel (IncludedApplications), so the
 *   rest of the phone keeps its normal connection.
 * - Network watching runs while [ProxyService] runs (see start/stop).
 *
 * The tunnel backend is the AmneziaWG Android library (com.zaneschepke:amneziawg-android).
 */
object WarpManager {
    private const val TAG = "WarpManager"
    private const val DEBOUNCE_MS = 1500L

    enum class Status { OFF, NO_CONFIG, NO_APPS, NEED_PERMISSION, WAITING, PAUSED_VPN, CONNECTING, UP, ERROR }

    /** A stored config as the UI sees it: never contains keys. [endpoint] is "host:port" or null. */
    class ConfigInfo(val id: String, val name: String, val endpoint: String?)

    /** Tunnel counters from the library; [handshakeMs] is the epoch time of the last handshake (0 = never). */
    class Stats(val rx: Long, val tx: Long, val handshakeMs: Long)

    private val statusState = mutableStateOf(Status.OFF)
    var status: Status
        get() = statusState.value
        private set(v) {
            if (statusState.value == v) return
            statusState.value = v
            appCtx?.let { WarpWidget.update(it) }
        }
    var lastError by mutableStateOf<String?>(null)
        private set

    /** Shown after a successful import when some options had to be skipped. */
    var lastNote by mutableStateOf<String?>(null)
        private set

    /** Bumped on every change of the stored configs/selection so the UI re-reads them. */
    var cfgVersion by mutableStateOf(0)
        private set

    /** Bumped on every change of the automatic switches (the UI and the widget both change them). */
    var switchVersion by mutableStateOf(0)
        private set

    /** True while the networks are watched, i.e. while ProxyService runs. */
    val watching: Boolean get() = networks.watching

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private var appCtx: Context? = null
    private var backend: GoBackend? = null
    @Volatile private var isUp = false
    @Volatile private var connecting = false
    @Volatile private var stopping = false
    /** Bumped by every stop(); an up() that started before it must tear itself down. */
    @Volatile private var stopGen = 0
    @Volatile private var retryCount = 0
    private val retryDelaysMs = longArrayOf(30_000L, 120_000L, 120_000L)
    /** Config ids that already failed during the current outage (failover tries each once). */
    private val outageTried = HashSet<String>()
    /** What the running tunnel was built for: active config id + routed packages. */
    @Volatile private var appliedKey: String? = null
    private const val HEALTH_FIRST_MS = 25_000L
    private const val HEALTH_NEXT_MS = 15_000L
    private var healthTries = 0
    private val healthTask = Runnable { checkHealth() }

    private val refreshTask = Runnable { appCtx?.let { refresh(it) } }
    private val networks = WarpNetworks(onChange = { schedule() })

    /** True while our own tunnel is coming up, up, or going down (its VPN network is ours). */
    fun tunnelActive(): Boolean = isUp || connecting || stopping

    private val tunnel = object : Tunnel {
        override fun getName(): String = "warp"
        override fun onStateChange(newState: Tunnel.State) {
            Log.i(TAG, "tunnel state: $newState")
            // DOWN that we did not ask for = another VPN app took over the single VPN slot.
            if (newState == Tunnel.State.DOWN && isUp && !stopping) {
                isUp = false
                main.post { schedule() }
            }
        }
        // WARP endpoint is dual-stack; the config endpoint is a literal IP, so no DNS
        // resolution preference is needed.
        override fun isIpv4ResolutionPreferred(): Boolean = false
        // The tunnel only runs on mobile data, which is a metered network; GoBackend
        // passes this to VpnService.Builder.setMetered().
        override fun isMetered(): Boolean = true
    }

    // ---- settings ---------------------------------------------------------------

    private fun prefs(ctx: Context) = warpPrefs(ctx)

    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean("enabled", false)
    fun hasConfig(ctx: Context): Boolean = store.hasConfig(ctx)

    /** Also keep WARP on while connected to Wi-Fi (off by default). */
    fun wifiEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("wifi_enabled", false)

    fun setWifiEnabled(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("wifi_enabled", v).apply()
        switchesChanged(ctx)
    }

    private fun anyEnabled(ctx: Context): Boolean = enabled(ctx) || wifiEnabled(ctx)

    fun setEnabled(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", v).apply()
        switchesChanged(ctx)
    }

    /**
     * The hero button: both automatic modes at once. Turning on enables the mobile mode, plus Wi-Fi when
     * the phone is on Wi-Fi now or the Wi-Fi switch was on before the last "off".
     */
    fun setMaster(ctx: Context, on: Boolean, onWifiNow: Boolean) {
        val p = prefs(ctx)
        val e = p.edit()
        if (on) {
            e.putBoolean("enabled", true).putBoolean("wifi_enabled", onWifiNow || p.getBoolean("wifi_keep", false))
        } else {
            e.putBoolean("wifi_keep", wifiEnabled(ctx)).putBoolean("enabled", false).putBoolean("wifi_enabled", false)
        }
        e.apply()
        switchesChanged(ctx)
    }

    private fun switchesChanged(ctx: Context) {
        switchVersion++
        refresh(ctx)
        WarpWidget.update(ctx) // the status may be unchanged while the switches are not
    }

    // ---- apps in the tunnel -------------------------------------------------------

    fun telegramPackages(): List<String> = WarpApps.telegram
    fun youtubePackages(): List<String> = WarpApps.youtube

    fun selectedApps(ctx: Context, wifi: Boolean): Set<String> = WarpApps.selectedApps(ctx, wifi)

    fun setSelectedApps(ctx: Context, mobile: Set<String>, wifi: Set<String>) {
        prefs(ctx).edit().putStringSet("apps", HashSet(mobile)).putStringSet("apps_wifi", HashSet(wifi)).apply()
        cfgVersion++
        refresh(ctx)
    }

    /** Selected packages that are installed right now (this is what goes into IncludedApplications). */
    fun effectivePackages(ctx: Context, wifi: Boolean): List<String> = WarpApps.effectivePackages(ctx, wifi)

    // ---- stored configs -------------------------------------------------------------

    // Declared after cfgVersion, which the callback bumps.
    private val store = WarpConfigStore { cfgVersion++ }

    fun configs(ctx: Context): List<ConfigInfo> = store.configs(ctx)
    fun activeConfigId(ctx: Context): String? = store.activeConfigId(ctx)
    fun activeConfig(ctx: Context): ConfigInfo? = store.activeConfig(ctx)

    /** Manual choice by the user. */
    fun setActive(ctx: Context, id: String) {
        if (!store.activate(ctx, id)) return
        outageTried.clear()
        retryCount = 0
        refresh(ctx)
    }

    fun renameConfig(ctx: Context, id: String, name: String) = store.renameConfig(ctx, id, name)

    fun deleteConfig(ctx: Context, id: String) {
        store.delete(ctx, id)
        lastNote = null
        outageTried.clear()
        refresh(ctx)
    }

    /**
     * Validates and stores a config file. Returns null on success or a readable error text.
     * Client-only AmneziaWG 2.0 signature options (I1..I5) are skipped when the bundled
     * library does not know them; [lastNote] then lists what was skipped.
     */
    fun saveConfig(ctx: Context, text: String, fileName: String? = null): String? {
        lastNote = null
        var t = normalize(text)
        if (!t.contains("[Interface]", ignoreCase = true) || !t.contains("[Peer]", ignoreCase = true)) {
            return "not a WireGuard/AmneziaWG config"
        }
        val skipped = ArrayList<String>()
        repeat(8) {
            try {
                Config.parse(ByteArrayInputStream(withApps(t, listOf(ctx.packageName)).toByteArray()))
                store.add(ctx, t, fileName)
                if (skipped.isNotEmpty()) lastNote = skipped.joinToString(", ")
                outageTried.clear()
                retryCount = 0
                refresh(ctx)
                return null
            } catch (e: Exception) {
                val key = unknownKey(e)
                if (key == null || !Regex("(?i)^I[1-5]$").matches(key)) return describe(e)
                skipped += key
                t = t.lines()
                    .filterNot { it.trim().substringBefore('=').trim().equals(key, ignoreCase = true) }
                    .joinToString("\n")
            }
        }
        return "too many unsupported options"
    }

    /** Non-null when the system VPN consent dialog has to be shown first. */
    fun vpnPermissionIntent(ctx: Context): Intent? = VpnService.prepare(ctx)

    // ---- lifecycle (called by ProxyService) --------------------------------------

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        appCtx = app
        retryCount = 0
        networks.start(app)
        refresh(app)
        WarpWidget.update(app)
    }

    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        networks.stop(app)
        stopGen++
        retryCount = 0
        main.removeCallbacks(refreshTask)
        main.removeCallbacks(healthTask)
        outageTried.clear()
        networks.clear()
        down(app)
        WarpConsentNotice.cancel(app)
        status = if (!anyEnabled(app)) Status.OFF else Status.WAITING
        WarpWidget.update(app)
    }

    // ---- decision logic -------------------------------------------------------------

    private fun schedule() {
        main.removeCallbacks(refreshTask)
        main.postDelayed(refreshTask, DEBOUNCE_MS)
    }

    /**
     * Re-evaluates what the tunnel should be doing right now:
     *  - WARP on only while mobile data is the only physical network;
     *  - never while another VPN app is active (Android allows one VPN at a time), and it comes
     *    back by itself once that VPN is gone. Android drops the VPN consent when another VPN app
     *    was approved, so after such a pause one tap on a notification re-approves it.
     */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        appCtx = app
        if (!anyEnabled(app)) {
            down(app)
            WarpConsentNotice.cancel(app)
            status = Status.OFF
            return
        }
        if (!hasConfig(app)) {
            down(app)
            status = Status.NO_CONFIG
            return
        }
        val onMobileOnly: Boolean = networks.onMobileOnly()
        val onWifi: Boolean = networks.onWifi()
        val want = (enabled(app) && onMobileOnly) || (wifiEnabled(app) && onWifi)
        if (!want) {
            down(app)
            WarpConsentNotice.cancel(app)
            outageTried.clear()
            status = Status.WAITING
            return
        }
        val pkgs = effectivePackages(app, onWifi)
        if (pkgs.isEmpty()) {
            down(app)
            status = Status.NO_APPS
            return
        }
        // Any VPN network that is present while ours is not up belongs to another app.
        val otherVpn: Boolean = !isUp && !connecting && networks.hasVpn()
        if (otherVpn) {
            status = Status.PAUSED_VPN
            return
        }
        if (isUp) {
            if (appliedKey != keyOf(activeConfigId(app), pkgs)) {
                // the active config or the set of routed apps changed: rebuild the tunnel
                down(app)
                exec.execute { main.post { refresh(app) } }
                status = Status.CONNECTING
                return
            }
            status = Status.UP
            return
        }
        if (VpnService.prepare(app) != null) {
            status = Status.NEED_PERMISSION
            WarpConsentNotice.showOnce(app)
            return
        }
        WarpConsentNotice.cancel(app)
        up(app)
    }

    // ---- tunnel control -----------------------------------------------------------

    private fun backend(ctx: Context): GoBackend =
        backend ?: makeBackend(ctx.applicationContext).also { backend = it }

    private fun up(ctx: Context) {
        if (isUp || connecting) return
        connecting = true
        status = Status.CONNECTING
        val gen = stopGen
        exec.execute {
            try {
                val (cfgId, raw) = store.activeText(ctx) ?: return@execute
                val pkgs = effectivePackages(ctx, networks.onWifi())
                if (pkgs.isEmpty()) return@execute
                if (gen != stopGen) return@execute // stopped before we even began
                val cfg = Config.parse(ByteArrayInputStream(withApps(raw, pkgs).toByteArray()))
                backend(ctx).setState(tunnel, Tunnel.State.UP, cfg)
                appliedKey = keyOf(cfgId, pkgs)
                isUp = true
                lastError = null
                if (gen != stopGen) {
                    // stop() arrived while connecting: do not leave the tunnel up.
                    stopping = true
                    try {
                        backend(ctx).setState(tunnel, Tunnel.State.DOWN, null)
                    } catch (e: Exception) {
                        Log.w(TAG, "tunnel down failed: $e")
                    } finally {
                        isUp = false
                        stopping = false
                    }
                    return@execute
                }
                retryCount = 0
                main.post {
                    status = Status.UP
                    healthTries = 0
                    main.removeCallbacks(healthTask)
                    main.postDelayed(healthTask, HEALTH_FIRST_MS)
                }
            } catch (e: Exception) {
                Log.w(TAG, "tunnel up failed: $e")
                isUp = false
                lastError = e.message ?: describe(e)
                if (gen == stopGen) {
                    main.post { status = Status.ERROR }
                    // Try the next stored config first; plain backoff retries only when none is left.
                    main.postDelayed({
                        if (gen == stopGen && watching && !isUp) {
                            val app = appCtx
                            if (app == null || !failover(app)) scheduleRetry()
                        }
                    }, 300L)
                }
            } finally {
                connecting = false
            }
        }
    }

    /** One retry with backoff (30 s, 2 min, 2 min) after a tunnel error while the proxy runs. */
    private fun scheduleRetry() {
        val n = retryCount
        if (testing || n >= retryDelaysMs.size) return
        retryCount = n + 1
        main.postDelayed({
            // Only while ProxyService is still watching networks (stop() clears the callbacks).
            if (watching) appCtx?.let { refresh(it) }
        }, retryDelaysMs[n])
    }

    private fun down(ctx: Context) {
        // Also when up() is still connecting: the executor is single-threaded, so this runs
        // after up() finished and tears down whatever it brought up.
        if (!isUp && !connecting) return
        exec.execute {
            if (!isUp) return@execute
            stopping = true
            try {
                backend(ctx).setState(tunnel, Tunnel.State.DOWN, null)
            } catch (e: Exception) {
                Log.w(TAG, "tunnel down failed: $e")
            } finally {
                isUp = false
                stopping = false
            }
        }
    }

    // ---- statistics, health, failover, restart ----------------------------------------

    /** Set while [WarpAuto] tries configs one by one: no failover or retry may switch under it. */
    @Volatile internal var testing = false

    /** Current tunnel counters, or null when the tunnel is not up / the library has none. Call off the main thread. */
    fun readStats(): Stats? {
        val b = backend ?: return null
        if (!isUp) return null
        return try {
            val s = b.getStatistics(tunnel)
            var hs = 0L
            for (k in s.peers()) {
                val p = s.peer(k) ?: continue
                val v = try {
                    p.javaClass.getMethod("latestHandshakeEpochMillis").invoke(p) as Long
                } catch (_: Exception) {
                    0L
                }
                if (v > hs) hs = v
            }
            Stats(s.totalRx(), s.totalTx(), hs)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Some time after the tunnel came up: no handshake and nothing received although we sent data
     * (or a keepalive should have produced one) means this config does not work, so try the next.
     */
    private fun checkHealth() {
        val app = appCtx ?: return
        if (!watching || !isUp) return
        val gen = stopGen
        exec.execute {
            val st = readStats()
            main.post {
                if (gen != stopGen || !isUp) return@post
                if (st != null && st.handshakeMs > 0L) {
                    outageTried.clear()
                    return@post
                }
                val dead = st != null && st.rx == 0L && (st.tx > 0L || store.activeHasKeepalive(app))
                if (dead && failover(app)) return@post
                if (++healthTries < 12) {
                    main.removeCallbacks(healthTask)
                    main.postDelayed(healthTask, HEALTH_NEXT_MS)
                }
            }
        }
    }

    /**
     * Switches to the next stored config (round-robin) that has not failed yet in this outage.
     * Returns false when there is nothing left to try.
     */
    private fun failover(app: Context): Boolean {
        val (list, cur) = store.snapshot(app)
        if (testing || cur == null || list.size < 2) return false
        outageTried.add(cur.id)
        val i = list.indexOfFirst { it.id == cur.id }
        val ordered = list.drop(i + 1) + list.take(i)
        val next = ordered.firstOrNull { it.id !in outageTried } ?: return false
        store.store(app, list, next.id)
        retryCount = 0
        refresh(app)
        return true
    }

    /** Tears the tunnel down and brings it up again (new handshake, same config). */
    fun restart(ctx: Context) {
        val app = ctx.applicationContext
        appCtx = app
        outageTried.clear()
        retryCount = 0
        lastError = null
        if (isUp || connecting) {
            down(app)
            status = Status.CONNECTING
            exec.execute { main.post { refresh(app) } }
        } else {
            refresh(app)
        }
    }
}
