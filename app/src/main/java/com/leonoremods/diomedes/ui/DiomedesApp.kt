package com.leonoremods.diomedes.ui

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import com.leonoremods.diomedes.actions.DeviceActions
import com.leonoremods.diomedes.data.*
import com.leonoremods.diomedes.voice.VoiceController
import com.leonoremods.diomedes.voice.ElevenLabsSpeaker
import kotlinx.coroutines.launch

private val Red = Color(0xFFFF354B)
private val DeepRed = Color(0xFF8E1022)
private val Muted = Color(0xFF9A969E)

@Composable
fun DiomedesApp(
    settings: SecureSettings,
    voiceController: VoiceController,
    audioPermissionGranted: Boolean,
    requestAudioPermission: () -> Unit
) {
    DiomedesTheme {
        var tab by remember { mutableStateOf("Home") }
        var config by remember { mutableStateOf(settings.load()) }
        var showSettings by remember { mutableStateOf(false) }
        var voiceStatus by remember { mutableStateOf("SYSTEM READY") }
        var wakeActive by remember { mutableStateOf(false) }
        val context = LocalContext.current
        val repo = remember { ChatRepository() }
        val scope = rememberCoroutineScope()
        val actions = remember { DeviceActions(context) }
        val elevenSpeaker = remember { ElevenLabsSpeaker(context) }
        var messages by remember { mutableStateOf(listOf(ChatMessage("assistant", "Diomedes online. Sistem siap menerima perintah."))) }
        var busy by remember { mutableStateOf(false) }

        fun send(text: String) {
            if (text.isBlank() || busy) return
            messages = messages + ChatMessage("user", text)
            busy = true
            scope.launch {
                try {
                    val answer = repo.send(config, messages) { toolName, args ->
                        actions.executeTool(toolName, args)
                    }
                    messages = messages + ChatMessage("assistant", answer)
                    if (config.speakReplies) {
                        if (config.voiceProvider == "elevenlabs") {
                            try {
                                elevenSpeaker.speak(answer, config.elevenLabsApiKey, config.elevenLabsVoiceId, config.elevenLabsModelId)
                            } catch (voiceError: Exception) {
                                voiceStatus = "ELEVENLABS ERROR: ${voiceError.message}".take(100)
                                voiceController.speak(answer.take(700))
                            }
                        } else voiceController.speak(answer.take(700))
                    }
                } catch (e: Exception) {
                    messages = messages + ChatMessage("assistant", "Koneksi gagal: ${e.message}")
                } finally { busy = false }
            }
        }

        Scaffold(
            containerColor = Color(0xFF08080B),
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF101015), contentColor = Color.White) {
                    listOf("Home", "Chat", "Control", "Memory").forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = {
                                Icon(
                                    when (item) {
                                        "Home" -> Icons.Default.Home
                                        "Chat" -> Icons.Default.Forum
                                        "Control" -> Icons.Default.Tune
                                        else -> Icons.Default.Bookmark
                                    }, contentDescription = item
                                )
                            },
                            label = { Text(item) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Red, selectedTextColor = Red,
                                indicatorColor = DeepRed.copy(alpha = .25f),
                                unselectedIconColor = Muted, unselectedTextColor = Muted
                            )
                        )
                    }
                }
            },
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("DIOMEDES", fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("MODS INTELLIGENCE SYSTEM", fontSize = 9.sp, color = Muted, letterSpacing = 2.sp)
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Red)
                    }
                }
            }
        ) { padding ->
            when (tab) {
                "Home" -> HomeScreen(
                    Modifier.padding(padding), voiceStatus, wakeActive,
                    onTalk = {
                        if (!audioPermissionGranted) requestAudioPermission()
                        else voiceController.listenOnce({ send(it); voiceStatus = "COMMAND RECEIVED" }, { voiceStatus = it.uppercase() })
                    },
                    onWake = {
                        if (!audioPermissionGranted) requestAudioPermission()
                        else {
                            if (wakeActive) { voiceController.stop(); wakeActive = false; voiceStatus = "WAKE WORD OFF" }
                            else {
                                wakeActive = true
                                voiceController.startForegroundWake(
                                    onWake = { voiceStatus = "WAKE WORD DETECTED"; voiceController.listenOnce({ send(it) }, { voiceStatus = it.uppercase() }) },
                                    onState = { voiceStatus = it.uppercase() }
                                )
                            }
                        }
                    },
                    onChat = { tab = "Chat" }
                )
                "Chat" -> ChatScreen(Modifier.padding(padding), messages, busy, ::send)
                "Control" -> ControlScreen(Modifier.padding(padding), actions)
                else -> MemoryScreen(Modifier.padding(padding), config)
            }
        }

        DisposableEffect(Unit) {
            onDispose { elevenSpeaker.release() }
        }

        if (showSettings) {
            SettingsDialog(
                current = config,
                onDismiss = { showSettings = false },
                onSave = {
                    config = it
                    settings.save(it)
                    showSettings = false
                },
                repository = repo
            )
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier, status: String, wakeActive: Boolean,
    onTalk: () -> Unit, onWake: () -> Unit, onChat: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val rotation by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "rotation")
    val pulse by infinite.animateFloat(.94f, 1.06f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(if (wakeActive) Red else Color(0xFF57D69B), CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(status, color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2, size.height / 2)
                drawCircle(Brush.radialGradient(listOf(Red.copy(alpha = .24f), DeepRed.copy(alpha = .08f), Color.Transparent), center, size.minDimension * .48f))
                drawCircle(Red.copy(alpha = .45f), size.minDimension * .43f, center, style = Stroke(1.2.dp.toPx()))
                drawCircle(Color.White.copy(alpha = .10f), size.minDimension * .36f, center, style = Stroke(1.dp.toPx()))
                val angle = Math.toRadians(rotation.toDouble())
                val orbit = size.minDimension * .43f
                val point = Offset(center.x + kotlin.math.cos(angle).toFloat() * orbit, center.y + kotlin.math.sin(angle).toFloat() * orbit)
                drawCircle(Red, 5.dp.toPx(), point)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9AA3), Red, DeepRed, Color(0xFF25060B)), center, size.minDimension * .31f), size.minDimension * .30f, center)
                drawCircle(Color.White.copy(alpha = .22f), size.minDimension * .25f, center, style = Stroke(1.dp.toPx()))
            }
            Text("D", fontSize = (70 * pulse).sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = (-5).sp)
        }
        Text("DIOMEDES", fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
        Text("YOUR PERSONAL INTELLIGENCE", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(28.dp))
        Button(onClick = onTalk, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Icon(Icons.Default.Mic, null)
            Spacer(Modifier.width(10.dp))
            Text("TALK TO DIOMEDES", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onWake, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(18.dp)) {
            Icon(if (wakeActive) Icons.Default.MicOff else Icons.Default.GraphicEq, null, tint = Red)
            Spacer(Modifier.width(8.dp))
            Text(if (wakeActive) "DISABLE HEY DIOMEDES" else "ENABLE HEY DIOMEDES")
        }
        Text("Wake phrase prototype aktif hanya saat aplikasi terbuka.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        TextButton(onClick = onChat) { Text("Open AI Chat  →", color = Red) }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusCard("AI CORE", "READY", Modifier.weight(1f))
            StatusCard("VOICE", "HYBRID", Modifier.weight(1f))
            StatusCard("DEVICE", "LOCAL", Modifier.weight(1f))
        }
        Spacer(Modifier.height(22.dp))
    }
}

@Composable
private fun StatusCard(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF151217)).border(1.dp, Color(0xFF332027), RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
        Text(value, color = Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChatScreen(modifier: Modifier, messages: List<ChatMessage>, busy: Boolean, onSend: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages) { message ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.role == "user") Arrangement.End else Arrangement.Start) {
                    Column(Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(16.dp)).background(if (message.role == "user") Color(0xFF35151D) else Color(0xFF17171E)).border(1.dp, if (message.role == "user") DeepRed else Color(0xFF2A2931), RoundedCornerShape(16.dp)).padding(13.dp)) {
                        Text(if (message.role == "user") "YOU" else "DIOMEDES", color = Red, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(message.content, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                }
            }
            if (busy) item { Text("Diomedes sedang berpikir…", color = Muted, modifier = Modifier.padding(8.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF17171E)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).padding(10.dp), textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp), decorationBox = { inner ->
                if (input.isEmpty()) Text("Tanya atau beri perintah…", color = Muted)
                inner()
            })
            IconButton(onClick = { if (input.isNotBlank() && !busy) { onSend(input); input = "" } }, enabled = input.isNotBlank() && !busy) {
                Icon(Icons.Default.Send, null, tint = Red)
            }
        }
    }
}

@Composable
private fun ControlScreen(modifier: Modifier, actions: DeviceActions) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("DEVICE CONTROL", fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 17.sp)
        Text("Aksi lokal yang tersedia di prototype.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        var result by remember { mutableStateOf("Pilih aksi untuk menjalankan kontrol perangkat.") }
        val controls = listOf(
            "Buka WhatsApp" to "open_app:whatsapp",
            "Buka YouTube" to "open_app:youtube",
            "Buka Chrome" to "open_app:chrome",
            "Nyalakan senter" to "flashlight:on",
            "Matikan senter" to "flashlight:off",
            "Volume naik" to "volume:up",
            "Volume turun" to "volume:down",
            "Buka pengaturan Android" to "open_settings",
            "Cek waktu" to "time_now"
        )
        controls.forEach { (label, command) ->
            OutlinedButton(onClick = { result = actions.execute(command) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(13.dp)) {
                Text(label, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null, tint = Red)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(result, color = Color(0xFFFFA0A8), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF211318)).padding(14.dp))
        Spacer(Modifier.height(12.dp))
        Text("Kontrol lebih luas seperti tap/swipe lintas aplikasi memerlukan Accessibility Service yang diaktifkan manual dan akan ditambahkan setelah fondasi ini stabil.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun MemoryScreen(modifier: Modifier, settings: AiSettings) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text("MEMORY CORE", fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 17.sp)
        Spacer(Modifier.height(12.dp))
        Text("System prompt", color = Red, fontWeight = FontWeight.Bold)
        Text(settings.systemPrompt, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Text("Diomedes v0.2 menyimpan kredensial ThirtyStore dan ElevenLabs secara terenkripsi menggunakan Android Keystore. Riwayat chat masih berada di memori sesi.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SettingsDialog(
    current: AiSettings, onDismiss: () -> Unit, onSave: (AiSettings) -> Unit, repository: ChatRepository
) {
    var key by remember { mutableStateOf(current.apiKey) }
    var base by remember { mutableStateOf(current.baseUrl) }
    var model by remember { mutableStateOf(current.model) }
    var prompt by remember { mutableStateOf(current.systemPrompt) }
    var voiceProvider by remember { mutableStateOf(current.voiceProvider) }
    var elevenKey by remember { mutableStateOf(current.elevenLabsApiKey) }
    var voiceId by remember { mutableStateOf(current.elevenLabsVoiceId) }
    var elevenModel by remember { mutableStateOf(current.elevenLabsModelId) }
    var speakReplies by remember { mutableStateOf(current.speakReplies) }
    var enableActions by remember { mutableStateOf(current.enableAiActions) }
    var models by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("DIOMEDES SETTINGS", fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState())) {
                Text("AI PROVIDER · THIRTYSTORE", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(key, { key = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("ThirtyStore API Key") })
                OutlinedTextField(base, { base = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Base URL") })
                OutlinedTextField(model, { model = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Model ID") })
                OutlinedButton(
                    onClick = {
                        loading = true
                        scope.launch {
                            try {
                                models = repository.listModels(AiSettings(apiKey = key, baseUrl = base, model = model))
                                status = "Ditemukan ${models.size} model."
                            } catch (e: Exception) { status = e.message ?: "Gagal memuat model." }
                            loading = false
                        }
                    }, enabled = !loading, modifier = Modifier.fillMaxWidth()
                ) { Text(if (loading) "Memuat…" else "Muat daftar model") }
                models.take(40).forEach { (name, id) ->
                    TextButton(onClick = { model = id }, modifier = Modifier.fillMaxWidth()) {
                        Text("$name · $id", fontSize = 10.sp)
                    }
                }
                if (status.isNotBlank()) Text(status, color = Red, fontSize = 11.sp)
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color(0xFF3A252B))
                Text("VOICE ENGINE", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Pilih mesin suara untuk membacakan jawaban AI.", color = Muted, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(selected = voiceProvider == "android", onClick = { voiceProvider = "android" }, label = { Text("Android TTS") })
                    FilterChip(selected = voiceProvider == "elevenlabs", onClick = { voiceProvider = "elevenlabs" }, label = { Text("ElevenLabs") })
                }
                if (voiceProvider == "elevenlabs") {
                    OutlinedTextField(elevenKey, { elevenKey = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), label = { Text("ElevenLabs API Key") })
                    OutlinedTextField(voiceId, { voiceId = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Voice ID") })
                    OutlinedTextField(elevenModel, { elevenModel = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("TTS Model ID") })
                    Text("Ambil API key dan Voice ID dari dashboard ElevenLabs. Penggunaan API mengikuti kuota dan paket akunmu; jangan anggap gratis tanpa mengecek dashboard.", color = Muted, fontSize = 10.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = speakReplies, onCheckedChange = { speakReplies = it })
                    Text("Bacakan balasan AI", fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = enableActions, onCheckedChange = { enableActions = it })
                    Text("Izinkan AI memanggil tool perangkat", fontSize = 12.sp)
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color(0xFF3A252B))
                Text("PERSONALITY", color = Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("System prompt") }, minLines = 3)
                Text("Semua API key disimpan terenkripsi menggunakan Android Keystore. Key tidak dimasukkan ke source code atau GitHub Actions.", color = Muted, fontSize = 10.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(AiSettings(
                    apiKey = key.trim(), baseUrl = base.trim().trimEnd('/'), model = model.trim(),
                    systemPrompt = prompt.trim(), voiceProvider = voiceProvider,
                    elevenLabsApiKey = elevenKey.trim(), elevenLabsVoiceId = voiceId.trim(),
                    elevenLabsModelId = elevenModel.trim(), speakReplies = speakReplies,
                    enableAiActions = enableActions
                ))
            }) { Text("SAVE", color = Red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
        containerColor = Color(0xFF17151A)
    )
}
