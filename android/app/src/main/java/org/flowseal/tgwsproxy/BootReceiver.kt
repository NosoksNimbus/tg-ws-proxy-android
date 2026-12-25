package org.flowseal.tgwsproxy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

/** Restores the proxy after a reboot or after the app was updated in place. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WarpWidget.update(context)
        val start = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> Settings.autostart(context)
            Intent.ACTION_MY_PACKAGE_REPLACED ->
                Settings.autostart(context) || Settings.wantRunning(context)
            else -> false
        }
        if (!start) {
            // A stale want_running must not survive a reboot when autostart is off.
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) Settings.setWantRunning(context, false)
            return
        }
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ProxyService::class.java).setAction(ProxyService.ACTION_START),
            )
        } catch (e: RuntimeException) {
            // ForegroundServiceStartNotAllowedException (API 31+) is an IllegalStateException.
            Log.w("TgWsProxy", "Cannot start the proxy from the receiver: $e")
        }
    }
}
