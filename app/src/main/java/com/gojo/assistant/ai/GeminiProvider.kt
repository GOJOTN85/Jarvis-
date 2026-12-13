package com.gojo.assistant.ai

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Gemini over the REST streaming endpoint (SSE). Streaming means the UI can start
 * speaking the answer while the rest is still arriving, and cancellation simply
 * closes the call.
 */
class GeminiProvider(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
) : AiProvider {

    override val id: String = "gemini"

    override fun stream(
        apiKey: String,
        model: String,
        system: String,
        history: List<Turn>,
        prompt: String,
    ): Flow<AiEvent> = flow {
        if (apiKey.isBlank()) {
            emit(AiEvent.Failed("No Gemini API key configured. Add one in Settings.", false))
            return@flow
        }
        val request = Request.Builder()
            .url("$baseUrl/models/${model}:streamGenerateContent?alt=sse&key=$apiKey")
            .post(buildRequestBody(system, history, prompt).toRequestBody(JSON))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null) {
                    val detail = body?.string()?.let(::errorMessage) ?: "HTTP ${response.code}"
                    emit(AiEvent.Failed(detail, retryable = response.code >= 500 || response.code == 429))
                    return@flow
                }
                val source = body.source()
                val full = StringBuilder()
                while (!source.exhausted()) {
                    if (!currentCoroutineContext().isActive) return@flow
                    val line = source.readUtf8Line() ?: break
                    val text = parseSseLine(line)
                    if (text.isNotEmpty()) {
                        full.append(text)
                        emit(AiEvent.Delta(text))
                    }
                }
                emit(AiEvent.Done(full.toString()))
            }
        } catch (io: IOException) {
            emit(AiEvent.Failed(friendlyError(io), retryable = true))
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Multimodal one-shot: send JPEG frames plus a question, get text back.
     * Used by camera vision and screen OCR follow-ups. Never called without the
     * user's `cloudVision` consent.
     */
    suspend fun vision(
        apiKey: String,
        model: String,
        system: String,
        prompt: String,
        frames: List<ByteArray>,
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "No Gemini API key configured."
        val encoded = frames.map { java.util.Base64.getEncoder().encodeToString(it) }
        val request = Request.Builder()
            .url("$baseUrl/models/${model}:generateContent?key=$apiKey")
            .post(buildVisionBody(system, prompt, encoded).toRequestBody(JSON))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) return@withContext errorMessage(body)
                parseResponseText(body).ifBlank { "I could not read anything useful there." }
            }
        } catch (io: IOException) {
            friendlyError(io)
        }
    }

    /** Pure helpers kept separate so they can be unit tested on the JVM. */
    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun buildRequestBody(system: String, history: List<Turn>, prompt: String): String {
            val contents = JSONArray()
            history.takeLast(20).forEach { turn ->
                contents.put(
                    JSONObject()
                        .put("role", if (turn.role == Turn.MODEL) "model" else "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                )
            }
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            )
            return JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", contents)
                .put("generationConfig", JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1024))
                .toString()
        }

        fun buildVisionBody(system: String, prompt: String, imagesBase64: List<String>): String {
            val parts = JSONArray()
            imagesBase64.forEach { encoded ->
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().put("mime_type", "image/jpeg").put("data", encoded),
                    )
                )
            }
            parts.put(JSONObject().put("text", prompt))
            return JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", JSONObject().put("temperature", 0.6).put("maxOutputTokens", 700))
                .toString()
        }

        /** Joins every text part of a non-streaming generateContent response. */
        fun parseResponseText(raw: String): String = runCatching {
            val candidates = JSONObject(raw).optJSONArray("candidates") ?: return ""
            val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
            val out = StringBuilder()
            for (i in 0 until parts.length()) out.append(parts.optJSONObject(i)?.optString("text").orEmpty())
            out.toString().trim()
        }.getOrDefault("")

        /** Returns the incremental text carried by one SSE line ("" when it carries none). */
        fun parseSseLine(line: String): String {
            if (!line.startsWith("data:")) return ""
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") return ""
            return runCatching {
                val candidates = JSONObject(payload).optJSONArray("candidates") ?: return ""
                val parts = candidates.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: return ""
                val builder = StringBuilder()
                for (i in 0 until parts.length()) {
                    builder.append(parts.optJSONObject(i)?.optString("text").orEmpty())
                }
                builder.toString()
            }.getOrDefault("")
        }

        fun errorMessage(raw: String): String = runCatching {
            JSONObject(raw).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "Request failed"
        }.getOrDefault("Request failed")

        fun friendlyError(error: Throwable): String = when (error) {
            is java.net.UnknownHostException -> "No internet connection."
            is java.net.SocketTimeoutException -> "Gemini took too long to answer. Try again."
            else -> error.message ?: "Network error."
        }
    }
}
