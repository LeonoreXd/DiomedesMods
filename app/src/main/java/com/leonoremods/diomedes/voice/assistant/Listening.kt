package com.leonoremods.diomedes.voice.assistant

import com.leonoremods.diomedes.voice.VoiceController
import com.leonoremods.diomedes.voice.wakeword.wakeSimilarity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** One recognition with the phone's recognizer; null on silence or error. Call from Main. */
suspend fun VoiceController.listenSuspend(onState: (String) -> Unit): String? = withTimeoutOrNull(15_000) {
    suspendCancellableCoroutine<String?> { cont ->
        cont.invokeOnCancellation { stop() }
        listenOnce({ text -> if (cont.isActive) cont.resume(text) }, { state ->
            onState(state)
            if ((state.startsWith("Voice error") || state.contains("tidak tersedia")) && cont.isActive) cont.resume(null)
        })
    }
}

/** Returns the command after the assistant's name, "" for the name alone, null if not addressed. */
fun commandAfterName(text: String): String? {
    val words = text.trim().split(Regex("\\s+"))
    for (start in words.indices) {
        for (size in 3 downTo 1) {
            if (start + size > words.size) continue
            val part = words.subList(start, start + size).joinToString("").lowercase().filter(Char::isLetter)
            if (wakeSimilarity(part, "diomedes") >= 0.65f)
                return words.drop(start + size).joinToString(" ").trim(',', '.', ' ')
        }
    }
    return null
}
