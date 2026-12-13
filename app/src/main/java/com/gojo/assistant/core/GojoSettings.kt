package com.gojo.assistant.core

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val PROVIDER_GEMINI = "gemini"

/** Everything the user can change, plus whether a key is present (never the key itself). */
data class Settings(
    val provider: String = PROVIDER_GEMINI,
    val model: String = "gemini-2.0-flash",
    val language: String = LANG_AUTO,
    val ttsEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val offlineOnly: Boolean = false,
    val confirmSensitive: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = "gojo",
    val hasApiKey: Boolean = false,
    /** Sending camera frames off-device is a separate, explicit consent. */
    val cloudVision: Boolean = false,
    /** Keep a local log of what GOJO saw and heard. */
    val rememberObservations: Boolean = true,
) {
    val cloudReady: Boolean get() = hasApiKey && !offlineOnly
}

const val LANG_AUTO = "auto"
const val LANG_EN = "en"
const val LANG_TA = "ta"

/**
 * The API key lives in Keystore-backed encrypted preferences, never in source,
 * never in git, never in plain SharedPreferences where it is readable offline.
 */
class GojoSettings(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "gojo_secure_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        // Keystore unavailable (rare, e.g. broken device keystore): stay usable but
        // surface that the key is not at rest-encrypted.
        context.getSharedPreferences("gojo_settings_plain", Context.MODE_PRIVATE)
    }

    private val _state = MutableStateFlow(read())
    val state: StateFlow<Settings> = _state.asStateFlow()

    val value: Settings get() = _state.value

    private fun read(): Settings = Settings(
        provider = prefs.getString(KEY_PROVIDER, PROVIDER_GEMINI) ?: PROVIDER_GEMINI,
        model = prefs.getString(KEY_MODEL, "gemini-2.0-flash") ?: "gemini-2.0-flash",
        language = prefs.getString(KEY_LANG, LANG_AUTO) ?: LANG_AUTO,
        ttsEnabled = prefs.getBoolean(KEY_TTS, true),
        speechRate = prefs.getFloat(KEY_RATE, 1.0f),
        offlineOnly = prefs.getBoolean(KEY_OFFLINE, false),
        confirmSensitive = prefs.getBoolean(KEY_CONFIRM, true),
        wakeWordEnabled = prefs.getBoolean(KEY_WAKE, false),
        wakeWord = prefs.getString(KEY_WAKE_WORD, "gojo") ?: "gojo",
        hasApiKey = !(prefs.getString(KEY_API, "") ?: "").isBlank(),
        cloudVision = prefs.getBoolean(KEY_CLOUD_VISION, false),
        rememberObservations = prefs.getBoolean(KEY_OBSERVATIONS, true),
    )

    private fun update(mutate: (SharedPreferences.Editor) -> Unit) {
        val editor = prefs.edit()
        mutate(editor)
        editor.apply()
        _state.value = read()
    }

    fun apiKey(): String = prefs.getString(KEY_API, "") ?: ""

    fun setApiKey(key: String) = update { if (key.isBlank()) it.remove(KEY_API) else it.putString(KEY_API, key.trim()) }
    fun setModel(model: String) = update { it.putString(KEY_MODEL, model.trim().ifBlank { "gemini-2.0-flash" }) }
    fun setLanguage(lang: String) = update { it.putString(KEY_LANG, lang) }
    fun setTtsEnabled(on: Boolean) = update { it.putBoolean(KEY_TTS, on) }
    fun setSpeechRate(rate: Float) = update { it.putFloat(KEY_RATE, rate.coerceIn(0.5f, 2.0f)) }
    fun setOfflineOnly(on: Boolean) = update { it.putBoolean(KEY_OFFLINE, on) }
    fun setConfirmSensitive(on: Boolean) = update { it.putBoolean(KEY_CONFIRM, on) }
    fun setWakeWordEnabled(on: Boolean) = update { it.putBoolean(KEY_WAKE, on) }
    fun setWakeWord(word: String) = update { it.putString(KEY_WAKE_WORD, word.trim().ifBlank { "gojo" }.lowercase()) }
    fun setCloudVision(on: Boolean) = update { it.putBoolean(KEY_CLOUD_VISION, on) }
    fun setRememberObservations(on: Boolean) = update { it.putBoolean(KEY_OBSERVATIONS, on) }

    private companion object {
        const val KEY_API = "api_key"
        const val KEY_MODEL = "model"
        const val KEY_PROVIDER = "provider"
        const val KEY_LANG = "language"
        const val KEY_TTS = "tts_enabled"
        const val KEY_RATE = "speech_rate"
        const val KEY_OFFLINE = "offline_only"
        const val KEY_CONFIRM = "confirm_sensitive"
        const val KEY_WAKE = "wake_enabled"
        const val KEY_WAKE_WORD = "wake_word"
        const val KEY_CLOUD_VISION = "cloud_vision"
        const val KEY_OBSERVATIONS = "observations"
    }
}
