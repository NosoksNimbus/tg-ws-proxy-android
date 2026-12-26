package org.flowseal.tgwsproxy

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

private const val TAG = "WarpManager"

/** The "WARP is paused, tap to allow the VPN" notification; posted once until cancelled. */
internal object WarpConsentNotice {
    private const val NOTIF_WARP = 5
    private var consentNotified = false

    fun showOnce(app: Context) {
        if (consentNotified) return
        consentNotified = true
        post(app)
    }

    fun cancel(app: Context) {
        consentNotified = false
        try { NotificationManagerCompat.from(app).cancel(NOTIF_WARP) } catch (_: Exception) { }
    }

    private fun post(app: Context) {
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
}
