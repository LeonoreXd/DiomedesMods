package com.leonoremods.diomedes.voice.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.OPENROUTER_URL
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Speaks and suspends until playback ends. Cancel or stop() to interrupt. Call from Main. */
class Speaker(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val client = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build()
    private val ready = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(app) { ready.complete(it == TextToSpeech.SUCCESS) }
    private var player: MediaPlayer? = null
    private var waiting: CancellableContinuation<Unit>? = null

    suspend fun speak(raw: String, config: AiSettings) {
        // Code blocks are shown in chat, not read aloud.
        val text = raw.replace(Regex("```[\\s\\S]*?```"), " Kodenya ada di chat. ")
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).build()).build()
        audio.requestAudioFocus(focus)
        try {
            if (config.voiceProvider == "android") system(text)
            else try {
                play(download(text, config))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                system(text)
                throw IllegalStateException("TTS ${config.voiceProvider} gagal, pakai suara Android: ${e.message}")
            }
        } finally {
            audio.abandonAudioFocusRequest(focus)
        }
    }

    private suspend fun download(text: String, c: AiSettings): File = withContext(Dispatchers.IO) {
        if (c.voiceProvider == "elevenlabs") {
            require(c.elevenLabsApiKey.isNotBlank() && c.elevenLabsVoiceId.isNotBlank()) { "API key atau Voice ID ElevenLabs kosong." }
            val json = JSONObject().put("text", text.take(4500)).put("model_id", c.elevenLabsModelId)
            fetch(Request.Builder().url("https://api.elevenlabs.io/v1/text-to-speech/${c.elevenLabsVoiceId}")
                .header("xi-api-key", c.elevenLabsApiKey)
                .post(json.toString().toRequestBody("application/json".toMediaType())).build())
        } else {
            require(c.ttsApiKey.isNotBlank()) { "API key TTS belum diisi." }
            fun request(model: String): Request {
                val json = JSONObject().put("model", model).put("input", text.take(1500)).put("response_format", "mp3")
                if (c.ttsVoiceId.isNotBlank()) json.put("voice", c.ttsVoiceId)
                if (c.ttsSpeed != 1f) json.put("speed", c.ttsSpeed.toDouble())
                return Request.Builder().url(c.ttsBaseUrl.ifBlank { OPENROUTER_URL }.trimEnd('/') + "/audio/speech")
                    .header("Authorization", "Bearer ${c.ttsApiKey}")
                    .post(json.toString().toRequestBody("application/json".toMediaType())).build()
            }
            try {
                fetch(request(c.ttsModelId))
            } catch (e: Exception) {
                if (c.ttsFallbackModelId.isBlank()) throw e
                fetch(request(c.ttsFallbackModelId))
            }
        }
    }

    private fun fetch(request: Request): File = client.newCall(request).execute().use { response ->
        if (response.code == 429) throw IllegalStateException("Kena rate limit.")
        if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}: ${response.body.string().take(200)}")
        File(app.cacheDir, "diomedes-voice.mp3").apply { writeBytes(response.body.bytes()) }
    }

    private suspend fun play(file: File) = suspendCancellableCoroutine<Unit> { cont ->
        stop()
        waiting = cont
        val media = MediaPlayer()
        player = media
        media.setOnCompletionListener { done() }
        media.setOnErrorListener { _, _, _ -> done(); true }
        media.setOnPreparedListener { it.start() }
        media.setDataSource(file.absolutePath)
        media.prepareAsync()
        cont.invokeOnCancellation { stop() }
    }

    private suspend fun system(text: String) {
        if (withTimeoutOrNull(5000) { ready.await() } != true) return
        tts.language = Locale("id", "ID")
        suspendCancellableCoroutine<Unit> { cont ->
            waiting = cont
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { done() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { done() }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { done() }
            })
            cont.invokeOnCancellation { tts.stop() }
            if (tts.speak(text.take(700), TextToSpeech.QUEUE_FLUSH, null, "diomedes") != TextToSpeech.SUCCESS) done()
        }
    }

    @Synchronized
    private fun done() {
        val cont = waiting
        waiting = null
        if (cont?.isActive == true) cont.resume(Unit)
    }

    fun stop() {
        tts.stop()
        player?.release()
        player = null
        done()
    }

    fun release() {
        stop()
        tts.shutdown()
    }
}
