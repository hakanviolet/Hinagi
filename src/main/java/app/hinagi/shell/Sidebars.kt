/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.hinagi.sidebar.Sidebar
import app.hinagi.sidebar.SidebarModel
import app.hinagi.ui.Backdrop
import app.hinagi.ui.LocalLook
import app.hinagi.ui.Sizes
import app.hinagi.ui.backdrop
import mozilla.components.lib.state.ext.observeAsComposableState
import org.mozilla.fenix.ext.components

/** The sidebar in its place next to the page, right on the backdrop. */
@Composable
internal fun Shell.PinnedSidebar(model: SidebarModel, metrics: Metrics, modifier: Modifier = Modifier) {
    Box(modifier.padding(metrics.beside(isSidebarAtEnd)).width(Sizes.pinnedSidebar).fillMaxHeight()) {
        Sidebar(
            model,
            actions,
            canUndo(),
            newVersion = newVersion(),
            isToolbarBelow = isToolbarBelow(),
            isAtEnd = isSidebarAtEnd,
        )
    }
}

/** Room to leave for the system bars around the sidebar, which has the page on its other side. */
private fun Metrics.beside(isAtEnd: Boolean) =
    PaddingValues(
        start = if (isAtEnd) 0.dp else bars.start,
        top = bars.top,
        end = if (isAtEnd) bars.end else 0.dp,
        bottom = bars.bottom,
    )

/** The sidebar as a card over the page, cut from the same backdrop. */
@Composable
internal fun Shell.FloatingSidebar(
    visibility: MutableTransitionState<Boolean>,
    metrics: Metrics,
    modifier: Modifier = Modifier,
    model: @Composable () -> SidebarModel,
) {
    if (!visibility.currentState && !visibility.targetState) return
    val transition = rememberTransition(visibility)
    val progress by
        transition.animateFloat({ spring(stiffness = Spring.StiffnessMediumLow) }) { if (it) 1f else 0f }
    val width = Sizes.floatingSidebar.coerceAtMost(metrics.width - 52.dp)
    val isAtEnd = isSidebarAtEnd
    val away = if (isAtEnd) metrics.bars.end + width + 24.dp else -(metrics.bars.start + width + 24.dp)

    Scrim({ progress }, onTap = ::hideSidebar)
    SidebarCard(
        backdrop = backdrop,
        modifier =
            modifier
                .offset { IntOffset(x = (away * (1f - progress)).roundToPx(), y = 0) }
                .padding(metrics.beside(isAtEnd))
                .width(width),
        isAtEnd = isAtEnd,
    ) {
        Sidebar(
            model(),
            actions,
            canUndo(),
            newVersion = newVersion(),
            isToolbarBelow = isToolbarBelow(),
            isAtEnd = isAtEnd,
        )
    }
}

/** Dims the page while something is in front of it. */
@Composable
internal fun Scrim(progress: () -> Float, onTap: () -> Unit) {
    val onTapNow by rememberUpdatedState(onTap)
    val color = LocalLook.current.scrim.copy(alpha = SCRIM)
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = progress() }
            .background(color)
            .pointerInput(Unit) { detectTapGestures { onTapNow() } }
            .clearAndSetSemantics {}
    )
}

@Composable
internal fun SidebarCard(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    isAtEnd: Boolean = false,
    content: @Composable () -> Unit,
) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(Sizes.panelCorner)
    val radius = with(LocalDensity.current) { Sizes.panelCorner.toPx() }
    Box(
        modifier
            .fillMaxHeight()
            .padding(start = if (isAtEnd) 0.dp else GAP, top = GAP, end = if (isAtEnd) GAP else 0.dp, bottom = GAP)
            .shadow(24.dp, shape, ambientColor = look.shadow, spotColor = look.shadow)
            .backdrop(backdrop) { size, _ -> addRoundRect(RoundRect(size.toRect(), CornerRadius(radius))) }
            .clip(shape)
            .border(1.dp, look.hairline, shape)
            // Taps between the rows must not reach the scrim.
            .pointerInput(Unit) { detectTapGestures {} }
    ) {
        content()
    }
}

@Composable
private fun canUndo(): Boolean {
    val store = LocalContext.current.components.core.store
    return store.observeAsComposableState { it.undoHistory.tabs.isNotEmpty() }.value
}

@Composable private fun newVersion() = LocalContext.current.components.updates.newVersion.collectAsState().value

/** Read again whenever the sidebar comes up. It is never there together with the settings. */
@Composable
private fun isToolbarBelow(): Boolean {
    val settings = LocalContext.current.components.settings
    return remember { settings.hinagiToolbarBelow }
}

private val GAP = 6.dp
private const val SCRIM = 0.32f
