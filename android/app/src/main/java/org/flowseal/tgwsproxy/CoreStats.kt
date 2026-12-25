package org.flowseal.tgwsproxy

import org.json.JSONObject

/**
 * One snapshot of [CoreEngine.stats]. This is the only place in the app that names its JSON keys;
 * when one is added here, add it to the test `keys_read_by_the_app` in rust-core/src/stats.rs too.
 * A missing counter reads as 0.
 */
data class CoreStats(
    val up: Long,
    val down: Long,
    val errors: Int,
    val poolHits: Long,
    val poolTotal: Long,
    val poolReady: Int,
    val poolTarget: Int,
    val routesActive: RouteCounts,
    /** Sorted by DC number. */
    val dcRoutes: List<DcRoute>,
) {
    companion object {
        /** Throws if [json] is not a JSON object. */
        fun parse(json: String): CoreStats {
            val o = JSONObject(json)
            return CoreStats(
                up = o.optLong("up"),
                down = o.optLong("down"),
                errors = o.optInt("errors"),
                poolHits = o.optLong("pool_hits"),
                poolTotal = o.optLong("pool_total"),
                poolReady = o.optInt("pool_ready"),
                poolTarget = o.optInt("pool_target"),
                routesActive = routes(o.optJSONObject("routes_active")),
                dcRoutes = dcRoutes(o.optJSONObject("dc_routes")),
            )
        }

        private fun routes(o: JSONObject?): RouteCounts = if (o == null) RouteCounts.EMPTY else RouteCounts(
            o.optInt("ws"), o.optInt("worker"), o.optInt("cf"), o.optInt("tcp"), o.optInt("h2"))

        private fun dcRoutes(o: JSONObject?): List<DcRoute> =
            if (o == null) emptyList() else o.keys().asSequence()
                .mapNotNull { k ->
                    val n = k.toIntOrNull() ?: return@mapNotNull null
                    val r = o.optJSONObject(k) ?: return@mapNotNull null
                    DcRoute(n, r.optString("method"), r.optInt("ms", -1))
                }.sortedBy { it.dc }.toList()
    }
}
