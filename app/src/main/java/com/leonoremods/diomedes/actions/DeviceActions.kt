package com.leonoremods.diomedes.actions

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.Settings
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeviceActions(private val context: Context) {
    fun execute(command: String): String {
        val normalized = command.lowercase(Locale.ROOT)
        return when {
            normalized.startsWith("open_app:") -> openApp(command.substringAfter(":").trim())
            normalized == "flashlight:on" -> flashlight(true)
            normalized == "flashlight:off" -> flashlight(false)
            normalized == "volume:up" -> stepVolume(AudioManager.ADJUST_RAISE)
            normalized == "volume:down" -> stepVolume(AudioManager.ADJUST_LOWER)
            normalized.startsWith("volume:") -> setVolume(command.substringAfter(":").trim().toIntOrNull() ?: 50)
            normalized == "open_settings" -> openSettings()
            normalized == "time_now" -> localTime()
            else -> "Perintah belum didukung."
        }
    }

    fun executeTool(name: String, args: JSONObject): String = when (name) {
        "open_app" -> openApp(args.optString("app"))
        "set_flashlight" -> flashlight(args.optBoolean("enabled"))
        "set_media_volume" -> setVolume(args.optInt("level", 50).coerceIn(0, 100))
        "device_volume_step" -> stepVolume(if (args.optString("direction") == "down") AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE)
        "open_android_settings" -> openSettings()
        "get_local_time" -> localTime()
        else -> "Tool '$name' tidak diizinkan oleh Action Engine."
    }

    private fun openApp(name: String): String {
        val aliases = mapOf(
            "whatsapp" to "com.whatsapp", "youtube" to "com.google.android.youtube",
            "chrome" to "com.android.chrome", "telegram" to "org.telegram.messenger",
            "instagram" to "com.instagram.android", "spotify" to "com.spotify.music",
            "settings" to "com.android.settings", "pengaturan" to "com.android.settings",
            "kamera" to "com.android.camera2", "camera" to "com.android.camera2"
        )
        val packageName = aliases[name.lowercase(Locale.ROOT)]
            ?: return "Aplikasi '$name' belum masuk daftar aman. Tambahkan alias package di DeviceActions."
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "Aplikasi $name tidak ditemukan atau tidak bisa dibuka."
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(intent); "Membuka $name." }
        catch (e: Exception) { "Gagal membuka $name: ${e.message}" }
    }

    private fun flashlight(enabled: Boolean): String = try {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "Flashlight tidak tersedia."
        manager.setTorchMode(cameraId, enabled)
        if (enabled) "Senter dinyalakan." else "Senter dimatikan."
    } catch (e: Exception) { "Tidak bisa mengubah senter: ${e.message}" }

    private fun setVolume(percent: Int): String = try {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val level = (max * percent.coerceIn(0, 100) / 100f).toInt().coerceIn(0, max)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
        "Volume media diatur ke $percent%."
    } catch (e: Exception) { "Gagal mengatur volume: ${e.message}" }

    private fun stepVolume(direction: Int): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return "Volume media diubah."
    }

    private fun openSettings(): String = try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Membuka pengaturan Android."
    } catch (e: Exception) { "Tidak bisa membuka Settings: ${e.message}" }

    private fun localTime() = "Waktu lokal ${SimpleDateFormat("EEEE, HH:mm", Locale("id", "ID")).format(Date())}."
}
