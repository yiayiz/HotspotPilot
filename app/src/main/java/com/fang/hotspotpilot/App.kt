package com.fang.hotspotpilot

import android.app.Application
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.service.Notifier
import com.fang.hotspotpilot.service.ShizukuHelper
import org.osmdroid.config.Configuration
import java.io.File

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        ShizukuHelper.init(this)
        Notifier.createChannels(this)
        try {
            val cfg = Configuration.getInstance()
            cfg.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
            cfg.userAgentValue = packageName
            cfg.osmdroidBasePath = File(filesDir, "osmdroid")
            cfg.osmdroidTileCache = File(filesDir, "osmdroid/tiles")
        } catch (_: Throwable) {
        }
    }
}
