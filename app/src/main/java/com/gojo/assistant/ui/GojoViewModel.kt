package com.gojo.assistant.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gojo.assistant.GojoApp
import com.gojo.assistant.ai.AiEvent
import com.gojo.assistant.ai.Turn
import com.gojo.assistant.command.Command
import com.gojo.assistant.command.CommandParser
import com.gojo.assistant.command.ContentKind
import com.gojo.assistant.data.ChatMessage
import com.gojo.assistant.data.ContentDraft
import com.gojo.assistant.data.MemoryItem
import com.gojo.assistant.data.Reminder
import com.gojo.assistant.core.DeviceProbe
import com.gojo.assistant.core.DeviceSnapshot
import com.gojo.assistant.core.LANG_EN
import com.gojo.assistant.core.Settings
import com.gojo.assistant.core.LANG_TA
import com.gojo.assistant.overlay.FloatingAssistantService
import com.gojo.assistant.screen.ScreenCaptureService
import com.gojo.assistant.screen.ScreenTextBus
import com.gojo.assistant.voice.Speaker
import com.gojo.assistant.voice.VoiceListener
import com.gojo.assistant.voice.WakeWordService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val messages: List<ChatMessage> = emptyList(),
    val partialText: String = "",
    val listening: Boolean = false,
    val thinking: Boolean = false,
    val speaking: Boolean = false,
    val statusLine: String = "Ready",
    val online: Boolean = false,
    val cloudReady: Boolean = false,
    val device: DeviceSnapshot? = null,
    val memories: List<MemoryItem> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val drafts: List<ContentDraft> = emptyList(),
    val permissions: List<Pair<String, Boolean>> = emptyList(),
    val pendingConfirmation: Command? = null,
    val lastScreenText: String = "",
    val capturing: Boolean = false,
    val bubbleOn: Boolean = false,
    val wakeOn: Boolean = false,
    val notice: String? = null,
    val settings: Settings = Settings(),
)

class GojoViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as GojoApp).container
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val speaker = Speaker(app)
    private var aiJob: Job? = null

    private val voice = VoiceListener(
        context = app,
        onPartial = { text -> _state.update { it.copy(partialText = text) } },
        onResult = { text ->
            _state.update { it.copy(partialText = "") }
            submit(text)
        },
        onError = { message -> _state.update { it.copy(statusLine = message, listening = false) } },
        onListeningChanged = { listening -> _state.update { it.copy(listening = listening) } },
    )

    init {
        speaker.init()
        speaker.setRate(container.settings.value.speechRate)
        speaker.onSpeakingChanged = { speaking -> _state.update { it.copy(speaking = speaking) } }

        viewModelScope.launch {
            container.db.messageDao().all().collect { messages -> _state.update { it.copy(messages = messages) } }
        }
        viewModelScope.launch {
            container.db.memoryDao().all().collect { items -> _state.update { it.copy(memories = items) } }
        }
        viewModelScope.launch {
            container.db.reminderDao().all().collect { items -> _state.update { it.copy(reminders = items) } }
        }
        viewModelScope.launch {
            container.db.draftDao().all().collect { items -> _state.update { it.copy(drafts = items) } }
        }
        viewModelScope.launch {
            container.settings.state.collect { settings ->
                _state.update { it.copy(cloudReady = settings.cloudReady, settings = settings) }
                speaker.setRate(settings.speechRate)
            }
        }
        refreshDevice()
    }

    // ------------------------------------------------------------- input
    fun submit(raw: String) {
        val text = raw.trim()
        if (text.isBlank()) return
        speaker.stop()
        viewModelScope.launch {
            container.db.messageDao().insert(ChatMessage(role = "user", text = text))
            val command = CommandParser.parse(text)
            when (command) {
                is Command.Chat -> askAi(command.text)
                is Command.CreateContent -> generateContent(command.kind, command.topic)
                else -> if (command.needsConfirmation && container.settings.value.confirmSensitive) {
                    _state.update { it.copy(pendingConfirmation = command, statusLine = "Waiting for confirmation") }
                } else {
                    runCommand(command)
                }
            }
        }
    }

    private suspend fun runCommand(command: Command) {
        _state.update { it.copy(thinking = true, statusLine = command.label) }
        val result = container.executor.execute(command)
        container.db.messageDao().insert(ChatMessage(role = "assistant", text = result.message))
        _state.update {
            it.copy(
                thinking = false,
                statusLine = when {
                    result.needsPermission != null -> "${result.needsPermission.name.lowercase()} permission needed"
                    result.ok -> "Done"
                    else -> "Could not do that"
                },
            )
        }
        if (container.settings.value.ttsEnabled) speaker.speak(result.speakable, container.settings.value.language)
    }

    fun confirmPending() {
        val command = _state.value.pendingConfirmation ?: return
        _state.update { it.copy(pendingConfirmation = null) }
        viewModelScope.launch { runCommand(command) }
    }

    fun cancelPending() {
        _state.update { it.copy(pendingConfirmation = null, statusLine = "Cancelled") }
    }

    // ------------------------------------------------------------- AI
    private fun askAi(prompt: String) {
        val settings = container.settings.value
        if (!settings.cloudReady) {
            viewModelScope.launch {
                container.db.messageDao().insert(
                    ChatMessage(role = "assistant", text = offlineMessage(settings.offlineOnly, settings.hasApiKey))
                )
                _state.update { it.copy(thinking = false, statusLine = "Local mode") }
            }
            return
        }
        val previous = aiJob
        previous?.cancel()
        _state.update { it.copy(thinking = true, partialText = "") }

        aiJob = viewModelScope.launch {
            val history = container.db.messageDao().latest(24).reversed()
                .map { Turn(if (it.role == "user") Turn.USER else Turn.MODEL, it.text) }
                .dropLast(1)
            val system = systemPrompt()
            val buffer = StringBuilder()
            container.ai.stream(container.settings.apiKey(), settings.model, system, history, prompt).collect { event ->
                when (event) {
                    is AiEvent.Delta -> {
                        buffer.append(event.text)
                        _state.update { it.copy(partialText = buffer.toString()) }
                    }
                    is AiEvent.Done -> {
                        val text = event.full.ifBlank { buffer.toString() }
                        if (text.isNotBlank()) {
                            container.db.messageDao().insert(ChatMessage(role = "assistant", text = text))
                            if (container.settings.value.ttsEnabled) {
                                speaker.speak(text, container.settings.value.language)
                            }
                        }
                        _state.update { it.copy(thinking = false, partialText = "", statusLine = "Ready") }
                    }
                    is AiEvent.Failed -> {
                        container.db.messageDao().insert(ChatMessage(role = "assistant", text = event.message))
                        _state.update { it.copy(thinking = false, partialText = "", statusLine = "Network issue") }
                    }
                }
            }
        }
    }

    private suspend fun systemPrompt(): String {
        val memories = container.db.memoryDao().recent(5).joinToString("; ") { it.text }
        val device = DeviceProbe.snapshot(getApplication())
        val language = when (container.settings.value.language) {
            LANG_TA -> "Reply in Tamil; if the user writes Tanglish, answer in Tanglish."
            LANG_EN -> "Reply in English."
            else -> "Reply in whatever language the user used: English, Tamil or Tanglish."
        }
        val memoryLine = if (memories.isBlank()) "" else "\nThings this user asked you to remember: $memories"
        return """
            You are GOJO, the user's personal Android assistant. Be warm, brief and concrete.
            $language
            Device actions (opening apps, torch, volume, reminders, reading the screen) are executed by the Android app itself, not by you.
            Never claim you performed an action on the device. If a request needs one, tell the user the exact phrase to say.
            Device: ${device.model}, ${device.androidVersion}, battery ${device.batteryPercent}%, ${if (device.online) "online" else "offline"}.$memoryLine
        """.trimIndent()
    }

    private fun offlineMessage(offlineOnly: Boolean, hasKey: Boolean): String = when {
        offlineOnly -> "Offline mode is on, so cloud answers are paused. Device commands, reminders, memory and notes still work."
        !hasKey -> "I have no Gemini API key yet, so I cannot think out loud. Local commands still work — add a key in Settings to unlock conversation."
        else -> "Cloud answers are unavailable right now. Local commands, reminders and memory still work."
    }

    // ------------------------------------------------------------- content studio
    fun generateContent(kind: ContentKind, topic: String) {
        val cleanTopic = topic.trim()
        viewModelScope.launch {
            container.db.messageDao().insert(
                ChatMessage(role = "user", text = "Create ${kind.humanName()} for ${cleanTopic.ifBlank { "my content" }}")
            )
            if (!container.settings.value.cloudReady) {
                container.db.messageDao().insert(
                    ChatMessage(role = "assistant", text = offlineMessage(container.settings.value.offlineOnly, container.settings.value.hasApiKey))
                )
                return@launch
            }
            _state.update { it.copy(thinking = true, partialText = "") }
            val prompt = contentPrompt(kind, cleanTopic)
            val buffer = StringBuilder()
            container.ai.stream(
                container.settings.apiKey(),
                container.settings.value.model,
                "You are a concise social media copywriter. Output only the requested content, no preamble.",
                emptyList(),
                prompt,
            ).collect { event ->
                when (event) {
                    is AiEvent.Delta -> {
                        buffer.append(event.text)
                        _state.update { it.copy(partialText = buffer.toString()) }
                    }
                    is AiEvent.Done -> {
                        val text = event.full.ifBlank { buffer.toString() }
                        if (text.isNotBlank()) {
                            container.db.draftDao().insert(
                                ContentDraft(
                                    kind = kind.name,
                                    title = cleanTopic.ifBlank { kind.humanName() }.take(60),
                                    body = text,
                                )
                            )
                            container.db.messageDao().insert(ChatMessage(role = "assistant", text = text))
                        }
                        _state.update { it.copy(thinking = false, partialText = "", statusLine = "Draft saved") }
                    }
                    is AiEvent.Failed -> {
                        container.db.messageDao().insert(ChatMessage(role = "assistant", text = event.message))
                        _state.update { it.copy(thinking = false, partialText = "", statusLine = "Network issue") }
                    }
                }
            }
        }
    }

    private fun contentPrompt(kind: ContentKind, topic: String): String {
        val tamil = container.settings.value.language == LANG_TA
        val language = if (tamil) "Write in Tamil (or Tanglish if it reads better)." else "Write in English."
        return when (kind) {
            ContentKind.CAPTION -> "Write 3 short Instagram captions about: $topic. One line each. $language"
            ContentKind.HASHTAGS -> "Write 20 relevant hashtags for: $topic. Mix broad and niche. $language"
            ContentKind.SCRIPT -> "Write a 30 second short-video script about: $topic. Hook, 3 beats, call to action. $language"
            ContentKind.REEL -> "Give 5 reel ideas about: $topic. One line each with a hook. $language"
            ContentKind.YOUTUBE_DESCRIPTION -> "Write a YouTube description with a 2-line summary, timestamps placeholder and 8 tags for: $topic"
            ContentKind.POST -> "Write one social post about: $topic with a strong first line. $language"
            ContentKind.IDEA -> "Give 8 content ideas about: $topic. One line each. $language"
            ContentKind.IMAGE_PROMPT -> "Write 3 detailed image-generation prompts for: $topic. Style, lighting, composition."
        }
    }

    // ------------------------------------------------------------- voice
    fun startListening() {
        if (!DeviceProbe.hasMic(getApplication())) {
            _state.update { it.copy(statusLine = "Microphone permission needed") }
            return
        }
        speaker.stop()
        voice.start(container.settings.value.language)
    }

    fun stopListening() = voice.stop()

    fun stopSpeaking() = speaker.stop()

    // ------------------------------------------------------------- memory
    fun addMemory(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        viewModelScope.launch { container.db.memoryDao().insert(MemoryItem(text = clean)) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { container.db.memoryDao().delete(id) }
    }

    fun clearMemory() {
        viewModelScope.launch { container.db.memoryDao().clear() }
    }

    fun deleteDraft(id: Long) {
        viewModelScope.launch { container.db.draftDao().delete(id) }
    }

    fun cancelReminder(id: Long) {
        viewModelScope.launch { container.reminders.cancel(id) }
    }

    fun clearChat() {
        viewModelScope.launch { container.db.messageDao().clear() }
    }

    // ------------------------------------------------------------- settings
    fun saveCredentials(key: String, model: String) {
        container.settings.setApiKey(key)
        container.settings.setModel(model)
        _state.update { it.copy(notice = if (key.isBlank()) "Key cleared" else "Key saved (keystore encrypted)") }
    }

    fun setLanguage(language: String) = container.settings.setLanguage(language)
    fun setSpeechRate(rate: Float) = container.settings.setSpeechRate(rate)
    fun setTtsEnabled(on: Boolean) = container.settings.setTtsEnabled(on)
    fun setOfflineOnly(on: Boolean) = container.settings.setOfflineOnly(on)
    fun setConfirmSensitive(on: Boolean) = container.settings.setConfirmSensitive(on)
    fun setWakeWord(word: String) = container.settings.setWakeWord(word)

    fun clearNotice() = _state.update { it.copy(notice = null) }

    // ------------------------------------------------------------- services
    fun toggleBubble() {
        val app = getApplication<Application>()
        if (FloatingAssistantService.running) {
            FloatingAssistantService.stop(app)
            _state.update { it.copy(bubbleOn = false) }
            return
        }
        if (!DeviceProbe.canDrawOverlays(app)) {
            _state.update { it.copy(statusLine = "Overlay permission needed") }
            return
        }
        FloatingAssistantService.start(app)
        _state.update { it.copy(bubbleOn = true) }
    }

    fun toggleWakeWord() {
        val app = getApplication<Application>()
        if (WakeWordService.running) {
            WakeWordService.stop(app)
            container.settings.setWakeWordEnabled(false)
            _state.update { it.copy(wakeOn = false) }
            return
        }
        if (!DeviceProbe.hasMic(app)) {
            _state.update { it.copy(statusLine = "Microphone permission needed") }
            return
        }
        WakeWordService.start(app)
        container.settings.setWakeWordEnabled(true)
        _state.update { it.copy(wakeOn = true, statusLine = "Listening for \"${container.settings.value.wakeWord}\"") }
    }

    fun onScreenPermissionResult(resultCode: Int, data: Intent?) {
        if (data == null) {
            _state.update { it.copy(statusLine = "Screen share cancelled") }
            return
        }
        ScreenCaptureService.start(getApplication(), resultCode, data)
        _state.update { it.copy(capturing = true, statusLine = "Reading the screen") }
    }

    fun captureScreenNow() {
        ScreenCaptureService.captureNow(getApplication())
        _state.update { it.copy(statusLine = "Capturing…") }
    }

    fun stopScreenShare() {
        ScreenCaptureService.stop(getApplication())
        _state.update { it.copy(capturing = false, lastScreenText = ScreenTextBus.lastText) }
    }

    fun summariseScreen() {
        val text = _state.value.lastScreenText.ifBlank { ScreenTextBus.lastText }
        if (text.isBlank()) {
            _state.update { it.copy(statusLine = "Nothing captured yet") }
            return
        }
        viewModelScope.launch {
            container.db.messageDao().insert(ChatMessage(role = "user", text = "Summarise my screen"))
            askAi("This is the text on my phone screen right now. Summarise it and point out anything actionable:\n\n${text.take(4000)}")
        }
    }

    fun refreshDevice() {
        val app = getApplication<Application>()
        val snapshot = DeviceProbe.snapshot(app)
        _state.update {
            it.copy(
                device = snapshot,
                online = snapshot.online,
                permissions = listOf(
                    "Microphone" to DeviceProbe.hasMic(app),
                    "Notifications" to DeviceProbe.hasNotifications(app),
                    "Overlay" to DeviceProbe.canDrawOverlays(app),
                    "Accessibility" to DeviceProbe.accessibilityEnabled(app),
                    "Exact alarms" to DeviceProbe.canScheduleExactAlarms(app),
                ),
                bubbleOn = FloatingAssistantService.running,
                wakeOn = WakeWordService.running,
                capturing = ScreenTextBus.capturing,
                lastScreenText = ScreenTextBus.lastText,
            )
        }
    }

    override fun onCleared() {
        aiJob?.cancel()
        voice.stop()
        speaker.shutdown()
        super.onCleared()
    }
}

fun ContentKind.humanName(): String = when (this) {
    ContentKind.CAPTION -> "caption"
    ContentKind.HASHTAGS -> "hashtags"
    ContentKind.SCRIPT -> "short-video script"
    ContentKind.REEL -> "reel ideas"
    ContentKind.YOUTUBE_DESCRIPTION -> "YouTube description"
    ContentKind.POST -> "post"
    ContentKind.IDEA -> "content ideas"
    ContentKind.IMAGE_PROMPT -> "image prompts"
}
