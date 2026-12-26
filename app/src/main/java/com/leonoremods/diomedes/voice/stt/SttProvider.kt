package com.leonoremods.diomedes.voice.stt

import android.util.Base64
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.OPENROUTER_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

interface SttProvider {
    suspend fun transcribe(wav: ByteArray): String
}

/** OpenRouter (JSON) or any OpenAI-compatible server (multipart). */
class HttpStt(private val config: AiSettings) : SttProvider {
    override suspend fun transcribe(wav: ByteArray): String = withContext(Dispatchers.IO) {
        require(config.sttApiKey.isNotBlank()) { "API key STT belum diisi." }
        try {
            call(wav, config.sttModelId)
        } catch (e: Exception) {
            if (config.sttFallbackModelId.isBlank()) throw e
            call(wav, config.sttFallbackModelId)
        }
    }

    private fun call(wav: ByteArray, model: String): String {
        val custom = config.sttProvider == "custom"
        val base = if (custom) config.sttBaseUrl else config.sttBaseUrl.ifBlank { OPENROUTER_URL }
        require(base.isNotBlank()) { "Base URL STT belum diisi." }
        val body = if (custom) {
            MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("model", model)
                .addFormDataPart("language", config.sttLanguage)
                .addFormDataPart("file", "speech.wav", wav.toRequestBody("audio/wav".toMediaType()))
                .build()
        } else {
            val json = JSONObject().put("model", model)
                .put("input_audio", JSONObject().put("data", Base64.encodeToString(wav, Base64.NO_WRAP)).put("format", "wav"))
            if (config.sttLanguage.isNotBlank()) json.put("language", config.sttLanguage)
            json.toString().toRequestBody("application/json".toMediaType())
        }
        val request = Request.Builder().url(base.trimEnd('/') + "/audio/transcriptions")
            .header("Authorization", "Bearer ${config.sttApiKey}").post(body).build()
        return client.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (response.code == 429) throw IllegalStateException("STT kena rate limit, coba lagi nanti.")
            if (!response.isSuccessful) throw IllegalStateException("STT HTTP ${response.code}: ${text.take(200)}")
            JSONObject(text).optString("text").trim()
        }
    }

    companion object {
        private val client = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()

        fun wav(pcm: ShortArray, rate: Int = 16000): ByteArray {
            val data = pcm.size * 2
            val buffer = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
            buffer.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
            buffer.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            buffer.put("data".toByteArray()).putInt(data)
            pcm.forEach { buffer.putShort(it) }
            return buffer.array()
        }
    }
}
