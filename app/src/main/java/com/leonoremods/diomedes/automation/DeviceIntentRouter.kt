package com.leonoremods.diomedes.automation

import org.json.JSONObject
import java.util.Locale

/** Deterministic fast-path for clear, low-risk spoken or typed device commands. */
object DeviceIntentRouter {
    data class Intent(val tool: String, val args: JSONObject)

    fun route(raw: String): Intent? {
        val text = raw.trim().lowercase(Locale.ROOT)
            .replace(Regex("[,!?。]+$"), "").replace(Regex("\\s+"), " ")
        if (text.isBlank()) return null

        val flashlightOn = setOf("nyalakan senter", "hidupkan senter", "aktifkan senter", "nyalakan flashlight", "turn on flashlight")
        val flashlightOff = setOf("matikan senter", "nonaktifkan senter", "matikan flashlight", "turn off flashlight")
        if (text in flashlightOn) return Intent("set_flashlight", JSONObject().put("enabled", true))
        if (text in flashlightOff) return Intent("set_flashlight", JSONObject().put("enabled", false))

        val volume = Regex("^(?:atur |setel |ubah )?volume(?: media)?(?: ke)?\\s*(\\d{1,3})\\s*(?:persen|%)?$").find(text)
        if (volume != null) {
            val level = volume.groupValues[1].toIntOrNull()?.takeIf { it in 0..100 } ?: return null
            return Intent("set_media_volume", JSONObject().put("level", level))
        }
        if (text in setOf("naikkan volume", "besarkan volume", "volume naik", "volume up"))
            return Intent("device_volume_step", JSONObject().put("direction", "up"))
        if (text in setOf("turunkan volume", "kecilkan volume", "volume turun", "volume down"))
            return Intent("device_volume_step", JSONObject().put("direction", "down"))

        if (text in setOf("buka pengaturan", "buka settings", "pengaturan android", "open settings"))
            return Intent("open_android_settings", JSONObject())
        val open = Regex("^(?:buka|jalankan|open|launch)\\s+(.+)$").find(text)
        if (open != null) {
            val app = open.groupValues[1].trim()
            if (app.isNotBlank()) return Intent("open_app", JSONObject().put("app", app))
        }
        if (text in setOf("kembali", "tombol kembali", "back")) return Intent("back", JSONObject())
        if (text in setOf("ke layar utama", "layar utama", "home screen", "kembali ke home"))
            return Intent("home", JSONObject())
        if (text in setOf("baca layar", "apa yang ada di layar", "read screen", "bacakan layar"))
            return Intent("read_screen", JSONObject())

        val scroll = Regex("^(?:scroll|gulir)\\s*(?:ke )?(bawah|atas|down|up)(?:\\s*(\\d{1,2})\\s*(?:kali|x))?$").find(text)
        if (scroll != null) {
            val direction = scroll.groupValues[1]
            val count = scroll.groupValues[2].toIntOrNull()?.coerceIn(1, 10) ?: 1
            return Intent("scroll", JSONObject().put("direction", if (direction in setOf("atas", "up")) "up" else "down").put("times", count))
        }
        // Ambiguous and consequential actions deliberately go through the AI tool/confirmation flow.
        return null
    }
}
