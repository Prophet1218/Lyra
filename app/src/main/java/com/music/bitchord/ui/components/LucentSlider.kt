package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Lyra: Lucent's slider (GlassSeekBar.kt), in Compose. No knob: a thin track
 * whose played part runs from a soft light blue into white, with a comet-like
 * glow trailing behind its head. Touched, the track thickens and the glow
 * brightens; let go, it settles back. On a light theme the played part is the
 * accent instead, so it still shows.
 *
 * Takes the value as Material's Slider does: [valueRange], and [steps] values
 * between its ends to snap to (0 for none).
 */
@Composable
fun LucentSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = MaterialTheme.colorScheme.primary
    var touching by remember { mutableStateOf(false) }
    val touch by animateFloatAsState(if (touching) 1f else 0f, tween(if (touching) 140 else 260), label = "lucentSliderTouch")
    val currentChange by rememberUpdatedState(onValueChange)
    val currentFinished by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun valueAt(x: Float, width: Float, padPx: Float): Float {
        val f = ((x - padPx) / (width - padPx * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val snapped = if (steps > 0) {
            val n = steps + 1
            (f * n).roundToInt() / n.toFloat()
        } else f
        return valueRange.start + snapped * span
    }

    val track = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { target ->
                    currentChange(target.coerceIn(valueRange.start, valueRange.endInclusive)); true
                }
            }
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier.pointerInput(valueRange, steps) {
                        val pad = 6.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            touching = true
                            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                            if (slop != null) {
                                currentChange(valueAt(slop.position.x, size.width.toFloat(), pad))
                                horizontalDrag(slop.id) { c ->
                                    c.consume()
                                    currentChange(valueAt(c.position.x, size.width.toFloat(), pad))
                                }
                                currentFinished?.invoke()
                            } else {
                                // A tap (lifted where it went down, not taken by a scroll) sets the value there.
                                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                                if (up != null && !up.pressed && !up.isConsumed) {
                                    currentChange(valueAt(up.position.x, size.width.toFloat(), pad))
                                    currentFinished?.invoke()
                                }
                            }
                            touching = false
                        }
                    }
                },
            ),
    ) {
        val pad = 6.dp.toPx()
        val rest = 3.dp.toPx()
        val thick = rest + (7.dp.toPx() - rest) * touch
        val cy = size.height / 2f
        val left = pad
        val right = size.width - pad
        val r = thick / 2f
        val alpha = if (enabled) 1f else 0.45f
        drawRoundRect(track.copy(alpha = track.alpha * alpha), Offset(left, cy - r), Size(right - left, thick), CornerRadius(r))
        val px = left + (right - left) * fraction
        if (px <= left + 0.5f) return@Canvas
        val head = px.coerceAtLeast(left + thick)
        // comet glow trailing behind the head, brighter while touched
        val g = (0.45f + 0.55f * touch) * alpha
        val glowR = 16.dp.toPx() * (0.8f + 0.4f * touch)
        val glowCol = if (dark) Color(225, 238, 255) else accent
        scale(2.4f, 1f, pivot = Offset(head - glowR * 1.2f, cy)) {
            drawCircle(
                Brush.radialGradient(
                    0f to glowCol.copy(alpha = 0.55f * g),
                    0.45f to glowCol.copy(alpha = 0.22f * g),
                    1f to Color.Transparent,
                    center = Offset(head - glowR * 1.2f, cy),
                    radius = glowR,
                ),
                radius = glowR,
                center = Offset(head - glowR * 1.2f, cy),
            )
        }
        val played = if (dark) {
            Brush.horizontalGradient(0f to Color(160, 196, 240, 235), 1f to Color.White, startX = left, endX = head)
        } else {
            Brush.horizontalGradient(0f to accent.copy(alpha = 0.7f), 1f to accent, startX = left, endX = head)
        }
        drawRoundRect(played, Offset(left, cy - r), Size(head - left, thick), CornerRadius(r), alpha = alpha)
        // bright core at the head
        val coreR = thick * 2.2f
        drawCircle(
            Brush.radialGradient(
                0f to (if (dark) Color.White else accent).copy(alpha = 0.8f * g),
                1f to Color.Transparent,
                center = Offset(head - r, cy),
                radius = coreR,
            ),
            radius = coreR,
            center = Offset(head - r, cy),
        )
    }
}
