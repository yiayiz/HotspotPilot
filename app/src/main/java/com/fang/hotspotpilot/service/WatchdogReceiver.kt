package com.fang.hotspotpilot.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fang.hotspotpilot.data.Store

class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Store.init(context)
        if (Store.monitorEnabled && !MonitorService.running) {
            try {
                MonitorService.start(context)
            } catch (_: Throwable) {
            }
        }
        if (Store.monitorEnabled) schedule(context)
    }

    companion object {
        private const val INTERVAL_MS = 15 * 60 * 1000L
        private const val REQUEST_CODE = 2001

        private fun pendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WatchdogReceiver::class.java)
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun schedule(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + INTERVAL_MS,
                    INTERVAL_MS,
                    pendingIntent(context)
                )
            } catch (_: Throwable) {
            }
        }

        fun cancel(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(pendingIntent(context))
            } catch (_: Throwable) {
            }
        }
    }
}
