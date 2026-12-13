package com.gojo.assistant.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.gojo.assistant.accessibility.GojoAccessibilityService

data class DeviceSnapshot(
    val batteryPercent: Int,
    val charging: Boolean,
    val online: Boolean,
    val unmetered: Boolean,
    val wifi: Boolean,
    val bluetooth: Boolean,
    val model: String,
    val androidVersion: String,
)

object DeviceProbe {

    fun snapshot(context: Context): DeviceSnapshot {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val unmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        return DeviceSnapshot(
            batteryPercent = percent,
            charging = charging,
            online = online,
            unmetered = unmetered,
            wifi = wifi,
            bluetooth = isBluetoothOn(context),
            model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
    }

    private fun isBluetoothOn(context: Context): Boolean = runCatching {
        val adapter = context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
        adapter?.isEnabled == true
    }.getOrDefault(false)

    fun isOnline(context: Context): Boolean = snapshot(context).online

    fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasMic(context: Context) = hasPermission(context, Manifest.permission.RECORD_AUDIO)

    fun hasNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else true

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** Reads the real accessibility enable list rather than trusting our own flag. */
    fun accessibilityEnabled(context: Context): Boolean {
        if (GojoAccessibilityService.isRunning) return true
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val expected = "${context.packageName}/${GojoAccessibilityService::class.java.name}"
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun canScheduleExactAlarms(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() == true
        } else true

    @Suppress("DEPRECATION")
    fun wifiEnabled(context: Context): Boolean = runCatching {
        context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true
    }.getOrDefault(false)
}
