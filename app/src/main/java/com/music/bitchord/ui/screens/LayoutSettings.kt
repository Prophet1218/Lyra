package com.music.bitchord.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.OrderedToggle
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons

/*
 * Lyra: the pieces of Dial's Settings › Layout that need more than a switch —
 * the bottom bar's pages, ordered and switched, and the page the app opens on.
 */

/** A bar page's name, by its id (see [AppSettings.NAV_HOME] and the rest). */
@Composable
internal fun navPageLabel(id: Int): String = stringResource(
    when (id) {
        AppSettings.NAV_EXPLORE -> R.string.explore
        AppSettings.NAV_RADIO -> R.string.radio
        AppSettings.NAV_LIBRARY -> R.string.library
        AppSettings.NAV_SEARCH -> R.string.search
        else -> R.string.home
    },
)

/** The Start Screen row: the page's name on the right, and the choices folding out under it. */
@Composable
internal fun StartScreenSetting(title: String) {
    val startPage by AppSettings.startPage.collectAsStateWithLifecycle()
    val navTabs by AppSettings.navTabs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        SettingsRow(
            icon = SfIcons.Apps,
            title = title,
            subtitle = stringResource(R.string.start_screen_subtitle),
            value = navPageLabel(startPage),
            onClick = { open = !open },
        )
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(240)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                AppSettings.visibleNavPages(navTabs).forEach { page ->
                    SettingsRow(
                        title = navPageLabel(page),
                        trailing = if (page == startPage) {
                            { Icon(SfIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else {
                            null
                        },
                        onClick = {
                            AppSettings.setStartPage(page)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

/** The Navigation Bar Tabs row, folding out the reorderable list under it. */
@Composable
internal fun NavBarTabsSetting(title: String) {
    val navTabs by AppSettings.navTabs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        SettingsRow(
            icon = SfIcons.Reorder,
            title = title,
            subtitle = stringResource(R.string.nav_bar_tabs_subtitle),
            trailing = { Chevron() },
            onClick = { open = !open },
        )
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(240)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160)),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = ROW_INSET, end = ROW_INSET, bottom = 10.dp)) {
                Text(
                    text = stringResource(R.string.nav_bar_tabs_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                ReorderableToggleList(
                    items = navTabs,
                    label = { navPageLabel(it) },
                    onChange = AppSettings::setNavTabs,
                    // At least one page beside Search stays on.
                    canDisable = { list, _ -> list.count { it.enabled } > 1 },
                )
            }
        }
    }
}

/** Rows that can be dragged by their handle into a new order, each with a switch (from Dial). */
@Composable
internal fun <T : Any> ReorderableToggleList(
    items: List<OrderedToggle<T>>,
    label: @Composable (T) -> String,
    onChange: (List<OrderedToggle<T>>) -> Unit,
    canDisable: (List<OrderedToggle<T>>, T) -> Boolean = { _, _ -> true },
) {
    var working by remember(items) { mutableStateOf(items) }
    var dragging by remember { mutableStateOf<T?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { REORDER_ROW_HEIGHT.toPx() }
    val haptics = LocalHapticFeedback.current
    val currentOnChange by rememberUpdatedState(onChange)

    Column(Modifier.fillMaxWidth()) {
        working.forEach { entry ->
            key(entry.item) {
                val isDragging = dragging == entry.item
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(REORDER_ROW_HEIGHT)
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffset else 0f
                            val lift = if (isDragging) 1.03f else 1f
                            scaleX = lift
                            scaleY = lift
                        },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.drag_to_reorder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(40.dp)
                            .padding(8.dp)
                            .pointerInput(entry.item) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragging = entry.item
                                        dragOffset = 0f
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val list = working
                                        val from = list.indexOfFirst { it.item == entry.item }
                                        val to = when {
                                            dragOffset > rowHeightPx / 2 && from < list.lastIndex -> from + 1
                                            dragOffset < -rowHeightPx / 2 && from > 0 -> from - 1
                                            else -> from
                                        }
                                        if (to != from) {
                                            working = list.toMutableList().apply { add(to, removeAt(from)) }
                                            dragOffset += if (to > from) -rowHeightPx else rowHeightPx
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = {
                                        dragging = null
                                        dragOffset = 0f
                                        currentOnChange(working)
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        dragOffset = 0f
                                        currentOnChange(working)
                                    },
                                )
                            },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label(entry.item),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    val allowed = !entry.enabled || canDisable(working, entry.item)
                    IosSwitch(
                        checked = entry.enabled,
                        enabled = allowed,
                        onCheckedChange = { on ->
                            working = working.map { if (it.item == entry.item) it.copy(enabled = on) else it }
                            currentOnChange(working)
                        },
                    )
                }
            }
        }
    }
}

private val REORDER_ROW_HEIGHT = 56.dp
