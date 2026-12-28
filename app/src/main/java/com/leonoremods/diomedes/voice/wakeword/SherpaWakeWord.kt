package com.leonoremods.diomedes.voice.wakeword

import android.content.Context
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.util.concurrent.TimeUnit

/** Test engine: multilingual streaming recognizer (includes Indonesian) with fuzzy name matching. */
class SherpaWakeWord(context: Context, phrase: String, aliases: String, sensitivity: Float) : WakeWordEngine {
    private val targets = (listOf(phrase) + aliases.split(","))
        .map { it.lowercase().filter(Char::isLetter) }.filter { it.length >= 5 }.distinct()
    private val threshold = 0.85f - sensitivity * 0.3f
    private val recognizer: OnlineRecognizer
    override var heard = ""
        private set

    init {
        val files = SherpaModelStore.dir(context).listFiles().orEmpty()
        fun find(prefix: String): String {
            val matches = files.filter { it.name.startsWith(prefix) && it.name.endsWith(".onnx") }
            // int8 is smaller; fall back to whatever the archive ships.
            return (matches.firstOrNull { it.name.contains("int8") } ?: matches.firstOrNull())?.absolutePath
                ?: error("File model $prefix tidak ada.")
        }
        recognizer = OnlineRecognizer(
            config = OnlineRecognizerConfig(
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = find("encoder"), decoder = find("decoder"), joiner = find("joiner")
                    ),
                    tokens = File(SherpaModelStore.dir(context), "tokens.txt").absolutePath,
                    numThreads = 2
                ),
                enableEndpoint = true
            )
        )
    }

    private val stream = recognizer.createStream()

    override fun accept(samples: ShortArray, length: Int): Boolean {
        stream.acceptWaveform(FloatArray(length) { samples[it] / 32768f }, 16000)
        while (recognizer.isReady(stream)) recognizer.decode(stream)
        val text = recognizer.getResult(stream).text.lowercase().trim()
        if (text.isNotEmpty()) heard = text.takeLast(60)
        val words = text.split(' ').filter { it.isNotEmpty() }.takeLast(8)
        val hit = words.indices.any { start ->
            (1..4).any { size ->
                val part = words.drop(start).take(size).joinToString("").filter(Char::isLetter)
                targets.any { wakeSimilarity(part, it) >= threshold }
            }
        }
        if (hit || recognizer.isEndpoint(stream)) reset()
        return hit
    }

    override fun reset() {
        recognizer.reset(stream)
    }

    override fun close() {
        stream.release()
        recognizer.release()
    }
}

object SherpaModelStore {
    private const val NAME = "sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10"
    private const val URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$NAME.tar.bz2"

    fun dir(context: Context) = File(context.filesDir, "sherpa/model")
    fun isInstalled(context: Context) = File(dir(context), ".complete").exists()

    /** Blocking; call on Dispatchers.IO. About 260 MB, extraction takes several minutes. */
    fun download(context: Context) {
        val target = dir(context)
        target.deleteRecursively()
        target.mkdirs()
        val client = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS).build()
        client.newCall(Request.Builder().url(URL).build()).execute().use { response ->
            check(response.isSuccessful) { "Download gagal: HTTP ${response.code}" }
            TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(response.body.byteStream()))).use { tar ->
                var entry = tar.nextEntry
                while (entry != null) {
                    // Only the flat model files are kept, so paths cannot escape the folder.
                    val name = entry.name.substringAfter('/').removePrefix("./")
                    if (entry.isFile && '/' !in name && (name.endsWith(".onnx") || name == "tokens.txt")) {
                        File(target, name).outputStream().use { tar.copyTo(it) }
                    }
                    entry = tar.nextEntry
                }
            }
        }
        check(File(target, "tokens.txt").exists()) { "Isi model tidak lengkap." }
        File(target, ".complete").createNewFile()
    }
}
