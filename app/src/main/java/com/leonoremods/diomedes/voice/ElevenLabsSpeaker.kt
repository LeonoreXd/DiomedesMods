package com.leonoremods.diomedes.voice

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class ElevenLabsSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build()
    private var player: MediaPlayer? = null

    suspend fun speak(text: String, apiKey: String, voiceId: String, modelId: String) = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "ElevenLabs API key belum diisi." }
        require(voiceId.isNotBlank()) { "ElevenLabs Voice ID belum diisi." }
        val payload = JSONObject().put("text", text.take(4500))
            .put("model_id", modelId.ifBlank { "eleven_multilingual_v2" })
            .put("voice_settings", JSONObject().put("stability", 0.48).put("similarity_boost", 0.78))
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
            .header("xi-api-key", apiKey)
            .header("Accept", "audio/mpeg")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val audio = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val detail = response.body?.string().orEmpty().take(350)
                throw IllegalStateException("ElevenLabs HTTP ${response.code}: $detail")
            }
            response.body?.bytes() ?: throw IllegalStateException("Audio ElevenLabs kosong.")
        }
        val file = File(appContext.cacheDir, "diomedes-voice.mp3")
        file.writeBytes(audio)
        withContext(Dispatchers.Main) {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { it.start() }
                setOnCompletionListener { it.release(); if (player === it) player = null }
                prepareAsync()
            }
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        player?.release()
        player = null
    }

    fun release() = stop()
}
