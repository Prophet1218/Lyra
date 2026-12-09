/*
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [com.music.bitchord.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0), cut down from Echo's full per-component/vibrancy-slider config
 * to the single on/off switch BitChord exposes in Settings. It is used by the
 * floating nav bar and, while enabled, the app-wide floating top controls.
 */
package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.lucentLens
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.highlight.HighlightElement
import com.music.bitchord.ui.components.backdrop.internal.ShapeProvider
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import androidx.compose.ui.unit.dp

/** Whether the liquid glass nav bar is turned on — see [AppSettings.liquidGlass]. */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/** The backdrop content (app UI) that a liquid glass surface samples from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/**
 * Where a [liquidGlass] surface composed under it also records the glass it
 * draws — the sampled, blurred and tinted backdrop, without its rim or shadow —
 * so a lens above it can refract that surface rather than the page behind it.
 * The tab bar's travelling selection pill is the one reader; see
 * [com.music.bitchord.ui.components.floatingtabbar.GlassSelectionPill].
 */
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

/** Apple-matched defaults (Echo's GlassEffectConfig()), fixed rather than user sliders. */
private const val VIBRANCY = 1f
private const val BLUR_RADIUS_DP = 8f
private const val LENS_HEIGHT = 0.5f
private const val LENS_AMOUNT = 0.5f
private const val LENS_MAX_DP = 48f
private const val SURFACE_OPACITY = 0.4f

/*
 * Lyra: Lucent's glass (the look shared by all of the author's apps). A light
 * blur, edge refraction 30dp deep and 30dp strong, a frost that leaves a
 * 2.2dp rim uncovered, and in that rim the colour-adapting edge light.
 */
private const val LUCENT_BLUR_DP = 3f
private const val LUCENT_REFRACTION_DP = 30f
private const val LUCENT_RIM_DP = 2.2f
internal const val LUCENT_RIM_ALPHA = 150f / 255f
internal const val LUCENT_DISPERSION = 0.06f
// Lyra 1.3.2: back to half resolution. Full resolution cost four times the
// pixels on every glass surface each frame and the app fell to about 60 fps;
// what had looked rough was the bare band inside the rim, now covered by the
// two-step frost. The outline itself is cut at full resolution by the clip.
private const val LUCENT_RESOLUTION_SCALE = 0.5f
private val LUCENT_FROST_DARK = Color(22, 24, 30, 110)
private val LUCENT_FROST_LIGHT = Color(250, 250, 252, 150)

/** Lyra: the colours the glass's frost can take (Dial's tint row); DEFAULT is the theme's own, as Lucent. */
enum class LyraGlassTint(val argb: Long?) {
    DEFAULT(null),
    WHITE(0xFFFFFFFF),
    BLACK(0xFF000000),
    BLUE(0xFF3D7BFF),
    PURPLE(0xFF9B5CFF),
    PINK(0xFFFF4F9A),
    ORANGE(0xFFFF8A3D),
    GREEN(0xFF34C77B),
    ;

    companion object {
        fun of(name: String): LyraGlassTint = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Lyra: the frost laid over a glass surface, from the glass settings: the
 * theme's own (Lucent's) or a picked tint, darkened as asked, as see-through
 * as the transparency says (0.5 is Lucent's own strength).
 */
@Composable
fun lyraFrost(): Color {
    val night = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val tintName by AppSettings.glassTint.collectAsStateWithLifecycle()
    val transparency by AppSettings.glassTransparency.collectAsStateWithLifecycle()
    val darkness by AppSettings.glassTintDarkness.collectAsStateWithLifecycle()
    val base = if (night) LUCENT_FROST_DARK else LUCENT_FROST_LIGHT
    val rgb = LyraGlassTint.of(tintName).argb?.let { Color(it) } ?: base.copy(alpha = 1f)
    val dark = lerpColor(rgb, Color.Black, darkness)
    val alpha = (base.alpha * (1f - transparency) * 2f).coerceIn(0f, 1f)
    return dark.copy(alpha = alpha)
}

private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)

/**
 * Lyra: Lucent's rim for a surface with no lens under it: a thin edge that is
 * bright along the top and fades down the sides, standing in for the lens's
 * edge light.
 */
fun Modifier.lucentRim(shape: Shape, night: Boolean = true): Modifier = border(
    width = 1.dp,
    brush = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (night) 0.42f else 0.85f),
        0.5f to Color.White.copy(alpha = if (night) 0.14f else 0.35f),
        1f to Color.White.copy(alpha = if (night) 0.22f else 0.5f),
    ),
    shape = shape,
)

/**
 * Resolution fraction the glass surface records and processes its backdrop at.
 *
 * A third, which is what Echo's `glassResolutionScale` comes to at this blur
 * radius. It was briefly raised to a half while the sharp-text bug was being
 * chased — wrongly, as it turned out: the cause was a transparent backdrop, not
 * the resample (see MainActivity's `paintBackdrop`). A third is nine times fewer
 * pixels than full resolution through the colour matrix, the blur and the lens
 * shader, on as many as six surfaces at once in the middle of a fold, and the
 * blur is what hides the upscale.
 */
private const val GLASS_RESOLUTION_SCALE = 0.33f

/**
 * The blur and resolution under [AppSettings.glassPerformance]. With no lens to
 * bend what is behind it, the frost alone has to break up a page's text, so it
 * is twice the radius — and that wider blur hides a smaller recording, which
 * takes the surface from about 11% of its pixels to about 6%.
 */
private const val FROST_BLUR_RADIUS_DP = 16f
private const val FROST_RESOLUTION_SCALE = 0.25f

/**
 * The hairline along a bar's edge, and what stands in for the glass rim
 * wherever the glass itself is not drawn.
 *
 * A surface filled with the theme's own `surface` colour has no edge of its own
 * against a dark page — it is the same near-black the page is. The glass gets
 * its edge from [Highlight], and this is that edge for everything that does not.
 */
internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

/**
 * Icon and label colour for content sitting on a glass surface.
 *
 * Glass shows whatever is behind it rather than the theme's surface colour, so
 * the usual onSurface greys have nothing dependable to sit against. Pure black
 * or white off the theme's luminance is the only tint that holds against
 * arbitrary artwork, and it is what Echo's own glass nav bar uses.
 */
@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Selected-tab indicator colour for a glass surface: white in both themes.
 *
 * In light theme that is the inverse of [glassContentColor], a bright lift
 * behind a dark glyph. In dark theme it is a faint white lift over the bar's
 * dark glass rather than a black scrim pressed into it — the selected tab is
 * raised out of the bar, as on iOS, not sunk.
 */
@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.White.copy(alpha = 0.5f)
    } else {
        Color.White.copy(alpha = DARK_INDICATOR_OPACITY)
    }

/** The selected tab's pill in dark theme, a step whiter than the bar. */
private const val DARK_INDICATOR_OPACITY = 0.14f

/**
 * A lightweight visual match for liquid glass over a stable background.
 *
 * This keeps the same translucent tint, directional highlight and hairline as
 * [liquidGlass], but intentionally performs no backdrop capture, blur, lens
 * refraction or shadow rendering. When Liquid Glass is disabled or unsupported,
 * [fallbackColor] preserves the control's existing filled appearance.
 */
@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    // Lyra: Lucent's frost and rim, from the glass settings.
    val night = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val frost = lyraFrost()

    return clip(shape)
        .background(
            color = if (useGlass) frost else fallbackColor,
            shape = shape,
        )
        .then(if (useGlass) Modifier.lucentRim(shape, night) else Modifier.border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape))
}

/**
 * Just the rim of liquid glass — the directional [Highlight] that catches the
 * light along a glass edge — for a control that keeps its own fill.
 *
 * Over a flat, stable page the blur and lens of [liquidGlass] would sample a
 * single colour and change nothing a reader could see; the rim is the part
 * that reads as glass. No backdrop capture, so it costs a stroke. Nothing at
 * all while Liquid Glass is off or unsupported.
 */
@Composable
fun Modifier.liquidGlassRim(shape: CornerBasedShape): Modifier {
    if (!LocalLiquidGlassEnabled.current || !isGlassSupported()) return this
    // Lyra: Lucent's rim in place of Kyant's highlight.
    val night = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    return lucentRim(shape, night)
}

/**
 * Renders this composable as a liquid glass surface sampling [LocalAppBackdrop]:
 * vibrancy, blur and lens refraction, then a theme-adaptive surface tint (light
 * glass on light theme, dark on dark). Returns the receiver unchanged on devices
 * without RenderEffect support — callers should still gate on [isGlassSupported]
 * to fall back to the regular Haze treatment there.
 *
 * Under "reduce dynamic blur" the surface is filled solid instead, which is what
 * that setting promises everywhere else in the app. It is checked here rather
 * than at each call site so there is one answer to it: [MainActivity] also stops
 * recording the backdrop layer when it is on, and a surface that still tried to
 * sample would be sampling a layer nothing is drawing into.
 *
 * Under [AppSettings.glassPerformance] the lens goes and the blur frosts instead,
 * for phones that can't spare the refraction shader. The vibrancy, tint, rim and
 * shadow are the same either way.
 *
 * [shape] is restricted to [CornerBasedShape] because the backdrop's lens effect
 * throws for any other shape type.
 */
@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    /** Drawn over the glass in place of the theme's default tint, when set. */
    surfaceTint: Color? = null,
): Modifier {
    if (!isGlassSupported()) return this
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    if (reduceDynamicBlur) {
        return background(MaterialTheme.colorScheme.surface, shape)
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
    }
    val glassPerformance by AppSettings.glassPerformance.collectAsStateWithLifecycle()
    val refraction by AppSettings.glassRefraction.collectAsStateWithLifecycle()
    val dispersionOn by AppSettings.glassDispersion.collectAsStateWithLifecycle()
    val backdrop = LocalAppBackdrop.current
    val exportedBackdrop = LocalGlassExport.current
    val density = LocalDensity.current
    val resolutionScale = if (glassPerformance) FROST_RESOLUTION_SCALE else LUCENT_RESOLUTION_SCALE
    val glassBlurDp by AppSettings.glassBlur.collectAsStateWithLifecycle()
    val saturation by AppSettings.glassSaturation.collectAsStateWithLifecycle()
    val blurRadiusDp = if (glassPerformance) maxOf(FROST_BLUR_RADIUS_DP, glassBlurDp) else glassBlurDp
    val blurPx = with(density) { blurRadiusDp.dp.toPx() } * resolutionScale
    val refrPx = with(density) { LUCENT_REFRACTION_DP.dp.toPx() } * resolutionScale
    val rimPx = with(density) { LUCENT_RIM_DP.dp.toPx() } * resolutionScale
    val insetPx = with(density) { LUCENT_RIM_DP.dp.toPx() }
    val surfaceTintColor = surfaceTint ?: lyraFrost()

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (saturation != 1f) colorControls(saturation = saturation)
            if (blurPx > 0f) blur(blurPx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lucentLens(
                    refractionHeight = if (glassPerformance) 0f else refrPx,
                    refractionAmount = if (glassPerformance) 0f else refrPx,
                    dispersion = if (dispersionOn && !glassPerformance) LUCENT_DISPERSION else 0f,
                    rimAlpha = LUCENT_RIM_ALPHA,
                    rimWidth = rimPx,
                    refractionScale = refraction,
                )
            }
        },
        // The rim is the lens's own edge light (it takes the colour behind it).
        highlight = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) null else ({ Highlight.Default }),
        // Lyra 1.3.2: no drop shadow. On these dark pages it never showed, and
        // each surface paid for a blurred shadow every frame.
        shadow = null,
        onDrawSurface = {
            // The frost is laid on in two steps: half of it right to the edge,
            // the rest inside the rim. The edge light still shows through at the
            // rim, and there is no bare band between the rim and the frost
            // (which on a dark page read as a black ring inside the outline).
            val radius = shape.topStart.toPx(size, this).coerceAtMost(size.minDimension / 2f)
            val a = surfaceTintColor.alpha
            val outer = a * 0.5f
            val inner = if (outer >= 1f) 0f else (1f - (1f - a) / (1f - outer)).coerceIn(0f, 1f)
            drawRoundRect(color = surfaceTintColor.copy(alpha = outer), cornerRadius = CornerRadius(radius, radius))
            val r = (radius - insetPx).coerceAtLeast(0f)
            drawRoundRect(
                color = surfaceTintColor.copy(alpha = inner),
                topLeft = Offset(insetPx, insetPx),
                size = Size(
                    (size.width - insetPx * 2).coerceAtLeast(0f),
                    (size.height - insetPx * 2).coerceAtLeast(0f),
                ),
                cornerRadius = CornerRadius(r, r),
            )
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resolutionScale,
    )
}
