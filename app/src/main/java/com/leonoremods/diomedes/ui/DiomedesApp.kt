package com.leonoremods.diomedes.ui

import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import android.provider.Settings as AndroidSettings
import android.net.Uri
import android.content.Context
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.leonoremods.diomedes.data.*
import com.leonoremods.diomedes.automation.accessibility.DiomedesAccessibilityService
import com.leonoremods.diomedes.voice.VoiceController
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.leonoremods.diomedes.core.Assistant
import com.leonoremods.diomedes.voice.tts.Speaker
import com.leonoremods.diomedes.voice.service.VoiceStandbyService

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
        var showQuickSettings by remember { mutableStateOf(false) }
        val voiceStatus by Assistant.status.collectAsState()
        val wakeActive by Assistant.standby.collectAsState()
        val messages by Assistant.messages.collectAsState()
        val busy by Assistant.busy.collectAsState()
        val context = LocalContext.current
        val repo = remember { ChatRepository() }
        val scope = rememberCoroutineScope()
        val speaker = remember { Speaker(context) }

        fun send(text: String, attachments: List<Attachment> = emptyList()) {
            if (text.isBlank() || busy) return
            scope.launch {
                val answer = Assistant.ask(context, text, config, attachments)
                if (config.speakReplies) {
                    try { speaker.speak(answer, config) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Assistant.status.value = e.message.orEmpty().take(100) }
                }
            }
        }

        fun service(action: String) = Intent(context, VoiceStandbyService::class.java).setAction(action)

        Scaffold(
            containerColor = Color(0xFF08080B),
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF101015), contentColor = Color.White) {
                    listOf("Home", "Chat", "Models", "Settings").forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = {
                                Icon(
                                    when (item) {
                                        "Home" -> Icons.Default.Home
                                        "Chat" -> Icons.Default.Forum
                                        "Models" -> Icons.Default.Memory
                                        else -> Icons.Default.Settings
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
                    IconButton(onClick = { showQuickSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Quick permissions", tint = Red)
                    }
                }
            }
        ) { padding ->
            when (tab) {
                "Home" -> HomeScreen(
                    Modifier.padding(padding), voiceStatus, wakeActive,
                    onTalk = {
                        speaker.stop()
                        if (!audioPermissionGranted) requestAudioPermission()
                        else if (wakeActive) context.startService(service(VoiceStandbyService.ACTION_TALK))
                        else voiceController.listenOnce({ send(it, emptyList()) }, { Assistant.status.value = it.uppercase() })
                    },
                    onWake = {
                        if (!audioPermissionGranted) requestAudioPermission()
                        else if (wakeActive) context.stopService(service(VoiceStandbyService.ACTION_STOP))
                        else {
                            try { ContextCompat.startForegroundService(context, service(VoiceStandbyService.ACTION_START)) }
                            catch (e: Exception) { Assistant.status.value = "SERVICE ERROR: ${e.message}".take(80) }
                        }
                    },
                    onChat = { tab = "Chat" }
                )
                "Chat" -> ChatScreen(Modifier.padding(padding), config, messages, busy, onConfigChange = { config = it; settings.save(it) }) { text, files -> send(text, files) }
                "Models" -> ModelTestingScreen(Modifier.padding(padding), config, repo) { updated ->
                    config = updated
                    settings.save(updated)
                }
                else -> {
                    // Memory remains part of the AI core; its controls and context are inside the full Settings page.
                    SettingsScreen(
                        modifier = Modifier.padding(padding),
                        current = config,
                        onBack = { tab = "Home" },
                        onSave = { updated -> config = updated; settings.save(updated) },
                        repository = repo
                    )
                }
            }
        }

        DisposableEffect(Unit) {
            onDispose { speaker.release() }
        }

        if (showQuickSettings) {
            val accessibilityEnabled = DiomedesAccessibilityService.instance != null
            val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            AlertDialog(
                onDismissRequest = { showQuickSettings = false },
                title = { Text("DEVICE ACCESS & PERMISSIONS", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PermissionToggle("Microphone", audioPermissionGranted) { enabled ->
                            if (enabled) requestAudioPermission()
                            else context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }
                        PermissionToggle("Accessibility Service", accessibilityEnabled) {
                            context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        PermissionToggle("Notifications", notificationsEnabled) {
                            val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                            context.startActivity(intent)
                        }
                        PermissionToggle("Battery optimization exemption", batteryExempt) {
                            context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                        Text("Toggle membuka halaman izin Android. Status akan mengikuti izin sistem setelah kamu kembali.", color = Muted, fontSize = 10.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { showQuickSettings = false }) { Text("CLOSE", color = Red) } },
                containerColor = Color(0xFF17151A)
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
        Text("Wake word diproses lokal (Vosk). Download modelnya dulu di Settings.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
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
private fun PermissionToggle(label: String, enabled: Boolean, onOpen: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(if (enabled) "Diizinkan / aktif" else "Belum diizinkan / nonaktif", fontSize = 10.sp, color = Muted)
        }
        Switch(checked = enabled, onCheckedChange = onOpen)
    }
}
