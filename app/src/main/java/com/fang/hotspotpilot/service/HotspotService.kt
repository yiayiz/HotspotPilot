package com.fang.hotspotpilot.service

import android.os.Build
import android.os.IBinder
import android.util.Log
import com.fang.hotspotpilot.IHotspotService
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Runs inside the Shizuku UserService process (UID 2000 / shell) and performs
 * privileged hotspot, Wi-Fi and shell operations on behalf of the app.
 */
class HotspotService : IHotspotService.Stub() {
    @Volatile
    private var lastError: String = ""

    companion object {
        private const val TAG = "HotspotService"
    }

    init {
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                HiddenApiBypass.addHiddenApiExemptions(
                    "Landroid/", "Landroidx/", "Lcom/android/", "Ldalvik/", "Llibcore/", "Ljava/lang/"
                )
            }
        } catch (_: Throwable) {
        }
    }

    override fun getLastError(): String = lastError

    override fun isHotspotOn(): Boolean {
        val state = getHotspotStateRaw()
        return state == 13 || state == 12
    }

    override fun getHotspotStateRaw(): Int {
        try {
            val wm = wifiManager()
            if (wm != null) {
                val iface = Class.forName("android.net.wifi.IWifiManager")
                val candidates = iface.methods.filter { m ->
                    m.parameterTypes.isEmpty() && m.returnType == Int::class.javaPrimitiveType &&
                        (m.name.contains("ApEnabledState", true) || m.name.contains("ApState", true)) &&
                        !m.name.contains("LocalOnly", true)
                }.sortedBy { m ->
                    when (m.name) {
                        "getWifiApEnabledState" -> 0
                        "getWifiApState" -> 1
                        else -> 2
                    }
                }
                for (m in candidates) {
                    try {
                        val v = m.invoke(wm) as? Int
                        if (v != null) {
                            Log.i(TAG, "state=" + v + " via " + m.name)
                            return v
                        }
                    } catch (t: Throwable) {
                        lastError = "state ${m.name}: ${t.javaClass.simpleName}: ${t.message}"
                        Log.w(TAG, "state via ${m.name} failed", t)
                    }
                }
            }
        } catch (t: Throwable) {
            lastError = "state: ${t.javaClass.simpleName}: ${t.message}"
        }
        return parseTetheringState()
    }

    override fun setHotspot(enable: Boolean): Boolean {
        return try {
            if (enable) startTethering() else stopTethering()
        } catch (t: Throwable) {
            lastError = "setHotspot: ${t.javaClass.simpleName}: ${t.message}"
            false
        }
    }

    override fun getWifiStatus(): String = runShell("cmd wifi status")

    override fun scanWifi(): String {
        runShell("cmd wifi start-scan")
        try {
            Thread.sleep(2500)
        } catch (_: InterruptedException) {
        }
        return runShell("cmd wifi list-scan-results")
    }

    override fun runShell(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
            val sb = StringBuilder()
            val reader = Thread {
                try {
                    process.inputStream.bufferedReader().forEachLine { sb.appendLine(it) }
                } catch (_: Throwable) {
                }
            }
            reader.start()
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            if (!finished) process.destroy()
            reader.join(1000)
            sb.toString()
        } catch (t: Throwable) {
            "ERROR: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    override fun addDozeWhitelist(pkg: String): Boolean {
        runShell("cmd deviceidle whitelist +$pkg")
        return isDozeWhitelisted(pkg)
    }

    override fun isDozeWhitelisted(pkg: String): Boolean {
        val out = runShell("cmd deviceidle whitelist")
        return out.lineSequence().any { it.contains(pkg) }
    }

    // ---------- internals ----------

    private fun serviceBinder(name: String): IBinder? {
        val sm = Class.forName("android.os.ServiceManager")
        val getService = sm.getMethod("getService", String::class.java)
        return getService.invoke(null, name) as? IBinder
    }

    private fun wifiManager(): Any? {
        val binder = serviceBinder("wifi") ?: return null
        val stub = Class.forName("android.net.wifi.IWifiManager\$Stub")
        return stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    }

    private fun tetheringConnector(): Any {
        val binder = serviceBinder("tethering") ?: throw IllegalStateException("tethering service not found")
        val stub = Class.forName("android.net.ITetheringConnector\$Stub")
        return stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            ?: throw IllegalStateException("ITetheringConnector is null")
    }

    private fun buildTetheringRequest(): Any {
        val builderCls = try {
            Class.forName("android.net.TetheringManager\$TetheringRequest\$Builder")
        } catch (_: ClassNotFoundException) {
            Class.forName("android.net.TetheringRequest\$Builder")
        }
        val builder = builderCls.getConstructor(Int::class.javaPrimitiveType).newInstance(0)
        try {
            builderCls.getMethod("setShouldShowEntitlementUi", Boolean::class.javaPrimitiveType).invoke(builder, false)
        } catch (_: Throwable) {
        }
        try {
            builderCls.getMethod("setExemptFromEntitlementCheck", Boolean::class.javaPrimitiveType).invoke(builder, true)
        } catch (_: Throwable) {
        }
        val request = builderCls.getMethod("build").invoke(builder)
            ?: throw IllegalStateException("TetheringRequest.build() returned null")
        return try {
            request.javaClass.getMethod("getParcel").invoke(request) ?: request
        } catch (_: NoSuchMethodException) {
            request
        }
    }

    private fun findStartTethering(iface: Class<*>, request: Any): Method {
        val all = iface.methods.filter { it.name == "startTethering" }
        if (all.isEmpty()) throw NoSuchMethodException("startTethering")
        return all.firstOrNull { m -> m.parameterTypes.any { it.isInstance(request) } }
            ?: all.firstOrNull { m -> m.parameterTypes.any { it.name.contains("TetheringRequest") } }
            ?: all.first()
    }

    private fun createResultListener(listenerType: Class<*>, onResult: (Int) -> Unit): Any {
        return Proxy.newProxyInstance(listenerType.classLoader, arrayOf(listenerType), InvocationHandler { _, method, args ->
            if (method.name == "onResult") {
                val code = (args?.getOrNull(0) as? Int) ?: -1
                onResult(code)
            }
            null
        })
    }

    private fun startTethering(): Boolean {
        val connector = tetheringConnector()
        val iface = Class.forName("android.net.ITetheringConnector")
        val request = buildTetheringRequest()
        val method = findStartTethering(iface, request)
        val listenerType = method.parameterTypes.firstOrNull { it.name.endsWith("ResultListener") }
            ?: Class.forName("android.os.IIntResultListener")
        val latch = CountDownLatch(1)
        val result = AtomicInteger(Int.MIN_VALUE)
        val listener = createResultListener(listenerType) { code ->
            result.set(code)
            latch.countDown()
        }
        var stringIndex = 0
        val args = method.parameterTypes.map { t ->
            when {
                t.isInstance(request) -> request
                t == String::class.java -> if (stringIndex++ == 0) "com.android.shell" else null
                t.name.endsWith("ResultListener") -> listener
                else -> null
            }
        }.toTypedArray()
        method.invoke(connector, *args)
        Log.i(TAG, "startTethering invoked: " + method.parameterTypes.joinToString { it.simpleName })
        val got = latch.await(1500, TimeUnit.MILLISECONDS)
        if (got) {
            val code = result.get()
            Log.i(TAG, "startTethering result=" + code)
            if (code == 0) return true
        }
        repeat(30) {
            if (isHotspotOn()) return true
            Thread.sleep(300)
        }
        lastError = if (got) "startTethering result=" + result.get() else "startTethering timeout"
        return false
    }

    private fun stopTethering(): Boolean {
        val connector = tetheringConnector()
        val iface = Class.forName("android.net.ITetheringConnector")
        val method = iface.methods.firstOrNull { it.name == "stopTethering" }
            ?: throw NoSuchMethodException("stopTethering")
        val listenerType = method.parameterTypes.firstOrNull { it.name.endsWith("ResultListener") }
            ?: Class.forName("android.os.IIntResultListener")
        val latch = CountDownLatch(1)
        val result = AtomicInteger(Int.MIN_VALUE)
        val listener = createResultListener(listenerType) { code ->
            result.set(code)
            latch.countDown()
        }
        var stringIndex = 0
        val args = method.parameterTypes.map { t ->
            when {
                t == Int::class.javaPrimitiveType || t == Integer::class.java -> 0
                t == String::class.java -> if (stringIndex++ == 0) "com.android.shell" else null
                t.name.endsWith("ResultListener") -> listener
                else -> null
            }
        }.toTypedArray()
        method.invoke(connector, *args)
        Log.i(TAG, "stopTethering invoked: " + method.parameterTypes.joinToString { it.simpleName })
        val got = latch.await(1500, TimeUnit.MILLISECONDS)
        if (got) {
            val code = result.get()
            Log.i(TAG, "stopTethering result=" + code)
            if (code == 0) return true
        }
        repeat(30) {
            if (!isHotspotOn()) return true
            Thread.sleep(300)
        }
        lastError = if (got) "stopTethering result=" + result.get() else "stopTethering timeout"
        return false
    }

    private fun parseTetheringState(): Int {
        val tethering = runShell("dumpsys tethering")
        val section = tethering.substringAfter("Tether state:", "")
        if (section.contains("TetheredState") || section.contains("Upstream wanted: true")) return 13
        if (section.contains("Upstream wanted: false")) return 11
        if (tethering.contains("TETHER_STATE_ACTIVE")) return 13
        if (tethering.contains("TETHER_STATE_IDLE") || tethering.contains("TETHER_STATE_UNAVAILABLE")) return 11
        val wifi = runShell("dumpsys wifi")
        Regex("mApState=(\\d+)").find(wifi)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        if (wifi.contains("ApState: ENABLED")) return 13
        if (wifi.contains("ApState: DISABLED")) return 11
        return -1
    }
}
