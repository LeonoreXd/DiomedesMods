package com.leonoremods.diomedes.voice.assistant

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.leonoremods.diomedes.core.Assistant
import com.leonoremods.diomedes.data.SecureSettings
import com.leonoremods.diomedes.voice.VoiceController
import com.leonoremods.diomedes.voice.service.VoiceStandbyService
import com.leonoremods.diomedes.voice.tts.Speaker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class DiomedesVoiceInteractionService : VoiceInteractionService()

class DiomedesSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = DiomedesSession(this)
}

/** Opened by the assistant gesture: listens at once, then gets out of the way and acts. */
class DiomedesSession(context: Context) : VoiceInteractionSession(context) {
    private var label: TextView? = null

    override fun onCreateContentView(): View = TextView(context).apply {
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(16, 8, 10))
        textSize = 20f
        gravity = Gravity.CENTER
        setPadding(48, 80, 48, 80)
        text = "DIOMEDES · mendengarkan…"
        label = this
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        if (active) return
        active = true
        label?.text = "DIOMEDES · mendengarkan…"
        val app = context.applicationContext
        // Process scope, so the work survives hiding the overlay.
        scope.launch {
            val wasStandby = Assistant.standby.value
            var voice: VoiceController? = null
            var speaker: Speaker? = null
            try {
                if (wasStandby) app.stopService(Intent(app, VoiceStandbyService::class.java))
                delay(600) // let the microphone be released
                val mic = VoiceController(app).also { voice = it }
                val text = mic.listenSuspend { state -> label?.text = state }
                hide()
                if (text != null) {
                    val config = SecureSettings(app).load()
                    val command = commandAfterName(text)?.ifEmpty { null } ?: text
                    val before = Assistant.appVisible
                    Assistant.appVisible = true
                    try {
                        delay(400)
                        val answer = Assistant.ask(app, command, config)
                        if (config.speakReplies) Speaker(app).also { speaker = it }.speak(answer, config)
                    } finally {
                        Assistant.appVisible = before
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Assistant.status.value = "ASSIST ERROR: ${e.message}".take(100)
            } finally {
                voice?.destroy()
                speaker?.release()
                active = false
                if (wasStandby) runCatching {
                    ContextCompat.startForegroundService(app,
                        Intent(app, VoiceStandbyService::class.java).setAction(VoiceStandbyService.ACTION_START))
                }
            }
        }
    }

    private companion object {
        val scope = MainScope()
        var active = false
    }
}

/** Android requires an assistant to declare a recognizer. Diomedes itself uses the phone's recognizer. */
class DiomedesRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: RecognitionService.Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_CLIENT) }
    }
    override fun onCancel(listener: RecognitionService.Callback?) {}
    override fun onStopListening(listener: RecognitionService.Callback?) {}
}
