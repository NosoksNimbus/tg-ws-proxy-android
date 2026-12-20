package org.flowseal.tgwsproxy

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.app.PendingIntent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.Executors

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

    private class Stored(val id: String, val name: String, val text: String)

    var status by mutableStateOf(Status.OFF)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set

    /** Shown after a successful import when some options had to be skipped. */
    var lastNote by mutableStateOf<String?>(null)
        private set

    /** Name of the config we switched to automatically after the previous one failed. */
    var failoverNote by mutableStateOf<String?>(null)
        private set

    /** Bumped on every change of the stored configs/selection so the UI re-reads them. */
    var cfgVersion by mutableStateOf(0)
        private set

    /** Telegram clients routed through the tunnel (only those that are installed are used). */
    private val TELEGRAM_PACKAGES = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.telegram.messenger.beta",
        "org.telegram.plus",
        "org.thunderdog.challegram",
        "com.exteragram.messenger",
        "tw.nekomimi.nekogram",
        "app.nicegram",
        "org.forkgram.messenger",
    )
    /** YouTube clients (official apps and the common patched builds). */
    private val YOUTUBE_PACKAGES = listOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        "com.google.android.apps.youtube.kids",
        "com.google.android.apps.youtube.creator",
        "app.revanced.android.youtube",
        "app.revanced.android.apps.youtube.music",
        "app.rvx.android.youtube",
        "com.vanced.android.youtube",
    )
    val queriedPackages: List<String> get() = TELEGRAM_PACKAGES + YOUTUBE_PACKAGES

    private const val NOTIF_WARP = 5

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val nets = HashMap<Network, Boolean>() // physical network -> is Wi-Fi/Ethernet (false = cellular)
    private val vpnNets = HashSet<Network>()       // every VPN network currently present (ours or not)

    private var appCtx: Context? = null
    private var netCb: ConnectivityManager.NetworkCallback? = null
    private var vpnCb: ConnectivityManager.NetworkCallback? = null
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
    private var consentNotified = false

    private val refreshTask = Runnable { appCtx?.let { refresh(it) } }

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

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("warp", Context.MODE_PRIVATE)

    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean("enabled", false)
    fun hasConfig(ctx: Context): Boolean = synchronized(cfgLock) { loadConfigs(ctx).isNotEmpty() }

    /** Also keep WARP on while connected to Wi-Fi (off by default). */
    fun wifiEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("wifi_enabled", false)

    fun setWifiEnabled(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("wifi_enabled", v).apply()
        refresh(ctx)
    }

    private fun anyEnabled(ctx: Context): Boolean = enabled(ctx) || wifiEnabled(ctx)

    fun setEnabled(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", v).apply()
        refresh(ctx)
    }

    // ---- apps in the tunnel -------------------------------------------------------

    fun telegramPackages(): List<String> = TELEGRAM_PACKAGES
    fun youtubePackages(): List<String> = YOUTUBE_PACKAGES

    private fun installed(pm: android.content.pm.PackageManager, pkg: String): Boolean =
        try { pm.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }

    /**
     * Packages the user wants in the tunnel. On first call the old behaviour is migrated once:
     * installed Telegram clients, YouTube apps if the old YouTube switch was on, and this app.
     */
    fun selectedApps(ctx: Context): Set<String> {
        val p = prefs(ctx)
        p.getStringSet("apps", null)?.let { return HashSet(it) }
        val pm = ctx.packageManager
        val set = HashSet<String>()
        for (pkg in TELEGRAM_PACKAGES) if (installed(pm, pkg)) set.add(pkg)
        val yt = p.getBoolean("youtube", false)
        if (yt) for (pkg in YOUTUBE_PACKAGES) if (installed(pm, pkg)) set.add(pkg)
        set.add(ctx.packageName)
        val e = p.edit().putStringSet("apps", HashSet(set)).remove("youtube")
        // The old YouTube switch kept the tunnel up on its own; keep that working.
        if (yt && !anyEnabled(ctx)) e.putBoolean("enabled", true)
        e.apply()
        return set
    }

    fun setSelectedApps(ctx: Context, apps: Set<String>) {
        prefs(ctx).edit().putStringSet("apps", HashSet(apps)).apply()
        cfgVersion++
        refresh(ctx)
    }

    /** Adds the installed apps of a preset to the selection, or removes them if all are already selected. */
    fun applyPreset(ctx: Context, youtube: Boolean) {
        val pm = ctx.packageManager
        val group = (if (youtube) YOUTUBE_PACKAGES else TELEGRAM_PACKAGES).filter { installed(pm, it) }
        if (group.isEmpty()) return
        val cur = selectedApps(ctx)
        setSelectedApps(ctx, if (cur.containsAll(group)) cur - group.toSet() else cur + group)
    }

    /** Selected packages that are installed right now (this is what goes into IncludedApplications). */
    fun effectivePackages(ctx: Context): List<String> {
        val pm = ctx.packageManager
        return selectedApps(ctx).filter { it == ctx.packageName || installed(pm, it) }.sorted()
    }

    // ---- stored configs -------------------------------------------------------------

    private val cfgLock = Any()

    /** Reads the stored configs, migrating the old single "conf" entry once. Call under [cfgLock]. */
    private fun loadConfigs(ctx: Context): MutableList<Stored> {
        val p = prefs(ctx)
        val list = ArrayList<Stored>()
        val raw = p.getString("configs", null)
        if (raw == null) {
            val legacy = p.getString("conf", null)
            if (!legacy.isNullOrBlank()) list.add(Stored(UUID.randomUUID().toString(), "WARP 1", legacy))
            val e = p.edit().remove("conf")
            e.putString("configs", encode(list))
            list.firstOrNull()?.let { e.putString("active", it.id) }
            e.apply()
            return list
        }
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Stored(o.getString("id"), o.getString("name"), o.getString("text")))
            }
        } catch (e: Exception) {
            Log.w(TAG, "configs unreadable: ${e.javaClass.simpleName}")
        }
        return list
    }

    private fun encode(list: List<Stored>): String {
        val arr = JSONArray()
        for (c in list) arr.put(JSONObject().put("id", c.id).put("name", c.name).put("text", c.text))
        return arr.toString()
    }

    private fun storeConfigs(ctx: Context, list: List<Stored>, active: String?) {
        val e = prefs(ctx).edit().putString("configs", encode(list))
        if (active != null) e.putString("active", active) else e.remove("active")
        e.apply()
        cfgVersion++
    }

    private fun activeOf(ctx: Context, list: List<Stored>): Stored? {
        val id = prefs(ctx).getString("active", null)
        return list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    private fun endpointOf(text: String): String? =
        Regex("(?im)^\\s*Endpoint\\s*=\\s*(\\S+)").find(text)?.groupValues?.get(1)

    fun configs(ctx: Context): List<ConfigInfo> = synchronized(cfgLock) {
        loadConfigs(ctx).map { ConfigInfo(it.id, it.name, endpointOf(it.text)) }
    }

    fun activeConfigId(ctx: Context): String? = synchronized(cfgLock) { activeOf(ctx, loadConfigs(ctx))?.id }

    fun activeConfig(ctx: Context): ConfigInfo? = synchronized(cfgLock) {
        activeOf(ctx, loadConfigs(ctx))?.let { ConfigInfo(it.id, it.name, endpointOf(it.text)) }
    }

    private fun activeText(ctx: Context): Pair<String, String>? = synchronized(cfgLock) {
        activeOf(ctx, loadConfigs(ctx))?.let { it.id to it.text }
    }

    /** True when the active config sets PersistentKeepalive (then a handshake is expected even when idle). */
    private fun activeHasKeepalive(ctx: Context): Boolean =
        activeText(ctx)?.second?.let { Regex("(?im)^\\s*PersistentKeepalive\\s*=\\s*[1-9]").containsMatchIn(it) } ?: false

    /** Manual choice by the user. */
    fun setActive(ctx: Context, id: String) {
        synchronized(cfgLock) {
            val list = loadConfigs(ctx)
            if (list.none { it.id == id }) return
            storeConfigs(ctx, list, id)
        }
        outageTried.clear()
        failoverNote = null
        retryCount = 0
        refresh(ctx)
    }

    fun renameConfig(ctx: Context, id: String, name: String) {
        val n = name.trim().take(40)
        if (n.isEmpty()) return
        synchronized(cfgLock) {
            val list = loadConfigs(ctx)
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) return
            list[i] = Stored(id, n, list[i].text)
            storeConfigs(ctx, list, activeOf(ctx, list)?.id)
        }
    }

    fun deleteConfig(ctx: Context, id: String) {
        synchronized(cfgLock) {
            val list = loadConfigs(ctx)
            val wasActive = activeOf(ctx, list)?.id == id
            list.removeAll { it.id == id }
            storeConfigs(ctx, list, if (wasActive) list.firstOrNull()?.id else activeOf(ctx, list)?.id)
        }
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
                addConfig(ctx, t, fileName)
                if (skipped.isNotEmpty()) lastNote = skipped.joinToString(", ")
                outageTried.clear()
                failoverNote = null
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

    /** Stores a validated config as a new entry and makes it active (an identical one is just activated). */
    private fun addConfig(ctx: Context, text: String, fileName: String?) = synchronized(cfgLock) {
        val list = loadConfigs(ctx)
        val same = list.firstOrNull { it.text == text }
        if (same != null) {
            storeConfigs(ctx, list, same.id)
        } else {
            val base = fileName?.substringBeforeLast('.')?.trim()?.take(40).orEmpty()
            val name = base.ifEmpty { "WARP ${list.size + 1}" }
            val id = UUID.randomUUID().toString()
            list.add(Stored(id, name, text))
            storeConfigs(ctx, list, id)
        }
    }

    private fun normalize(raw: String): String =
        raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ').trim()

    /** Calls a no-arg getter by name, so this code does not depend on the library's exact API. */
    private fun getter(e: Exception, name: String): Any? = try {
        e.javaClass.getMethod(name).invoke(e)
    } catch (_: Exception) {
        null
    }

    /** The option name the parser did not recognise, or null for any other kind of error. */
    private fun unknownKey(e: Exception): String? {
        val reason = getter(e, "getReason")?.toString() ?: return null
        if (!reason.contains("UNKNOWN", ignoreCase = true)) return null
        val txt = getter(e, "getText")?.toString() ?: return null
        return txt.substringBefore('=').trim().ifEmpty { null }
    }

    /** Human-readable parser error (BadConfigException has no message of its own). */
    private fun describe(e: Exception): String = buildString {
        append(e.javaClass.simpleName)
        for (n in listOf("getSection", "getLocation", "getReason")) {
            getter(e, n)?.let { append(' ').append(n.removePrefix("get").lowercase()).append('=').append(it) }
        }
        // The offending text can contain secrets (keys), so only show its option name.
        getter(e, "getText")?.toString()?.substringBefore('=')?.trim()?.takeIf { it.isNotEmpty() && it.length < 40 }
            ?.let { append(" key=").append(it) }
        e.cause?.let { append(" cause=").append(it.javaClass.simpleName) }
    }

    /** Non-null when the system VPN consent dialog has to be shown first. */
    fun vpnPermissionIntent(ctx: Context): Intent? = VpnService.prepare(ctx)

    // ---- lifecycle (called by ProxyService) --------------------------------------

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        appCtx = app
        retryCount = 0
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (netCb == null) {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    synchronized(nets) {
                        when {
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> nets[network] = true
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> nets[network] = false
                            else -> nets.remove(network)
                        }
                    }
                    schedule()
                }

                override fun onLost(network: Network) {
                    synchronized(nets) { nets.remove(network) }
                    schedule()
                }
            }
            try {
                cm.registerNetworkCallback(req, cb)
                netCb = cb
            } catch (e: Exception) {
                Log.w(TAG, "cannot watch networks: $e")
            }
        }
        if (vpnCb == null) {
            // Default requests only match non-VPN networks, so NOT_VPN has to be removed explicitly.
            val vreq = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            val vcb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    synchronized(vpnNets) { vpnNets.add(network) }
                    schedule()
                }

                override fun onLost(network: Network) {
                    synchronized(vpnNets) { vpnNets.remove(network) }
                    schedule()
                }
            }
            try {
                cm.registerNetworkCallback(vreq, vcb)
                vpnCb = vcb
            } catch (e: Exception) {
                Log.w(TAG, "cannot watch VPN networks: $e")
            }
        }
        refresh(app)
    }

    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)
        for (cb in listOf(netCb, vpnCb)) {
            if (cb != null) {
                try { cm.unregisterNetworkCallback(cb) } catch (_: Exception) { }
            }
        }
        netCb = null
        vpnCb = null
        stopGen++
        retryCount = 0
        main.removeCallbacks(refreshTask)
        main.removeCallbacks(healthTask)
        outageTried.clear()
        synchronized(nets) { nets.clear() }
        synchronized(vpnNets) { vpnNets.clear() }
        down(app)
        cancelConsentNotification(app)
        status = if (!anyEnabled(app)) Status.OFF else Status.WAITING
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
            cancelConsentNotification(app)
            status = Status.OFF
            return
        }
        if (!hasConfig(app)) {
            down(app)
            status = Status.NO_CONFIG
            return
        }
        val onMobileOnly: Boolean = synchronized(nets) { nets.isNotEmpty() && nets.values.none { it } }
        val onWifi: Boolean = synchronized(nets) { nets.values.any { it } }
        val want = (enabled(app) && onMobileOnly) || (wifiEnabled(app) && onWifi)
        if (!want) {
            down(app)
            cancelConsentNotification(app)
            outageTried.clear()
            status = Status.WAITING
            return
        }
        val pkgs = effectivePackages(app)
        if (pkgs.isEmpty()) {
            down(app)
            status = Status.NO_APPS
            return
        }
        // Any VPN network that is present while ours is not up belongs to another app.
        val otherVpn: Boolean = !isUp && !connecting && synchronized(vpnNets) { vpnNets.isNotEmpty() }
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
            if (!consentNotified) {
                consentNotified = true
                postConsentNotification(app)
            }
            return
        }
        cancelConsentNotification(app)
        up(app)
    }

    private fun postConsentNotification(app: Context) {
        try {
            ProxyService.ensureChannels(app)
            val pi = PendingIntent.getActivity(
                app, 5, Intent(app, WarpConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(app, ProxyService.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(app.getString(R.string.warp_notif_title))
                .setContentText(app.getString(R.string.warp_notif_text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(app).notify(NOTIF_WARP, n)
        } catch (e: SecurityException) {
            Log.w(TAG, "notification not allowed: $e")
        } catch (e: Exception) {
            Log.w(TAG, "notification failed: $e")
        }
    }

    private fun cancelConsentNotification(app: Context) {
        consentNotified = false
        try { NotificationManagerCompat.from(app).cancel(NOTIF_WARP) } catch (_: Exception) { }
    }

    // ---- tunnel control -----------------------------------------------------------

    private fun backend(ctx: Context): GoBackend =
        backend ?: makeBackend(ctx.applicationContext).also { backend = it }

    /**
     * The library's GoBackend runs PreUp/PostUp/PreDown/PostDown hooks through a
     * TunnelActionHandler; with the plain one-argument constructor it is null and starting a
     * tunnel crashes with a NullPointerException. We give it a handler that does nothing
     * (WARP configs have no hook scripts). Done by reflection so this does not depend on the
     * handler's exact method list or on how the library accepts it (constructor or setter).
     */
    private fun makeBackend(app: Context): GoBackend {
        try {
            val hCls = Class.forName("org.amnezia.awg.backend.TunnelActionHandler")
            val handler = java.lang.reflect.Proxy.newProxyInstance(
                hCls.classLoader, arrayOf(hCls),
                java.lang.reflect.InvocationHandler { _, m, _ ->
                    when (m.returnType) {
                        java.lang.Boolean.TYPE -> false
                        java.lang.Integer.TYPE -> 0
                        java.lang.Long.TYPE -> 0L
                        else -> null
                    }
                },
            )
            GoBackend::class.java.constructors.firstOrNull {
                it.parameterTypes.size == 2 &&
                    it.parameterTypes[0] == Context::class.java &&
                    it.parameterTypes[1] == hCls
            }?.let { return it.newInstance(app, handler) as GoBackend }

            // Older builds: one-arg constructor plus a setter.
            val b = GoBackend::class.java.constructors
                .first { it.parameterTypes.size == 1 && it.parameterTypes[0] == Context::class.java }
                .newInstance(app) as GoBackend
            GoBackend::class.java.methods.firstOrNull {
                it.name.contains("TunnelActionHandler", ignoreCase = true) &&
                    it.parameterTypes.size == 1 && it.parameterTypes[0] == hCls
            }?.invoke(b, handler)
            return b
        } catch (e: Exception) {
            Log.w(TAG, "backend setup fallback: $e")
            // Last resort: in 2.3.7 the (Context, TunnelActionHandler) constructor is
            // the only one, so a null handler must never be passed.
            val hCls = Class.forName("org.amnezia.awg.backend.TunnelActionHandler")
            val ctor = GoBackend::class.java.constructors.first {
                it.parameterTypes.size == 2 && it.parameterTypes[1] == hCls
            }
            val handler = java.lang.reflect.Proxy.newProxyInstance(
                hCls.classLoader, arrayOf(hCls),
                java.lang.reflect.InvocationHandler { _, m, _ ->
                    when (m.returnType) {
                        java.lang.Boolean.TYPE -> false
                        java.lang.Integer.TYPE -> 0
                        java.lang.Long.TYPE -> 0L
                        else -> null
                    }
                },
            )
            return ctor.newInstance(app, handler) as GoBackend
        }
    }

    private fun up(ctx: Context) {
        if (isUp || connecting) return
        connecting = true
        status = Status.CONNECTING
        val gen = stopGen
        exec.execute {
            try {
                val (cfgId, raw) = activeText(ctx) ?: return@execute
                val pkgs = effectivePackages(ctx)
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
                        if (gen == stopGen && netCb != null && !isUp) {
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
        if (n >= retryDelaysMs.size) return
        retryCount = n + 1
        main.postDelayed({
            // Only while ProxyService is still watching networks (stop() clears the callbacks).
            if (netCb != null) appCtx?.let { refresh(it) }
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

    // ---- config post-processing ------------------------------------------------------

    /** Adds "IncludedApplications": only the given packages use the tunnel. */
    private fun withApps(raw: String, pkgs: List<String>): String {
        if (Regex("(?im)^\\s*(Included|Excluded)Applications\\s*=").containsMatchIn(raw)) return raw
        val header = Regex("(?im)^\\s*\\[Interface\\][^\\n]*$")
        // Fail closed: without the section header (or without apps) we must not tunnel every app.
        if (!header.containsMatchIn(raw)) throw IllegalStateException("no [Interface] section")
        if (pkgs.isEmpty()) throw IllegalStateException("no apps selected")
        return header.replaceFirst(raw, Regex.escapeReplacement(
            "[Interface]\nIncludedApplications = " + pkgs.joinToString(", ")))
    }

    private fun keyOf(configId: String?, pkgs: List<String>): String = (configId ?: "") + "|" + pkgs.joinToString(",")

    // ---- statistics, health, failover, restart ----------------------------------------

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
        if (netCb == null || !isUp) return
        val gen = stopGen
        exec.execute {
            val st = readStats()
            main.post {
                if (gen != stopGen || !isUp) return@post
                if (st != null && st.handshakeMs > 0L) {
                    outageTried.clear()
                    return@post
                }
                val dead = st != null && st.rx == 0L && (st.tx > 0L || activeHasKeepalive(app))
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
        val (list, cur) = synchronized(cfgLock) {
            val l = loadConfigs(app)
            l to activeOf(app, l)
        }
        if (cur == null || list.size < 2) return false
        outageTried.add(cur.id)
        val i = list.indexOfFirst { it.id == cur.id }
        val ordered = list.drop(i + 1) + list.take(i)
        val next = ordered.firstOrNull { it.id !in outageTried } ?: return false
        synchronized(cfgLock) { storeConfigs(app, list, next.id) }
        failoverNote = next.name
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
