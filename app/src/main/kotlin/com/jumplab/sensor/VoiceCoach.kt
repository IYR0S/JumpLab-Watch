package com.jumplab.sensor

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * 100% offline on-device Hebrew Text-To-Speech coach for Galaxy Watch 7.
 * Gracefully stays silent if no Hebrew TTS voice is installed or when muted.
 */
class VoiceCoach(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready: Boolean = false
    private var pendingUtterance: String? = null

    @Volatile
    var muted: Boolean = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val hebrew = Locale("he", "IL")
                val res = tts?.setLanguage(hebrew)
                ready = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(1.05f)
                if (ready && !muted) {
                    pendingUtterance?.let { speak(it) }
                }
                pendingUtterance = null
            }
        }
    }

    fun speak(text: String) {
        if (muted || text.isBlank()) return
        if (!ready) {
            pendingUtterance = text
            return
        }
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jumplab_${System.nanoTime()}")
        }
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
