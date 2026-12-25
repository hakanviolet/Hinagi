/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.peek

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.sidebar.siteLabel
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.Sizes
import app.hinagi.ui.Type
import kotlinx.coroutines.launch
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/**
 * A card with a page in it, over the page it was called from.
 *
 * Its handle is at the bottom, where the thumb already is. Pulled down the card goes away, pushed up it becomes a tab.
 *
 * @param progress How much of the page is there, null once it all is.
 */
@Composable
fun PeekCard(
    title: String,
    url: String,
    progress: Float?,
    insets: PaddingValues,
    onDismiss: () -> Unit,
    onKeep: () -> Unit,
    isSecure: Boolean = false,
    page: @Composable () -> Unit,
) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(Sizes.panelCorner)
    val scope = rememberCoroutineScope()
    val arrival = remember { Animatable(0f) }
    val pull = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    LaunchedEffect(Unit) { arrival.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = arrival.value }
                .background(look.scrim.copy(alpha = SCRIM))
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                .clearAndSetSemantics {}
        )
        Column(
            Modifier.align(Alignment.BottomCenter)
                .padding(insets)
                // Enough of the page below stays visible to know where one is.
                .padding(start = 12.dp, end = 12.dp, top = maxHeight * 0.07f, bottom = 10.dp)
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .graphicsLayer {
                    val scale = 0.9f + 0.1f * arrival.value
                    scaleX = scale
                    scaleY = scale
                    alpha = arrival.value.coerceIn(0f, 1f)
                    translationY = pull.value
                }
                .shadow(24.dp, shape, ambientColor = look.shadow, spotColor = look.shadow)
                .clip(shape)
                .background(look.panel)
                .border(1.dp, look.panelHairline, shape)
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) { page() }
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(Sizes.dock)
                        .drawWithContent {
                            drawContent()
                            if (progress != null) {
                                drawRect(look.accent, Offset.Zero, Size(size.width * progress, 2.dp.toPx()))
                            }
                        }
                        .draggable(
                            state =
                                rememberDraggableState { delta ->
                                    scope.launch { pull.snapTo((pull.value + delta).coerceAtLeast(-threshold * 1.4f)) }
                                },
                            orientation = Orientation.Vertical,
                            onDragStopped = {
                                when {
                                    pull.value > threshold -> onDismiss()
                                    pull.value < -threshold -> onKeep()
                                    else -> pull.animateTo(0f)
                                }
                            },
                        )
                        .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_cross_24,
                    label = stringResource(R.string.hinagi_peek_close),
                    tint = look.onPanel,
                    onClick = onDismiss,
                )
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (title.isNotBlank()) PeekLine(title, isTitle = true)
                    PeekOrigin(siteLabel(url), isSecure, prominent = title.isBlank())
                }
                IconPebble(
                    icon = R.drawable.hinagi_ic_keep_24,
                    label = stringResource(R.string.hinagi_peek_open),
                    tint = look.onPanel,
                    onClick = onKeep,
                )
            }
        }
    }
}

@Composable
private fun PeekOrigin(site: String, isSecure: Boolean, prominent: Boolean) {
    val look = LocalLook.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter =
                painterResource(
                    if (isSecure) iconsR.drawable.mozac_ic_shield_checkmark_24 else iconsR.drawable.mozac_ic_shield_slash_24
                ),
            contentDescription = null,
            modifier = Modifier.size(if (prominent) 14.dp else 12.dp),
            tint = if (isSecure) look.onPanelMuted else look.danger,
        )
        PeekLine(site, isTitle = prominent, isAddress = true)
    }
}

@Composable
private fun PeekLine(text: String, isTitle: Boolean, isAddress: Boolean = false) {
    val look = LocalLook.current
    Text(
        text = text,
        color = if (isTitle) look.onPanel else look.onPanelMuted,
        style = if (isTitle) Type.row else Type.label,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = if (isAddress) TextOverflow.StartEllipsis else TextOverflow.Ellipsis,
    )
}

private const val SCRIM = 0.42f
