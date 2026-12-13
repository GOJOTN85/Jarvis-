package com.gojo.assistant.device

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import com.gojo.assistant.command.SettingsTarget
import com.gojo.assistant.core.DeviceProbe

/**
 * Only public, user-visible Android APIs live here: intents, AudioManager and the
 * torch mode API. Nothing tries to do something the platform forbids.
 */
class DeviceController(private val context: Context) {

    fun installedApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm).toString()
            label to pkg
        }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    /** Fuzzy, forgiving match: "yt" finds YouTube, "whats app" finds WhatsApp. */
    fun findApp(query: String): Pair<String, String>? {
        val q = query.lowercase().replace(" ", "")
        if (q.isBlank()) return null
        val apps = installedApps()
        return apps.firstOrNull { it.first.lowercase().replace(" ", "") == q }
            ?: apps.firstOrNull { it.first.lowercase().replace(" ", "").contains(q) }
            ?: apps.firstOrNull { q.contains(it.first.lowercase().replace(" ", "")) }
            ?: apps.firstOrNull { acronym(it.first) == q }
    }

    private fun acronym(label: String): String =
        label.split(" ", "-", "_").mapNotNull { it.firstOrNull()?.lowercase() }.joinToString("")

    fun launchApp(query: String): Pair<String, String>? {
        val match = findApp(query) ?: return null
        val intent = context.packageManager.getLaunchIntentForPackage(match.second)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
        return match
    }

    fun openSettings(target: SettingsTarget): String {
        val action = when (target) {
            SettingsTarget.WIFI -> Settings.ACTION_WIFI_SETTINGS
            SettingsTarget.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsTarget.SOUND -> Settings.ACTION_SOUND_SETTINGS
            SettingsTarget.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingsTarget.NOTIFICATIONS -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            SettingsTarget.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            SettingsTarget.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            SettingsTarget.DATA_USAGE -> Settings.ACTION_DATA_USAGE_SETTINGS
            SettingsTarget.APPS -> Settings.ACTION_APPLICATION_SETTINGS
            SettingsTarget.BATTERY -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            SettingsTarget.WIFI_PANEL -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_WIFI
            } else Settings.ACTION_WIFI_SETTINGS
            SettingsTarget.HOME_SETTINGS -> Settings.ACTION_SETTINGS
        }
        val ok = runCatching {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (target == SettingsTarget.NOTIFICATIONS) {
                intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            context.startActivity(intent)
        }.isSuccess
        return if (ok) "${target.name.lowercase().replace('_', ' ')} settings opened."
        else "Could not open ${target.name.lowercase()} settings on this device."
    }

    fun setVolumePercent(percent: Int): String {
        val audio = context.getSystemService(AudioManager::class.java) ?: return "Audio unavailable."
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (max * percent.coerceIn(0, 100)) / 100
        return runCatching {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            "Volume set to $percent%."
        }.getOrElse { "This device blocks direct volume control." }
    }

    fun bumpVolume(up: Boolean): String {
        val audio = context.getSystemService(AudioManager::class.java) ?: return "Audio unavailable."
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val now = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        return "Media volume ${if (up) "up" else "down"} to $now%."
    }

    fun setTorch(on: Boolean): String {
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return "No camera service, so no torch."
        return runCatching {
            val id = manager.cameraIdList.firstOrNull { cameraId ->
                manager.getCameraCharacteristics(cameraId)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id == null) {
                "This device has no flash."
            } else {
                manager.setTorchMode(id, on)
                if (on) "Torch on." else "Torch off."
            }
        }.getOrElse { "Could not switch the torch: ${it.message ?: "not supported"}." }
    }

    fun setAlarm(hour: Int, minute: Int): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (runCatching { context.startActivity(intent) }.isSuccess) {
            "Alarm set for %02d:%02d.".format(hour, minute)
        } else {
            "This device has no alarm app I can talk to."
        }
    }

    fun openUrl(url: String): String = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Opened."
    }.getOrElse { "Could not open that link." }

    fun batteryLine(): String {
        val s = DeviceProbe.snapshot(context)
        if (s.batteryPercent < 0) return "Battery level is not reported by this device."
        val state = if (s.charging) "and charging" else "on battery"
        return "Battery is ${s.batteryPercent}% $state."
    }

    fun networkLine(): String {
        val s = DeviceProbe.snapshot(context)
        return when {
            !s.online -> "You are offline. Local commands still work."
            s.wifi -> "Online over Wi-Fi."
            else -> "Online over mobile data."
        }
    }

    fun deviceLine(): String {
        val s = DeviceProbe.snapshot(context)
        return "${s.model}, ${s.androidVersion}, battery ${s.batteryPercent}%."
    }
}
