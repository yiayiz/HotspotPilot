package com.fang.hotspotpilot.service

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.fang.hotspotpilot.IHotspotService
import rikka.shizuku.Shizuku
import java.util.concurrent.CopyOnWriteArrayList

object ShizukuHelper {
    const val REQUEST_CODE = 4242
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val TAG = "ShizukuHelper"

    @Volatile
    var service: IHotspotService? = null
        private set

    @Volatile
    var bound: Boolean = false
        private set

    private var appContext: Context? = null
    private var args: Shizuku.UserServiceArgs? = null
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            Log.i(TAG, "onServiceConnected binder=" + (binder != null))
            service = if (binder != null) IHotspotService.Stub.asInterface(binder) else null
            bound = service != null
            notifyListeners()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.w(TAG, "onServiceDisconnected")
            service = null
            bound = false
            notifyListeners()
        }
    }

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        try {
            Shizuku.addBinderReceivedListenerSticky {
                notifyListeners()
                ensureBound()
            }
            Shizuku.addBinderDeadListener {
                service = null
                bound = false
                notifyListeners()
            }
            Shizuku.addRequestPermissionResultListener { requestCode, _ ->
                if (requestCode == REQUEST_CODE) {
                    notifyListeners()
                    ensureBound()
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        for (l in listeners) {
            try {
                l()
            } catch (_: Throwable) {
            }
        }
    }

    fun isBinderAlive(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        isBinderAlive() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission() {
        try {
            if (isBinderAlive() && !hasPermission()) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        } catch (_: Throwable) {
        }
    }

    fun isShizukuInstalled(): Boolean = try {
        val ctx = appContext ?: return false
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) != null
    } catch (_: Throwable) {
        false
    }

    fun ensureBound() {
        val ctx = appContext ?: return
        if (service != null) return
        if (!hasPermission()) return
        try {
            val a = args ?: Shizuku.UserServiceArgs(
                ComponentName(ctx.packageName, HotspotService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("service")
                .version(1)
                .debuggable(false)
                .also { args = it }
            Log.i(TAG, "bindUserService -> " + HotspotService::class.java.name)
            Shizuku.bindUserService(a, connection)
        } catch (t: Throwable) {
            Log.w(TAG, "bindUserService failed", t)
        }
    }

    fun unbind() {
        val a = args ?: return
        try {
            Shizuku.unbindUserService(a, connection, true)
        } catch (_: Throwable) {
        }
        service = null
        bound = false
    }

    fun statusText(): String = when {
        !isShizukuInstalled() -> "未安装 Shizuku"
        !isBinderAlive() -> "Shizuku 未运行"
        !hasPermission() -> "未授权 Shizuku"
        service == null -> "正在连接服务…"
        else -> "已连接"
    }

    fun isReady(): Boolean = isBinderAlive() && hasPermission() && service != null
}
