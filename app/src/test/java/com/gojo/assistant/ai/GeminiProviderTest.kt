package com.gojo.assistant.ai

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiProviderTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun requestBodyCarriesSystemPromptHistoryAndPrompt() {
        val body = GeminiProvider.buildRequestBody(
            "you are gojo",
            listOf(Turn(Turn.USER, "hi"), Turn(Turn.MODEL, "hello")),
            "what is the battery",
        )
        assertTrue(body.contains("systemInstruction"))
        assertTrue(body.contains("you are gojo"))
        assertTrue(body.contains("what is the battery"))
        assertTrue(body.contains("\"role\":\"model\""))
    }

    @Test
    fun sseLineExtraction() {
        val line = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hel\"}]}}]}"
        assertEquals("Hel", GeminiProvider.parseSseLine(line))
        assertEquals("", GeminiProvider.parseSseLine("event: ping"))
        assertEquals("", GeminiProvider.parseSseLine("data: [DONE]"))
        assertEquals("", GeminiProvider.parseSseLine("data: not-json"))
    }

    @Test
    fun errorMessageIsPulledOutOfJson() {
        val raw = "{\"error\":{\"code\":400,\"message\":\"API key not valid\"}}"
        assertEquals("API key not valid", GeminiProvider.errorMessage(raw))
    }

    @Test
    fun visionBodyCarriesImagesSystemAndPrompt() {
        val body = GeminiProvider.buildVisionBody("you are gojo", "what do you see?", listOf("QUJD", "REVG"))
        assertTrue(body.contains("inline_data"))
        assertTrue(body.contains("\"mime_type\":\"image/jpeg\""))
        assertTrue(body.contains("QUJD"))
        assertTrue(body.contains("REVG"))
        assertTrue(body.contains("you are gojo"))
        assertTrue(body.contains("what do you see?"))
        // the question must come after the images so reference order is unambiguous
        assertTrue(body.indexOf("QUJD") < body.indexOf("what do you see?"))
    }

    @Test
    fun visionResponseTextJoinsEveryPart() {
        val raw = """{"candidates":[{"content":{"parts":[{"text":"A red cup"},{"text":" on a desk."}]}}]}"""
        assertEquals("A red cup on a desk.", GeminiProvider.parseResponseText(raw))
        assertEquals("", GeminiProvider.parseResponseText("{\"error\":{\"message\":\"nope\"}}"))
    }

    @Test
    fun visionRequestIsActuallySentToGenerateContent() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"candidates":[{"content":{"parts":[{"text":"a keyboard"}]}}]}""")
        )
        val provider = GeminiProvider(
            client = OkHttpClient(),
            baseUrl = server.url("/v1beta").toString().trimEnd('/'),
        )
        val answer = provider.vision("key", "gemini-2.0-flash", "sys", "what is this?", listOf(byteArrayOf(1, 2, 3)))
        assertEquals("a keyboard", answer)
        val recorded = server.takeRequest()
        assertTrue(recorded.path!!.contains(":generateContent"))
        assertTrue(recorded.body.readUtf8().contains("inline_data"))
    }

    @Test
    fun visionWithoutKeyDoesNotHitTheNetwork() = runTest {
        val provider = GeminiProvider(client = OkHttpClient(), baseUrl = server.url("/v1beta").toString().trimEnd('/'))
        val answer = provider.vision("", "m", "sys", "hi", listOf(byteArrayOf(1)))
        assertTrue(answer.contains("No Gemini API key"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun streamsDeltasAndCompletes() = runTest {
        val sse = """
            data: {"candidates":[{"content":{"parts":[{"text":"Hello"}]}}]}

            data: {"candidates":[{"content":{"parts":[{"text":" there"}]}}]}

        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(sse))

        val provider = GeminiProvider(
            client = OkHttpClient(),
            baseUrl = server.url("/v1beta").toString().trimEnd('/'),
        )
        val events = provider.stream("key", "gemini-2.0-flash", "sys", emptyList(), "hi").toList()

        val deltas = events.filterIsInstance<AiEvent.Delta>().map { it.text }
        assertEquals(listOf("Hello", " there"), deltas)
        val done = events.filterIsInstance<AiEvent.Done>().firstOrNull()
        assertEquals("Hello there", done?.full)
        assertTrue(events.none { it is AiEvent.Failed })
    }

    @Test
    fun http429FailsWithRetryableError() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(429)
                .setBody("{\"error\":{\"message\":\"Quota exceeded\"}}")
        )
        val provider = GeminiProvider(
            client = OkHttpClient(),
            baseUrl = server.url("/v1beta").toString().trimEnd('/'),
        )
        val events = provider.stream("key", "m", "sys", emptyList(), "hi").toList()
        val failed = events.filterIsInstance<AiEvent.Failed>().firstOrNull()
        assertEquals("Quota exceeded", failed?.message)
        assertEquals(true, failed?.retryable)
    }

    @Test
    fun missingKeyFailsFast() = runTest {
        val provider = GeminiProvider(client = OkHttpClient(), baseUrl = "http://127.0.0.1:1")
        val events = provider.stream("", "m", "sys", emptyList(), "hi").toList()
        assertTrue(events.first() is AiEvent.Failed)
        assertEquals(0, server.requestCount)
    }
}
