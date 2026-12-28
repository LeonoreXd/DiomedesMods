package com.leonoremods.diomedes.voice.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.leonoremods.diomedes.MainActivity
import com.leonoremods.diomedes.core.Assistant
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.SecureSettings
import com.leonoremods.diomedes.voice.VoiceController
import com.leonoremods.diomedes.voice.assistant.commandAfterName
import com.leonoremods.diomedes.voice.assistant.listenSuspend
import com.leonoremods.diomedes.voice.stt.HttpStt
import com.leonoremods.diomedes.voice.tts.Speaker
import com.leonoremods.diomedes.voice.wakeword.SherpaModelStore
import com.leonoremods.diomedes.voice.wakeword.SherpaWakeWord
import com.leonoremods.diomedes.voice.wakeword.VoskModelStore
import com.leonoremods.diomedes.voice.wakeword.VoskWakeWord
import com.leonoremods.diomedes.voice.wakeword.WakeWordEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * One microphone pipeline: standby (local wake word) -> capture -> STT -> AI -> TTS -> follow-up.
 * While Diomedes is thinking or speaking, saying the wake word interrupts it.
 */
class VoiceStandbyService : Service() {
    private enum class Mode { STANDBY, CAPTURE, BUSY, EXTERNAL }
    private enum class Request { STANDBY, TALK, FOLLOW_UP, EXTERNAL }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var running = false
    @Volatile private var request: Request? = null
    private var audioThread: Thread? = null
    private var job: Job? = null
    private var speaker: Speaker? = null
    private var systemVoice: VoiceController? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start()
            ACTION_TALK -> if (running && audioThread != null) {
                job?.cancel()
                systemVoice?.stop()
                speaker?.stop()
                // The audio thread performs the microphone handoff before starting SpeechRecognizer.
                request = if (SecureSettings(this).load().sttProvider == "android") Request.EXTERNAL else Request.TALK
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start() {
        if (running) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail("IZIN MIKROFON BELUM DIBERIKAN")
            return
        }
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Diomedes Voice", NotificationManager.IMPORTANCE_LOW))
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(ID, notification())
            val config = SecureSettings(this).load()
            if (config.jarvisMode) {
                startJarvis()
                return
            }
            val sherpa = config.wakeEngine == "sherpa"
            val installed = if (sherpa) SherpaModelStore.isInstalled(this) else VoskModelStore.isInstalled(this)
            if (!installed) {
                fail("DOWNLOAD MODEL WAKE WORD DI SETTINGS")
                return
            }
            speaker = Speaker(this)
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "diomedes:standby").apply { acquire(4 * 60 * 60 * 1000L) }
            running = true
            Assistant.standby.value = true
            Assistant.status.value = "STANDBY LISTENING"
            if (sherpa) Assistant.status.value = "MEMUAT MODEL BESAR…"
            // Loading the model takes seconds, so it happens off the main thread.
            audioThread = Thread {
                try {
                    val engine: WakeWordEngine =
                        if (sherpa) SherpaWakeWord(this, config.wakePhrase, config.wakeAliases, config.wakeSensitivity)
                        else VoskWakeWord(this, config.wakePhrase, config.wakeAliases, config.wakeSensitivity)
                    if (sherpa) Assistant.status.value = "STANDBY LISTENING"
                    listen(engine)
                } catch (e: Throwable) {
                    Assistant.status.value = "VOICE ERROR: ${e.message}".take(100)
                    stopSelf()
                }
            }.apply { start() }
        } catch (e: Throwable) {
            fail("SERVICE ERROR: ${e.message}")
        }
    }

    /** Hands-free without a wake model: keep using the phone's recognizer and react to the name. */
    private fun startJarvis() {
        speaker = Speaker(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "diomedes:jarvis").apply { acquire(4 * 60 * 60 * 1000L) }
        running = true
        Assistant.standby.value = true
        val voice = VoiceController(this)
        systemVoice = voice
        job = scope.launch {
            var awaiting = false // the name was said alone, so the next sentence is the command
            while (running) {
                Assistant.status.value = if (awaiting) "YA? SILAKAN…" else "MODE JARVIS · panggil Diomedes"
                val text = voice.listenSuspend {}
                if (text == null) {
                    awaiting = false
                    kotlinx.coroutines.delay(700)
                    continue
                }
                Assistant.status.value = "DENGAR: ${text.take(60)}"
                val command = commandAfterName(text) ?: if (awaiting) text else null
                if (command == null) continue
                val config = SecureSettings(this@VoiceStandbyService).load()
                awaiting = command.isEmpty()
                if (awaiting) say("Ya?", config)
                else {
                    Assistant.status.value = "THINKING"
                    val answer = Assistant.ask(this@VoiceStandbyService, command, config)
                    if (config.speakReplies) say(answer, config)
                }
            }
        }
    }

    private fun fail(message: String) {
        Assistant.status.value = message.take(100)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    @SuppressLint("MissingPermission")
    private fun listen(engine: WakeWordEngine) {
        var record: AudioRecord? = null
        try {
            val minimum = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, 32000))
            record = mic
            mic.startRecording()
            val chunk = ShortArray(1600) // 100 ms
            val preRoll = ArrayDeque<ShortArray>()
            val captured = ArrayList<ShortArray>()
            var mode = Mode.STANDBY
            var heard = false
            var silent = 0
            var skip = 0
            var noise = 200.0
            var externalRecognizerStarted = false
            var shown = ""

            fun capture(initial: List<ShortArray>, afterWake: Boolean) {
                captured.clear()
                captured.addAll(initial)
                heard = afterWake
                silent = 0
                skip = if (afterWake) 0 else 3
                mode = Mode.CAPTURE
                Assistant.status.value = "LISTENING"
            }

            while (running) {
                request?.let { next ->
                    request = null
                    when (next) {
                        Request.TALK, Request.FOLLOW_UP -> capture(emptyList(), false)
                        Request.STANDBY -> {
                            engine.reset()
                            preRoll.clear()
                            externalRecognizerStarted = false
                            mode = Mode.STANDBY
                            Assistant.status.value = "STANDBY LISTENING"
                        }
                        Request.EXTERNAL -> {
                            externalRecognizerStarted = false
                            mode = Mode.EXTERNAL
                        }
                    }
                    if (next != Request.EXTERNAL && mic.recordingState != AudioRecord.RECORDSTATE_RECORDING) mic.startRecording()
                }
                if (mode == Mode.EXTERNAL) {
                    // SpeechRecognizer and AudioRecord must never own the microphone simultaneously.
                    if (mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) mic.stop()
                    if (!externalRecognizerStarted) {
                        externalRecognizerStarted = true
                        Assistant.status.value = "VOICE INPUT READY"
                        scope.launch { listenWithAndroid() }
                    }
                    Thread.sleep(100)
                    continue
                }
                val count = mic.read(chunk, 0, chunk.size)
                check(count >= 0) { "Mikrofon error $count" }
                if (count == 0) continue
                val samples = chunk.copyOf(count)
                var sum = 0.0
                samples.forEach { sum += it.toDouble() * it }
                val level = sqrt(sum / count)

                if (mode == Mode.CAPTURE) {
                    if (skip > 0) { skip--; continue }
                    captured.add(samples)
                    if (level > maxOf(600.0, noise * 3)) { heard = true; silent = 0 } else silent++
                    when {
                        heard && (silent >= 12 || captured.size >= 150) -> {
                            val pcm = ShortArray(captured.sumOf { it.size })
                            var offset = 0
                            captured.forEach { it.copyInto(pcm, offset); offset += it.size }
                            mode = Mode.BUSY
                            engine.reset()
                            scope.launch { process(pcm) }
                        }
                        !heard && captured.size >= 80 -> request = Request.STANDBY
                    }
                } else {
                    if (mode == Mode.STANDBY) noise = noise * 0.95 + level.coerceAtMost(2000.0) * 0.05
                    preRoll.addLast(samples)
                    while (preRoll.size > 20) preRoll.removeFirst()
                    val woke = engine.accept(samples, count)
                    if (mode == Mode.STANDBY && engine.heard != shown) {
                        shown = engine.heard
                        Assistant.status.value = "STANDBY · dengar: $shown"
                    }
                    if (woke) {
                        scope.launch { job?.cancel(); speaker?.stop() }
                        Assistant.status.value = "WAKE WORD DETECTED"
                        if (SecureSettings(this).load().sttProvider == "android") {
                            mode = Mode.EXTERNAL
                            externalRecognizerStarted = false
                        } else capture(preRoll.toList(), true)
                    }
                }
            }
        } catch (e: Exception) {
            scope.launch {
                Assistant.status.value = "VOICE ERROR: ${e.message}".take(100)
                stopSelf()
            }
        } finally {
            record?.release()
            engine.close()
        }
    }

    private fun listenWithAndroid() {
        systemVoice?.destroy()
        val voice = VoiceController(this)
        systemVoice = voice
        // Recognizer errors arrive only as status text, so a watchdog returns to standby.
        job = scope.launch {
            kotlinx.coroutines.delay(12_000)
            voice.stop()
            request = Request.STANDBY
        }
        voice.listenOnce({ text ->
            job?.cancel()
            job = scope.launch { respond(text, SecureSettings(this@VoiceStandbyService).load()) }
        }, { state ->
            Assistant.status.value = state.uppercase()
            if (state.startsWith("Voice error")) {
                job?.cancel()
                request = Request.STANDBY
            }
        })
    }

    private fun process(pcm: ShortArray) {
        job = scope.launch {
            val config = SecureSettings(this@VoiceStandbyService).load()
            try {
                Assistant.status.value = "TRANSCRIBING"
                respond(HttpStt(config).transcribe(HttpStt.wav(pcm)), config)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Assistant.status.value = "ERROR: ${e.message}".take(100)
                request = Request.STANDBY
            }
        }
    }

    private suspend fun respond(transcript: String, config: AiSettings) {
        val wake = Regex("(?:(?:hey|hei|hai)[\\s,]+)?(?:dio\\s?med(?:es|is)?|${Regex.escape(config.wakePhrase)})[\\s,.!?:-]*",
            RegexOption.IGNORE_CASE)
        val match = wake.find(transcript)
        val command = if (match != null && match.range.first < 40) transcript.substring(match.range.last + 1).trim() else transcript.trim()
        if (command.trimEnd('.', '!').lowercase() in listOf("batal", "batalkan", "cancel", "stop", "berhenti")) {
            say("Oke, dibatalkan.", config)
            request = Request.STANDBY
            return
        }
        if (command.isEmpty()) say("Ya, aku di sini.", config)
        else {
            Assistant.status.value = "THINKING"
            val answer = Assistant.ask(this, command, config)
            if (config.speakReplies) say(answer, config)
        }
        // Keep the conversation open; silence sends it back to standby.
        request = if (config.sttProvider == "android") Request.EXTERNAL else Request.FOLLOW_UP
    }

    private suspend fun say(text: String, config: AiSettings) {
        Assistant.status.value = "SPEAKING"
        try {
            speaker?.speak(text, config)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Assistant.status.value = e.message.orEmpty().take(100)
        }
    }

    private fun notification(): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, VoiceStandbyService::class.java).setAction(ACTION_STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Diomedes Mods").setContentText("Mikrofon aktif · standby")
            .setContentIntent(open).setOngoing(true)
            .addAction(0, "Open Diomedes", open)
            .addAction(0, "Stop Standby", stop)
            .build()
    }

    override fun onDestroy() {
        val wasRunning = running
        running = false
        scope.cancel()
        audioThread?.join(1000)
        speaker?.release()
        systemVoice?.destroy()
        wakeLock?.let { if (it.isHeld) it.release() }
        Assistant.standby.value = false
        if (wasRunning && !Assistant.status.value.contains("ERROR")) Assistant.status.value = "WAKE WORD OFF"
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.leonoremods.diomedes.START_STANDBY"
        const val ACTION_STOP = "com.leonoremods.diomedes.STOP_STANDBY"
        const val ACTION_TALK = "com.leonoremods.diomedes.TALK"
        private const val CHANNEL = "diomedes_voice_standby"
        private const val ID = 7301
    }
}
