package com.gojo.assistant.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gojo.assistant.data.ChatMessage
import com.gojo.assistant.ui.UiState
import com.gojo.assistant.ui.components.EmptyHint
import com.gojo.assistant.ui.components.GojoCore
import com.gojo.assistant.ui.components.MicButton
import com.gojo.assistant.ui.components.QuickChip
import com.gojo.assistant.ui.components.StatusChip
import com.gojo.assistant.ui.components.Waveform
import com.gojo.assistant.ui.theme.GojoBlue
import com.gojo.assistant.ui.theme.GojoBg
import com.gojo.assistant.ui.theme.GojoMuted
import com.gojo.assistant.ui.theme.GojoSurface
import com.gojo.assistant.ui.theme.GojoText

@Composable
fun HomeScreen(
    state: UiState,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onStopSpeaking: () -> Unit,
    onQuick: (String) -> Unit,
    onSummarise: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    Column(
        Modifier
            .fillMaxSize()
            .background(GojoBg)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GojoCore(
                modifier = Modifier.size(62.dp),
                listening = state.listening,
                thinking = state.thinking,
                speaking = state.speaking,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("GOJO", color = GojoText, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                Text(statusText(state), color = GojoMuted, fontSize = 12.sp)
            }
            StatusChip(if (state.cloudReady) "AI ONLINE" else "LOCAL", state.cloudReady)
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.messages.isEmpty() && state.partialText.isBlank()) {
                item {
                    EmptyHint(
                        "Tap the mic and try \"open youtube\" or \"battery evlo\".\n" +
                            "Add a Gemini key in Settings for real conversation."
                    )
                }
            }
            items(state.messages, key = { it.id }) { message -> MessageBubble(message) }
            if (state.partialText.isNotBlank()) {
                item { MessageBubble(ChatMessage(role = "assistant", text = state.partialText)) }
            }
            if (state.thinking && state.partialText.isBlank()) {
                item { ThinkingBubble() }
            }
        }

        LaunchedEffect(state.messages.size, state.partialText.length, state.thinking) {
            val count = listState.layoutInfo.totalItemsCount
            if (count > 0) listState.animateScrollToItem(count - 1)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickChip("Battery") { onQuick("battery evlo") }
            QuickChip("Torch") { onQuick("torch on") }
            QuickChip("Wi-Fi settings") { onQuick("open wifi settings") }
            QuickChip("Read screen") { onQuick("read the screen") }
            QuickChip("Reminders") { onQuick("show my reminders") }
            QuickChip("Summarise screen") { onSummarise() }
        }

        if (state.listening) {
            Waveform(level = 0.7f, active = true, modifier = Modifier.fillMaxWidth())
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            MicButton(listening = state.listening) { onMic() }
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask GOJO…", color = GojoMuted, fontSize = 14.sp) },
                maxLines = 3,
                shape = RoundedCornerShape(20.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = GojoSurface,
                    unfocusedContainerColor = GojoSurface,
                    focusedIndicatorColor = GojoBlue,
                    unfocusedIndicatorColor = GojoBlue.copy(alpha = 0.25f),
                    focusedTextColor = GojoText,
                    unfocusedTextColor = GojoText,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(GojoBlue)
                    .clickable {
                        if (draft.isNotBlank()) {
                            onSend(draft)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("↑", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (state.speaking) {
            TextButton(onClick = onStopSpeaking) { Text("Stop speaking", color = GojoMuted, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun statusText(state: UiState): String = when {
    state.listening -> "Listening…"
    state.thinking -> "Thinking…"
    state.speaking -> "Speaking"
    else -> state.statusLine
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isUser) GojoBlue.copy(alpha = 0.85f) else GojoSurface,
            border = if (isUser) null else BorderStroke(1.dp, GojoBlue.copy(alpha = 0.18f)),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Text(
                text = message.text,
                color = if (isUser) Color.White else GojoText,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun ThinkingBubble() {
    Row {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GojoSurface,
            border = BorderStroke(1.dp, GojoBlue.copy(alpha = 0.18f)),
        ) {
            Text(
                "GOJO is thinking…",
                color = GojoMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
