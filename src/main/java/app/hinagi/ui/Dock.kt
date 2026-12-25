/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * The bar at the bottom of a phone.
 *
 * @param carriesPage Whether there is a page above. The dock then rounds the lower corners of the page itself, in an
 *   extra strip on top of its own height, so that they stay together while the dock scrolls away.
 */
@Composable
fun Dock(
    backdrop: Backdrop,
    carriesPage: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val look = LocalLook.current
    val density = LocalDensity.current
    val corner = with(density) { if (carriesPage) Sizes.pageCorner.toPx() else 0f }
    val margin = with(density) { if (carriesPage) Sizes.pageMargin.toPx() else 0f }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .backdrop(backdrop) { size, _ ->
                    moveTo(0f, 0f)
                    pageBottom(size, corner, margin)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                .drawWithCache {
                    val edge = Path().apply { pageBottom(size, corner, margin, start = true) }
                    val stroke = Stroke(1.dp.toPx())
                    onDrawBehind { if (carriesPage) drawPath(edge, look.hairline, style = stroke) }
                }
                .padding(top = if (carriesPage) Sizes.pageCorner else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier.widthIn(max = 640.dp).fillMaxWidth().height(Sizes.dock).padding(horizontal = Sizes.pageMargin),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** The lower edge of the page: down around one corner, along the dock and up around the other. */
private fun Path.pageBottom(size: Size, corner: Float, margin: Float, start: Boolean = false) {
    if (start) moveTo(margin, 0f) else lineTo(margin, 0f)
    if (corner > 0f) {
        arcTo(Rect(Offset(margin + corner, 0f), corner), startAngleDegrees = 180f, sweepAngleDegrees = -90f, false)
        lineTo(size.width - margin - corner, corner)
        arcTo(
            Rect(Offset(size.width - margin - corner, 0f), corner),
            startAngleDegrees = 90f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
        )
    }
}

/**
 * Where the page is, or where to go.
 *
 * @param label The site, or null to show [hint] instead.
 * @param progress How much of the page is loaded, 0 to 1, or null if nothing is happening.
 */
@Composable
fun AddressPill(
    label: String?,
    hint: String,
    progress: Float?,
    modifier: Modifier = Modifier,
    isAddress: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    start: @Composable RowScope.() -> Unit = {},
    end: @Composable RowScope.() -> Unit = {},
) {
    val look = LocalLook.current
    Row(
        modifier =
            modifier
                .height(Sizes.control)
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .background(look.pebble)
                .drawWithContent {
                    drawContent()
                    if (progress != null) {
                        val height = 2.dp.toPx()
                        drawRect(look.accent, Offset(0f, size.height - height), Size(size.width * progress, height))
                    }
                },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        start()
        Box(
            modifier =
                Modifier.weight(1f)
                    .fillMaxHeight()
                    .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
                    .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label ?: hint,
                modifier = Modifier.fillMaxWidth(),
                style = Type.row,
                color = if (label != null) look.ink else look.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = if (label != null && isAddress) TextOverflow.StartEllipsis else TextOverflow.Ellipsis,
            )
        }
        end()
    }
}
