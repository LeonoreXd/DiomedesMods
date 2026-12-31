package com.leonoremods.diomedes.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val OPENROUTER_URL = "https://openrouter.ai/api/v1"

data class AiSettings(
    val apiKey: String = "",
    val baseUrl: String = "https://api.thirtystore.com/v1",
    val model: String = "thirty/gpt-6-sol",
    val systemPrompt: String = "Kamu adalah Diomedes, asisten AI personal yang ramah, cerdas, proaktif, dan berbahasa Indonesia santai. Gunakan tool perangkat jika diperlukan. Jelaskan tindakan yang dilakukan. Jangan mengklaim berhasil jika tool gagal.",
    val voiceProvider: String = "android",
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "",
    val elevenLabsModelId: String = "eleven_v4_turbo",
    val sttProvider: String = "android",
    val sttApiKey: String = "",
    val sttModelId: String = "fish-audio/transcribe-2-pro:free",
    val sttFallbackModelId: String = "",
    val sttBaseUrl: String = "",
    val sttLanguage: String = "id",
    val ttsApiKey: String = "",
    val ttsModelId: String = "fish-audio/s3-pro:free",
    val ttsFallbackModelId: String = "fish-audio/s2.1-pro-free:free",
    val ttsVoiceId: String = "",
    val ttsBaseUrl: String = "",
    val ttsSpeed: Float = 1f,
    val wakePhrase: String = "hey diomedes",
    val wakeAliases: String = "hey dio meads, hey dio medes, hey dio me these",
    val wakeSensitivity: Float = 0.6f,
    val wakeEngine: String = "vosk",
    val jarvisMode: Boolean = false,
    val automationEnabled: Boolean = false,
    val githubToken: String = "",
    val githubRepo: String = "",
    val githubBranch: String = "main",
    // Multi-model collaboration. Provider A remains the existing ThirtyStore gateway.
    val providerBBaseUrl: String = "https://api.groq.com/openai/v1",
    val providerBApiKey: String = "",
    val providerBModel: String = "openai/gpt-oss-20b",
    // Core can be selected explicitly or auto-resolved when exactly one endpoint is configured.
    val coreProvider: String = "auto",
    val localBaseUrl: String = "http://127.0.0.1:8080/v1",
    val localApiKey: String = "",
    val localModel: String = "local-model",
    val useProviderBReview: Boolean = false,
    val useLocalPlanner: Boolean = false,
    // Level berpikir untuk model: low, medium, high. Dikirim sebagai reasoning_effort.
    val reasoningLevel: String = "high",
    val skillsEnabled: Boolean = true,
    val speakReplies: Boolean = true,
    val enableAiActions: Boolean = true
)

class SecureSettings(context: Context) {
    private val prefs = context.getSharedPreferences("diomedes_secure", Context.MODE_PRIVATE)
    private val alias = "diomedes_aes_key"

    fun load(): AiSettings {
        val encrypted = prefs.getString("settings", null) ?: return AiSettings()
        return try {
            val j = JSONObject(decrypt(encrypted))
            val d = AiSettings()
            fun s(key: String, fallback: String) = j.optString(key, fallback)
            fun f(key: String, fallback: Float) = j.optDouble(key, fallback.toDouble()).toFloat()
            // v0.3.0 stored STT providers that had no adapter; reset those to safe values.
            val sttOk = s("sttProvider", d.sttProvider) in listOf("android", "openrouter", "custom")
            AiSettings(
                apiKey = s("apiKey", ""),
                baseUrl = s("baseUrl", d.baseUrl),
                model = s("model", d.model),
                systemPrompt = s("systemPrompt", d.systemPrompt),
                voiceProvider = s("voiceProvider", d.voiceProvider),
                elevenLabsApiKey = s("elevenLabsApiKey", ""),
                elevenLabsVoiceId = s("elevenLabsVoiceId", ""),
                elevenLabsModelId = s("elevenLabsModelId", d.elevenLabsModelId),
                sttProvider = if (sttOk) s("sttProvider", d.sttProvider) else d.sttProvider,
                sttApiKey = if (sttOk) s("sttApiKey", "") else "",
                sttModelId = s("sttModelId", d.sttModelId).let { if (it == "scribe_v3_live") d.sttModelId else it },
                sttFallbackModelId = s("sttFallbackModelId", ""),
                sttBaseUrl = if (sttOk) s("sttBaseUrl", "") else "",
                sttLanguage = s("sttLanguage", d.sttLanguage),
                ttsApiKey = s("ttsApiKey", ""),
                ttsModelId = s("ttsModelId", d.ttsModelId),
                ttsFallbackModelId = s("ttsFallbackModelId", d.ttsFallbackModelId),
                ttsVoiceId = s("ttsVoiceId", ""),
                ttsBaseUrl = s("ttsBaseUrl", ""),
                ttsSpeed = f("ttsSpeed", 1f),
                wakePhrase = s("wakePhrase", d.wakePhrase),
                wakeAliases = s("wakeAliases", d.wakeAliases),
                wakeSensitivity = f("wakeSensitivity", d.wakeSensitivity),
                wakeEngine = s("wakeEngine", "vosk"),
                jarvisMode = false,
                automationEnabled = j.optBoolean("automationEnabled", false),
                githubToken = s("githubToken", ""),
                githubRepo = s("githubRepo", ""),
                githubBranch = s("githubBranch", "main"),
                providerBBaseUrl = s("providerBBaseUrl", d.providerBBaseUrl),
                providerBApiKey = s("providerBApiKey", ""),
                providerBModel = s("providerBModel", d.providerBModel),
                coreProvider = s("coreProvider", d.coreProvider),
                localBaseUrl = s("localBaseUrl", d.localBaseUrl),
                localApiKey = s("localApiKey", ""),
                localModel = s("localModel", d.localModel),
                useProviderBReview = j.optBoolean("useProviderBReview", false),
                reasoningLevel = s("reasoningLevel", "high"),
                useLocalPlanner = j.optBoolean("useLocalPlanner", false),
                skillsEnabled = j.optBoolean("skillsEnabled", true),
                speakReplies = j.optBoolean("speakReplies", true),
                enableAiActions = j.optBoolean("enableAiActions", true)
            )
        } catch (_: Exception) { AiSettings() }
    }

    fun save(v: AiSettings) {
        val j = JSONObject()
        mapOf(
            "apiKey" to v.apiKey, "baseUrl" to v.baseUrl, "model" to v.model, "systemPrompt" to v.systemPrompt,
            "voiceProvider" to v.voiceProvider, "elevenLabsApiKey" to v.elevenLabsApiKey,
            "elevenLabsVoiceId" to v.elevenLabsVoiceId, "elevenLabsModelId" to v.elevenLabsModelId,
            "sttProvider" to v.sttProvider, "sttApiKey" to v.sttApiKey, "sttModelId" to v.sttModelId,
            "sttFallbackModelId" to v.sttFallbackModelId, "sttBaseUrl" to v.sttBaseUrl, "sttLanguage" to v.sttLanguage,
            "ttsApiKey" to v.ttsApiKey, "ttsModelId" to v.ttsModelId, "ttsFallbackModelId" to v.ttsFallbackModelId,
            "ttsVoiceId" to v.ttsVoiceId, "ttsBaseUrl" to v.ttsBaseUrl, "wakePhrase" to v.wakePhrase,
            "wakeAliases" to v.wakeAliases, "wakeEngine" to v.wakeEngine, "githubToken" to v.githubToken,
            "githubRepo" to v.githubRepo, "githubBranch" to v.githubBranch,
            "providerBBaseUrl" to v.providerBBaseUrl, "providerBApiKey" to v.providerBApiKey,
            "providerBModel" to v.providerBModel, "coreProvider" to v.coreProvider,
            "localBaseUrl" to v.localBaseUrl, "localApiKey" to v.localApiKey,
            "localModel" to v.localModel
        ).forEach { (key, value) -> j.put(key, value) }
        j.put("ttsSpeed", v.ttsSpeed.toDouble()).put("wakeSensitivity", v.wakeSensitivity.toDouble()).put("jarvisMode591", v.jarvisMode)
        j.put("automationEnabled", v.automationEnabled).put("speakReplies", v.speakReplies)
        j.put("enableAiActions", v.enableAiActions)
        j.put("useProviderBReview", v.useProviderBReview).put("reasoningLevel", v.reasoningLevel).put("useLocalPlanner", v.useLocalPlanner)
        j.put("skillsEnabled", v.skillsEnabled)
        prefs.edit().putString("settings", encrypt(j.toString())).apply()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        require(bytes.size > 12) { "Encrypted settings invalid" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }
}
