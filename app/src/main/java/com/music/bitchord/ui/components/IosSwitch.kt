package com.music.bitchord.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics

/**
 * Lyra: Lucent's glass switch (GlassSwitch.kt), in Compose. A green capsule
 * and a white knob; pressed, the knob grows and turns into clear glass (a
 * sheen and a bright rim), then springs to the other side with a small
 * overshoot that squashes it against the end of the track.
 *
 * It keeps Material3's `Switch` call shape so every settings row uses it by
 * name. [thumbContent] and [colors] are accepted and ignored. A null
 * [onCheckedChange] makes it a read-out: the row around it owns the tap.
 * It buzzes when [checked] flips, whichever way that happened.
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") colors: SwitchColors? = null,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Under-damped, so it runs a little past the end and squashes the knob there.
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "glassSwitchKnob",
    )
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(if (pressed) 180 else 300, easing = FastOutSlowInEasing),
        label = "glassSwitchPress",
    )
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val offColor = if (dark) Color(120, 120, 128, 70) else Color(120, 120, 128, 40)
    val onColor = Color(0xFF34C759)

    val haptics = rememberHaptics()
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) haptics.play(if (checked) Haptic.ToggleOn else Haptic.ToggleOff)
        settled = true
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier.minimumInteractiveComponentSize().toggleable(
                        value = checked,
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(TrackWidth, TrackHeight)) {
            val tw = size.width
            val th = size.height
            val p = position.coerceIn(0f, 1f)
            drawRoundRect(lerp(offColor, onColor, p), cornerRadius = CornerRadius(th / 2f))

            val knob = Knob.toPx()
            val kw = knob + 8.dp.toPx() * press
            val kh = knob + 3.dp.toPx() * press
            val inset = (th - knob) / 2f
            val minC = inset + kw / 2f
            val maxC = tw - inset - kw / 2f
            val along = if (ltr) position else 1f - position
            val raw = minC + (maxC - minC) * along
            val over = if (raw < minC) minC - raw else if (raw > maxC) raw - maxC else 0f
            val cx = raw.coerceIn(minC, maxC)
            val cy = th / 2f
            val squash = (over * 0.6f).coerceAtMost(4.dp.toPx())
            val w2 = kw / 2f - squash / 2f
            val shift = if (raw < minC) -squash / 2f else squash / 2f
            val topLeft = Offset(cx - w2 + shift, cy - kh / 2f)
            val knobSize = Size(w2 * 2f, kh)
            val r = CornerRadius(kh / 2f)
            // a soft shadow under the resting white knob
            if (press < 0.99f) {
                drawRoundRect(
                    Color.Black.copy(alpha = 0.18f * (1f - press)),
                    topLeft = topLeft + Offset(0f, 1.dp.toPx()),
                    size = knobSize,
                    cornerRadius = r,
                )
            }
            // white knob fading into clear glass
            drawRoundRect(Color.White.copy(alpha = 1f - 0.8f * press), topLeft = topLeft, size = knobSize, cornerRadius = r)
            if (press > 0.01f) {
                drawRoundRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.35f * press),
                        1f to Color.White.copy(alpha = 0.04f * press),
                        startY = topLeft.y,
                        endY = topLeft.y + kh,
                    ),
                    topLeft = topLeft,
                    size = knobSize,
                    cornerRadius = r,
                )
                drawRoundRect(
                    Color.White.copy(alpha = 0.78f * press),
                    topLeft = topLeft,
                    size = knobSize,
                    cornerRadius = r,
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
        }
    }
}

private val TrackWidth = 52.dp
private val TrackHeight = 31.dp
private val Knob = 27.dp
