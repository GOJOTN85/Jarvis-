package com.gojo.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.gojo.assistant.core.LANG_AUTO
import com.gojo.assistant.core.LANG_EN
import com.gojo.assistant.core.LANG_TA
import java.util.Locale

/** Speech-to-text on the device's own recognizer. Audio never leaves for our servers. */
class VoiceListener(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
) : RecognitionListener {

    private var recognizer: SpeechRecognizer? = null
    private var listening = false

    fun languageFor(setting: String): Locale = when (setting) {
        LANG_TA -> Locale("ta", "IN")
        LANG_EN -> Locale("en", "IN")
        else -> Locale.getDefault()
    }

    fun start(languageSetting: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("This device has no speech recognition service. Type instead.")
            return
        }
        stop()
        val rec = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = rec
        rec.setRecognitionListener(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageFor(languageSetting).toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        runCatching { rec.startListening(intent) }
            .onFailure { onError("Could not start listening: ${it.message}") }
        listening = true
        onListeningChanged(true)
    }

    fun stop() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        if (listening) {
            listening = false
            onListeningChanged(false)
        }
    }

    private fun finish() {
        listening = false
        onListeningChanged(false)
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    override fun onError(error: Int) {
        finish()
        val message = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I did not catch that."
            SpeechRecognizer.ERROR_AUDIO -> "Microphone error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is off."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Speech recognition needs a connection on this device."
            else -> "Speech error ($error)."
        }
        onError(message)
    }

    override fun onResults(results: Bundle?) {
        finish()
        val text = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (text.isBlank()) onError("I did not catch that.") else onResult(text)
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val text = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
        if (text.isNotBlank()) onPartial(text)
    }
}

/** Text-to-speech with a rate the user controls and honest failure reporting. */
class Speaker(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private var rate = 1.0f

    var onSpeakingChanged: (Boolean) -> Unit = {}

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setSpeechRate(rate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { onSpeakingChanged(true) }
                    override fun onDone(utteranceId: String?) { onSpeakingChanged(false) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { onSpeakingChanged(false) }
                })
                pending?.let { speak(it) }
                pending = null
            }
        }
    }

    fun setRate(value: Float) {
        rate = value.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(rate)
    }

    fun speak(text: String, languageSetting: String = LANG_AUTO, append: Boolean = false) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val engine = tts
        if (engine == null || !ready) {
            pending = clean
            init()
            return
        }
        val locale = when (languageSetting) {
            LANG_TA -> Locale("ta", "IN")
            LANG_EN -> Locale("en", "IN")
            else -> Locale.getDefault()
        }
        val available = engine.isLanguageAvailable(locale)
        if (available >= TextToSpeech.LANG_AVAILABLE) engine.language = locale
        val mode = if (append) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
        engine.speak(clean.take(3800), mode, null, "gojo-utt-" + System.nanoTime())
    }

    fun stop() {
        runCatching { tts?.stop() }
        onSpeakingChanged(false)
    }

    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}
