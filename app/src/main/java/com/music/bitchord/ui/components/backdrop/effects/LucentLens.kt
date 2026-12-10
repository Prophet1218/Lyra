/*
 * Lyra: the liquid glass of Lucent (Prophet1218/Glass-Tube, LensEffect.kt),
 * the look shared by all of the author's apps, ported to the backdrop effect
 * pipeline in place of Kyant's refraction shader.
 *
 * Per surface, in the surface's own coordinates:
 *  - edge refraction: a circular profile inside [refractionHeight] of the rim
 *    pulls the picture in from the edge, scaled by the user's refraction slider,
 *  - an optional magnifying drop ([lens] 0..1, the lifted tab capsule): the
 *    middle is enlarged and the rim bends hard,
 *  - optional colour dispersion (off by default, a setting),
 *  - the colour-adapting edge light: light is ADDED to the picture under the
 *    rim, so the rim takes on the colour of what is behind it instead of
 *    being a flat white line.
 */
package com.music.bitchord.ui.components.backdrop.effects

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.internal.RuntimeShaderEffect
import com.music.bitchord.ui.components.backdrop.isRuntimeShaderSupported

fun BackdropEffectScope.lucentLens(
    refractionHeight: Float,
    refractionAmount: Float,
    /** 0 = none; Lucent uses 0.06 when the dispersion setting is on. */
    dispersion: Float = 0f,
    /** Edge light strength 0..1 (Lucent: 150/255). */
    rimAlpha: Float = 0.59f,
    rimWidth: Float = 0f,
    /** Magnifying drop 0..1 (the lifted tab capsule). */
    lens: Float = 0f,
    /** The refraction slider, 0..1.5 (1 = normal). */
    refractionScale: Float = 1f,
) {
    if (!isRuntimeShaderSupported()) return
    val shape = shape as? CornerBasedShape ?: return
    val s = size
    if (s.width <= 0f || s.height <= 0f) return

    if (padding > 0f) {
        padding = (padding - refractionHeight).fastCoerceAtLeast(0f)
    }
    // One radius for the whole surface: every glass surface here is a capsule
    // or an evenly rounded rectangle.
    val radius = shape.topStart.toPx(s, this).fastCoerceAtMost(s.minDimension / 2f)

    // Small round buttons (as Lucent's back and icon buttons): the bending stays
    // in a band at the rim, so the middle is not dragged across the whole button.
    var rh = refractionHeight
    var ra = refractionAmount
    if (lens <= 0f && s.maxDimension < 64.dp.toPx()) {
        rh = minOf(rh, radius * 0.36f)
        ra = minOf(ra, rh * 0.8f)
    }
    val shader = obtainRuntimeShader("LucentLens", LucentLensShaderString)
    shader.apply {
        setFloatUniform("size", s.width, s.height)
        setFloatUniform("offset", -padding, -padding)
        setFloatUniform("radius", radius)
        setFloatUniform("refrHeight", rh)
        setFloatUniform("refrAmount", ra)
        setFloatUniform("dispersion", dispersion)
        setFloatUniform("rimAlpha", rimAlpha)
        setFloatUniform("rimWidth", rimWidth.fastCoerceAtLeast(0.5f))
        setFloatUniform("lensAmt", lens.coerceIn(0f, 1f))
        setFloatUniform("refrScale", refractionScale)
    }
    effect(RuntimeShaderEffect(shader, "content"))
}

private const val LucentLensShaderString = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float radius;
uniform float refrHeight;
uniform float refrAmount;
uniform float dispersion;
uniform float rimAlpha;
uniform float rimWidth;
uniform float lensAmt;
uniform float refrScale;

half4 main(float2 coord) {
    float2 hs = size * 0.5;
    float2 p = (coord + offset) - hs;
    float2 q = abs(p) - hs + float2(radius);
    float d = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
    // Lyra 1.8.0: no hard cut at the outline. The lens is worked out at half
    // resolution, and stopping dead at d = 0 left a staircase of half-res
    // pixels along every curve (lit rim inside, bare picture outside) that the
    // full-resolution clip could not hide. Past the outline the edge is simply
    // held, so the rim's last row carries on and the surface's own
    // anti-aliased clip draws the curve.
    d = min(d, 0.0);
    float2 n = float2(0.0, 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        n = normalize(q);
    } else if (q.x > q.y) {
        n = float2(1.0, 0.0);
    }
    n = n * sign(p);

    float rh = max(min(refrHeight, radius), 1.0);
    float ra = refrAmount;
    if (lensAmt > 0.0) {
        // the bending stays in a band at the rim, the middle (the icon) is magnified
        rh = max(radius * 0.36, 1.0);
        ra = min(refrAmount, rh * 1.1);
    }
    float t = clamp(1.0 + d / rh, 0.0, 1.0);
    float k = (1.0 - sqrt(1.0 - t * t)) * ra * refrScale;
    float2 off = n * k;

    float bev = max(min(radius, min(hs.x, hs.y)), 1.0);
    float u = clamp(1.0 + d / bev, 0.0, 1.0);
    float tilt = u * u;
    if (lensAmt > 0.0) {
        // thick lens: pulls in harder towards the rim, gently enlarges the middle
        off += (n * (tilt * u) * (bev * 0.32) + p * 0.045) * (lensAmt * 0.2);
        // magnifying drop
        off += (p * 0.05 + n * (tilt * tilt * tilt) * (bev * 0.1)) * lensAmt * refrScale;
    }

    float disp = max(dispersion, 0.08 * lensAmt * step(0.001, dispersion));
    float2 c = coord - off;
    half4 col = content.eval(c);
    if (disp > 0.0 && dot(off, off) > 0.0) {
        col.r = content.eval(coord - off * (1.0 + disp)).r;
        col.b = content.eval(coord - off * (1.0 - disp)).b;
    }

    if (rimAlpha > 0.0) {
        // edge light: added to the picture under the rim, so it takes its colour;
        // light from 45 degrees, the lit and the opposite side shine more
        float e = clamp(1.0 + d / rimWidth, 0.0, 1.0);
        e = e * e;
        float f = abs(dot(n, float2(-0.7071, -0.7071)));
        float a = e * (0.35 + 0.65 * f) * rimAlpha;
        float lum = dot(float3(col.rgb), float3(0.213, 0.715, 0.072));
        float3 rgb = mix(float3(lum), float3(col.rgb), 1.0 + 0.6 * e * rimAlpha);
        rgb = clamp(rgb + float3(a) * float(col.a), 0.0, 1.0);
        col.rgb = half3(rgb);
    }
    return col;
}
"""
