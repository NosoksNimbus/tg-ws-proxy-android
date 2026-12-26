package org.flowseal.tgwsproxy

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "WarpManager"

internal class StoredConfig(val id: String, val name: String, val text: String)

/**
 * The stored tunnel configs and which one is active. Every access is serialised on one lock;
 * [onChanged] is called after each change made through this class. Used through [WarpManager].
 */
internal class WarpConfigStore(private val onChanged: () -> Unit) {
    private val lock = Any()

    /** Reads the stored configs, migrating the old single "conf" entry once. Call under [lock]. */
    private fun loadConfigs(ctx: Context): MutableList<StoredConfig> {
        val p = warpPrefs(ctx)
        val list = ArrayList<StoredConfig>()
        val raw = p.getString("configs", null)
        if (raw == null) {
            val legacy = p.getString("conf", null)
            if (!legacy.isNullOrBlank()) list.add(StoredConfig(UUID.randomUUID().toString(), "WARP 1", legacy))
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
                list.add(StoredConfig(o.getString("id"), o.getString("name"), o.getString("text")))
            }
        } catch (e: Exception) {
            Log.w(TAG, "configs unreadable: ${e.javaClass.simpleName}")
        }
        return list
    }

    private fun encode(list: List<StoredConfig>): String {
        val arr = JSONArray()
        for (c in list) arr.put(JSONObject().put("id", c.id).put("name", c.name).put("text", c.text))
        return arr.toString()
    }

    private fun storeConfigs(ctx: Context, list: List<StoredConfig>, active: String?) {
        val e = warpPrefs(ctx).edit().putString("configs", encode(list))
        if (active != null) e.putString("active", active) else e.remove("active")
        e.apply()
        onChanged()
    }

    private fun activeOf(ctx: Context, list: List<StoredConfig>): StoredConfig? {
        val id = warpPrefs(ctx).getString("active", null)
        return list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    fun configs(ctx: Context): List<WarpManager.ConfigInfo> = synchronized(lock) {
        loadConfigs(ctx).map { WarpManager.ConfigInfo(it.id, it.name, endpointOf(it.text)) }
    }

    fun activeConfigId(ctx: Context): String? = synchronized(lock) { activeOf(ctx, loadConfigs(ctx))?.id }

    fun activeConfig(ctx: Context): WarpManager.ConfigInfo? = synchronized(lock) {
        activeOf(ctx, loadConfigs(ctx))?.let { WarpManager.ConfigInfo(it.id, it.name, endpointOf(it.text)) }
    }

    fun activeText(ctx: Context): Pair<String, String>? = synchronized(lock) {
        activeOf(ctx, loadConfigs(ctx))?.let { it.id to it.text }
    }

    /** True when the active config sets PersistentKeepalive (then a handshake is expected even when idle). */
    fun activeHasKeepalive(ctx: Context): Boolean =
        activeText(ctx)?.second?.let { Regex("(?im)^\\s*PersistentKeepalive\\s*=\\s*[1-9]").containsMatchIn(it) } ?: false

    /** Makes [id] the active config; false if there is no such config. */
    fun activate(ctx: Context, id: String): Boolean = synchronized(lock) {
        val list = loadConfigs(ctx)
        if (list.none { it.id == id }) return false
        storeConfigs(ctx, list, id)
        true
    }

    fun renameConfig(ctx: Context, id: String, name: String) {
        val n = name.trim().take(40)
        if (n.isEmpty()) return
        synchronized(lock) {
            val list = loadConfigs(ctx)
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) return
            list[i] = StoredConfig(id, n, list[i].text)
            storeConfigs(ctx, list, activeOf(ctx, list)?.id)
        }
    }

    fun delete(ctx: Context, id: String) {
        synchronized(lock) {
            val list = loadConfigs(ctx)
            val wasActive = activeOf(ctx, list)?.id == id
            list.removeAll { it.id == id }
            storeConfigs(ctx, list, if (wasActive) list.firstOrNull()?.id else activeOf(ctx, list)?.id)
        }
    }

    /** All configs together with the active one, read under one lock. */
    fun snapshot(ctx: Context): Pair<List<StoredConfig>, StoredConfig?> = synchronized(lock) {
        val l = loadConfigs(ctx)
        l to activeOf(ctx, l)
    }

    fun store(ctx: Context, list: List<StoredConfig>, active: String) {
        synchronized(lock) { storeConfigs(ctx, list, active) }
    }

    fun hasConfig(ctx: Context): Boolean = synchronized(lock) { loadConfigs(ctx).isNotEmpty() }

    /** Stores a validated config as a new entry and makes it active (an identical one is just activated). */
    fun add(ctx: Context, text: String, fileName: String?) = synchronized(lock) {
        val list = loadConfigs(ctx)
        val same = list.firstOrNull { it.text == text }
        if (same != null) {
            storeConfigs(ctx, list, same.id)
        } else {
            val base = fileName?.substringBeforeLast('.')?.trim()?.take(40).orEmpty()
            val name = base.ifEmpty { "WARP ${list.size + 1}" }
            val id = UUID.randomUUID().toString()
            list.add(StoredConfig(id, name, text))
            storeConfigs(ctx, list, id)
        }
    }
}
