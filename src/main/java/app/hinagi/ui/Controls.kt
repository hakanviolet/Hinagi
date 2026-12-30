/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.hinagi.space.Symbol
import org.mozilla.fenix.R
import org.mozilla.fenix.compose.Favicon

/** Measurements shared by the parts of the shell, so that they line up. */
object Sizes {
    /** Between the page and the edge of the window. */
    val pageMargin = 6.dp
    val pageCorner = 16.dp

    /** Between two pages on screen. */
    val splitGap = 10.dp

    /** The dock without the page corners it carries on top. */
    val dock = 56.dp
    val control = 44.dp
    val controlCorner = 13.dp
    val panelCorner = 22.dp
    val pinnedSidebar = 272.dp
    val floatingSidebar = 340.dp
}

/** A button that is nothing but an icon. All of [size] can be touched. */
@Composable
fun IconPebble(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = Sizes.control,
    iconSize: Dp = 22.dp,
    tint: Color = LocalLook.current.ink,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = if (enabled) tint else tint.copy(alpha = tint.alpha * 0.35f),
        )
    }
}

/** Shows the side the sidebar is on. */
@DrawableRes
fun sidebarIcon(isAtEnd: Boolean) = if (isAtEnd) R.drawable.hinagi_ic_sidebar_end_24 else R.drawable.hinagi_ic_sidebar_24

/** Closes the panel it is on. There is nothing to confirm, whatever was chosen there already counts. */
@Composable
fun DoneButton(onClick: () -> Unit) {
    val look = LocalLook.current
    Text(
        text = stringResource(R.string.hinagi_editor_done),
        modifier =
            Modifier.clip(RoundedCornerShape(12.dp))
                .background(look.accent)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        color = look.onAccent,
        style = Type.heading,
    )
}

/** A switch the size of the text next to it. It only shows a state: what gets touched is the row it stands in. */
@Composable
fun Toggle(isOn: Boolean, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val position by animateFloatAsState(if (isOn) 1f else 0f, label = "toggle")
    Canvas(modifier.size(width = 38.dp, height = 22.dp)) {
        val middle = size.height / 2
        val way = if (layoutDirection == LayoutDirection.Rtl) 1 - position else position
        drawRoundRect(lerp(look.onPanel.copy(alpha = 0.46f), look.accent, position), cornerRadius = CornerRadius(middle))
        drawCircle(
            color = lerp(look.panel, look.onAccent, position),
            radius = middle - 3.dp.toPx(),
            center = Offset(middle + (size.width - size.height) * way, middle),
        )
    }
}

/** What a Space is recognised by: a drawn [Symbol] or an emoji. */
@Composable
fun SpaceSymbol(symbol: String, modifier: Modifier = Modifier, size: Dp = 20.dp, tint: Color = LocalLook.current.ink) {
    val drawn = Symbol.find(symbol)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (drawn != null) {
            Icon(painterResource(drawn.icon), contentDescription = null, Modifier.size(size), tint = tint)
        } else {
            // Emoji are drawn a little larger than their font size. They should not grow with the font scale either.
            val fontSize = with(LocalDensity.current) { (size * 0.82f).toSp() }
            Text(symbol, style = TextStyle(fontSize = fontSize), color = tint, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * A thin shadow around a shape that is not quite opaque. An ordinary one would shine through and leave a visible edge
 * inside the shape.
 */
fun Modifier.halo(corner: Dp, color: Color) = drawWithCache {
    val radius = CornerRadius(corner.toPx())
    val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }
    val step = 0.6.dp.toPx()
    onDrawBehind {
        clipPath(shape, ClipOp.Difference) {
            for (ring in 1..3) {
                val reach = ring * step
                drawRoundRect(
                    color = color.copy(alpha = color.alpha * 0.22f),
                    topLeft = Offset(-reach, -reach + step),
                    size = Size(size.width + reach * 2, size.height + reach * 2),
                    cornerRadius = CornerRadius(radius.x + reach),
                )
            }
        }
    }
}

/** Marks the tab that is on screen together with the selected one. */
fun Modifier.beside(shape: Shape) = composed {
    val look = LocalLook.current
    background(look.pebble).border(1.dp, look.inkFaint, shape)
}

/** Holds two tabs that share the screen, so that they read as one. The pair on screen now stands out a little more. */
fun Modifier.pair(shape: Shape, isOnScreen: Boolean) = composed {
    val look = LocalLook.current
    clip(shape).background(look.pebble).border(1.dp, if (isOnScreen) look.inkFaint else look.hairline, shape)
}

/** Draws the icon of a site. Replaced where there is no browser to get icons from. */
val LocalSiteIcon =
    staticCompositionLocalOf<@Composable (url: String, size: Dp, isPrivate: Boolean) -> Unit> {
        { url, size, isPrivate ->
            Favicon(url = url, size = size, isPrivate = isPrivate, shape = RoundedCornerShape(size / 4))
        }
    }

/** A menu on a panel, anchored to whatever it is called in. */
@Composable
fun PanelMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = look.panel,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, look.panelHairline),
        content = content,
    )
}

@Composable
fun MenuRow(label: String, @DrawableRes icon: Int?, isDangerous: Boolean = false, onClick: () -> Unit) {
    val look = LocalLook.current
    val color = if (isDangerous) look.danger else look.onPanel
    DropdownMenuItem(
        text = { Text(label, style = Type.row) },
        onClick = onClick,
        leadingIcon =
            icon?.let { { Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp)) } },
        colors = MenuDefaults.itemColors(textColor = color, leadingIconColor = color),
    )
}
