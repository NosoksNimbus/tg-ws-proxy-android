package org.flowseal.tgwsproxy

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Invisible target of the widget button. An activity rather than a receiver because it may have to
 * open the app, and because starting the foreground service from it is always allowed (Android 12+).
 * Uses Theme.NoDisplay, so it must finish inside [onCreate].
 */
class WarpToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            toggle(applicationContext)
        } catch (e: Throwable) {
            Log.w(TAG, "widget toggle failed: $e")
        }
        WarpWidget.update(this)
        finish()
    }

    /** Same switches and same call as the in-app "Turn WARP on / off" button. */
    private fun toggle(app: Context) {
        val on = WarpWidget.switchedOn(app)
        // Something the user has to fix in the app first.
        val blocked = if (on) {
            WarpManager.status == WarpManager.Status.NEED_PERMISSION ||
                WarpManager.status == WarpManager.Status.NO_CONFIG ||
                WarpManager.status == WarpManager.Status.NO_APPS
        } else {
            !WarpManager.hasConfig(app) || WarpManager.effectivePackages(app, Net.current(app) == Net.WIFI).isEmpty() ||
                VpnService.prepare(app) != null
        }
        if (blocked) {
            startActivity(MainActivity.warpTabIntent(this))
            return
        }
        WarpManager.setMaster(app, !on, Net.current(app) == Net.WIFI)
        // WARP only runs while the proxy service watches the network: start it if it is not up.
        if (!on && !ProxyService.running && !WarpManager.watching) {
            ProxyService.lastError = ""
            ContextCompat.startForegroundService(
                app, Intent(app, ProxyService::class.java).setAction(ProxyService.ACTION_START))
        }
    }

    private companion object {
        const val TAG = "WarpWidget"
    }
}
