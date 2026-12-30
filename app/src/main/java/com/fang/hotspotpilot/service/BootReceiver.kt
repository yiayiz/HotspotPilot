package com.fang.hotspotpilot.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fang.hotspotpilot.data.Store

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Store.init(context)
        if (!Store.monitorEnabled) return
        try {
            MonitorService.start(context)
        } catch (_: Throwable) {
        }
        WatchdogReceiver.schedule(context)
    }
}
