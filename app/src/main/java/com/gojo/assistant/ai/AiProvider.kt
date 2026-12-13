package com.gojo.assistant.ai

import kotlinx.coroutines.flow.Flow

/** A single turn of conversation, provider-neutral. */
data class Turn(val role: String, val text: String) {
    companion object {
        const val USER = "user"
        const val MODEL = "model"
    }
}

sealed interface AiEvent {
    data class Delta(val text: String) : AiEvent
    data class Done(val full: String) : AiEvent
    data class Failed(val message: String, val retryable: Boolean) : AiEvent
}

/**
 * Providers are pluggable: add another implementation and register it in
 * [com.gojo.assistant.core.PROVIDER_GEMINI]'s place. Nothing in the app calls Gemini
 * directly.
 */
interface AiProvider {
    val id: String
    fun stream(
        apiKey: String,
        model: String,
        system: String,
        history: List<Turn>,
        prompt: String,
    ): Flow<AiEvent>
}
