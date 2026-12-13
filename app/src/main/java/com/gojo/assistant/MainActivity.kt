package com.gojo.assistant

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gojo.assistant.core.DeviceProbe
import com.gojo.assistant.ui.GojoViewModel
import com.gojo.assistant.ui.screens.GojoRoot
import com.gojo.assistant.ui.theme.GojoTheme

class MainActivity : ComponentActivity() {

    private val viewModel: GojoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            GojoTheme { GojoApp(viewModel) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val query = intent?.getStringExtra(EXTRA_QUERY).orEmpty()
        if (query.isNotBlank()) viewModel.submit(query)
    }

    companion object {
        const val EXTRA_START_VOICE = "start_voice"
        const val EXTRA_QUERY = "query"
    }
}

@Composable
private fun GojoApp(viewModel: GojoViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? ComponentActivity
    val startVoiceOnOpen = remember {
        activity?.intent?.getBooleanExtra(MainActivity.EXTRA_START_VOICE, false) == true
    }

    var hasCamera by remember {
        mutableStateOf(DeviceProbe.hasPermission(context, Manifest.permission.CAMERA))
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) viewModel.startListening() }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCamera = granted
        viewModel.refreshDevice()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshDevice() }

    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> viewModel.onScreenPermissionResult(result.resultCode, result.data) }

    val requestMic: () -> Unit = {
        if (DeviceProbe.hasMic(context)) viewModel.startListening()
        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refreshDevice()
        }
    }

    val startScreenShare: () -> Unit = {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        if (manager == null) {
            viewModel.refreshDevice()
        } else {
            runCatching { captureLauncher.launch(manager.createScreenCaptureIntent()) }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDevice()
                hasCamera = DeviceProbe.hasPermission(context, Manifest.permission.CAMERA)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (startVoiceOnOpen) requestMic()
    }

    GojoRoot(
        state = state,
        onSend = viewModel::submit,
        onMic = { if (state.listening) viewModel.stopListening() else requestMic() },
        onStopSpeaking = viewModel::stopSpeaking,
        onQuick = viewModel::submit,
        onSummarise = viewModel::summariseScreen,
        onConfirm = viewModel::confirmPending,
        onCancel = viewModel::cancelPending,
        onAddMemory = viewModel::addMemory,
        onDeleteMemory = viewModel::deleteMemory,
        onClearMemory = viewModel::clearMemory,
        onCancelReminder = viewModel::cancelReminder,
        onGenerate = viewModel::generateContent,
        onDeleteDraft = viewModel::deleteDraft,
        onSaveCredentials = viewModel::saveCredentials,
        onLanguage = viewModel::setLanguage,
        onRate = viewModel::setSpeechRate,
        onTts = viewModel::setTtsEnabled,
        onOffline = viewModel::setOfflineOnly,
        onConfirmSensitive = viewModel::setConfirmSensitive,
        onWakeWord = viewModel::setWakeWord,
        onToggleBubble = viewModel::toggleBubble,
        onToggleWake = viewModel::toggleWakeWord,
        onCaptureScreen = startScreenShare,
        onStopSharing = viewModel::stopScreenShare,
        onRequestMic = requestMic,
        onRequestNotifications = requestNotifications,
        onOpenAccessibility = {
            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        },
        onOpenOverlay = {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                )
            }
        },
        onClearChat = viewModel::clearChat,
        hasCamera = hasCamera,
        onRequestCamera = { cameraLauncher.launch(Manifest.permission.CAMERA) },
        onAskVision = viewModel::askVision,
        onWhoIsThis = viewModel::whoIsThis,
        onIntroduce = viewModel::registerPerson,
        onDeletePerson = viewModel::deletePerson,
        onClearObservations = viewModel::clearObservations,
        onRefreshVision = viewModel::refreshVision,
        onTestKey = viewModel::testKey,
        onCloudVision = viewModel::setCloudVision,
        onRememberObservations = viewModel::setRememberObservations,
    )
}
