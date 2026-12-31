package com.leonoremods.diomedes.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.leonoremods.diomedes.data.SkillManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leonoremods.diomedes.automation.accessibility.DiomedesAccessibilityService
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.ChatRepository
import com.leonoremods.diomedes.data.GitHub
import com.leonoremods.diomedes.voice.stt.HttpStt
import com.leonoremods.diomedes.voice.tts.Speaker
import com.leonoremods.diomedes.voice.wakeword.VoskModelStore
import com.leonoremods.diomedes.voice.wakeword.SherpaModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import com.leonoremods.diomedes.core.Assistant
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Accent = Color(0xFFFF354B)

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color(0xFF3A252B))
    Text(title, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Field(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
private fun Choice(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { FilterChip(selected = selected == it, onClick = { onSelect(it) }, label = { Text(it, fontSize = 11.sp) }) }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = value, onCheckedChange = onChange)
        Text(label, fontSize = 12.sp)
    }
}

@Composable
internal fun SettingsScreen(modifier: Modifier, current: AiSettings, onBack: () -> Unit, onSave: (AiSettings) -> Unit, repository: ChatRepository) {
    var c by remember { mutableStateOf(current) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var providerBModels by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var installed by remember { mutableStateOf(false) }
    var skillList by remember { mutableStateOf(emptyList<SkillManager.Skill>()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speaker = remember { Speaker(context) }
    fun task(label: String, block: suspend () -> String) {
        loading = true
        status = "$label…"
        scope.launch {
            status = try { block() } catch (e: Exception) { e.message ?: "Gagal." }
            loading = false
        }
    }

    DisposableEffect(Unit) { onDispose { speaker.release() } }
    LaunchedEffect(Unit) {
        installed = VoskModelStore.isInstalled(context)
        skillList = SkillManager.installed(context)
    }
    val skillPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task("Memasang skill") {
            val skill = withContext(Dispatchers.IO) { SkillManager.install(context, uri) }
            skillList = SkillManager.installed(context)
            "Skill ${skill.name} v${skill.version} berhasil dipasang. Restart percakapan agar instruksinya dimuat."
        }
    }

    Column(modifier.fillMaxSize().background(Color(0xFF0B0A0E)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("BACK", color = Accent) }
                    Text("DIOMEDES SETTINGS", fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                }
                if (status.isNotBlank()) Text(status, color = Accent, fontSize = 11.sp, modifier = Modifier.padding(vertical = 6.dp))
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Section("CORE AI · PILIH OTAK UTAMA")
                    Text("Pilih endpoint yang menjadi otak utama. Auto hanya bekerja jika tepat satu endpoint siap; jika beberapa endpoint siap, pilih salah satunya agar tidak ada provider yang dipaksakan.", fontSize = 10.sp, color = Color.Gray)
                    Choice(listOf("Auto", "Provider A", "Provider B", "Local"), when (c.coreProvider) {
                        "provider_a" -> "Provider A"
                        "provider_b" -> "Provider B"
                        "local" -> "Local"
                        else -> "Auto"
                    }) { selected ->
                        c = c.copy(coreProvider = when (selected) {
                            "Provider A" -> "provider_a"
                            "Provider B" -> "provider_b"
                            "Local" -> "local"
                            else -> "auto"
                        })
                    }
                    Section("PROVIDER A · GATEWAY")
                    Field("API Key", c.apiKey, true) { c = c.copy(apiKey = it) }
                    Field("Base URL", c.baseUrl) { c = c.copy(baseUrl = it) }
                    Field("Model ID", c.model) { c = c.copy(model = it) }
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Memuat model") {
                            models = repository.listModels(c)
                            "Ditemukan ${models.size} model."
                        }
                    }) { Text("Muat daftar model") }
                    models.take(40).forEach { (name, id) ->
                        TextButton(onClick = { c = c.copy(model = id) }) { Text("$name · $id", fontSize = 10.sp) }
                    }

                    Section("MULTI-MODEL INTELLIGENCE")
                    Text("Provider A tetap memakai gateway utama yang sudah kamu gunakan.", fontSize = 10.sp)
                    Field("Provider B Base URL", c.providerBBaseUrl) { c = c.copy(providerBBaseUrl = it) }
                    Field("Provider B API Key", c.providerBApiKey, true) { c = c.copy(providerBApiKey = it) }
                    Field("Provider B Model ID", c.providerBModel) { c = c.copy(providerBModel = it) }
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Memuat model Provider B") {
                            providerBModels = repository.listProviderBModels(c)
                            "Ditemukan ${providerBModels.size} model Provider B."
                        }
                    }) { Text("MUAT DAFTAR MODEL PROVIDER B") }
                    providerBModels.take(40).forEach { (name, id) ->
                        TextButton(onClick = { c = c.copy(providerBModel = id) }) { Text("$name · $id", fontSize = 10.sp) }
                    }
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Tes Provider B") { repository.testProviderB(c).take(180) }
                    }) { Text("TEST PROVIDER B") }
                    Toggle("Aktifkan review Provider B setelah jawaban utama", c.useProviderBReview) { c = c.copy(useProviderBReview = it) }
                    Text("Provider B hanya mengulas jawaban; tidak mendapat akses eksekusi tool. Review menambah pemakaian token Provider B.", fontSize = 10.sp)
                    Field("Local model Base URL", c.localBaseUrl) { c = c.copy(localBaseUrl = it) }
                    Field("Local model API Key (opsional)", c.localApiKey, true) { c = c.copy(localApiKey = it) }
                    Field("Local model ID", c.localModel) { c = c.copy(localModel = it) }
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Tes local model") { repository.testLocalPlanner(c).take(180) }
                    }) { Text("TEST LOCAL MODEL") }
                    Toggle("Gunakan local model sebagai planner", c.useLocalPlanner) { c = c.copy(useLocalPlanner = it) }
                    Text("Local endpoint harus OpenAI-compatible. Contoh: llama.cpp llama-server di Termux pada 127.0.0.1:8080. Jika server mati, planner dilewati.", fontSize = 10.sp)

                    Section("SKILL MANAGER · ZIP")
                    Toggle("Aktifkan instruksi skill terpasang", c.skillsEnabled) { c = c.copy(skillsEnabled = it) }
                    OutlinedButton(enabled = !loading, onClick = { skillPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }) {
                        Text("IMPORT SKILL ZIP")
                    }
                    if (skillList.isEmpty()) Text("Belum ada skill terpasang.", fontSize = 11.sp)
                    skillList.forEach { skill ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(skill.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${skill.id} · v${skill.version}", fontSize = 10.sp, color = Color.Gray)
                                Text(skill.description, fontSize = 10.sp, color = Color.Gray)
                            }
                            TextButton(onClick = {
                                SkillManager.remove(context, skill.id)
                                skillList = SkillManager.installed(context)
                            }) { Text("REMOVE", color = Accent) }
                        }
                    }
                    Text("Keamanan v5.3: ZIP hanya boleh berisi manifest.json dan SKILL.md serta aset data. Script/executable ditolak dan tidak pernah dijalankan.", fontSize = 10.sp)

                    Section("LEVEL BERPIKIR")
                    Choice(listOf("low", "medium", "high"), c.reasoningLevel) { c = c.copy(reasoningLevel = it) }
                    Text("Rendah = cepat, Tinggi = paling teliti. Model yang tidak mendukung akan mengabaikan.", fontSize = 10.sp)

                    Section("ASISTEN DEFAULT · JARVIS")
                    OutlinedButton(onClick = {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS))
                    }) { Text("Jadikan asisten default") }
                    if (false) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = c.jarvisMode, onCheckedChange = { c = c.copy(jarvisMode = it) })
                        Text("Pendengar utama: STT HP Indonesia (Mode Jarvis)", fontSize = 12.sp)
                    }
                    Text("Mode Jarvis bisa berbunyi berulang, lebih boros baterai, dan suara bisa diproses server Google. Matikan lalu nyalakan standby setelah mengubahnya.", fontSize = 10.sp)

                    Section("WAKE WORD · ENGINE (TES)")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("vosk", "sherpa").forEach { name ->
                            FilterChip(selected = c.wakeEngine == name, onClick = { c = c.copy(wakeEngine = name) },
                                label = { Text(name, fontSize = 11.sp) })
                        }
                    }
                    if (c.wakeEngine == "sherpa") {
                        Text("Model multibahasa ±260 MB. Download dan ekstrak bisa beberapa menit: tetap di halaman ini. Kosongkan alias, lalu SAVE.", fontSize = 10.sp)
                        OutlinedButton(enabled = !loading, onClick = {
                            task("Download model besar") {
                                withContext(Dispatchers.IO) { SherpaModelStore.download(context) }
                                "Model besar terpasang. Tekan SAVE."
                            }
                        }) { Text(if (SherpaModelStore.isInstalled(context)) "Download ulang model besar" else "Download model besar") }
                    }

                    Section("WAKE WORD · VOSK OFFLINE")
                    Text(if (installed) "Model terpasang." else "Model belum ada (±40 MB, sekali download).", fontSize = 11.sp)
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Download model") {
                            withContext(Dispatchers.IO) { VoskModelStore.download(context) }
                            installed = true
                            "Model terpasang."
                        }
                    }) { Text("Download model") }
                    OutlinedButton(enabled = !loading && installed, onClick = {
                        task("Latih wake word") {
                            check(!Assistant.standby.value) { "Matikan standby dulu." }
                            val heard = mutableListOf<String>()
                            for (i in 1..3) {
                                status = "Siap-siap ($i/3)…"
                                delay(1000)
                                status = "Ucapkan sekarang: ${c.wakePhrase}"
                                val text = withContext(Dispatchers.IO) { VoskModelStore.hear(context) }
                                // Very short results would trigger on ordinary speech.
                                if (text.trim().contains(' ')) heard.add(text.trim())
                            }
                            check(heard.isNotEmpty()) { "Suara kurang jelas, coba lagi di tempat sepi." }
                            c = c.copy(wakeAliases = heard.distinct().joinToString(", "))
                            "Terdengar: ${c.wakeAliases}. Tekan SAVE."
                        }
                    }) { Text("Latih wake word (3x)") }
                    Field("Wake phrase", c.wakePhrase) { c = c.copy(wakePhrase = it) }
                    Field("Alias bunyi (pisahkan koma)", c.wakeAliases) { c = c.copy(wakeAliases = it) }
                    Text("Sensitivitas ${(c.wakeSensitivity * 100).toInt()}%", fontSize = 11.sp)
                    Slider(c.wakeSensitivity, { c = c.copy(wakeSensitivity = it) })
                    Text("Matikan lalu nyalakan standby setelah mengubah wake word.", fontSize = 10.sp)

                    Section("SPEECH-TO-TEXT")
                    Choice(listOf("android", "openrouter", "custom"), c.sttProvider) { c = c.copy(sttProvider = it) }
                    if (c.sttProvider != "android") {
                        Field("STT API Key", c.sttApiKey, true) { c = c.copy(sttApiKey = it) }
                        Field("Model ID", c.sttModelId) { c = c.copy(sttModelId = it) }
                        Field("Fallback model (opsional)", c.sttFallbackModelId) { c = c.copy(sttFallbackModelId = it) }
                        Field("Base URL (kosong = OpenRouter)", c.sttBaseUrl) { c = c.copy(sttBaseUrl = it) }
                        Field("Bahasa (id / en)", c.sttLanguage) { c = c.copy(sttLanguage = it) }
                        OutlinedButton(enabled = !loading, onClick = {
                            task("Tes STT") {
                                HttpStt(c).transcribe(HttpStt.wav(ShortArray(16000)))
                                "STT tersambung."
                            }
                        }) { Text("Test connection") }
                    }

                    Section("TEXT-TO-SPEECH")
                    Choice(listOf("android", "openrouter", "elevenlabs"), c.voiceProvider) { c = c.copy(voiceProvider = it) }
                    if (c.voiceProvider == "openrouter") {
                        Field("TTS API Key", c.ttsApiKey, true) { c = c.copy(ttsApiKey = it) }
                        Field("Model ID", c.ttsModelId) { c = c.copy(ttsModelId = it) }
                        Field("Fallback model", c.ttsFallbackModelId) { c = c.copy(ttsFallbackModelId = it) }
                        Field("Voice ID (opsional)", c.ttsVoiceId) { c = c.copy(ttsVoiceId = it) }
                        Field("Base URL (kosong = OpenRouter)", c.ttsBaseUrl) { c = c.copy(ttsBaseUrl = it) }
                        Text("Speed ${"%.1f".format(c.ttsSpeed)} (hanya didukung sebagian model)", fontSize = 11.sp)
                        Slider(c.ttsSpeed, { c = c.copy(ttsSpeed = (it * 10).toInt() / 10f) }, valueRange = 0.5f..1.5f)
                    }
                    if (c.voiceProvider == "elevenlabs") {
                        Field("ElevenLabs API Key", c.elevenLabsApiKey, true) { c = c.copy(elevenLabsApiKey = it) }
                        Field("Voice ID", c.elevenLabsVoiceId) { c = c.copy(elevenLabsVoiceId = it) }
                        Field("Model ID", c.elevenLabsModelId) { c = c.copy(elevenLabsModelId = it) }
                    }
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Tes suara") {
                            speaker.speak("Halo, ini Diomedes.", c)
                            "Selesai."
                        }
                    }) { Text("Test voice") }
                    Toggle("Bacakan balasan AI", c.speakReplies) { c = c.copy(speakReplies = it) }

                    Section("DEVICE AUTOMATION")
                    Text(if (DiomedesAccessibilityService.instance != null) "Accessibility: AKTIF" else "Accessibility: NONAKTIF", fontSize = 11.sp)
                    Text("Dipakai untuk scroll, tap, ketik, back, home, dan membaca teks layar. Teks layar yang dibaca dikirim ke AI Brain.", fontSize = 10.sp)
                    Toggle("Izinkan AI memanggil tool perangkat", c.enableAiActions) { c = c.copy(enableAiActions = it) }
                    Toggle("Aktifkan otomatisasi layar", c.automationEnabled) { c = c.copy(automationEnabled = it) }
                    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Buka Accessibility Settings")
                    }
                    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                        Text("Pengaturan baterai")
                    }

                    Section("GITHUB")
                    Field("GitHub OAuth / Fine-grained token", c.githubToken, true) { c = c.copy(githubToken = it) }
                    Field("Repo (owner/nama)", c.githubRepo) { c = c.copy(githubRepo = it) }
                    Field("Branch", c.githubBranch) { c = c.copy(githubBranch = it) }
                    OutlinedButton(enabled = !loading, onClick = {
                        task("Tes GitHub") { withContext(Dispatchers.IO) { GitHub(c).test() } }
                    }) { Text("Test GitHub") }
                    Text("Gunakan GitHub OAuth access token atau fine-grained PAT dengan izin Contents untuk repository yang dipilih. Simpan token secara privat.", fontSize = 10.sp)

                    Section("MEMORY · CONTEXT")
                    Text("Hybrid Memory tetap aktif sebagai bagian dari AI Core. Riwayat chat sesi dan konteks skill dipakai bersama oleh model yang dikonfigurasi.", fontSize = 10.sp, color = Color.LightGray)

                    Section("PERSONALITY")
                    OutlinedTextField(c.systemPrompt, { c = c.copy(systemPrompt = it) }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("System prompt") }, minLines = 3)
                    Text("Semua API key disimpan terenkripsi dengan Android Keystore.", fontSize = 10.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("CANCEL", color = Color.LightGray) }
                    TextButton(onClick = {
                        onSave(c.copy(apiKey = c.apiKey.trim(), baseUrl = c.baseUrl.trim().trimEnd('/'), model = c.model.trim(),
                            sttApiKey = c.sttApiKey.trim(), githubToken = c.githubToken.trim(), githubRepo = c.githubRepo.trim(),
                            githubBranch = c.githubBranch.trim().ifEmpty { "main" }, ttsApiKey = c.ttsApiKey.trim(), elevenLabsApiKey = c.elevenLabsApiKey.trim(),
                            providerBBaseUrl = c.providerBBaseUrl.trim().trimEnd('/'), providerBApiKey = c.providerBApiKey.trim(),
                            providerBModel = c.providerBModel.trim(), coreProvider = c.coreProvider,
                            localBaseUrl = c.localBaseUrl.trim().trimEnd('/'), localApiKey = c.localApiKey.trim(), localModel = c.localModel.trim()))
                        status = "Settings saved."
                    }) { Text("SAVE", color = Accent, fontWeight = FontWeight.Bold) }
                }
}
}
