package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lyra, after Dial's OutgoingArtwork: the previous song's cover, left on top of
 * the sleeve's own picture and faded out once the new cover is in, so a skip
 * dissolves from one cover into the next rather than cutting.
 *
 * Drawn from the old cover's decoded bitmap, so it is up in the very frame the
 * cover changes (no load, no flash of the new one first). Decided in
 * composition, in the pass that hands the sleeve its new cover. A skip arriving
 * mid-fade fades from whichever of the two was more on screen. Nothing is faded
 * between two songs off one album (same cover), nor from a cover that was not on
 * screen because a Canvas clip played over it ([lastCoverHidden]), nor with
 * reduced animation.
 */
@Composable
internal fun OutgoingPlayerCover(
    art: PlayerArtwork,
    modifier: Modifier = Modifier,
    /** Whether the new cover is drawn underneath, so the old one can go. */
    ready: () -> Boolean = { art.loaded },
    lastCoverHidden: () -> Boolean = { false },
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val history = remember { CoverHistory() }
    val fade = remember(art) {
        val previous = history.fade
        val hidden = Snapshot.withoutReadObservation { lastCoverHidden() }
        if (hidden) history.settled = null
        val fromArt = previous?.fromArt?.takeIf {
            !hidden && !previous.done && previous.alpha.value > 0.5f && it !== art
        } ?: history.settled
        val usable = fromArt?.takeIf {
            it !== art && it.url != art.url && !reduceAnimation && !hidden
        }
        CoverFade(usable, usable?.displayedCover).also { history.fade = it }
    }
    LaunchedEffect(fade) {
        if (fade.cover == null) return@LaunchedEffect
        // Hold the old cover until the new one is drawn; bounded, so a cover
        // that never comes doesn't pin the old one.
        withTimeoutOrNull(COVER_WAIT_MS) { snapshotFlow { ready() }.first { it } }
        fade.alpha.animateTo(0f, tween(COVER_FADE_MS, easing = FastOutSlowInEasing))
        fade.done = true
    }
    LaunchedEffect(art) {
        snapshotFlow { art.loaded && art.displayedCover != null }.first { it }
        history.settled = art
    }

    val cover = fade.cover?.takeIf { !fade.done } ?: return
    val context = LocalPlatformContext.current
    val painter = cover.painter ?: remember(cover.image, context) { cover.image.asPainter(context) }
    Image(
        painter = painter,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.graphicsLayer { alpha = fade.alpha.value },
    )
}

@Stable
private class CoverFade(val fromArt: PlayerArtwork?, val cover: DecodedAutoMixCover?) {
    val alpha = Animatable(1f)
    var done by mutableStateOf(false)
}

/** What [OutgoingPlayerCover] remembers across covers. Not state: nothing draws from it. */
private class CoverHistory {
    var settled: PlayerArtwork? = null
    var fade: CoverFade? = null
}

private const val COVER_WAIT_MS = 1_600L

/** Dial's change length, on one easing. */
private const val COVER_FADE_MS = 500
