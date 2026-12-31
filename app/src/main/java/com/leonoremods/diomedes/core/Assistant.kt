package com.leonoremods.diomedes.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.leonoremods.diomedes.actions.DeviceActions
import com.leonoremods.diomedes.automation.DeviceIntentRouter
import com.leonoremods.diomedes.automation.accessibility.DiomedesAccessibilityService
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.Attachment
import com.leonoremods.diomedes.data.Attachments
import com.leonoremods.diomedes.data.ChatMessage
import com.leonoremods.diomedes.data.ChatRepository
import com.leonoremods.diomedes.data.GitHub
import com.leonoremods.diomedes.data.SkillManager
import com.leonoremods.diomedes.data.WebAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** State and AI brain shared by the UI and the standby service. */
object Assistant {
    val messages = MutableStateFlow(listOf(ChatMessage("assistant", "Diomedes online. Sistem siap menerima perintah.")))
    val status = MutableStateFlow("SYSTEM READY")
    val standby = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    @Volatile var appVisible = false

    private val repo = ChatRepository()
    private val mutex = Mutex()
    private val created = mutableListOf<String>()
    private var pending: Pair<String, JSONObject>? = null
    private val sensitive = Regex(
        "kirim|send|bayar|pay|beli|buy|order|checkout|transfer|hapus|delete|remove|install|izinkan|allow|konfirmasi|confirm|post",
        RegexOption.IGNORE_CASE
    )

    suspend fun ask(
        context: Context, text: String, config: AiSettings, attachments: List<Attachment> = emptyList()
    ): String = mutex.withLock {
        val app = context.applicationContext
        busy.value = true
        created.clear()
        messages.value = messages.value + ChatMessage(
            "user", text,
            attachmentNames = attachments.map { it.name },
            attachmentText = attachments.filter { it.text.isNotEmpty() }.joinToString("\n\n") { "### ${it.name}\n${it.text}" },
            images = attachments.flatMap { it.images }
        )
        try {
            val action = pending
            pending = null
            val answer = if (action != null && AgentRuntime.isAffirmative(text)) {
                // Confirmed by the user, so it runs without asking the model again.
                run(app, action.first, action.second, config, confirmed = true)
            } else {
                val directIntent = if (config.enableAiActions) DeviceIntentRouter.route(text) else null
                if (directIntent != null) {
                    run(app, directIntent.tool, directIntent.args, config, confirmed = false)
                } else {
                    val rules = AgentRuntime.systemInstructions()
                    val skillContext = if (config.skillsEnabled) SkillManager.promptContext(app) else ""
                    repo.send(config.copy(systemPrompt = config.systemPrompt + rules + skillContext), messages.value.takeLast(20)) { name, args ->
                        run(app, name, args, config, confirmed = false)
                    }
                }
            }
            val finalAnswer = AgentRuntime.finalOnly(answer)
            messages.value = messages.value + ChatMessage("assistant", finalAnswer, outputs = created.toList())
            finalAnswer
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val error = "Koneksi gagal: ${e.message}"
            messages.value = messages.value + ChatMessage("assistant", error)
            error
        } finally {
            busy.value = false
        }
    }

    private suspend fun run(context: Context, name: String, args: JSONObject, config: AiSettings, confirmed: Boolean): String =
        withContext(Dispatchers.Main) {
            status.value = "EXECUTING ${name.uppercase()}"
            val automation = listOf("scroll", "swipe", "tap", "long_press", "back", "home", "recents", "open_notifications", "open_quick_settings", "read_screen", "enter_text")
            when {
                name == "run_script" -> runScript(context, args, confirmed)
                name == "open_app" && bankingKeywords.any { args.optString("app").contains(it, true) } ->
                    "Diomedes tidak mengontrol aplikasi perbankan."
                name == "create_file" -> createFile(context, args)
                name == "github_read" -> withContext(Dispatchers.IO) { GitHub(config).read(args.optString("path")) }
                name == "web_search" -> withContext(Dispatchers.IO) { WebAccess.search(args.optString("query"), args.optInt("limit", 6)) }
                name == "web_open" -> withContext(Dispatchers.IO) { WebAccess.open(args.optString("url")) }
                name == "github_write" && !confirmed -> {
                    pending = name to args
                    "BUTUH KONFIRMASI: Diomedes akan menulis '${args.optString("path")}' ke ${config.githubRepo} (${config.githubBranch}) dan membuat commit '${args.optString("message")}'. Balas 'ya' untuk melanjutkan."
                }
                name == "github_write" -> withContext(Dispatchers.IO) {
                    GitHub(config).writeFile(args.optString("path"), args.optString("content"), args.optString("message"))
                }
                name == "github_create_branch" && !confirmed -> {
                    pending = name to args
                    "BUTUH KONFIRMASI: Diomedes akan membuat branch '${args.optString("branch")}' pada ${config.githubRepo}. Balas 'ya' untuk melanjutkan."
                }
                name == "github_create_branch" -> withContext(Dispatchers.IO) {
                    GitHub(config).createBranch(args.optString("branch"))
                }
                !config.enableAiActions -> "Tool perangkat dimatikan di Settings."
                name == "open_app" -> openApp(context, args.optString("app"))
                name !in automation -> DeviceActions(context).executeTool(name, args)
                !config.automationEnabled -> "Otomatisasi perangkat dimatikan di Settings."
                else -> {
                    val service = DiomedesAccessibilityService.instance
                    when {
                        service == null -> "Accessibility Service Diomedes belum diaktifkan."
                        name in setOf("back", "home", "recents", "open_notifications", "open_quick_settings") -> service.global(name)
                        service.blockedScreen() -> "Otomatisasi diblokir di layar pengaturan atau izin."
                        name == "scroll" -> service.scroll(args.optString("direction", "down") != "up", args.optInt("times", 1))
                        name == "swipe" -> service.swipe(args.optString("direction", "down"))
                        name == "read_screen" -> service.screenText().ifBlank { "Tidak ada teks yang terbaca." }
                        name == "enter_text" -> service.enterText(args.optString("text"))
                        else -> {
                            val target = args.optString("text")
                            if (target.isBlank()) "Target kosong."
                            else if (!confirmed && sensitive.containsMatchIn(target + " " + service.labelFor(target))) {
                                pending = name to args
                                "BUTUH KONFIRMASI: minta pengguna menjawab 'ya' untuk menekan '$target'."
                            } else service.press(target, name == "long_press")
                        }
                    }
                }
            }
        }

    private fun runScript(context: Context, args: JSONObject, confirmed: Boolean): String {
        val lang = args.optString("language").lowercase()
        val code = args.optString("code")
        if (lang != "sh" && lang != "python") return "Bahasa script harus sh atau python."
        if (code.isBlank() || code.length > 8000) return "Script kosong atau terlalu panjang (maks 8000 karakter)."
        if (Regex("\\brm\\b|\\bsudo\\b|\\bsu\\b|curl|wget|pip|chmod|mkfs|\\bdd\\b|/sdcard|/storage").containsMatchIn(code))
            return "Script ditolak: berisi perintah yang dilarang."
        if (!confirmed) {
            pending = "run_script" to args
            return "BUTUH KONFIRMASI: tampilkan script ini ke pengguna dan minta jawab 'ya' untuk menjalankannya:\n$code"
        }
        val ext = if (lang == "python") "py" else "sh"
        val runner = if (lang == "python") "python3" else "sh"
        val encoded = android.util.Base64.encodeToString(code.toByteArray(), android.util.Base64.NO_WRAP)
        val cmd = "mkdir -p ~/diomedes && echo $encoded | base64 -d > ~/diomedes/run.$ext && timeout 30 $runner ~/diomedes/run.$ext"
        val intent = Intent("com.termux.RUN_COMMAND")
            .setClassName("com.termux", "com.termux.app.RunCommandService")
            .putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/sh")
            .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", cmd))
            .putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        return try {
            context.startService(intent)
            java.io.File(context.filesDir, "script.log").appendText("${System.currentTimeMillis()} $lang ${code.length} karakter\n")
            "Script dikirim ke Termux (batas 30 detik). Output belum tampil di chat; cek Termux."
        } catch (e: Exception) {
            "Gagal menjalankan: pastikan Termux terpasang dan 'Allow external apps' aktif. (${e.message})"
        }
    }

    private suspend fun createFile(context: Context, args: JSONObject): String {
        val array = args.optJSONArray("files") ?: return "Parameter files kosong."
        val files = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            .map { it.optString("path") to it.optString("content") }
        val path = withContext(Dispatchers.IO) { Attachments.create(context, args.optString("filename"), files) }
        created.add(path)
        return "File dibuat. Pengguna bisa menekan tombol Simpan di chat."
    }

    private suspend fun openApp(context: Context, name: String): String {
        val wanted = name.trim()
        if (wanted.isEmpty()) return "Nama aplikasi kosong."
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(query, 0).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        // Labels differ from spoken names (e.g. "WA Business"), so known apps are matched by package.
        val key = wanted.lowercase().replace(" ", "")
        val alias = when (key) {
            "whatsappbusiness", "whatsappbisnis", "wabusiness", "wabisnis" -> "com.whatsapp.w4b"
            "whatsapp", "wa" -> "com.whatsapp"
            else -> null
        }
        val match = apps.firstOrNull { it.second == alias }
            ?: apps.firstOrNull { it.first.equals(wanted, true) }
            ?: apps.firstOrNull { it.first.contains(wanted, true) }
            // "Tik Tok" must also match the label "TikTok".
            ?: apps.firstOrNull { it.first.lowercase().replace(" ", "") == key }
            ?: apps.firstOrNull { key.length >= 4 && it.first.lowercase().replace(" ", "").contains(key) }
            ?: return "Aplikasi '$wanted' tidak ditemukan."
        val intent = pm.getLaunchIntentForPackage(match.second)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return "Aplikasi ${match.first} tidak bisa dibuka."
        // Android blocks background activity starts unless the accessibility service is active.
        val service = DiomedesAccessibilityService.instance
        if (service == null && !appVisible) return "Android memblokir membuka aplikasi dari background. Aktifkan Accessibility Service."
        return try {
            (service ?: context).startActivity(intent)
            delay(2500) // let the app draw before the next screen action
            "Membuka ${match.first}."
        } catch (e: ActivityNotFoundException) { "Gagal membuka: ${e.message}" }
    }
}

/** Apps Diomedes never opens or automates. */
internal val bankingKeywords = listOf("bca", "bri", "mandiri", "bni", "bank", "jago", "gopay", "ovo", "dana", "seabank")
