package com.leonoremods.diomedes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatMessage(val role: String, val content: String)

class ChatRepository {
    private val client = OkHttpClient.Builder()
        .callTimeout(100, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(100, TimeUnit.SECONDS)
        .build()

    suspend fun send(
        settings: AiSettings,
        history: List<ChatMessage>,
        executeTool: (String, JSONObject) -> String
    ): String = withContext(Dispatchers.IO) {
        require(settings.apiKey.isNotBlank()) { "API Key ThirtyStore belum diisi. Buka Settings." }
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", settings.systemPrompt))
            history.forEach { put(JSONObject().put("role", it.role).put("content", it.content)) }
        }
        val tools = toolDefinitions()
        repeat(5) {
            val payload = JSONObject()
                .put("model", settings.model)
                .put("messages", messages)
                .put("temperature", 0.65)
            if (settings.enableAiActions) payload.put("tools", tools).put("tool_choice", "auto")
            val request = Request.Builder()
                .url(settings.baseUrl.trimEnd('/') + "/chat/completions")
                .header("Authorization", "Bearer ${settings.apiKey}")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
                    throw IllegalStateException("HTTP ${response.code}: ${detail?.takeIf { it.isNotBlank() } ?: body.take(500)}")
                }
                val message = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    ?: throw IllegalStateException("Format respons API tidak dikenali.")
                val calls = message.optJSONArray("tool_calls")
                if (calls == null || calls.length() == 0) {
                    return@withContext message.optString("content").takeIf { it.isNotBlank() }
                        ?: "Model mengembalikan respons kosong."
                }
                val assistantMessage = JSONObject().put("role", "assistant").put("tool_calls", calls)
                message.opt("content")?.let { assistantMessage.put("content", it) }
                messages.put(assistantMessage)
                for (i in 0 until calls.length()) {
                    val call = calls.optJSONObject(i) ?: continue
                    val function = call.optJSONObject("function") ?: continue
                    val name = function.optString("name")
                    val args = runCatching { JSONObject(function.optString("arguments", "{}")) }.getOrDefault(JSONObject())
                    val result = runCatching { executeTool(name, args) }.getOrElse { "Tool gagal: ${it.message}" }
                    messages.put(JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", call.optString("id"))
                        .put("content", result))
                }
            }
        }
        throw IllegalStateException("AI terlalu banyak melakukan pemanggilan tool. Coba perintah yang lebih sederhana.")
    }

    private fun toolDefinitions() = JSONArray().put(
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "open_app")
            .put("description", "Buka aplikasi yang terpasang di ponsel. Hanya gunakan nama aplikasi umum.")
            .put("parameters", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("app", JSONObject().put("type", "string")))
                .put("required", JSONArray().put("app")).put("additionalProperties", false))
    )).put(
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "set_flashlight")
            .put("description", "Nyalakan atau matikan senter ponsel.")
            .put("parameters", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("enabled", JSONObject().put("type", "boolean")))
                .put("required", JSONArray().put("enabled")).put("additionalProperties", false))
    )).put(
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "set_media_volume")
            .put("description", "Atur volume media. Level 0 sampai 100 persen.")
            .put("parameters", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("level", JSONObject().put("type", "integer").put("minimum", 0).put("maximum", 100)))
                .put("required", JSONArray().put("level")).put("additionalProperties", false))
    )).put(
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "open_android_settings")
            .put("description", "Buka halaman pengaturan utama Android.")
            .put("parameters", JSONObject().put("type", "object").put("properties", JSONObject()).put("additionalProperties", false))
    )).put(
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "get_local_time")
            .put("description", "Dapatkan waktu lokal ponsel saat ini.")
            .put("parameters", JSONObject().put("type", "object").put("properties", JSONObject()).put("additionalProperties", false))
    ))

    suspend fun listModels(settings: AiSettings): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        require(settings.apiKey.isNotBlank()) { "API Key belum diisi." }
        val request = Request.Builder().url(settings.baseUrl.trimEnd('/') + "/models")
            .header("Authorization", "Bearer ${settings.apiKey}").get().build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}: ${body.take(400)}")
            val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    if (id.isNotBlank()) add((item.optString("name").ifBlank { id }) to id)
                }
            }
        }
    }
}
