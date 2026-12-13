package com.gojo.assistant.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.gojo.assistant.ui.UiState
import com.gojo.assistant.ui.theme.GojoBg
import com.gojo.assistant.ui.theme.GojoMuted
import com.gojo.assistant.ui.theme.GojoSurface

@Composable
fun GojoRoot(
    state: UiState,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onStopSpeaking: () -> Unit,
    onQuick: (String) -> Unit,
    onSummarise: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearMemory: () -> Unit,
    onCancelReminder: (Long) -> Unit,
    onGenerate: (com.gojo.assistant.command.ContentKind, String) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onSaveCredentials: (String, String) -> Unit,
    onLanguage: (String) -> Unit,
    onRate: (Float) -> Unit,
    onTts: (Boolean) -> Unit,
    onOffline: (Boolean) -> Unit,
    onConfirmSensitive: (Boolean) -> Unit,
    onWakeWord: (String) -> Unit,
    onToggleBubble: () -> Unit,
    onToggleWake: () -> Unit,
    onCaptureScreen: () -> Unit,
    onStopSharing: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onClearChat: () -> Unit,
    hasCamera: Boolean,
    onRequestCamera: () -> Unit,
    onAskVision: (String) -> Unit,
    onWhoIsThis: () -> Unit,
    onIntroduce: (String) -> Unit,
    onDeletePerson: (Long) -> Unit,
    onClearObservations: () -> Unit,
    onRefreshVision: () -> Unit,
    onTestKey: () -> Unit,
    onCloudVision: (Boolean) -> Unit,
    onRememberObservations: (Boolean) -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Home", "Vision", "Memory", "Studio", "Device", "Settings")

    Scaffold(
        containerColor = GojoBg,
        bottomBar = {
            NavigationBar(containerColor = GojoSurface) {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = {
                            Icon(
                                imageVector = when (index) {
                                    0 -> Icons.Filled.Home
                                    1 -> Icons.Filled.Person
                                    2 -> Icons.Filled.List
                                    3 -> Icons.Filled.Star
                                    4 -> Icons.Filled.Build
                                    else -> Icons.Filled.Settings
                                },
                                contentDescription = label,
                            )
                        },
                        label = { Text(label, fontSize = 9.sp, color = GojoMuted) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(state, onSend, onMic, onStopSpeaking, onQuick, onSummarise)
                1 -> VisionScreen(
                    state = state,
                    hasCamera = hasCamera,
                    onRequestCamera = onRequestCamera,
                    onAsk = onAskVision,
                    onWhoIsThis = onWhoIsThis,
                    onIntroduce = onIntroduce,
                    onDeletePerson = onDeletePerson,
                    onClearObservations = onClearObservations,
                    onRefresh = onRefreshVision,
                )
                2 -> MemoryScreen(state, onAddMemory, onDeleteMemory, onClearMemory, onCancelReminder)
                3 -> StudioScreen(state, onGenerate, onDeleteDraft)
                4 -> DeviceScreen(
                    state = state,
                    onToggleBubble = onToggleBubble,
                    onToggleWake = onToggleWake,
                    onCaptureScreen = onCaptureScreen,
                    onStopSharing = onStopSharing,
                    onRequestMic = onRequestMic,
                    onRequestNotifications = onRequestNotifications,
                    onOpenAccessibility = onOpenAccessibility,
                    onOpenOverlay = onOpenOverlay,
                )
                else -> SettingsScreen(
                    state = state,
                    onTestKey = onTestKey,
                    onCloudVision = onCloudVision,
                    onRememberObservations = onRememberObservations,
                    onSaveCredentials = onSaveCredentials,
                    onLanguage = onLanguage,
                    onRate = onRate,
                    onTts = onTts,
                    onOffline = onOffline,
                    onConfirmSensitive = onConfirmSensitive,
                    onWakeWord = onWakeWord,
                    onClearChat = onClearChat,
                )
            }
        }
    }

    state.pendingConfirmation?.let { command ->
        AlertDialog(
            onDismissRequest = onCancel,
            title = { Text("Confirm", color = com.gojo.assistant.ui.theme.GojoText) },
            text = {
                Text(
                    "GOJO is about to ${command.label.lowercase()}. Do you want to continue?",
                    color = com.gojo.assistant.ui.theme.GojoText,
                )
            },
            confirmButton = { TextButton(onClick = onConfirm) { Text("Do it") } },
            dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
            containerColor = GojoSurface,
        )
    }
}
