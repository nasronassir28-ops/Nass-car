package com.mahmoud.cardoctor.util

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** نطق النتائج بالعربية بمحرك الهاتف (يعمل غالباً بلا إنترنت) */
class Speaker(context: Context) {
    private var ready = false
    private var arabic = true
    private var pending: String? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("ar")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                arabic = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                ready = true
                pending?.let { speak(it) }
                pending = null
            }
        }
    }

    /** false إن لم يكن الصوت العربي مثبتاً في الهاتف */
    fun speak(text: String): Boolean {
        if (!ready) {
            pending = text
            return true
        }
        if (!arabic) return false
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nasscar")
        return true
    }

    fun stop() {
        pending = null
        tts?.stop()
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
    }
}
