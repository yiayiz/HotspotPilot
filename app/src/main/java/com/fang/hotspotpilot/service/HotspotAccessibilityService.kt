package com.fang.hotspotpilot.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional fallback: toggles the hotspot by clicking the quick settings tile.
 * Disabled by default; only used when the user enables it in Settings and the
 * Shizuku path fails.
 */
class HotspotAccessibilityService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    }

    override fun onInterrupt() {
    }

    fun toggleHotspot(timeoutMs: Long = 5000): Boolean {
        val latch = CountDownLatch(1)
        val clicked = AtomicBoolean(false)
        mainHandler.post {
            try {
                performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            } catch (_: Throwable) {
            }
            mainHandler.postDelayed({
                try {
                    val root = rootInActiveWindow
                    val node = root?.let { findHotspotNode(it) }
                    if (node != null) {
                        clicked.set(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                    }
                } catch (_: Throwable) {
                }
                mainHandler.postDelayed({
                    try {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    } catch (_: Throwable) {
                    }
                    latch.countDown()
                }, 700)
            }, 1000)
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return clicked.get()
    }

    private fun findHotspotNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 400) {
            val node = queue.removeFirst()
            visited++
            val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
            val matches = labels.any {
                it.contains("热点") || it.contains("Hotspot", true) || it.contains("Tethering", true)
            }
            if (matches) {
                if (node.isClickable) return node
                val parent = node.parent
                if (parent != null && parent.isClickable) return parent
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    companion object {
        @Volatile
        var instance: HotspotAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            return try {
                val expected = ComponentName(context, HotspotAccessibilityService::class.java)
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                enabled.split(':').any {
                    val cn = ComponentName.unflattenFromString(it.trim())
                    cn != null && cn.packageName == expected.packageName && cn.className == expected.className
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun toggle(timeoutMs: Long = 5000): Boolean {
            val svc = instance ?: return false
            return svc.toggleHotspot(timeoutMs)
        }
    }
}
