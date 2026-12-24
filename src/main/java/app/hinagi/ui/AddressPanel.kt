/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import mozilla.components.compose.browser.toolbar.BrowserEditToolbar
import mozilla.components.compose.browser.toolbar.store.BrowserEditToolbarAction.SearchQueryUpdated
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarAction.CommitUrl
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarStore
import mozilla.components.lib.state.ext.observeAsComposableState

/**
 * Where addresses and searches are typed.
 *
 * It floats above everything instead of being attached to the bar, so it looks the same no matter where it was
 * called from: a page, an empty Space or the sidebar.
 *
 * @param insets What the system covers, including the keyboard.
 * @param suggestions Shown right below what is typed.
 */
@Composable
fun AddressPanel(
    store: BrowserToolbarStore,
    insets: PaddingValues,
    onDismiss: () -> Unit,
    suggestions: @Composable () -> Unit,
) {
    val state = store.observeAsComposableState { it.editState }.value
    FloatingPanel(insets, onDismiss) {
        FlatField {
            BrowserEditToolbar(
                query = state.query.current,
                hint = stringResource(state.hint),
                isQueryPrefilled = state.isQueryPrefilled,
                usePrivateModeQueries = state.isQueryPrivate,
                backgroundColor = Color.Transparent,
                showDivider = false,
                suggestion = state.suggestion,
                editActionsStart = state.editActionsStart,
                editActionsEnd = state.editActionsEnd,
                onUrlCommitted = { store.dispatch(CommitUrl(it)) },
                onUrlEdit = { store.dispatch(SearchQueryUpdated(it)) },
                onInteraction = { store.dispatch(it) },
            )
        }
        val hairline = LocalLook.current.panelHairline
        Box(
            // Takes no more than its content needs, and no more than there is room for.
            Modifier.weight(1f, fill = false).drawWithContent {
                drawContent()
                // A line below what is typed, but only once there is something to separate it from.
                if (size.height > 0) drawRect(hairline, size = size.copy(height = 1.dp.toPx()))
            }
        ) {
            suggestions()
        }
    }
}

/** The panel is the field. A second one inside of it, as the toolbar draws it, would be one too many. */
@Composable
private fun FlatField(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val flat = remember(colors) { colors.copy(surfaceContainerHighest = Color.Transparent) }
    MaterialTheme(colorScheme = flat, content = content)
}

/** A panel near the top of the window, over a scrim that dismisses it. */
@Composable
fun FloatingPanel(
    insets: PaddingValues,
    onDismiss: () -> Unit,
    scrim: Float = SCRIM,
    content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(Sizes.panelCorner)
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = arrival.value }
                .background(look.scrim.copy(alpha = scrim))
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                .clearAndSetSemantics {}
        )
        val top = insets.calculateTopPadding()
        val bottom = insets.calculateBottomPadding()
        // A little above the middle where there is room, close to the edge where the keyboard leaves none.
        val offset = if (maxHeight - bottom > 560.dp) maxHeight * 0.13f else 8.dp
        val start = top + (offset - top).coerceAtLeast(8.dp)
        Column(
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .padding(start = 10.dp, end = 10.dp, top = start)
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .heightIn(max = (maxHeight - start - bottom - 10.dp).coerceAtLeast(64.dp))
                    .graphicsLayer {
                        val scale = 0.96f + 0.04f * arrival.value
                        scaleX = scale
                        scaleY = scale
                        alpha = arrival.value
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .shadow(24.dp, shape, ambientColor = look.shadow, spotColor = look.shadow)
                    .clip(shape)
                    .background(look.panel)
                    .border(1.dp, look.panelHairline, shape)
                    // Taps between the rows must not reach the scrim.
                    .pointerInput(Unit) { detectTapGestures {} },
            content = content,
        )
    }
}

private const val SCRIM = 0.34f
