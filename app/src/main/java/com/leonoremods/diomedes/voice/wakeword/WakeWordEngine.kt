package com.leonoremods.diomedes.voice.wakeword

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.zip.ZipInputStream

interface WakeWordEngine {
    /** Last words the engine heard, shown on screen for troubleshooting. */
    val heard: String
    fun accept(samples: ShortArray, length: Int): Boolean
    fun reset()
    fun close()
}

/** Offline wake detection: free recognition plus fuzzy matching, so the name need not be in the vocabulary. */
class VoskWakeWord(context: Context, phrase: String, aliases: String, sensitivity: Float) : WakeWordEngine {
    private val targets = (listOf(phrase) + aliases.split(","))
        .map { it.lowercase().filter(Char::isLetter) }.filter { it.length >= 5 }.distinct()
    private val threshold = 0.85f - sensitivity * 0.3f
    private val model = Model(VoskModelStore.dir(context).absolutePath)
    private val recognizer = Recognizer(model, 16000f)
    override var heard = ""
        private set

    override fun accept(samples: ShortArray, length: Int): Boolean {
        val final = recognizer.acceptWaveForm(samples, length)
        val json = JSONObject(if (final) recognizer.result else recognizer.partialResult)
        val text = json.optString(if (final) "text" else "partial")
        if (text.isBlank()) return false
        heard = text.takeLast(60)
        val words = text.split(' ').takeLast(8)
        val hit = words.indices.any { start ->
            (1..4).any { size ->
                val part = words.drop(start).take(size).joinToString("")
                targets.any { similarity(part, it) >= threshold }
            }
        }
        if (hit) reset()
        return hit
    }

    private fun similarity(a: String, b: String): Float {
        if (a.isEmpty()) return 0f
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return 1f - row[b.length].toFloat() / maxOf(a.length, b.length)
    }

    override fun reset() {
        recognizer.reset()
    }

    override fun close() {
        recognizer.close()
        model.close()
    }
}

object VoskModelStore {
    private const val NAME = "vosk-model-small-en-us-0.15"
    private const val URL = "https://alphacephei.com/vosk/models/$NAME.zip"

    fun dir(context: Context) = File(context.filesDir, "vosk/$NAME")
    fun isInstalled(context: Context) = File(dir(context), ".complete").exists()

    /** Records 3 seconds and returns what the model hears, so aliases match this voice. Blocking. */
    @SuppressLint("MissingPermission")
    fun hear(context: Context): String {
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 64000)
        try {
            return Model(dir(context).absolutePath).use { model ->
                Recognizer(model, 16000f).use { recognizer ->
                    record.startRecording()
                    val buffer = ShortArray(1600)
                    val words = mutableListOf<String>()
                    repeat(30) {
                        val count = record.read(buffer, 0, buffer.size)
                        check(count >= 0) { "Mikrofon error $count" }
                        if (recognizer.acceptWaveForm(buffer, count)) words.add(JSONObject(recognizer.result).optString("text"))
                    }
                    words.add(JSONObject(recognizer.finalResult).optString("text"))
                    words.filter { it.isNotBlank() }.joinToString(" ")
                }
            }
        } finally {
            record.release()
        }
    }

    /** Blocking; call on Dispatchers.IO. About 40 MB, Apache-2.0. */
    fun download(context: Context) {
        val root = File(context.filesDir, "vosk")
        root.deleteRecursively()
        root.mkdirs()
        OkHttpClient().newCall(Request.Builder().url(URL).build()).execute().use { response ->
            check(response.isSuccessful) { "Download gagal: HTTP ${response.code}" }
            ZipInputStream(response.body.byteStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val out = File(root, entry.name)
                    check(out.canonicalPath.startsWith(root.canonicalPath + File.separator)) { "Zip tidak valid" }
                    if (entry.isDirectory) out.mkdirs()
                    else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                    entry = zip.nextEntry
                }
            }
        }
        check(File(dir(context), "am").exists()) { "Isi model tidak lengkap" }
        File(dir(context), ".complete").createNewFile()
    }
}
