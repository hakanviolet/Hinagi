/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.menu

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.Sizes
import app.hinagi.ui.Toggle
import app.hinagi.ui.Type
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import mozilla.components.compose.base.text.value
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuAttribution
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemSummary
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIcon
import mozilla.components.compose.menu.ui.MenuItemIconBitmap
import mozilla.components.compose.menu.ui.MenuItemIconDrawable
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.compose.menu.ui.MenuItemState
import mozilla.components.lib.state.ext.observeAsComposableState
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.store.MenuAction
import mozilla.components.compose.base.R as baseR
import mozilla.components.ui.icons.R as iconsR

/**
 * Firefox's menus, on a card: buttons to move through pages, the extensions, and short rows for the rest.
 *
 * What can be chosen, and what happens then, is up to [store].
 */
@Composable
fun PageMenu(store: MenuStore, modifier: Modifier = Modifier) {
    val state by store.observeAsComposableState { it }
    val layout = remember(state.menuGroups) { MenuLayout.of(state.menuGroups) }
    val send: (MenuEvent) -> Unit = remember(store) { { store.dispatch(it) } }
    val scroll = rememberScrollState()

    Column(modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        state.attribution?.let { Attribution(it) }
        if (layout.controls.isNotEmpty()) {
            Tiles(Modifier.padding(bottom = 10.dp)) {
                layout.controls.forEach { Control(it, send, Modifier.weight(1f)) }
            }
        }
        Column(Modifier.weight(1f, fill = false).edges(scroll).verticalScroll(scroll)) {
            if (layout.extensions.isNotEmpty()) {
                Extensions(layout, send)
                Rule()
            }
            layout.groups.forEachIndexed { index, group ->
                if (index > 0) Rule()
                when (group) {
                    is MenuItemsGroup.Grid ->
                        Tiles { group.items.forEach { Place(it, send, Modifier.weight(1f)) } }
                    is MenuItemsGroup.Row -> Rows(group.items, send)
                }
            }
        }
        if (layout.footer.isNotEmpty()) {
            Tiles(Modifier.padding(top = 10.dp)) {
                layout.footer.forEach { Foot(it, send, Modifier.weight(1f)) }
            }
        }
    }
}

/** The app that shows this menu, where another one could be expected. */
@Composable
private fun Attribution(attribution: MenuAttribution) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        attribution.icon?.let { Icon(it.painter(), contentDescription = null, Modifier.size(16.dp), Color.Unspecified) }
        Text(attribution.title.value, color = look.onPanelMuted, style = Type.label)
    }
}

@Composable
private fun Tiles(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), content = content)

/** Back, forward and the like. Their icons say it all. */
@Composable
private fun Control(item: MenuItem, send: (MenuEvent) -> Unit, modifier: Modifier) {
    val label = item.contentDescription?.value ?: item.title.text.value
    Tile(item, send, modifier.height(48.dp), label) { item.icon?.let { ItemIcon(it, item.state.muted, 22.dp) } }
}

/** One of the places the browser keeps things in. */
@Composable
private fun Place(item: MenuItem, send: (MenuEvent) -> Unit, modifier: Modifier) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .choosable(item, send)
                .padding(vertical = 8.dp)
                .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        item.icon?.let { ItemIcon(it, item.state.muted, 22.dp) }
        Text(
            text = item.title.text.value,
            color = item.state.color,
            style = Type.label,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Foot(item: MenuItem, send: (MenuEvent) -> Unit, modifier: Modifier) {
    val look = LocalLook.current
    val summary = item.summary
    val label = listOfNotNull(item.title.text.value, summary?.text?.value).joinToString()
    // There is no room for more words here. If they are a warning, the colour has to do.
    val state = summary?.state?.takeIf { it == MenuItemState.WARNING } ?: item.state
    Tile(item, send, modifier.height(Sizes.control), label) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item.icon?.let { ItemIcon(it, state.muted, 20.dp) }
            Text(
                text = item.title.text.value,
                color = if (state == MenuItemState.DEFAULT) look.onPanel else state.color,
                style = Type.row,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A raised button that is read out as [label], whatever it shows. */
@Composable
private fun Tile(
    item: MenuItem,
    send: (MenuEvent) -> Unit,
    modifier: Modifier,
    label: String,
    onLongClick: MenuEvent? = item.onLongClickEvent,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .background(LocalLook.current.panelRaised)
                .choosable(item, send, onLongClick)
                .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
private fun Extensions(layout: MenuLayout, send: (MenuEvent) -> Unit) {
    val look = LocalLook.current
    val manage = stringResource(R.string.browser_menu_manage_extensions)
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp).heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.browser_menu_extensions),
            modifier = Modifier.weight(1f).semantics { heading() },
            color = look.onPanelMuted,
            style = Type.label,
        )
        if (layout.canManage) {
            Text(
                text = stringResource(R.string.hinagi_menu_manage),
                modifier =
                    Modifier.clip(CircleShape)
                        .clickable(role = Role.Button) { send(MenuAction.Navigate.ManageExtensions) }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .semantics { contentDescription = manage },
                color = look.accent,
                style = Type.label,
            )
        }
    }
    layout.notice?.let {
        Text(it.text.value, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp), look.danger, style = Type.label)
    }
    Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The last cell leads to more of them.
        val cells = if (layout.canManage) layout.extensions + null else layout.extensions
        for (row in cells.chunked(COLUMNS)) {
            Tiles {
                for (extension in row) {
                    if (extension != null) {
                        Extension(extension, send, Modifier.weight(1f))
                    } else {
                        MoreExtensions(send, Modifier.weight(1f))
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** What an extension offers for this page. A long press leads to its settings. */
@Composable
private fun Extension(item: StandardMenuItem, send: (MenuEvent) -> Unit, modifier: Modifier) {
    val look = LocalLook.current
    val label = listOfNotNull(item.title.text, item.badge?.text, item.summary?.text).map { it.value }.joinToString()
    Tile(item, send, modifier.height(48.dp), label, onLongClick = item.actionButton?.onClickEvent) {
        Box(Modifier.size(width = 46.dp, height = 40.dp), contentAlignment = Alignment.Center) {
            item.icon?.let { ItemIcon(it, item.state.muted, 24.dp) }
            item.badge?.let {
                Text(
                    text = it.text.value,
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .widthIn(min = 16.dp, max = 34.dp)
                            .background(look.accent, CircleShape)
                            .padding(horizontal = 4.dp),
                    color = look.onAccent,
                    style = Type.badge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            if (item.summary?.state == MenuItemState.WARNING) Dot(look.danger, Modifier.align(Alignment.TopStart))
        }
    }
}

@Composable
private fun MoreExtensions(send: (MenuEvent) -> Unit, modifier: Modifier) {
    val look = LocalLook.current
    val label = stringResource(R.string.browser_menu_discover_more_extensions)
    Box(
        modifier =
            modifier
                .height(48.dp)
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .background(look.panelRaised)
                .clickable(role = Role.Button) { send(MenuAction.Navigate.DiscoverMoreExtensions) }
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconsR.drawable.mozac_ic_plus_24), null, Modifier.size(20.dp), look.onPanelMuted)
    }
}

@Composable
private fun Rows(items: List<MenuItem>, send: (MenuEvent) -> Unit) {
    Column(Modifier.padding(horizontal = 6.dp)) {
        for (item in items) {
            if (item is ExpandableMenuItem) Expandable(item, send) else RowOf(item, send)
        }
    }
}

/** A row that makes place for others. */
@Composable
private fun Expandable(item: ExpandableMenuItem, send: (MenuEvent) -> Unit) {
    var isExpanded by rememberSaveable(item.title.toString()) { mutableStateOf(false) }
    val isHeaderShown = !isExpanded || !item.hideOnExpand
    val description =
        stringResource(
            if (isExpanded) {
                baseR.string.mozac_compose_base_a11y_state_label_expanded
            } else {
                baseR.string.mozac_compose_base_a11y_state_label_collapsed
            }
        )
    if (isHeaderShown) {
        RowOf(
            item = item,
            send = send,
            modifier =
                Modifier.clickable(role = Role.Button) {
                        isExpanded = !isExpanded
                        send(item.onClickEvent)
                    }
                    .semantics { stateDescription = description },
        ) {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_chevron_down_24),
                contentDescription = null,
                modifier = Modifier.size(18.dp).rotate(if (isExpanded) 180f else 0f),
                tint = LocalLook.current.onPanelMuted,
            )
        }
    }
    AnimatedVisibility(
        visible = isExpanded,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        Column {
            for (entry in item.subMenuItems) {
                entry.onShownEvent?.let { LaunchedEffect(it) { send(it) } }
                RowOf(entry, send)
            }
        }
    }
}

@Composable
private fun RowOf(
    item: MenuItem,
    send: (MenuEvent) -> Unit,
    modifier: Modifier? = null,
    end: @Composable RowScope.() -> Unit = {},
) {
    val look = LocalLook.current
    val isSwitch = item.role == Role.Switch
    val isOn = item.badge?.state == MenuItemState.ACTIVE
    val isDisabled = item.state == MenuItemState.DISABLED
    val click = item.onClickEvent
    val description = item.contentDescription?.value
    // A switch shows that it is on. Its text does not have to.
    val state = if (isSwitch && !isDisabled) MenuItemState.DEFAULT else item.state

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Sizes.controlCorner)), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier =
                Modifier.weight(1f)
                    .then(
                        when {
                            modifier != null -> modifier
                            isSwitch && click != null ->
                                Modifier.toggleable(isOn, enabled = !isDisabled, role = Role.Switch) { send(click) }
                            else -> Modifier.choosable(item, send)
                        }
                    )
                    .semantics(mergeDescendants = true) { description?.let { contentDescription = it } }
                    .heightIn(min = 46.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(20.dp)) { item.icon?.let { ItemIcon(it, state.muted, 20.dp) } }
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.title.text.value,
                    color = state.color,
                    style = Type.row,
                    maxLines = item.title.maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                item.summary?.let { Summary(it) }
            }
            if (item.showNewIndicator) Dot(look.accent)
            if (isSwitch) {
                if (!isDisabled) Toggle(isOn)
            } else {
                item.badge?.let { Text(it.text.value, color = it.state.muted, style = Type.label, maxLines = 1) }
            }
            (item as? StandardMenuItem)?.trailingIcon?.let { TrailingIcon(it, state) }
            end()
        }
        (item as? StandardMenuItem)?.actionButton?.let {
            IconPebble(
                icon = it.icon,
                label = it.contentDescription.value,
                iconSize = 20.dp,
                tint = it.state.muted,
                onClick = { send(it.onClickEvent) },
            )
        }
    }
}

@Composable
private fun Summary(summary: MenuItemSummary) =
    Text(
        text = summary.text.value,
        color = summary.state.muted,
        style = Type.label,
        maxLines = summary.maxLines,
        overflow = TextOverflow.Ellipsis,
    )

@Composable
private fun TrailingIcon(@DrawableRes icon: Int, state: MenuItemState) =
    Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp), state.muted)

/** An icon in one colour, unless it is a picture of its own. */
@Composable
private fun ItemIcon(icon: MenuItemIcon, tint: Color, size: Dp) {
    Box {
        Icon(
            painter = icon.painter(),
            contentDescription = null,
            modifier = Modifier.size(size).then(if (icon is MenuItemIconBitmap) Modifier.clip(PICTURE) else Modifier),
            tint = if (icon is MenuItemIconRes) tint else Color.Unspecified,
        )
        if (icon.isHighlighted) Dot(LocalLook.current.accent, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Dot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(7.dp).background(color, CircleShape))

@Composable
private fun Rule() =
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 7.dp)
            .height(1.dp)
            .background(LocalLook.current.panelHairline)
    )

@Composable
private fun MenuItemIcon.painter(): Painter =
    when (this) {
        is MenuItemIconRes -> painterResource(iconRes)
        is MenuItemIconDrawable -> rememberDrawablePainter(icon)
        is MenuItemIconBitmap -> remember(icon) { BitmapPainter(icon.asImageBitmap()) }
    }

private val MenuItemState.color: Color
    @Composable
    get() {
        val look = LocalLook.current
        return when (this) {
            MenuItemState.DEFAULT -> look.onPanel
            MenuItemState.ACTIVE -> look.accent
            MenuItemState.DISABLED -> look.onPanel.copy(alpha = DISABLED)
            MenuItemState.WARNING -> look.danger
        }
    }

/** The colour of whatever goes with the text: icons and the small print. */
private val MenuItemState.muted: Color
    @Composable get() = if (this == MenuItemState.DEFAULT) LocalLook.current.onPanelMuted else color

/** Sends what [item] stands for when it is touched. */
@Composable
private fun Modifier.choosable(
    item: MenuItem,
    send: (MenuEvent) -> Unit,
    onLongClick: MenuEvent? = item.onLongClickEvent,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val click = item.onClickEvent ?: return this
    return combinedClickable(
        enabled = item.state != MenuItemState.DISABLED,
        role = item.role,
        onLongClick =
            onLongClick?.let {
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    send(it)
                }
            },
        onClick = { send(click) },
    )
}

/** Lines where the rows go on behind what stays in place. */
@Composable
private fun Modifier.edges(scroll: ScrollState): Modifier {
    val hairline = LocalLook.current.panelHairline
    return drawWithContent {
        drawContent()
        val stroke = 1.dp.toPx()
        if (scroll.canScrollBackward) drawLine(hairline, Offset.Zero, Offset(size.width, 0f), stroke)
        if (scroll.canScrollForward) {
            drawLine(hairline, Offset(0f, size.height), Offset(size.width, size.height), stroke)
        }
    }
}

private const val COLUMNS = 6
private const val DISABLED = 0.38f
private val PICTURE = RoundedCornerShape(5.dp)
