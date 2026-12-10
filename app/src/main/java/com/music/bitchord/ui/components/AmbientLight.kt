package com.music.bitchord.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/*
 * Lyra: Dial's ambient light. Three soft colour blobs drift behind the pages
 * and through each other: the playing song's accent, a dimmer copy of it and
 * the artwork's most common colour. Plain radial gradients, no blur pass, and
 * stepped a dozen times a second rather than every frame — the blobs sit
 * inside the layer the glass bars sample, so each step re-blurs those too.
 */

/** Lyra's own colour, for the light while nothing plays. */
val AmbientLyraColor = Color(0xFF6C8CFF)

/** Held between a floor and a ceiling of brightness, so text over it stays legible and a dark cover still shows. */
private fun ambientTone(target: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(target.toArgb(), hsv)
    hsv[2] = hsv[2].coerceIn(AMBIENT_MIN_VALUE, AMBIENT_MAX_VALUE)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** A second colour for a single one: the same hue turned a little and darkened. */
fun ambientCompanion(color: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    hsv[0] = (hsv[0] + 28f) % 360f
    hsv[2] = hsv[2] * 0.8f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

class AmbientBlobs internal constructor(
    internal val primary: () -> Color,
    internal val secondary: () -> Color,
    internal val phase: State<Float>,
)

@Composable
fun rememberAmbientBlobs(primary: Color, secondary: Color, animate: Boolean): AmbientBlobs {
    val first by animateColorAsState(ambientTone(primary), tween(AMBIENT_COLOR_FADE_MS), label = "ambientFirst")
    val second by animateColorAsState(ambientTone(secondary), tween(AMBIENT_COLOR_FADE_MS), label = "ambientSecond")
    val phase = remember { mutableFloatStateOf(0.15f) }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it } - (phase.floatValue * AMBIENT_CYCLE_MS * 1_000_000L).toLong()
            while (true) {
                delay(AMBIENT_STEP_MS)
                val now = withFrameNanos { it }
                phase.floatValue = ((now - start) / 1_000_000L % AMBIENT_CYCLE_MS) / AMBIENT_CYCLE_MS.toFloat()
            }
        }
    }
    return remember(phase) { AmbientBlobs({ first }, { second }, phase) }
}

/** Draws [blobs] behind this; a null [blobs] draws nothing. */
fun Modifier.ambientBlobs(blobs: AmbientBlobs?): Modifier =
    if (blobs == null) {
        this
    } else {
        drawBehind {
            // Each blob runs its own Lissajous path at a different whole-number
            // speed, so they keep crossing but the loop still joins up.
            val t = blobs.phase.value * 2f * PI.toFloat()
            val w = size.width
            val h = size.height
            val radius = max(w, h) * AMBIENT_RADIUS_FRACTION
            val main = blobs.primary()
            fun blob(centre: Offset, colour: Color, strength: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colour.copy(alpha = strength),
                            colour.copy(alpha = strength * 0.45f),
                            Color.Transparent,
                        ),
                        center = centre,
                        radius = radius,
                    ),
                    radius = radius,
                    center = centre,
                )
            }
            blob(
                Offset(w * (0.5f + 0.38f * sin(t)), h * (0.35f + 0.28f * sin(2f * t + 0.6f))),
                main,
                AMBIENT_ALPHA,
            )
            blob(
                Offset(w * (0.5f + 0.38f * cos(2f * t + 1.3f)), h * (0.6f + 0.3f * sin(t + 2.2f))),
                main.copy(red = main.red * 0.7f, green = main.green * 0.7f, blue = main.blue * 0.7f),
                AMBIENT_ALPHA * 0.9f,
            )
            blob(
                Offset(w * (0.5f + 0.4f * sin(3f * t + 2.4f)), h * (0.5f + 0.34f * cos(t + 0.9f))),
                blobs.secondary(),
                AMBIENT_ALPHA * 0.95f,
            )
        }
    }

private const val AMBIENT_MAX_VALUE = 0.85f
private const val AMBIENT_MIN_VALUE = 0.6f
private const val AMBIENT_ALPHA = 0.30f
private const val AMBIENT_RADIUS_FRACTION = 0.48f
private const val AMBIENT_CYCLE_MS = 36_000
private const val AMBIENT_COLOR_FADE_MS = 900
private const val AMBIENT_STEP_MS = 80L
