package com.leonoremods.diomedes.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale
import com.leonoremods.diomedes.voice.assistant.commandAfterName

class VoiceController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var onText: ((String) -> Unit)? = null
    private var onStatus: ((String) -> Unit)? = null
    private var wakeMode = false
    private var initialized = false

    override fun onInit(status: Int) {
        initialized = status == TextToSpeech.SUCCESS
        if (initialized) tts?.language = Locale("id", "ID")
    }

    fun speak(text: String) {
        if (initialized) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "diomedes-${System.currentTimeMillis()}")
    }

    fun listenOnce(onResult: (String) -> Unit, onState: (String) -> Unit) {
        wakeMode = false
        onText = onResult
        onStatus = onState
        startRecognition()
    }

    // Wake phrase is intentionally foreground-only in this prototype.
    // Android restricts starting microphone foreground services from background on modern versions.
    fun startForegroundWake(onWake: () -> Unit, onState: (String) -> Unit) {
        wakeMode = true
        onText = { phrase ->
            if (phrase.contains("hey diomedes", ignoreCase = true) || phrase.contains("hei diomedes", ignoreCase = true)) {
                wakeMode = false
                onWake()
            } else {
                startRecognition()
            }
        }
        onStatus = onState
        startRecognition()
    }

    fun stop() {
        wakeMode = false
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        onStatus?.invoke("Voice standby")
    }

    private fun startRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onStatus?.invoke("Speech recognition tidak tersedia")
            return
        }
        recognizer?.destroy()
        recognizer = newRecognizer().also { sr ->
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { onStatus?.invoke(if (wakeMode) "Mendengarkan Hey Diomedes…" else "Mendengarkan…") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { onStatus?.invoke("Memproses suara…") }
                override fun onError(error: Int) {
                    if (wakeMode) startRecognition() else onStatus?.invoke("Voice error ($error)")
                }
                override fun onResults(results: Bundle?) {
                    val options = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val phrase = options.firstOrNull { commandAfterName(it) != null } ?: options.firstOrNull().orEmpty()
                    if (phrase.isNotBlank()) onText?.invoke(phrase)
                    else if (wakeMode) startRecognition() else onStatus?.invoke("Voice error (kosong)")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
                // Ask for alternatives so the name can be found even when it is not the first guess.
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                if (Build.VERSION.SDK_INT >= 33) {
                    putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, arrayListOf("Diomedes"))
                }
            }
            sr.startListening(intent)
        }
    }

    private fun newRecognizer(): SpeechRecognizer {
        val services = appContext.packageManager
            .queryIntentServices(Intent("android.speech.RecognitionService"), 0)
            .map { it.serviceInfo }.filter { it.packageName != appContext.packageName }
        val pick = services.firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" }
            ?: services.firstOrNull { it.packageName == "com.google.android.tts" }
            ?: services.firstOrNull()
        return if (pick == null) SpeechRecognizer.createSpeechRecognizer(appContext)
        else SpeechRecognizer.createSpeechRecognizer(appContext, ComponentName(pick.packageName, pick.name))
    }

    fun destroy() {
        stop()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
