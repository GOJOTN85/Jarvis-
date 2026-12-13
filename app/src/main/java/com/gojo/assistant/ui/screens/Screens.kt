package com.gojo.assistant.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gojo.assistant.command.ContentKind
import com.gojo.assistant.core.LANG_AUTO
import com.gojo.assistant.core.LANG_EN
import com.gojo.assistant.core.LANG_TA
import com.gojo.assistant.command.TimeParser
import com.gojo.assistant.ui.UiState
import com.gojo.assistant.ui.components.EmptyHint
import com.gojo.assistant.ui.components.GlassCard
import com.gojo.assistant.ui.components.QuickChip
import com.gojo.assistant.ui.components.SectionLabel
import com.gojo.assistant.ui.components.StatusChip
import com.gojo.assistant.ui.humanName
import com.gojo.assistant.ui.theme.GojoBg
import com.gojo.assistant.ui.theme.GojoBlue
import com.gojo.assistant.ui.theme.GojoMuted
import com.gojo.assistant.ui.theme.GojoOk
import com.gojo.assistant.ui.theme.GojoSurface
import com.gojo.assistant.ui.theme.GojoText
import com.gojo.assistant.ui.theme.GojoDanger

@Composable
private fun ScreenColumn(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(GojoBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

// ---------------------------------------------------------------- memory
@Composable
fun MemoryScreen(
    state: UiState,
    onAdd: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onClear: () -> Unit,
    onCancelReminder: (Long) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    ScreenColumn {
        Text("Memory", color = GojoText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Only what you explicitly ask GOJO to remember is stored, on this phone, in Room.", color = GojoMuted, fontSize = 12.sp)

        GlassCard {
            SectionLabel("Add a note")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. my gym is closed on Sundays", color = GojoMuted, fontSize = 13.sp) },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onAdd(draft)
                            draft = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GojoBlue),
                ) { Text("Remember") }
                OutlinedButton(onClick = onClear) { Text("Forget everything", color = GojoDanger) }
            }
        }

        GlassCard {
            SectionLabel("Saved (${state.memories.size})")
            Spacer(Modifier.height(6.dp))
            if (state.memories.isEmpty()) {
                EmptyHint("Nothing saved yet. Say \"remember …\" or add a note above.")
            } else {
                state.memories.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.text, color = GojoText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onDelete(item.id) }) { Text("Delete", color = GojoMuted, fontSize = 11.sp) }
                    }
                }
            }
        }

        GlassCard {
            SectionLabel("Reminders (${state.reminders.size})")
            Spacer(Modifier.height(6.dp))
            if (state.reminders.isEmpty()) {
                EmptyHint("No reminders. Try \"remind me to study at 7 pm\".")
            } else {
                state.reminders.forEach { reminder ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(reminder.title, color = if (reminder.done) GojoMuted else GojoText, fontSize = 13.sp)
                            Text(
                                TimeParser.format(reminder.triggerAt) + if (reminder.repeatDaily) " · daily" else "",
                                color = GojoMuted,
                                fontSize = 11.sp,
                            )
                        }
                        if (!reminder.done) {
                            TextButton(onClick = { onCancelReminder(reminder.id) }) {
                                Text("Cancel", color = GojoMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- studio
@Composable
fun StudioScreen(
    state: UiState,
    onGenerate: (ContentKind, String) -> Unit,
    onDeleteDraft: (Long) -> Unit,
) {
    var topic by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ContentKind.CAPTION) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    ScreenColumn {
        Text("Content studio", color = GojoText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Drafts are generated by the AI, saved locally, and never posted for you.", color = GojoMuted, fontSize = 12.sp)

        GlassCard {
            SectionLabel("What do you need")
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ContentKind.entries.forEach { entry ->
                    QuickChip(
                        text = entry.humanName().replaceFirstChar { it.uppercase() },
                        onClick = { kind = entry },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Selected: ${kind.humanName()}", color = GojoOk, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Topic, e.g. filter coffee reel", color = GojoMuted, fontSize = 13.sp) },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onGenerate(kind, topic) },
                colors = ButtonDefaults.buttonColors(containerColor = GojoBlue),
            ) { Text("Generate") }
        }

        GlassCard {
            SectionLabel("Drafts (${state.drafts.size})")
            Spacer(Modifier.height(6.dp))
            if (state.drafts.isEmpty()) {
                EmptyHint("No drafts yet. Generate a caption and it lands here.")
            } else {
                state.drafts.forEach { draft ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(
                            "${draft.kind.lowercase()} · ${draft.title}",
                            color = GojoMuted,
                            fontSize = 11.sp,
                        )
                        Text(draft.body, color = GojoText, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        Row {
                            TextButton(onClick = { clipboard.setText(AnnotatedString(draft.body)) }) {
                                Text("Copy", color = GojoBlue, fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, draft.body)
                                }
                                runCatching { context.startActivity(Intent.createChooser(send, "Share draft")) }
                            }) { Text("Share", color = GojoBlue, fontSize = 11.sp) }
                            TextButton(onClick = { onDeleteDraft(draft.id) }) {
                                Text("Delete", color = GojoMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- device
@Composable
fun DeviceScreen(
    state: UiState,
    onToggleBubble: () -> Unit,
    onToggleWake: () -> Unit,
    onCaptureScreen: () -> Unit,
    onStopSharing: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
) {
    val context = LocalContext.current
    val device = state.device

    ScreenColumn {
        Text("Device", color = GojoText, fontSize = 24.sp, fontWeight = FontWeight.Bold)

        GlassCard {
            SectionLabel("Status")
            Spacer(Modifier.height(8.dp))
            Text(device?.model ?: "Unknown device", color = GojoText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(device?.androidVersion ?: "", color = GojoMuted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip("Battery ${device?.batteryPercent ?: -1}%", (device?.batteryPercent ?: 0) > 15)
                StatusChip(if (device?.charging == true) "Charging" else "On battery", device?.charging == true)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(if (device?.wifi == true) "Wi-Fi" else "Mobile data", device?.online == true)
                StatusChip(if (state.cloudReady) "Cloud AI" else "Local only", state.cloudReady)
            }
        }

        GlassCard {
            SectionLabel("Permissions")
            Spacer(Modifier.height(8.dp))
            state.permissions.forEach { (name, granted) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = GojoText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    StatusChip(if (granted) "granted" else "off", granted)
                    Spacer(Modifier.width(8.dp))
                    if (!granted) {
                        TextButton(onClick = {
                            when (name) {
                                "Microphone" -> onRequestMic()
                                "Notifications" -> onRequestNotifications()
                                "Accessibility" -> onOpenAccessibility()
                                "Overlay" -> onOpenOverlay()
                                else -> runCatching {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                }
                            }
                        }) { Text("Enable", color = GojoBlue, fontSize = 11.sp) }
                    }
                }
            }
        }

        GlassCard {
            SectionLabel("Assistive services")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Floating bubble", color = GojoText, fontSize = 14.sp)
                    Text("Tap to talk from any app", color = GojoMuted, fontSize = 11.sp)
                }
                Switch(checked = state.bubbleOn, onCheckedChange = { onToggleBubble() })
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Wake word", color = GojoText, fontSize = 14.sp)
                    Text("Shows a mic notification while on", color = GojoMuted, fontSize = 11.sp)
                }
                Switch(checked = state.wakeOn, onCheckedChange = { onToggleWake() })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Screen reading", color = GojoText, fontSize = 14.sp)
                    Text(
                        if (state.capturing) "Sharing is on — tap stop" else "OCR a screenshot you approve",
                        color = GojoMuted,
                        fontSize = 11.sp,
                    )
                }
                if (state.capturing) {
                    TextButton(onClick = onStopSharing) { Text("Stop", color = GojoDanger, fontSize = 12.sp) }
                } else {
                    TextButton(onClick = onCaptureScreen) { Text("Start", color = GojoBlue, fontSize = 12.sp) }
                }
            }
        }

        GlassCard {
            SectionLabel("Shortcuts")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS,
                    "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
                    "Sound" to Settings.ACTION_SOUND_SETTINGS,
                    "Display" to Settings.ACTION_DISPLAY_SETTINGS,
                    "Apps" to Settings.ACTION_APPLICATION_SETTINGS,
                ).forEach { (label, action) ->
                    QuickChip(label) {
                        runCatching { context.startActivity(Intent(action)) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings
@Composable
fun SettingsScreen(
    state: UiState,
    onTestKey: () -> Unit,
    onCloudVision: (Boolean) -> Unit,
    onRememberObservations: (Boolean) -> Unit,
    onSaveCredentials: (String, String) -> Unit,
    onLanguage: (String) -> Unit,
    onRate: (Float) -> Unit,
    onTts: (Boolean) -> Unit,
    onOffline: (Boolean) -> Unit,
    onConfirmSensitive: (Boolean) -> Unit,
    onWakeWord: (String) -> Unit,
    onClearChat: () -> Unit,
) {
    val context = LocalContext.current
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("gemini-2.0-flash") }

    ScreenColumn {
        Text("Settings", color = GojoText, fontSize = 24.sp, fontWeight = FontWeight.Bold)

        GlassCard {
            SectionLabel("AI provider")
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.cloudReady) "Gemini key configured (Keystore encrypted)" else "No key yet — GOJO runs local commands only",
                color = if (state.cloudReady) GojoOk else GojoMuted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Gemini API key", color = GojoMuted, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Model", color = GojoMuted, fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveCredentials(key, model) },
                    colors = ButtonDefaults.buttonColors(containerColor = GojoBlue),
                ) { Text("Save") }
                OutlinedButton(onClick = {
                    key = ""
                    onSaveCredentials("", model)
                }) { Text("Remove key", color = GojoDanger) }
                OutlinedButton(onClick = onTestKey) { Text("Test key", color = GojoOk) }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Get a key at ai.google.dev. It is stored in Keystore-backed encrypted preferences, never in code or git. If you ever pasted a key in chat or a repo, rotate it.",
                color = GojoMuted,
                fontSize = 10.sp,
            )
        }

        GlassCard {
            SectionLabel("Privacy")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Camera vision", color = GojoText, fontSize = 14.sp)
                    Text("Sends a photo to Gemini when you ask about what you see", color = GojoMuted, fontSize = 11.sp)
                }
                Switch(checked = state.settings.cloudVision, onCheckedChange = onCloudVision)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Remember what I notice", color = GojoText, fontSize = 14.sp)
                    Text("Keeps a local log so GOJO can recall it later", color = GojoMuted, fontSize = 11.sp)
                }
                Switch(checked = state.settings.rememberObservations, onCheckedChange = onRememberObservations)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Everything else — chat, memory, faces, reminders — stays in this phone's app storage. " +
                    "Faces and the observation log are deletable from the Vision tab.",
                color = GojoMuted,
                fontSize = 10.sp,
            )
        }

        GlassCard {
            SectionLabel("Voice & language")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(LANG_AUTO to "Auto", LANG_EN to "English", LANG_TA to "Tamil").forEach { (code, label) ->
                    QuickChip((if (state.settings.language == code) "✓ " else "") + label) { onLanguage(code) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Speak replies", color = GojoText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = state.settings.ttsEnabled, onCheckedChange = onTts)
            }
            Spacer(Modifier.height(4.dp))
            Text("Speech rate", color = GojoMuted, fontSize = 11.sp)
            Slider(value = state.settings.speechRate, onValueChange = onRate, valueRange = 0.5f..2.0f)
        }

        GlassCard {
            SectionLabel("Behaviour")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Offline mode", color = GojoText, fontSize = 14.sp)
                    Text("Never call the cloud, even with a key", color = GojoMuted, fontSize = 11.sp)
                }
                Switch(checked = state.settings.offlineOnly, onCheckedChange = onOffline)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Confirm sensitive actions", color = GojoText, fontSize = 14.sp)
                    Text("Tap, type and delete ask first", color = GojoMuted, fontSize = 11.sp)
                }
                Switch(checked = state.settings.confirmSensitive, onCheckedChange = onConfirmSensitive)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.settings.wakeWord,
                onValueChange = onWakeWord,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Wake word", color = GojoMuted, fontSize = 11.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }

        GlassCard {
            SectionLabel("Data")
            Spacer(Modifier.height(6.dp))
            Text("Conversation history lives in a local Room database. Clearing it cannot be undone.", color = GojoMuted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onClearChat) { Text("Clear chat history", color = GojoDanger) }
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://ai.google.dev/gemini-api/docs"))
                        )
                    }
                }) { Text("Gemini docs", color = GojoBlue) }
            }
        }

        GlassCard {
            SectionLabel("About")
            Spacer(Modifier.height(6.dp))
            Text("GOJO 2.0 — native Android assistant", color = GojoText, fontSize = 14.sp)
            Text(
                "Kotlin + Jetpack Compose. No analytics, no telemetry, no ads. " +
                    "Audio is handled by the device speech service; text goes to Gemini only when you send it with a key configured.",
                color = GojoMuted,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
