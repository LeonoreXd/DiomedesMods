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

data class AiSettings(
    val apiKey: String = "",
    val baseUrl: String = "https://api.thirtystore.com/v1",
    val model: String = "thirty/gpt-6-sol",
    val systemPrompt: String = "Kamu adalah Diomedes, asisten AI personal yang ramah, cerdas, proaktif, dan berbahasa Indonesia santai. Gunakan tool perangkat jika diperlukan. Jelaskan tindakan yang dilakukan. Jangan mengklaim berhasil jika tool gagal.",
    val voiceProvider: String = "android",
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "",
    val elevenLabsModelId: String = "eleven_multilingual_v2",
    val speakReplies: Boolean = true,
    val enableAiActions: Boolean = true
)

class SecureSettings(context: Context) {
    private val prefs = context.getSharedPreferences("diomedes_secure", Context.MODE_PRIVATE)
    private val alias = "diomedes_aes_key"

    fun load(): AiSettings {
        val encrypted = prefs.getString("settings", null) ?: return AiSettings()
        return try {
            val json = JSONObject(decrypt(encrypted))
            AiSettings(
                apiKey = json.optString("apiKey"),
                baseUrl = json.optString("baseUrl", AiSettings().baseUrl),
                model = json.optString("model", AiSettings().model),
                systemPrompt = json.optString("systemPrompt", AiSettings().systemPrompt),
                voiceProvider = json.optString("voiceProvider", "android"),
                elevenLabsApiKey = json.optString("elevenLabsApiKey"),
                elevenLabsVoiceId = json.optString("elevenLabsVoiceId"),
                elevenLabsModelId = json.optString("elevenLabsModelId", "eleven_multilingual_v2"),
                speakReplies = json.optBoolean("speakReplies", true),
                enableAiActions = json.optBoolean("enableAiActions", true)
            )
        } catch (_: Exception) { AiSettings() }
    }

    fun save(settings: AiSettings) {
        val json = JSONObject().apply {
            put("apiKey", settings.apiKey)
            put("baseUrl", settings.baseUrl)
            put("model", settings.model)
            put("systemPrompt", settings.systemPrompt)
            put("voiceProvider", settings.voiceProvider)
            put("elevenLabsApiKey", settings.elevenLabsApiKey)
            put("elevenLabsVoiceId", settings.elevenLabsVoiceId)
            put("elevenLabsModelId", settings.elevenLabsModelId)
            put("speakReplies", settings.speakReplies)
            put("enableAiActions", settings.enableAiActions)
        }.toString()
        prefs.edit().putString("settings", encrypt(json)).apply()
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
