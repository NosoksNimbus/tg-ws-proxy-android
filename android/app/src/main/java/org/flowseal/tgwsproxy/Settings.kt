package org.flowseal.tgwsproxy

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

/** Persistent app settings; serialised to the JSON the proxy core expects. */
object Settings {
    const val DEFAULT_PORT = 1443
    const val DEFAULT_POOL = 8
    // Only DC4 uses the direct WebSocket endpoint; the other DCs go through Cloudflare.
    const val DEFAULT_DC_IP = "4:149.154.167.220"
    // Previous defaults (all five DCs on one IP, then DC2 + DC4); migrated to the new default once.
    private val LEGACY_DC_IP = setOf(
        "1:149.154.167.220\n2:149.154.167.220\n3:149.154.167.220\n4:149.154.167.220\n5:149.154.167.220",
        "2:149.154.167.220\n4:149.154.167.220",
    )

    private const val SETTINGS_VERSION = 2
    private val AppThemeKeys = listOf("glass", "gta", "amoled", "light")
    private val BatteryModes = listOf("auto", "on", "off")

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("proxy", Context.MODE_PRIVATE)

    fun port(ctx: Context): Int = prefs(ctx).getInt("port", DEFAULT_PORT)

    fun secret(ctx: Context): String {
        val p = prefs(ctx)
        val cur = p.getString("secret", null)
        if (cur != null && cur.length == 32) return cur
        val fresh = newSecret()
        p.edit().putString("secret", fresh).apply()
        return fresh
    }

    fun newSecret(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    fun dcIp(ctx: Context): String {
        val p = prefs(ctx)
        val saved = p.getString("dc_ip", null)
        if (p.getInt("settings_ver", 0) < SETTINGS_VERSION) {
            // One-time migration: only the old built-in defaults are replaced; any value the
            // user chose (including "4:149.154.167.220") is kept as is.
            val e = p.edit().putInt("settings_ver", SETTINGS_VERSION)
            if (saved != null && saved.trim() in LEGACY_DC_IP) e.putString("dc_ip", DEFAULT_DC_IP)
            e.apply()
            if (saved != null && saved.trim() in LEGACY_DC_IP) return DEFAULT_DC_IP
        }
        return saved ?: DEFAULT_DC_IP
    }
    fun lastSession(ctx: Context): LastSession? {
        val p = prefs(ctx)
        if (!p.contains("session_ms")) return null
        return LastSession(p.getLong("session_ms", 0L), p.getLong("session_bytes", 0L), p.getInt("session_err", 0))
    }
    fun setLastSession(ctx: Context, s: LastSession) = prefs(ctx).edit()
        .putLong("session_ms", s.durationMs).putLong("session_bytes", s.bytes).putInt("session_err", s.errors).apply()
    fun onboardingDone(ctx: Context): Boolean = prefs(ctx).getBoolean("onboarding_done", false)
    fun setOnboardingDone(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("onboarding_done", v).apply()
    /** How many times the notification permission dialog was requested (Android stops after 2). */
    fun notifAsks(ctx: Context): Int = prefs(ctx).getInt("notif_asks", 0)
    fun addNotifAsk(ctx: Context) =
        prefs(ctx).edit().putInt("notif_asks", notifAsks(ctx) + 1).apply()
    fun theme(ctx: Context): String = prefs(ctx).getString("theme", "glass") ?: "glass"
    fun setTheme(ctx: Context, key: String) = prefs(ctx).edit().putString("theme", key).apply()
    fun cfproxy(ctx: Context): Boolean = prefs(ctx).getBoolean("cfproxy", true)
    /**
     * Pre-opened upstream sockets per DC. Bursts above this fall back to slower routes.
     * [poolMobile] is the general value; [poolWifi] only applies with [profiles] enabled.
     */
    fun poolMobile(ctx: Context): Int =
        prefs(ctx).getInt("pool_mobile", prefs(ctx).getInt("pool_size", DEFAULT_POOL))
    fun poolWifi(ctx: Context): Int = prefs(ctx).getInt("pool_wifi", poolMobile(ctx))
    fun profiles(ctx: Context): Boolean = prefs(ctx).getBoolean("profiles", false)

    /** The pool size to use right now, following the current network when profiles are on. */
    fun effectivePool(ctx: Context, net: Net = Net.current(ctx)): Int =
        if (profiles(ctx) && net == Net.WIFI) poolWifi(ctx) else poolMobile(ctx)
    /** Fake-TLS masking domain; empty = off (classic `dd` secret). */
    fun fakeTls(ctx: Context): String = prefs(ctx).getString("fake_tls", "") ?: ""
    fun setFakeTls(ctx: Context, v: String) = prefs(ctx).edit().putString("fake_tls", v.trim().lowercase()).apply()
    fun h2Media(ctx: Context): Boolean = prefs(ctx).getBoolean("h2_media", true)
    fun setH2Media(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("h2_media", v).apply()
    fun tlsFragment(ctx: Context): Boolean = prefs(ctx).getBoolean("tls_fragment", false)
    fun setTlsFragment(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("tls_fragment", v).apply()

    /** Battery saving mode: "auto" (follow Android Battery Saver), "on" or "off". */
    fun batteryMode(ctx: Context): String =
        BatteryModes.firstOrNull { it == prefs(ctx).getString("battery_mode", "auto") } ?: "auto"
    fun setBatteryMode(ctx: Context, v: String) =
        prefs(ctx).edit().putString("battery_mode", if (v in BatteryModes) v else "auto").apply()

    /** True when saving mode is effective right now (explicitly on, or auto + Android Battery Saver). */
    fun batterySaving(ctx: Context): Boolean = when (batteryMode(ctx)) {
        "on" -> true
        "off" -> false
        else -> try {
            (ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
        } catch (_: Exception) {
            false
        }
    }

    /** Optional silent background connection check (Wi-Fi, screen on, proxy running). */
    fun quietCheck(ctx: Context): Boolean = prefs(ctx).getBoolean("quiet_check", false)
    fun setQuietCheck(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("quiet_check", v).apply()

    fun cfWorker(ctx: Context): String = prefs(ctx).getString("cf_worker", "") ?: ""
    fun autostart(ctx: Context): Boolean = prefs(ctx).getBoolean("autostart", false)
    fun verbose(ctx: Context): Boolean = prefs(ctx).getBoolean("verbose", false)

    /** Hold a partial wake lock while the proxy runs (keeps the radio path alive in Doze). */
    fun keepAwake(ctx: Context): Boolean = prefs(ctx).getBoolean("keep_awake", true)

    // --- state shared between service, boot receiver and UI ---
    fun wantRunning(ctx: Context): Boolean = prefs(ctx).getBoolean("want_running", false)
    fun setWantRunning(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("want_running", v).apply()

    // --- updates ---
    fun autoUpdate(ctx: Context): Boolean = prefs(ctx).getBoolean("auto_update", true)
    fun updateWifiOnly(ctx: Context): Boolean = prefs(ctx).getBoolean("update_wifi_only", true)
    fun lastUpdateCheck(ctx: Context): Long = prefs(ctx).getLong("update_last_check", 0L)
    fun setLastUpdateCheck(ctx: Context, t: Long) =
        prefs(ctx).edit().putLong("update_last_check", t).apply()

    /** Last release seen on GitHub that is newer than this build (JSON), or null. */
    fun updateInfo(ctx: Context): String? = prefs(ctx).getString("update_info", null)
    fun setUpdateInfo(ctx: Context, json: String?) =
        prefs(ctx).edit().putString("update_info", json).apply()

    fun save(
        ctx: Context, port: Int, secret: String, dcIp: String, cfWorker: String,
        poolMobile: Int, poolWifi: Int, profiles: Boolean, cfproxy: Boolean, autostart: Boolean, verbose: Boolean,
        keepAwake: Boolean, autoUpdate: Boolean, updateWifiOnly: Boolean,
    ) {
        prefs(ctx).edit()
            .putInt("port", port)
            .putString("secret", secret)
            .putString("dc_ip", dcIp)
            .putString("cf_worker", cfWorker)
            .putInt("pool_mobile", poolMobile)
            .putInt("pool_wifi", poolWifi)
            .putBoolean("profiles", profiles)
            .putBoolean("cfproxy", cfproxy)
            .putBoolean("autostart", autostart)
            .putBoolean("verbose", verbose)
            .putBoolean("keep_awake", keepAwake)
            .putBoolean("auto_update", autoUpdate)
            .putBoolean("update_wifi_only", updateWifiOnly)
            .apply()
    }

    fun link(ctx: Context): String {
        val d = fakeTls(ctx)
        val sec = if (d.isEmpty()) "dd${secret(ctx)}"
        else "ee${secret(ctx)}" + d.toByteArray(Charsets.US_ASCII).joinToString("") { "%02x".format(it) }
        return "tg://proxy?server=127.0.0.1&port=${port(ctx)}&secret=$sec"
    }

    fun toJson(ctx: Context): String {
        val dc = JSONArray()
        dcIp(ctx).lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { dc.put(it) }
        // Domains may be separated by commas or newlines, as in the desktop UI.
        val workers = JSONArray()
        cfWorker(ctx).split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            .forEach { workers.put(it) }
        return JSONObject()
            .put("host", "127.0.0.1")
            .put("port", port(ctx))
            .put("secret", secret(ctx))
            .put("dc_ip", dc)
            .put("cfproxy", cfproxy(ctx))
            .put("cfproxy_worker_domain", workers)
            .put("pool_size", effectivePool(ctx))
            .put("verbose", verbose(ctx))
            .put("fake_tls_domain", fakeTls(ctx))
            .put("h2_media", h2Media(ctx))
            .put("tls_fragment", tlsFragment(ctx))
            .toString()
    }

    /** Everything that needs a service restart to take effect (core config + wake lock). */
    fun restartSignature(ctx: Context): String = toJson(ctx) + "|keepAwake=" + keepAwake(ctx)

    // ---- backup ------------------------------------------------------------------

    /** All user settings as pretty JSON (contains the secret!; the WARP config is NOT included). */
    fun exportJson(ctx: Context): String = JSONObject()
        .put("app", "tg-ws-proxy-android")
        .put("format", 2)
        .put("port", port(ctx))
        .put("secret", secret(ctx))
        .put("dc_ip", dcIp(ctx))
        .put("cf_worker", cfWorker(ctx))
        .put("cfproxy", cfproxy(ctx))
        .put("pool_mobile", poolMobile(ctx))
        .put("pool_wifi", poolWifi(ctx))
        .put("profiles", profiles(ctx))
        .put("keep_awake", keepAwake(ctx))
        .put("autostart", autostart(ctx))
        .put("verbose", verbose(ctx))
        .put("auto_update", autoUpdate(ctx))
        .put("update_wifi_only", updateWifiOnly(ctx))
        .put("fake_tls", fakeTls(ctx))
        .put("h2_media", h2Media(ctx))
        .put("tls_fragment", tlsFragment(ctx))
        .put("theme", theme(ctx))
        .put("battery_mode", batteryMode(ctx))
        .put("quiet_check", quietCheck(ctx))
        .toString(2)

    /** Validates and applies exported settings. Returns null on success or an error text. */
    fun importJson(ctx: Context, text: String): String? {
        val o = try {
            JSONObject(text)
        } catch (e: Exception) {
            return "not a JSON file"
        }
        if (o.optString("app") != "tg-ws-proxy-android") return "not a TG WS Proxy settings file"
        if (o.optInt("format", 1) !in 1..2) return "unsupported file version"

        val port = o.optInt("port", port(ctx))
        if (port !in 1024..65535) return "bad port"
        val secret = o.optString("secret", secret(ctx)).lowercase()
        if (!Regex("[0-9a-f]{32}").matches(secret)) return "bad secret"
        val pm = o.optInt("pool_mobile", poolMobile(ctx))
        val pw = o.optInt("pool_wifi", poolWifi(ctx))
        if (pm !in 1..16 || pw !in 1..16) return "bad pool size"
        val dc = o.optString("dc_ip", dcIp(ctx))
        val dcLines = dc.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (dcLines.isEmpty() ||
            !dcLines.all { Regex("[0-9]{1,3}:[0-9]{1,3}(\\.[0-9]{1,3}){3}").matches(it) }
        ) return "bad dc_ip"
        val worker = o.optString("cf_worker", cfWorker(ctx))
        val domain = Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+")
        if (!worker.split(',', '\n').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                .all { domain.matches(it) }
        ) return "bad cf_worker"
        val fakeTls = o.optString("fake_tls", fakeTls(ctx)).trim().lowercase()
        if (fakeTls.isNotEmpty() && !domain.matches(fakeTls)) return "bad fake_tls"
        val theme = AppThemeKeys.firstOrNull { it == o.optString("theme", theme(ctx)) } ?: theme(ctx)
        // Missing key = auto; an unknown value is ignored (keeps the current mode).
        val battery = BatteryModes.firstOrNull { it == o.optString("battery_mode", "auto") } ?: batteryMode(ctx)

        prefs(ctx).edit()
            .putInt("port", port)
            .putString("secret", secret)
            .putString("dc_ip", dc)
            .putString("cf_worker", worker)
            .putString("fake_tls", fakeTls)
            .putBoolean("h2_media", o.optBoolean("h2_media", h2Media(ctx)))
            .putBoolean("tls_fragment", o.optBoolean("tls_fragment", tlsFragment(ctx)))
            .putString("theme", theme)
            .putString("battery_mode", battery)
            .putBoolean("quiet_check", o.optBoolean("quiet_check", false))
            .putInt("settings_ver", SETTINGS_VERSION)
            .putBoolean("cfproxy", o.optBoolean("cfproxy", cfproxy(ctx)))
            .putInt("pool_mobile", pm)
            .putInt("pool_wifi", pw)
            .putBoolean("profiles", o.optBoolean("profiles", profiles(ctx)))
            .putBoolean("keep_awake", o.optBoolean("keep_awake", keepAwake(ctx)))
            .putBoolean("autostart", o.optBoolean("autostart", autostart(ctx)))
            .putBoolean("verbose", o.optBoolean("verbose", verbose(ctx)))
            .putBoolean("auto_update", o.optBoolean("auto_update", autoUpdate(ctx)))
            .putBoolean("update_wifi_only", o.optBoolean("update_wifi_only", updateWifiOnly(ctx)))
            .apply()
        return null
    }
}
