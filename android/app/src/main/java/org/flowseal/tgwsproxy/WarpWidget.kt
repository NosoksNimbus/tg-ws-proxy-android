package org.flowseal.tgwsproxy

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews

/**
 * Home-screen WARP switch. It has no state of its own: it draws the persisted WARP switches and
 * [WarpManager.status], and [WarpManager] calls [update] whenever either changes (no polling).
 */
class WarpWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle,
    ) {
        update(context)
    }

    private class Look(val text: Int, val color: Int, val button: Int, val icon: Int)

    companion object {
        private const val TAG = "WarpWidget"
        /** Narrower than this (a single launcher cell) only the button is shown. */
        private const val TEXT_MIN_WIDTH_DP = 100
        private const val REQ_TOGGLE = 6
        private const val REQ_OPEN = 7

        /** The in-app button counts as "on" when either automatic mode is on. */
        fun switchedOn(ctx: Context): Boolean = WarpManager.enabled(ctx) || WarpManager.wifiEnabled(ctx)

        /** Redraws every placed widget. Safe to call at any time; never throws. */
        fun update(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val manager = AppWidgetManager.getInstance(app) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(app, WarpWidget::class.java))
                if (ids.isEmpty()) return
                for (id in ids) {
                    val width = manager.getAppWidgetOptions(id)
                        ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
                    manager.updateAppWidget(id, views(app, width in 1 until TEXT_MIN_WIDTH_DP))
                }
            } catch (e: Throwable) {
                Log.w(TAG, "widget update failed: $e")
            }
        }

        private fun look(ctx: Context): Look {
            fun off(text: Int) = Look(text, R.color.widget_dim, R.drawable.widget_btn_off, R.color.widget_dim)
            fun wait(text: Int) =
                Look(text, R.color.widget_amber, R.drawable.widget_btn_wait, R.color.widget_on_amber)
            if (!switchedOn(ctx)) return off(R.string.widget_off)
            // Networks are only watched while the proxy service runs; without it WARP cannot start.
            fun idle() = wait(
                when {
                    !WarpManager.watching -> R.string.widget_wait_proxy
                    WarpManager.enabled(ctx) -> R.string.widget_wait_mobile
                    else -> R.string.widget_wait_wifi
                })
            return when (WarpManager.status) {
                WarpManager.Status.UP ->
                    Look(R.string.widget_on, R.color.widget_green, R.drawable.widget_btn_on, R.color.widget_on_green)
                WarpManager.Status.ERROR ->
                    Look(R.string.widget_error, R.color.widget_red, R.drawable.widget_btn_error, R.color.widget_on_red)
                WarpManager.Status.CONNECTING -> wait(R.string.widget_connecting)
                WarpManager.Status.PAUSED_VPN -> wait(R.string.widget_paused)
                WarpManager.Status.NEED_PERMISSION -> wait(R.string.widget_perm)
                WarpManager.Status.NO_CONFIG -> wait(R.string.widget_noconfig)
                WarpManager.Status.NO_APPS -> wait(R.string.widget_noapps)
                // OFF with a switch on: a fresh process that has not evaluated the state yet.
                WarpManager.Status.WAITING, WarpManager.Status.OFF -> idle()
            }
        }

        private fun views(ctx: Context, compact: Boolean): RemoteViews {
            val look = look(ctx)
            val v = RemoteViews(ctx.packageName, R.layout.widget_warp)
            v.setTextViewText(R.id.widget_status, ctx.getString(look.text))
            v.setTextColor(R.id.widget_status, ctx.getColor(look.color))
            v.setViewVisibility(R.id.widget_texts, if (compact) View.GONE else View.VISIBLE)
            v.setInt(R.id.widget_button, "setBackgroundResource", look.button)
            v.setInt(R.id.widget_button, "setColorFilter", ctx.getColor(look.icon))
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val toggle = Intent(ctx, WarpToggleActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            v.setOnClickPendingIntent(
                R.id.widget_button, PendingIntent.getActivity(ctx, REQ_TOGGLE, toggle, flags))
            v.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(ctx, REQ_OPEN, MainActivity.warpTabIntent(ctx), flags))
            return v
        }
    }
}
