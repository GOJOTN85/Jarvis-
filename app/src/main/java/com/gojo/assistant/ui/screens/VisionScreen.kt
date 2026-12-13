package com.gojo.assistant.ui.screens

import android.graphics.BitmapFactory
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gojo.assistant.ui.UiState
import com.gojo.assistant.ui.components.EmptyHint
import com.gojo.assistant.ui.components.GlassCard
import com.gojo.assistant.ui.components.QuickChip
import com.gojo.assistant.ui.components.SectionLabel
import com.gojo.assistant.ui.components.StatusChip
import com.gojo.assistant.ui.theme.GojoBg
import com.gojo.assistant.ui.theme.GojoBlue
import com.gojo.assistant.ui.theme.GojoDanger
import com.gojo.assistant.ui.theme.GojoMuted
import com.gojo.assistant.ui.theme.GojoOk
import com.gojo.assistant.ui.theme.GojoText
import com.gojo.assistant.vision.VisionController
import kotlinx.coroutines.delay

@Composable
fun VisionScreen(
    state: UiState,
    hasCamera: Boolean,
    onRequestCamera: () -> Unit,
    onAsk: (String) -> Unit,
    onWhoIsThis: () -> Unit,
    onIntroduce: (String) -> Unit,
    onDeletePerson: (Long) -> Unit,
    onClearObservations: () -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val vision = remember { VisionController(context) }
    var name by remember { mutableStateOf("") }
    var backCamera by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { vision.release() }
    }
    LaunchedEffect(hasCamera, backCamera) {
        if (hasCamera) {
            if (backCamera) vision.useBackCamera() else vision.useFrontCamera()
            vision.bind(lifecycleOwner)
            while (true) {
                onRefresh()
                delay(900)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(GojoBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Vision", color = GojoText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "GOJO sees what the camera sees. Face counting happens on this phone; a photo only " +
                "leaves the device when you ask a question, and only if camera vision is switched on.",
            color = GojoMuted,
            fontSize = 12.sp,
        )

        GlassCard {
            if (!hasCamera) {
                EmptyHint("Camera permission is off.")
                Button(
                    onClick = onRequestCamera,
                    colors = ButtonDefaults.buttonColors(containerColor = GojoBlue),
                ) { Text("Allow camera") }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = vision.cameraController
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(
                        if (state.watching) "seeing" else "paused",
                        state.watching,
                    )
                    StatusChip(
                        if (state.faces > 0) "${state.faces} face(s)" else "no faces",
                        state.faces > 0,
                    )
                    StatusChip(
                        if (state.settings.cloudVision) "cloud on" else "private",
                        !state.settings.cloudVision,
                    )
                }
            }
        }

        GlassCard {
            SectionLabel("Ask about what you see")
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickChip("What do you see?") { onAsk("What do you see right now? Be specific and brief.") }
                QuickChip("Look at me") { onAsk("Look at me. How do I look — tired, focused, fine? Be kind but honest.") }
                QuickChip("Read this") { onAsk("Read out all the text you can see, exactly as it appears.") }
                QuickChip("Is this healthy?") { onAsk("Look at what I am eating or holding and tell me if it is healthy, briefly.") }
                QuickChip("Who is this?") { onWhoIsThis() }
            }
            if (!state.settings.cloudVision) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Camera vision is off, so these answers will refuse until you allow photos in Settings.",
                    color = GojoDanger,
                    fontSize = 11.sp,
                )
            }
        }

        GlassCard {
            SectionLabel("People you introduced (${state.people.size})")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Name of the person in front of the camera", color = GojoMuted, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onIntroduce(name)
                        name = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GojoBlue),
            ) { Text("Save face on this phone") }

            Spacer(Modifier.height(10.dp))
            if (state.people.isEmpty()) {
                EmptyHint("Nobody introduced yet. Face matching only works for people you name yourself.")
            } else {
                state.people.forEach { person ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(GojoBlue.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val avatar = remember(person.id) {
                                runCatching {
                                    val bytes = java.util.Base64.getDecoder().decode(person.photoBase64)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                }.getOrNull()
                            }
                            if (avatar != null) {
                                Image(avatar, contentDescription = person.name, modifier = Modifier.fillMaxSize())
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(person.name, color = GojoText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onDeletePerson(person.id) }) {
                            Text("Remove", color = GojoMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        GlassCard {
            SectionLabel("What GOJO noticed recently")
            Spacer(Modifier.height(6.dp))
            if (state.observations.isEmpty()) {
                EmptyHint("Nothing yet. Ask a question with the camera on.")
            } else {
                state.observations.take(12).forEach { observation ->
                    Text("• " + observation.summary, color = GojoText, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onClearObservations) {
                    Text("Delete this log", color = GojoDanger)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickChip(if (backCamera) "Use front camera" else "Use back camera") {
                backCamera = !backCamera
            }
            Text(
                if (backCamera) "back camera" else "front camera",
                color = GojoOk,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
