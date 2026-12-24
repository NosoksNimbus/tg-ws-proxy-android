package org.flowseal.tgwsproxy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Editable settings form. Every field is Compose state so the UI recomposes on change. */
class FormState {
    var port by mutableStateOf("")
    var secret by mutableStateOf("")
    var dcIp by mutableStateOf("")
    var cfWorker by mutableStateOf("")
    var fakeTls by mutableStateOf("")
    var h2Media by mutableStateOf(true)
    var tlsFragment by mutableStateOf(false)
    var poolMobile by mutableStateOf("")
    var poolWifi by mutableStateOf("")
    var profiles by mutableStateOf(false)
    var cfproxy by mutableStateOf(true)
    var keepAwake by mutableStateOf(true)
    var autostart by mutableStateOf(false)
    var verbose by mutableStateOf(false)
    var autoUpdate by mutableStateOf(true)
    var wifiOnly by mutableStateOf(true)

    var portError by mutableStateOf<String?>(null)
    var secretError by mutableStateOf<String?>(null)
}

enum class RunState { OFF, STARTING, ON, ERROR }

class CheckLine(val name: String, val ok: Boolean, val detail: String)

/** Live sessions per upstream method, from the core's stats. */
class RouteCounts(val ws: Int, val worker: Int, val cf: Int, val tcp: Int, val h2: Int) {
    companion object {
        val EMPTY = RouteCounts(0, 0, 0, 0, 0)
        fun of(o: JSONObject?) = if (o == null) EMPTY else RouteCounts(
            o.optInt("ws"), o.optInt("worker"), o.optInt("cf"), o.optInt("tcp"), o.optInt("h2"))
    }
}

/** Last working upstream method for one DC; [ms] < 0 = unknown. */
class DcRoute(val dc: Int, val method: String, val ms: Int)

/** Summary of the previous proxy run, shown on the stopped home screen. */
class LastSession(val durationMs: Long, val bytes: Long, val errors: Int)
