package com.music.bitchord.ui.performance

import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_PERFORMANCE_REFRESH_RATE = 50
private const val MAX_REASONABLE_REFRESH_RATE = 240

/** Refresh rates the current display can actually select, normalized for UI labels. */
fun Display?.supportedPerformanceRefreshRates(): List<Int> {
    val fallback = this?.refreshRate?.roundToInt()?.coerceAtLeast(MIN_PERFORMANCE_REFRESH_RATE) ?: 60
    return this?.supportedModes
        ?.asSequence()
        ?.map { it.refreshRate.roundToInt() }
        ?.filter { it in MIN_PERFORMANCE_REFRESH_RATE..MAX_REASONABLE_REFRESH_RATE }
        ?.distinct()
        ?.sorted()
        ?.toList()
        ?.ifEmpty { listOf(fallback) }
        ?: listOf(fallback)
}

/** Maps a saved preference to a real mode, including preferences restored on another device. */
fun Display?.resolvePerformanceRefreshRate(preferred: Int): Int =
    supportedPerformanceRefreshRates().minBy { abs(it - preferred) }

/**
 * Lyra: asks [window] for [refreshRate] as firmly as an app may: the window's
 * preferred rate, the display mode at the same resolution with that rate
 * (some phones, Vivo's among them, go by the mode and not by the rate), and on
 * Android 15 the view's requested frame rate. [enabled] false hands the choice
 * back to the system. Used for the activity's window and for the player's
 * sheet, which is a window of its own: asked only on the activity's, the
 * player ran at whatever the system chose for it.
 */
fun applyWindowRefreshRate(window: android.view.Window, view: android.view.View?, enabled: Boolean, refreshRate: Int) {
    val display = view?.display ?: return
    val rate = display.resolvePerformanceRefreshRate(refreshRate)
    val current = display.mode
    val mode = if (enabled) {
        display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .minByOrNull { abs(it.refreshRate - rate) }
    } else {
        null
    }
    window.attributes = window.attributes.apply {
        preferredRefreshRate = if (enabled) rate.toFloat() else 0f
        preferredDisplayModeId = mode?.modeId ?: 0
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        window.setFrameRatePowerSavingsBalanced(!enabled)
        view.requestedFrameRate = if (enabled) rate.toFloat() else android.view.View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
    }
}
