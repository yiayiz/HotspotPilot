package com.fang.hotspotpilot.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.fang.hotspotpilot.data.LatLng
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object LocationHelper {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                lm.isLocationEnabled
            } else {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun lastKnown(context: Context): Pair<LatLng, Long>? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var best: Location? = null
        for (provider in listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )) {
            try {
                if (!lm.isProviderEnabled(provider)) continue
                val loc = lm.getLastKnownLocation(provider) ?: continue
                if (best == null || loc.time > best.time) best = loc
            } catch (_: Throwable) {
            }
        }
        val loc = best ?: return null
        return LatLng(loc.latitude, loc.longitude) to loc.time
    }

    fun requestSingle(context: Context, timeoutMs: Long = 6000): Pair<LatLng, Long>? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val deadline = System.currentTimeMillis() + timeoutMs
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (!lm.isProviderEnabled(provider)) continue
            } catch (_: Throwable) {
                continue
            }
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 500) break
            val loc = requestFromProvider(context, lm, provider, remaining)
            if (loc != null) return LatLng(loc.latitude, loc.longitude) to loc.time
        }
        return null
    }

    private fun requestFromProvider(
        context: Context,
        lm: LocationManager,
        provider: String,
        timeoutMs: Long
    ): Location? {
        val latch = CountDownLatch(1)
        val ref = AtomicReference<Location?>()
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                val signal = CancellationSignal()
                lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { loc ->
                    ref.set(loc)
                    latch.countDown()
                }
                if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    signal.cancel()
                }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        ref.set(location)
                        latch.countDown()
                    }

                    override fun onProviderEnabled(provider: String) {
                    }

                    override fun onProviderDisabled(provider: String) {
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                    }
                }, Looper.getMainLooper())
                latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            }
            ref.get()
        } catch (_: Throwable) {
            null
        }
    }
}
