package com.fang.hotspotpilot.service

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object BluetoothHelper {
    private const val PROFILE_HID = 4

    fun hasPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 31) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }

    fun adapter(context: Context): BluetoothAdapter? = try {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    } catch (_: Throwable) {
        null
    }

    fun isSupported(context: Context): Boolean = adapter(context) != null

    fun isEnabled(context: Context): Boolean = try {
        adapter(context)?.isEnabled == true
    } catch (_: Throwable) {
        false
    }

    /**
     * Names of currently connected Bluetooth devices (classic + BLE).
     * Returns an empty set when Bluetooth is off, or null when unavailable
     * (no permission / no Bluetooth adapter).
     */
    fun connectedNames(context: Context): Set<String>? {
        if (!hasPermission(context)) return null
        val manager = try {
            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        } catch (_: Throwable) {
            null
        } ?: return null
        val adapter = manager.adapter ?: return null
        val enabled = try {
            adapter.isEnabled
        } catch (_: Throwable) {
            false
        }
        if (!enabled) return emptySet()
        val out = HashSet<String>()
        val profiles = intArrayOf(
            BluetoothProfile.HEADSET,
            BluetoothProfile.A2DP,
            BluetoothProfile.GATT,
            BluetoothProfile.GATT_SERVER,
            PROFILE_HID
        )
        for (profile in profiles) {
            try {
                for (device in manager.getConnectedDevices(profile)) {
                    addNames(device, out)
                }
            } catch (_: Throwable) {
            }
        }
        return out
    }

    /** Paired devices with their current connected state, for the picker. */
    fun bondedDevices(context: Context): List<Pair<String, Boolean>> {
        if (!hasPermission(context)) return emptyList()
        val adapter = adapter(context) ?: return emptyList()
        val connected = connectedNames(context) ?: emptySet()
        return try {
            adapter.bondedDevices
                .mapNotNull { device ->
                    val name = displayName(device) ?: return@mapNotNull null
                    val isConnected = connected.contains(name) ||
                        device.name?.let { connected.contains(it) } == true ||
                        (Build.VERSION.SDK_INT >= 30 && device.alias?.let { connected.contains(it) } == true)
                    name to isConnected
                }
                .distinctBy { it.first }
                .sortedBy { it.first.lowercase() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun addNames(device: BluetoothDevice, out: MutableSet<String>) {
        try {
            device.name?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        } catch (_: Throwable) {
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                device.alias?.takeIf { it.isNotBlank() }?.let { out.add(it) }
            } catch (_: Throwable) {
            }
        }
    }

    private fun displayName(device: BluetoothDevice): String? {
        val alias = if (Build.VERSION.SDK_INT >= 30) {
            try {
                device.alias?.takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        val name = try {
            device.name?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
        return alias ?: name
    }
}
