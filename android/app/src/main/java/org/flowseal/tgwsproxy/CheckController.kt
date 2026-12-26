package org.flowseal.tgwsproxy

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The connectivity check and its stored history. */
internal class CheckController(
    ctx: Application, private val scope: CoroutineScope, private val saveForm: () -> Boolean,
) : Controller(ctx) {
    var running by mutableStateOf(false); private set
    var lines by mutableStateOf<List<CheckLine>>(emptyList()); private set
    var history by mutableStateOf<List<CheckRun>>(emptyList())
    var verdict by mutableStateOf<String?>(null); private set

    fun runCheck() {
        if (running) return
        if (!saveForm.invoke()) return
        running = true
        lines = emptyList()
        verdict = null
        val cfg = Settings.toJson(ctx)
        scope.launch(Dispatchers.IO) {
            var out: JSONObject? = null
            var error: String? = null
            try {
                out = JSONObject(Engine.get(ctx).diagnose(cfg))
            } catch (e: Throwable) {
                error = e.message ?: e.toString()
            }
            withContext(Dispatchers.Main) {
                running = false
                if (out == null) verdict = str(R.string.check_failed, error ?: "?")
                else {
                    showCheck(out)
                    CheckStore.add(ctx, out, Net.current(ctx), Net.isVpn(ctx))
                    history = CheckStore.list(ctx)
                }
            }
        }
    }

    fun clearCheckHistory() {
        CheckStore.clear(ctx)
        history = emptyList()
    }

    private fun showCheck(o: JSONObject) {
        val found = ArrayList<CheckLine>()
        val arr = o.optJSONArray("results")
        var ws = false; var cf = false; var tcp = false; var net = false
        if (arr != null) for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val name = r.optString("name")
            val ok = r.optBoolean("ok")
            if (ok) {
                if (name.startsWith("WS")) ws = true
                if (name.startsWith("CF") || name.startsWith("Worker")) cf = true
                if (name.startsWith("TCP")) tcp = true
                if (name.startsWith("NET")) net = true
            }
            found += CheckLine(
                name, ok, if (ok) str(R.string.check_ms, r.optInt("ms")) else r.optString("error"))
        }
        lines = found
        val extra = if (o.optBoolean("cf_needs_proxy")) "\n" + str(R.string.check_cf_needs_proxy) else ""
        verdict = str(
            when {
                ws -> R.string.verdict_ws
                cf -> R.string.verdict_cf
                tcp -> R.string.verdict_tcp
                net -> R.string.verdict_filtered
                else -> R.string.verdict_none
            }) + extra
    }
}
