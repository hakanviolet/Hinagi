/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.hinagi.ui.LocalLook
import app.hinagi.ui.MenuRow
import app.hinagi.ui.PanelMenu
import app.hinagi.ui.Sizes
import app.hinagi.ui.Type
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/** Close enough to the middle to mean it. */
private const val SNAP = 0.04f

/**
 * What lies on top of two pages: a ring around the one in use, the origin of the other one, and the handle between
 * them.
 *
 * @param front Where the page in use is.
 * @param side Where the other one is, below or above [front] or to one side of it.
 * @param onResize Called with the share of the page that comes first in the direction of reading.
 * @param sideLabel Host or label of the inactive page, shown so both origins remain visible at once.
 * @param isSideSecure Whether the inactive page is loaded over a secure connection.
 */
@Composable
fun SplitLayer(
    front: IntRect,
    side: IntRect,
    onResize: (Float) -> Unit,
    onSwap: () -> Unit,
    onEnd: () -> Unit,
    sideLabel: String? = null,
    isSideSecure: Boolean = false,
) {
    val look = LocalLook.current
    val isStacked = front.left == side.left
    Box(
        modifier =
            Modifier.fillMaxSize().drawBehind {
                val width = 2.dp.toPx()
                drawRoundRect(
                    color = look.accent,
                    topLeft = Offset(front.left + width / 2, front.top + width / 2),
                    size = Size(front.width - width, front.height - width),
                    cornerRadius = CornerRadius(Sizes.pageCorner.toPx() - width / 2),
                    style = Stroke(width),
                )
            },
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        if (!sideLabel.isNullOrBlank()) {
            SideOriginBadge(side, sideLabel, isSideSecure)
        }
        val gap =
            if (isStacked) {
                IntRect(side.left, min(front.bottom, side.bottom), side.right, max(front.top, side.top))
            } else {
                IntRect(min(front.right, side.right), side.top, max(front.left, side.left), side.bottom)
            }
        val length = if (isStacked) max(front.bottom, side.bottom) else max(front.right, side.right)
        Handle(gap, isStacked, length, onResize, onSwap, onEnd)
    }
}

@Composable
private fun SideOriginBadge(side: IntRect, label: String, isSecure: Boolean) {
    val look = LocalLook.current
    val density = LocalDensity.current
    val sideWidth = with(density) { side.width.toDp() }
    val inset = with(density) { 8.dp.roundToPx() }
    Box(
        modifier =
            Modifier.absoluteOffset { IntOffset(side.left, side.top + inset) }
                .width(sideWidth)
                .padding(horizontal = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier =
                Modifier.widthIn(max = 220.dp)
                    .clip(CircleShape)
                    .background(look.panel.copy(alpha = 0.92f))
                    .border(1.dp, look.panelHairline, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter =
                    painterResource(
                        if (isSecure) iconsR.drawable.mozac_ic_shield_checkmark_24 else iconsR.drawable.mozac_ic_shield_slash_24
                    ),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = if (isSecure) look.onPanelMuted else look.danger,
            )
            Text(
                text = label,
                color = look.onPanel,
                style = Type.label,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
    }
}

/**
 * Moves the border between the pages when it is dragged and opens a menu when it is tapped.
 *
 * @param gap The room between the pages.
 * @param length How far the pages reach together.
 */
@Composable
private fun Handle(
    gap: IntRect,
    isStacked: Boolean,
    length: Int,
    onResize: (Float) -> Unit,
    onSwap: () -> Unit,
    onEnd: () -> Unit,
) {
    val look = LocalLook.current
    val breadth = if (isStacked) gap.height else gap.width
    val isReversed = !isStacked && LocalLayoutDirection.current == LayoutDirection.Rtl
    val label = stringResource(R.string.hinagi_split_menu)
    val area = if (isStacked) DpSize(96.dp, 36.dp) else DpSize(36.dp, 96.dp)
    val bar = if (isStacked) DpSize(40.dp, 4.dp) else DpSize(4.dp, 40.dp)
    var middle by
        remember(gap, length) { mutableFloatStateOf(if (isStacked) gap.top + breadth / 2f else gap.left + breadth / 2f) }
    var isDragged by remember { mutableStateOf(false) }
    var isMenuOpen by remember { mutableStateOf(false) }
    val drag = rememberDraggableState {
        middle = (middle + it).coerceIn(length * Splits.SMALLEST_SHARE, length * (1 - Splits.SMALLEST_SHARE))
    }
    Box(
        modifier =
            Modifier.absoluteOffset {
                    val x = if (isStacked) gap.left + gap.width / 2f else middle
                    val y = if (isStacked) middle else gap.top + gap.height / 2f
                    IntOffset((x - area.width.toPx() / 2).roundToInt(), (y - area.height.toPx() / 2).roundToInt())
                }
                .size(area)
                .draggable(
                    state = drag,
                    orientation = if (isStacked) Orientation.Vertical else Orientation.Horizontal,
                    onDragStarted = { isDragged = true },
                    onDragStopped = {
                        isDragged = false
                        val exact = (middle - breadth / 2f) / (length - breadth)
                        val share = if (abs(exact - 0.5f) < SNAP) 0.5f else exact
                        middle = share * (length - breadth) + breadth / 2f
                        onResize(if (isReversed) 1 - share else share)
                    },
                )
                .clip(CircleShape)
                .clickable(role = Role.Button) { isMenuOpen = true }
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(bar).background(if (isDragged) look.accent else look.inkMuted, CircleShape))
        PanelMenu(isMenuOpen, onDismiss = { isMenuOpen = false }) {
            MenuRow(stringResource(R.string.hinagi_split_swap), iconsR.drawable.mozac_ic_swap_horizontal_24) {
                isMenuOpen = false
                onSwap()
            }
            MenuRow(stringResource(R.string.hinagi_split_end), iconsR.drawable.mozac_ic_cross_24) {
                isMenuOpen = false
                onEnd()
            }
        }
    }
}
