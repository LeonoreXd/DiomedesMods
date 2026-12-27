package com.leonoremods.diomedes.automation

import org.json.JSONObject
import java.util.Locale

/** Fast path for obvious, low-risk commands. Ambiguous language falls through to the AI planner. */
object DeviceIntentRouter {
    data class Intent(val tool: String, val args: JSONObject)

    fun route(raw: String): Intent? {
        val text = raw.trim().lowercase(Locale.ROOT)
            .replace(Regex("[,!?。]+$"), "")
            .replace(Regex("\\s+"), " ")
        if (text.isBlank()) return null
        // Negations, questions and multi-step sentences need the language model.
        if (Regex("\\b(jangan|gak usah|ga usah|nggak usah|tidak usah|kenapa|mengapa|don't)\\b").containsMatchIn(text)) return null
        if (Regex("\\b(terus|lalu|kemudian|dan|then|and|setelah|cari|ketik|putar|kirim|chat)\\b|,").containsMatchIn(text)) return null

        val on = Regex("^(?:tolong |coba )?(?:nyalakan|hidupkan|aktifkan|buka) (?:lampu )?(?:senter|flashlight)(?: ya)?$")
        val off = Regex("^(?:tolong |coba )?(?:matikan|nonaktifkan|padamkan) (?:lampu )?(?:senter|flashlight)(?: ya)?$")
        if (on.matches(text)) return Intent("set_flashlight", JSONObject().put("enabled", true))
        if (off.matches(text)) return Intent("set_flashlight", JSONObject().put("enabled", false))

        val exactVolume = Regex("^(?:(?:tolong )?(?:atur|setel|ubah) )?volume(?: media)?(?: ke)?\\s*(\\d{1,3})\\s*(?:persen|%)?$").find(text)
        if (exactVolume != null) {
            val level = exactVolume.groupValues[1].toIntOrNull()?.takeIf { it in 0..100 } ?: return null
            return Intent("set_media_volume", JSONObject().put("level", level))
        }
        val upVolume = listOf("naikkan volume", "naikin volume", "besarkan volume", "gedein volume", "volume naik", "volume up", "suara kurang", "suara kecil", "naikin suara", "keraskan suara", "gedein suara")
        val downVolume = listOf("turunkan volume", "turunin volume", "kecilkan volume", "volume turun", "volume down", "suara terlalu keras", "kecilkan suara", "pelankan suara", "pelanin suara")
        if (upVolume.any { text == it || text.startsWith("$it ") || text.endsWith(" $it") })
            return Intent("device_volume_step", JSONObject().put("direction", "up"))
        if (downVolume.any { text == it || text.startsWith("$it ") || text.endsWith(" $it") })
            return Intent("device_volume_step", JSONObject().put("direction", "down"))

        if (text in setOf("buka pengaturan", "buka settings", "pengaturan android", "open settings", "masuk ke pengaturan"))
            return Intent("open_android_settings", JSONObject())
        val open = Regex("^(?:tolong |coba )?(?:buka|jalankan|open|launch)\\s+(.+)$").find(text)
        if (open != null) {
            val app = open.groupValues[1].trim().removeSuffix(" dong").removeSuffix(" ya")
            if (app.isNotBlank() && app.split(" ").size <= 3 && app !in setOf("panel notifikasi", "notifikasi", "quick settings", "pengaturan cepat"))
                return Intent("open_app", JSONObject().put("app", app))
            if (app in setOf("panel notifikasi", "notifikasi")) return Intent("open_notifications", JSONObject())
            if (app in setOf("quick settings", "pengaturan cepat")) return Intent("open_quick_settings", JSONObject())
        }
        if (text in setOf("kembali", "balik", "tombol kembali", "back", "mundur satu halaman"))
            return Intent("back", JSONObject())
        if (text in setOf("ke layar utama", "layar utama", "home screen", "kembali ke home", "pulang ke home"))
            return Intent("home", JSONObject())
        if (text in setOf("baca layar", "apa yang ada di layar", "read screen", "bacakan layar", "lihat layar sekarang"))
            return Intent("read_screen", JSONObject())

        val scroll = Regex("^(?:tolong )?(?:scroll|gulir)\\s*(?:ke )?(bawah|atas|down|up)(?:\\s*(\\d{1,2})\\s*(?:kali|x))?(?: ya)?$").find(text)
        if (scroll != null) {
            val direction = scroll.groupValues[1]
            val count = scroll.groupValues[2].toIntOrNull()?.coerceIn(1, 10) ?: 1
            return Intent("scroll", JSONObject().put("direction", if (direction in setOf("atas", "up")) "up" else "down").put("times", count))
        }
        // Non-exact or ambiguous instructions go to the language model, not a brittle keyword matcher.
        return null
    }
}
