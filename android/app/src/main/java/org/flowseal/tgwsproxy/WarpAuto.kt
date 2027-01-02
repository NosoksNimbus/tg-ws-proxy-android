package org.flowseal.tgwsproxy

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** "Find the fastest" on the configs card. */
object WarpAuto {
    private const val TAG = "WarpAuto"
    private const val TRACE = "https://www.cloudflare.com/cdn-cgi/trace"
    private const val BYTES = 1_000_000
    private const val DOWNLOAD = "https://speed.cloudflare.com/__down?bytes=$BYTES"

    /** A line for the card: a string resource and its arguments. */
    class Message(val res: Int, vararg val args: Any)

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<Message?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())

    /** Tries every config in turn through the live tunnel and leaves the fastest one active. */
    fun pickFastest(ctx: Context) {
        if (busy) return
        val app = ctx.applicationContext
        val wifi = Net.current(app) == Net.WIFI
        val switchedOn = if (wifi) WarpManager.wifiEnabled(app) else WarpManager.enabled(app)
        // Without these the test requests would not go through the tunnel at all.
        val problem = when {
            !WarpManager.watching || !switchedOn || WarpManager.vpnPermissionIntent(app) != null ->
                R.string.warp_auto_need_on
            app.packageName !in WarpManager.effectivePackages(app, wifi) -> R.string.warp_auto_need_self
            else -> null
        }
        if (problem != null) {
            message = Message(problem)
            return
        }
        val list = WarpManager.configs(app)
        val before = WarpManager.activeConfigId(app)
        busy = true
        WarpManager.testing = true
        thread {
            var best: WarpManager.ConfigInfo? = null
            var bestSpeed = 0.0
            try {
                list.forEachIndexed { i, config ->
                    if (!WarpManager.watching) return@forEachIndexed
                    main.post {
                        message = Message(R.string.warp_auto_testing, i + 1, list.size, config.name)
                        WarpManager.setActive(app, config.id)
                    }
                    Thread.sleep(700) // let the old tunnel start going down
                    val speed = measure()
                    Log.i(TAG, "config ${i + 1}: $speed Mbit/s")
                    if (speed > bestSpeed) {
                        bestSpeed = speed
                        best = config
                    }
                }
            } finally {
                main.post {
                    WarpManager.testing = false
                    busy = false
                    val winner = best
                    (winner?.id ?: before)?.let { WarpManager.setActive(app, it) }
                    message = if (winner == null) Message(R.string.warp_auto_none)
                    else Message(R.string.warp_auto_best, winner.name, "%.1f".format(bestSpeed))
                }
            }
        }
    }

    /** Download speed through the tunnel in Mbit/s, or 0 when this config does not work. */
    private fun measure(): Double {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (WarpManager.status == WarpManager.Status.ERROR) return 0.0
            if (WarpManager.status == WarpManager.Status.UP && throughWarp()) {
                return runCatching { download() }.getOrDefault(0.0)
            }
            Thread.sleep(500)
        }
        return 0.0
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_000
        readTimeout = 4_000
        useCaches = false
        // a connection kept from the previous tunnel would be dead
        setRequestProperty("Connection", "close")
    }

    private fun throughWarp(): Boolean = runCatching {
        val c = open(TRACE)
        try {
            c.inputStream.bufferedReader().use { r -> r.readText() }.let { "warp=on" in it || "warp=plus" in it }
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)

    private fun download(): Double {
        val c = open(DOWNLOAD)
        try {
            val start = System.nanoTime()
            var total = 0L
            c.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                // slow configs are judged by what arrived in 6 seconds
                while (System.nanoTime() - start < 6_000_000_000L) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                }
            }
            val seconds = (System.nanoTime() - start) / 1e9
            return if (seconds > 0) total * 8 / seconds / 1e6 else 0.0
        } finally {
            c.disconnect()
        }
    }
}
