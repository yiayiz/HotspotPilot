package com.fang.hotspotpilot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.StateSnapshot
import com.fang.hotspotpilot.ui.MainActivity

object Notifier {
    const val CHANNEL_MONITOR = "monitor"
    const val CHANNEL_EVENTS = "events"
    const val NOTIF_MONITOR = 1001
    const val NOTIF_EVENT = 1002

    fun createChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MONITOR,
                context.getString(R.string.channel_monitor),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_monitor_desc)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_EVENTS,
                context.getString(R.string.channel_events),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_events_desc)
            }
        )
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildMonitorNotification(context: Context, snapshot: StateSnapshot): Notification {
        val evalIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, MonitorService::class.java).setAction(MonitorService.ACTION_EVAL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, MonitorService::class.java).setAction(MonitorService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when {
            snapshot.quietNow -> "热点哨兵 · 静默时段"
            snapshot.shizukuStatus == "已连接" -> "热点哨兵运行中"
            else -> "热点哨兵 · ${snapshot.shizukuStatus}"
        }
        val nextHm = if (snapshot.nextEvalAt > 0) {
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(snapshot.nextEvalAt))
        } else null
        val text = if (snapshot.quietNow) {
            "静默中，不评估不扫描" + if (nextHm != null) " · 下次评估 $nextHm" else ""
        } else buildString {
            append("热点：").append(
                when (snapshot.hotspotOn) {
                    true -> "开"
                    false -> "关"
                    null -> "未知"
                }
            )
            if (snapshot.wifiEnabled) {
                append(" · WiFi：").append(snapshot.connectedSsid ?: "未连接")
            }
            append(" · 规则：").append(snapshot.winnerRuleName ?: "无命中")
            if (nextHm != null) append(" · 下次 $nextHm")
        }
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "立即评估", evalIntent)
            .addAction(0, "停止", stopIntent)
            .build()
    }

    fun notifyEvent(context: Context, title: String, text: String) {
        try {
            val n = NotificationCompat.Builder(context, CHANNEL_EVENTS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openAppIntent(context))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIF_EVENT, n)
        } catch (_: Throwable) {
        }
    }
}
