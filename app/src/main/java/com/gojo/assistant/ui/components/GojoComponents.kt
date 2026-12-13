package com.gojo.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gojo.assistant.ui.theme.GojoBlue
import com.gojo.assistant.ui.theme.GojoCyan
import com.gojo.assistant.ui.theme.GojoDanger
import com.gojo.assistant.ui.theme.GojoMuted
import com.gojo.assistant.ui.theme.GojoOk
import com.gojo.assistant.ui.theme.GojoSurface
import com.gojo.assistant.ui.theme.GojoText
import com.gojo.assistant.ui.theme.GojoViolet

/** The animated AI core. Colour and motion reflect what GOJO is doing. */
@Composable
fun GojoCore(
    modifier: Modifier = Modifier,
    listening: Boolean,
    thinking: Boolean,
    speaking: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "core")
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    val activity by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "activity",
    )
    val tint = when {
        listening -> GojoCyan
        thinking -> GojoViolet
        speaking -> GojoBlue
        else -> GojoBlue
    }
    val active = listening || thinking || speaking

    Canvas(modifier) {
        val radius = size.minDimension / 2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = 0.45f), Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius * pulse,
        )
        drawCircle(color = tint.copy(alpha = 0.14f), radius = radius * 0.74f * pulse)
        drawCircle(color = Color(0xFF080B18), radius = radius * 0.52f)
        drawCircle(color = tint.copy(alpha = if (active) 0.95f else 0.8f), radius = radius * 0.3f * pulse)
        drawCircle(color = Color.White.copy(alpha = 0.55f), radius = radius * 0.1f * activity)
        drawArc(
            color = tint.copy(alpha = 0.85f),
            startAngle = spin,
            sweepAngle = 96f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.84f, center.y - radius * 0.84f),
            size = Size(radius * 1.68f, radius * 1.68f),
            style = Stroke(width = radius * 0.035f),
        )
        drawArc(
            color = GojoViolet.copy(alpha = 0.6f),
            startAngle = -spin * 1.4f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = Offset(center.x - radius * 0.66f, center.y - radius * 0.66f),
            size = Size(radius * 1.32f, radius * 1.32f),
            style = Stroke(width = radius * 0.022f),
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GojoSurface.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, GojoBlue.copy(alpha = 0.22f)),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = GojoMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.6.sp,
        modifier = modifier,
    )
}

@Composable
fun StatusChip(text: String, on: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) GojoOk.copy(alpha = 0.12f) else GojoMuted.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(if (on) GojoOk else GojoMuted, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.sp, color = if (on) GojoOk else GojoMuted)
    }
}

@Composable
fun QuickChip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = GojoCyan,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(GojoBlue.copy(alpha = 0.13f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/** A mic drawn with paths so we do not pull in the multi-megabyte icon pack. */
@Composable
fun MicButton(listening: Boolean, onClick: () -> Unit) {
    val brush = Brush.linearGradient(
        listOf(if (listening) GojoDanger else GojoBlue, GojoViolet)
    )
    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .background(brush)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val w = size.width
            val ink = Color.White
            drawRoundRect(
                color = ink,
                topLeft = Offset(w * 0.34f, w * 0.04f),
                size = Size(w * 0.32f, w * 0.5f),
                cornerRadius = CornerRadius(w * 0.16f),
            )
            drawArc(
                color = ink,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.2f, w * 0.26f),
                size = Size(w * 0.6f, w * 0.48f),
                style = Stroke(width = w * 0.075f),
            )
            drawLine(
                color = ink,
                start = Offset(w * 0.5f, w * 0.74f),
                end = Offset(w * 0.5f, w * 0.92f),
                strokeWidth = w * 0.075f,
            )
        }
    }
}

/** Live level bars while listening, a static "thinking" pulse otherwise. */
@Composable
fun Waveform(level: Float, active: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    Canvas(modifier.height(26.dp).fillMaxWidth()) {
        val bars = 18
        val gap = size.width / bars
        for (i in 0 until bars) {
            val seed = (i * 37 % 17) / 17f
            val wave = if (active) {
                (0.25f + 0.75f * kotlin.math.abs(kotlin.math.sin((phase + seed) * 6.283f))).coerceIn(0.2f, 1f)
            } else 0.18f
            val h = size.height * wave * (if (active) (0.4f + level * 0.6f) else 1f)
            drawRoundRect(
                color = if (active) GojoCyan.copy(alpha = 0.85f) else GojoBlue.copy(alpha = 0.35f),
                topLeft = Offset(i * gap + gap * 0.25f, (size.height - h) / 2f),
                size = Size(gap * 0.5f, h),
                cornerRadius = CornerRadius(gap * 0.25f),
            )
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = GojoMuted,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(vertical = 18.dp),
    )
}

@Composable
fun RowSpacer() = Spacer(Modifier.height(10.dp))

@Composable
fun ChipRow(items: List<Pair<String, () -> Unit>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, action) -> QuickChip(label, action) }
            }
        }
    }
}

val GojoCardTitle = GojoText
