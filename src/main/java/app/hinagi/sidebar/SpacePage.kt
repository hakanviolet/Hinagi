/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.hinagi.space.Folder
import app.hinagi.space.Space
import app.hinagi.space.Symbol
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.MenuRow
import app.hinagi.ui.PanelMenu
import app.hinagi.ui.SpaceSymbol
import app.hinagi.ui.Type
import app.hinagi.ui.beside
import app.hinagi.ui.halo
import app.hinagi.ui.pair
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/** How far the sites in a folder are from the edge. */
private val INDENT = 16.dp

/** How many stories a live folder can be for. */
private val COUNTS = listOf(3, 5, 10, 20)
private const val PINNED_END = "hinagi:pinned-end"
private const val TABS_START = "hinagi:tabs-start"

/** One Space: its name, what is pinned in it and its tabs. */
@Composable
internal fun SpacePage(entries: SpaceEntries, spaces: List<Space>, actions: SidebarActions) {
    val folders =
        remember(entries) {
            entries.folders.map {
                if (it.folder.feed == null) {
                    FolderLines(it.folder, it.visible.lines(), it.entries.size)
                } else {
                    FolderLines(it.folder, emptyList(), it.stories.count { story -> !story.isOpened }, it.stories)
                }
            }
        }
    val pinned = remember(entries) { entries.pinned.lines() }
    val tabs = remember(entries) { entries.tabs.lines() }
    val byKey = remember(entries) { (folders.flatMap { it.lines } + pinned + tabs).associateBy { it.key } }
    var menuKey by remember { mutableStateOf<Any?>(null) }
    val list = rememberLazyListState()
    val lift =
        rememberLiftState(
            list = list,
            canLift = { key -> key in byKey || folders.any { it.key == key } },
            gapsAt = { lifted, key ->
                val folder = folders.firstOrNull { it.key == key }
                when {
                    folders.any { it.key == lifted } ->
                        listOfNotNull(
                            Side.ABOVE.takeIf { folder != null },
                            Side.BELOW.takeIf { key == folders.last().lastKey(lifted) },
                        )
                    // A live folder is filled by its feed alone.
                    folder?.isLive == true -> emptyList()
                    folder != null -> listOf(if (folder.lines.isEmpty()) Side.INSIDE else Side.BELOW)
                    key == PINNED_END -> if (pinned.isEmpty()) listOf(Side.ABOVE) else emptyList()
                    key == TABS_START -> if (tabs.isEmpty()) listOf(Side.BELOW) else emptyList()
                    key in byKey -> listOf(Side.ABOVE, Side.BELOW)
                    else -> emptyList()
                }
            },
            onDrop = { key, gap ->
                val folder = folders.firstOrNull { it.key == gap.key }
                val line = byKey[key]
                val target = byKey[gap.key]
                val isBelow = gap.side == Side.BELOW
                when {
                    line == null ->
                        actions.placeFolder(
                            folderId = key.toString(),
                            targetId = if (isBelow) folders.last().key else gap.key.toString(),
                            below = isBelow,
                        )
                    folder != null -> actions.drop(line, Slot.Inside(folder.key, first = isBelow))
                    gap.key == PINNED_END -> actions.drop(line, Slot.Pinned)
                    gap.key == TABS_START -> actions.drop(line, Slot.Tabs)
                    target != null -> actions.drop(line, Slot.Beside(target.anchor, isBelow))
                }
            },
            onPress = { key, touched ->
                // Of a pair, the half that was touched.
                val pressed = byKey[key]?.entries
                menuKey = pressed?.get((touched * pressed.size).toInt().coerceIn(pressed.indices))?.key ?: key
            },
        )

    val row: @Composable (Line) -> Unit = { line ->
        LineRow(line, actions, { menuKey = it.key }) { entry ->
            EntryMenu(
                entry = entry,
                isOpen = menuKey == entry.key,
                onDismiss = { menuKey = null },
                spaces = spaces,
                isPrivate = false,
                actions = actions,
                folders = entries.folders.map { it.folder }.filter { it.feed == null },
                spaceId = entries.space.id,
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().liftable(lift),
        state = list,
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        item(key = "hinagi:name") { SpaceName(entries, spaces, actions) }
        folders.forEach { folder ->
            item(key = folder.key) {
                LiftedRow(lift, folder.key, startOf = { side -> if (side == Side.BELOW) INDENT else 0.dp }) {
                    FolderRow(folder, actions) { menuKey = folder.key }
                    FolderMenu(folder.folder, menuKey == folder.key, { menuKey = null }, actions)
                }
            }
            // While a folder moves, it is closed.
            if (lift.isMoving && lift.liftedKey == folder.key) return@forEach
            if (folder.isLive && folder.folder.isOpen) {
                if (folder.stories.isEmpty()) {
                    item(key = folder.emptyKey) { LiftedRow(lift, folder.emptyKey) { NothingNew() } }
                }
                items(folder.stories, key = folder::keyOf) { story ->
                    LiftedRow(lift, folder.keyOf(story)) { StoryRow(folder.key, story, actions) }
                }
            }
            items(folder.lines, key = { it.key }) { line ->
                val isFolderLifted = folders.any { it.key == lift.liftedKey }
                LiftedRow(lift, line.key, startOf = { if (isFolderLifted) 0.dp else INDENT }) {
                    Box(Modifier.padding(start = INDENT)) { row(line) }
                }
            }
        }
        items(pinned, key = { it.key }) { line -> LiftedRow(lift, line.key) { row(line) } }
        item(key = PINNED_END) {
            LiftedRow(lift, PINNED_END) { PinnedEnd(entries, actions) }
        }
        item(key = TABS_START) {
            LiftedRow(lift, TABS_START) { NewTabRow(actions) }
        }
        items(tabs, key = { it.key }) { line -> LiftedRow(lift, line.key) { row(line) } }
    }
}

/**
 * @property count How many sites are in the folder, whether they show or not. In a live folder, how many stories were
 *   not opened yet.
 * @property stories What is in a live folder.
 */
private class FolderLines(
    val folder: Folder,
    val lines: List<Line>,
    val count: Int,
    val stories: List<StoryEntry> = emptyList(),
) {
    val key: String
        get() = folder.id

    val isLive: Boolean
        get() = folder.feed != null

    /** Key of the row that says there is nothing in a live folder. */
    val emptyKey = "hinagi:empty:$key"

    fun keyOf(entry: StoryEntry) = "hinagi:story:$key:${entry.story.id}"

    /** The last row there is of this folder while the one with the key [lifted] moves. */
    fun lastKey(lifted: Any) =
        when {
            key == lifted -> key
            isLive && folder.isOpen -> stories.lastOrNull()?.let(::keyOf) ?: emptyKey
            else -> lines.lastOrNull()?.key ?: key
        }
}

/** Private tabs belong to no Space and leave no pins behind, so all there is to them is a list. */
@Composable
internal fun PrivateTabs(tabs: List<Entry>, actions: SidebarActions, modifier: Modifier) {
    val look = LocalLook.current
    var menuKey by remember { mutableStateOf<String?>(null) }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
        item(key = "hinagi:name") {
            Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(iconsR.drawable.mozac_ic_private_mode_24),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = look.ink,
                )
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.hinagi_private_tabs), color = look.ink, style = Type.heading)
            }
        }
        item(key = TABS_START) { NewTabRow(actions) }
        items(tabs.lines(), key = { it.key }) { line ->
            Box(Modifier.animateItem()) {
                LineRow(line, actions, { menuKey = it.key }, isPrivate = true, hasLongPress = true) { entry ->
                    EntryMenu(entry, menuKey == entry.key, { menuKey = null }, emptyList(), isPrivate = true, actions)
                }
            }
        }
    }
}

@Composable
private fun SpaceName(entries: SpaceEntries, spaces: List<Space>, actions: SidebarActions) {
    val look = LocalLook.current
    val space = entries.space
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpaceSymbol(space.symbol, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = space.name,
            modifier = Modifier.weight(1f),
            color = look.ink,
            style = Type.heading,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box {
            IconPebble(
                icon = iconsR.drawable.mozac_ic_ellipsis_horizontal_24,
                label = stringResource(R.string.hinagi_space_menu, space.name),
                iconSize = 18.dp,
                tint = look.inkMuted,
            ) {
                isMenuOpen = true
            }
            SpaceMenu(space, spaces.indexOf(space), spaces.size, isMenuOpen, { isMenuOpen = false }, actions, isInFront = true)
        }
    }
}

/**
 * Holds a row in the list, lets it follow the finger and shows where another one would land.
 *
 * @param startOf How far from the edge another row would be there.
 */
@Composable
private fun LazyItemScope.LiftedRow(
    lift: LiftState,
    key: Any,
    startOf: (Side) -> Dp = { 0.dp },
    content: @Composable () -> Unit,
) {
    val look = LocalLook.current
    val isLifted = lift.liftedKey == key
    Box(
        modifier =
            Modifier.zIndex(if (isLifted) 1f else 0f)
                .then(if (isLifted) Modifier else Modifier.animateItem())
                .drawWithContent {
                    drawContent()
                    val gap = lift.gap
                    if (gap?.key != key) return@drawWithContent
                    val thickness = 2.5.dp.toPx()
                    if (gap.side == Side.INSIDE) {
                        drawRoundRect(
                            color = look.accent,
                            topLeft = Offset(thickness / 2, thickness / 2),
                            size = Size(size.width - thickness, size.height - thickness),
                            cornerRadius = CornerRadius(12.dp.toPx()),
                            style = Stroke(thickness),
                        )
                        return@drawWithContent
                    }
                    val inset = 10.dp.toPx()
                    val start = startOf(gap.side).toPx()
                    val y = (if (gap.side == Side.BELOW) size.height else 0f) - thickness / 2
                    drawRoundRect(
                        color = look.accent,
                        topLeft = Offset(if (layoutDirection == LayoutDirection.Ltr) inset + start else inset, y),
                        size = Size(size.width - inset * 2 - start, thickness),
                        cornerRadius = CornerRadius(thickness / 2),
                    )
                }
                .graphicsLayer {
                    if (lift.liftedKey == key) {
                        translationY = lift.shift
                        scaleX = 1.02f
                        scaleY = 1.02f
                        alpha = 0.92f
                    }
                }
    ) {
        content()
    }
}

/** A folder: a tap opens and closes it. */
@Composable
private fun FolderRow(folder: FolderLines, actions: SidebarActions, onMenu: () -> Unit) {
    val look = LocalLook.current
    val isOpen = folder.folder.isOpen
    val turn by animateFloatAsState(if (isOpen) 0f else -90f, label = "folder")
    val menuLabel = stringResource(R.string.hinagi_entry_menu)
    val state = stringResource(if (isOpen) R.string.hinagi_folder_open else R.string.hinagi_folder_closed)
    val unopened = pluralStringResource(R.plurals.hinagi_feed_unopened, folder.count, folder.count)
    Row(
        modifier =
            Modifier.padding(vertical = 1.dp)
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { actions.toggleFolder(folder.key) }
                .semantics {
                    stateDescription = state
                    onLongClick(menuLabel) {
                        onMenu()
                        true
                    }
                }
                .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter =
                painterResource(
                    if (folder.isLive) iconsR.drawable.mozac_ic_newsfeed_24 else iconsR.drawable.mozac_ic_folder_24
                ),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = look.ink,
        )
        Spacer(Modifier.width(10.dp))
        RowTitle(folder.folder.name, Modifier.weight(1f))
        if ((!isOpen || folder.isLive) && folder.count > 0) {
            Text(
                text = folder.count.toString(),
                modifier =
                    Modifier.padding(start = 6.dp).semantics { if (folder.isLive) contentDescription = unopened },
                color = look.inkMuted,
                style = Type.label,
            )
        }
        Icon(
            painter = painterResource(iconsR.drawable.mozac_ic_chevron_down_20),
            contentDescription = null,
            // Closed, it points to where the text goes.
            modifier =
                Modifier.padding(start = 6.dp).size(18.dp).rotate(
                    if (LocalLayoutDirection.current == LayoutDirection.Ltr) turn else -turn
                ),
            tint = look.inkMuted,
        )
    }
}

@Composable
private fun FolderMenu(folder: Folder, isOpen: Boolean, onDismiss: () -> Unit, actions: SidebarActions) {
    var isCounting by remember(isOpen) { mutableStateOf(false) }
    val feed = folder.feed
    PanelMenu(isOpen, onDismiss) {
        if (feed != null && isCounting) {
            COUNTS.forEach { count ->
                MenuRow(
                    stringResource(R.string.hinagi_feed_count, count),
                    iconsR.drawable.mozac_ic_checkmark_24.takeIf { count == feed.count },
                ) {
                    onDismiss()
                    actions.setFeed(folder.id, feed.copy(count = count))
                }
            }
            return@PanelMenu
        }
        if (feed != null) {
            MenuRow(stringResource(R.string.hinagi_feed_refresh), iconsR.drawable.mozac_ic_arrow_clockwise_24) {
                onDismiss()
                actions.refreshFolder(folder.id)
            }
            MenuRow(
                stringResource(R.string.hinagi_feed_count, feed.count),
                iconsR.drawable.mozac_ic_reading_list_24,
            ) {
                isCounting = true
            }
            MenuRow(
                stringResource(if (feed.keepsOpened) R.string.hinagi_feed_hide_opened else R.string.hinagi_feed_keep_opened),
                iconsR.drawable.mozac_ic_checkmark_24,
            ) {
                onDismiss()
                actions.setFeed(folder.id, feed.copy(keepsOpened = !feed.keepsOpened))
            }
        }
        MenuRow(stringResource(R.string.hinagi_rename), iconsR.drawable.mozac_ic_edit_24) {
            onDismiss()
            actions.renameFolder(folder.id)
        }
        MenuRow(
            stringResource(if (feed == null) R.string.hinagi_folder_remove else R.string.hinagi_feed_remove),
            iconsR.drawable.mozac_ic_delete_24,
        ) {
            onDismiss()
            actions.removeFolder(folder.id)
        }
    }
}

/** A story in a live folder. A tap opens it, a long press shows it in Peek. */
@Composable
private fun StoryRow(folderId: String, entry: StoryEntry, actions: SidebarActions) {
    val look = LocalLook.current
    val state = stringResource(if (entry.isOpened) R.string.hinagi_feed_opened else R.string.hinagi_feed_new)
    Row(
        modifier =
            Modifier.padding(start = INDENT, top = 1.dp, bottom = 1.dp)
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.hinagi_peek),
                    onLongClick = { actions.peekAtStory(folderId, entry.story) },
                    onClick = { actions.openStory(folderId, entry.story) },
                )
                .semantics { stateDescription = state }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(6.dp).background(if (entry.isOpened) Color.Transparent else look.accent, CircleShape)
            )
        }
        Spacer(Modifier.width(10.dp))
        // One line is hardly enough for a headline.
        RowTitle(entry.story.title, Modifier.weight(1f), isFaint = entry.isOpened, lines = 2)
    }
}

/** Stands in a live folder that has nothing to show. */
@Composable
private fun NothingNew() {
    Box(
        Modifier.padding(start = INDENT).fillMaxWidth().height(42.dp).padding(start = 40.dp, end = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        RowTitle(stringResource(R.string.hinagi_feed_empty), isFaint = true)
    }
}

/**
 * The rows of a [line]. Two pages that share the screen lie in one frame.
 *
 * @param menu The menu of an entry. It opens where it is called.
 */
@Composable
private fun LineRow(
    line: Line,
    actions: SidebarActions,
    onMenu: (Entry) -> Unit,
    isPrivate: Boolean = false,
    hasLongPress: Boolean = false,
    menu: @Composable (Entry) -> Unit,
) {
    val frame =
        if (line.isPair) {
            Modifier.padding(vertical = 3.dp).pair(RoundedCornerShape(15.dp), line.anchor.isOnScreen).padding(3.dp)
        } else {
            Modifier
        }
    Column(frame) {
        line.entries.forEach { entry ->
            Box {
                EntryRow(entry, actions, { onMenu(entry) }, isPrivate, hasLongPress, isPaired = line.isPair)
                menu(entry)
            }
        }
    }
}

/** Stands for the other page of a split view, where that is in another part of the sidebar. */
@Composable
internal fun PartnerSign(partner: Partner, isPrivate: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(18.dp), contentAlignment = Alignment.Center) {
        LocalSiteIcon.current(partner.iconUrl, 14.dp, isPrivate)
    }
}

/**
 * @param hasLongPress Whether the row opens its menu by itself. Rows that can be lifted leave long presses to the list.
 * @param isPaired Whether the page it shares the screen with is right above or below.
 */
@Composable
private fun EntryRow(
    entry: Entry,
    actions: SidebarActions,
    onMenu: () -> Unit,
    isPrivate: Boolean,
    hasLongPress: Boolean,
    isPaired: Boolean,
) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(12.dp)
    val menuLabel = stringResource(R.string.hinagi_entry_menu)
    val partner = entry.partner?.let { stringResource(R.string.hinagi_split_with, it.title) }
    Row(
        modifier =
            Modifier.padding(vertical = if (isPaired) 0.dp else 1.dp)
                .fillMaxWidth()
                .height(42.dp)
                .then(if (entry.isSelected) Modifier.halo(12.dp, look.shadow) else Modifier)
                .clip(shape)
                .background(if (entry.isSelected) look.pebbleSelected else Color.Transparent)
                .then(if (entry.isBeside && !isPaired) Modifier.beside(shape) else Modifier)
                .combinedClickable(
                    role = Role.Tab,
                    onLongClick = if (hasLongPress) onMenu else null,
                    onClick = { actions.open(entry) },
                )
                .semantics {
                    selected = entry.isSelected
                    partner?.let { stateDescription = it }
                    onLongClick(menuLabel) {
                        onMenu()
                        true
                    }
                }
                .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.alpha(if (entry.isAsleep) ASLEEP else 1f)) {
            LocalSiteIcon.current(entry.iconUrl, 20.dp, isPrivate)
        }
        Spacer(Modifier.width(if (entry.isAway) 3.dp else 10.dp))
        if (entry.isAway) {
            // The site is no longer where it was pinned. Tapping its mark brings it back.
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_append_up_left_24),
                contentDescription = stringResource(R.string.hinagi_pin_return),
                modifier =
                    Modifier.size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { actions.returnToPin(entry) }
                        .padding(5.dp),
                tint = look.inkMuted,
            )
            Spacer(Modifier.width(1.dp))
        }
        RowTitle(entry.title, Modifier.weight(1f), isFaint = entry.isAsleep && !entry.isSelected)
        if (entry.partner != null && !isPaired) {
            Icon(
                painter = painterResource(R.drawable.hinagi_ic_split_24),
                contentDescription = null,
                modifier = Modifier.padding(start = 6.dp).size(16.dp),
                tint = look.inkMuted,
            )
            PartnerSign(entry.partner, isPrivate, Modifier.padding(start = 2.dp))
        }
        if (entry.hasSound) MuteButton(entry, actions, size = 36.dp, iconSize = 16.dp, tint = look.inkMuted)
        if (entry.tabId != null) {
            IconPebble(
                icon = iconsR.drawable.mozac_ic_cross_20,
                label = stringResource(R.string.hinagi_close_entry, entry.title),
                size = 42.dp,
                iconSize = 16.dp,
                tint = if (entry.isSelected) look.inkMuted else look.inkFaint,
            ) {
                actions.close(entry)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun NewTabRow(actions: SidebarActions) {
    val look = LocalLook.current
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = actions::newTab)
                .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(iconsR.drawable.mozac_ic_plus_24),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = look.inkMuted,
        )
        Spacer(Modifier.width(10.dp))
        RowTitle(stringResource(R.string.hinagi_new_tab), isFaint = true)
    }
}

/** The line between what stays and what does not. */
@Composable
private fun PinnedEnd(entries: SpaceEntries, actions: SidebarActions) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Rule(Modifier.weight(1f))
        if (entries.tabs.isNotEmpty()) {
            Text(
                text = stringResource(R.string.hinagi_clear),
                modifier =
                    Modifier.padding(start = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { actions.closeTabs(entries.space.id) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                color = look.inkMuted,
                style = Type.label,
            )
        }
    }
}

/** @param isInFront Whether this Space is in view, and with it whatever is added to it. */
@Composable
internal fun SpaceMenu(
    space: Space,
    index: Int,
    count: Int,
    isOpen: Boolean,
    onDismiss: () -> Unit,
    actions: SidebarActions,
    isInFront: Boolean = false,
) {
    var isRemoving by remember(isOpen) { mutableStateOf(false) }
    PanelMenu(isOpen, onDismiss) {
        if (isRemoving) {
            Text(
                text =
                    stringResource(
                        if (space.ownLogins) {
                            R.string.hinagi_space_remove_warning_logins
                        } else {
                            R.string.hinagi_space_remove_warning
                        },
                        space.name,
                    ),
                modifier = Modifier.width(240.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                color = LocalLook.current.onPanel,
                style = Type.row,
            )
            MenuRow(stringResource(R.string.hinagi_space_remove), iconsR.drawable.mozac_ic_delete_24, isDangerous = true) {
                onDismiss()
                actions.removeSpace(space.id)
            }
            MenuRow(stringResource(R.string.hinagi_cancel), iconsR.drawable.mozac_ic_cross_24, onClick = onDismiss)
            return@PanelMenu
        }
        if (isInFront) {
            MenuRow(stringResource(R.string.hinagi_folder_new), iconsR.drawable.mozac_ic_folder_add_24) {
                onDismiss()
                actions.addFolder(space.id)
            }
            MenuRow(stringResource(R.string.hinagi_feed_add), iconsR.drawable.mozac_ic_newsfeed_24) {
                onDismiss()
                actions.addLiveFolder(space.id)
            }
        }
        MenuRow(stringResource(R.string.hinagi_window_new), R.drawable.hinagi_ic_window_24) {
            onDismiss()
            actions.openWindow(space.id)
        }
        MenuRow(stringResource(R.string.hinagi_space_edit), iconsR.drawable.mozac_ic_themes_24) {
            onDismiss()
            actions.editSpace(space.id)
        }
        if (index > 0) {
            MenuRow(stringResource(R.string.hinagi_space_move_back), iconsR.drawable.mozac_ic_back_24) {
                onDismiss()
                actions.moveSpace(space.id, -1)
            }
        }
        if (index < count - 1) {
            MenuRow(stringResource(R.string.hinagi_space_move_on), iconsR.drawable.mozac_ic_forward_24) {
                onDismiss()
                actions.moveSpace(space.id, 1)
            }
        }
        if (count > 1) {
            MenuRow(stringResource(R.string.hinagi_space_remove), iconsR.drawable.mozac_ic_delete_24, isDangerous = true) {
                isRemoving = true
            }
        }
    }
}

/**
 * @param folders The folders [entry] can be put into.
 * @param spaceId The Space [entry] is in, or null if it is in none.
 */
@Composable
internal fun EntryMenu(
    entry: Entry,
    isOpen: Boolean,
    onDismiss: () -> Unit,
    spaces: List<Space>,
    isPrivate: Boolean,
    actions: SidebarActions,
    folders: List<Folder> = emptyList(),
    spaceId: String? = null,
) {
    var isMoving by remember(isOpen) { mutableStateOf(false) }
    var isFiling by remember(isOpen) { mutableStateOf(false) }
    val then = { action: () -> Unit ->
        {
            onDismiss()
            action()
        }
    }
    PanelMenu(isOpen, onDismiss) {
        if (isMoving) {
            spaces.forEach { space ->
                MenuRow(space.name, Symbol.find(space.symbol)?.icon, onClick = then { actions.moveToSpace(entry, space.id) })
            }
            return@PanelMenu
        }
        if (isFiling && spaceId != null) {
            FolderRows(entry, folders, spaceId, then, actions)
            return@PanelMenu
        }
        if (!isPrivate) PinRows(entry, then, actions)
        if (spaceId != null) {
            MenuRow(stringResource(R.string.hinagi_folder_move), iconsR.drawable.mozac_ic_folder_24) { isFiling = true }
        }
        if (spaces.size > 1) {
            MenuRow(stringResource(R.string.hinagi_move_to_space), iconsR.drawable.mozac_ic_folder_arrow_right_24) {
                isMoving = true
            }
        }
        if (spaceId != null && entry.isSiteAtHome != null) {
            MenuRow(
                stringResource(if (entry.isSiteAtHome) R.string.hinagi_site_release else R.string.hinagi_site_keep),
                if (entry.isSiteAtHome) iconsR.drawable.mozac_ic_location_slash_24 else iconsR.drawable.mozac_ic_location_24,
                onClick = then { actions.openSiteIn(spaceId.takeUnless { entry.isSiteAtHome }, entry) },
            )
        }
        when (entry.split) {
            SplitChoice.OPEN ->
                MenuRow(stringResource(R.string.hinagi_split), R.drawable.hinagi_ic_split_24, onClick = then { actions.split(entry) })
            SplitChoice.CLOSE ->
                MenuRow(stringResource(R.string.hinagi_split_end), R.drawable.hinagi_ic_split_24, onClick = then { actions.endSplit(entry) })
            null -> Unit
        }
        MenuRow(
            stringResource(R.string.hinagi_window_move),
            R.drawable.hinagi_ic_window_24,
            onClick = then { actions.moveToWindow(entry) },
        )
        if (entry.hasSound) {
            MenuRow(
                stringResource(if (entry.isMuted) R.string.hinagi_unmute else R.string.hinagi_mute),
                entry.soundIcon,
                onClick = then { actions.toggleMute(entry) },
            )
        }
        if (entry.tabId != null) {
            MenuRow(
                stringResource(R.string.hinagi_duplicate),
                iconsR.drawable.mozac_ic_tab_24,
                onClick = then { actions.duplicate(entry) },
            )
        }
        MenuRow(stringResource(R.string.hinagi_copy_link), iconsR.drawable.mozac_ic_link_24, onClick = then { actions.copyLink(entry) })
        MenuRow(stringResource(R.string.hinagi_share), iconsR.drawable.mozac_ic_share_android_24, onClick = then { actions.share(entry) })
        if (entry.tabId != null) {
            MenuRow(stringResource(R.string.hinagi_close), iconsR.drawable.mozac_ic_cross_24, onClick = then { actions.close(entry) })
        }
    }
}

/** Where a site can go within its Space. */
@Composable
private fun FolderRows(
    entry: Entry,
    folders: List<Folder>,
    spaceId: String,
    then: (() -> Unit) -> () -> Unit,
    actions: SidebarActions,
) {
    folders.filter { it.id != entry.folderId }.forEach { folder ->
        MenuRow(
            folder.name,
            iconsR.drawable.mozac_ic_folder_24,
            onClick = then { actions.moveToFolder(entry, folder.id) },
        )
    }
    MenuRow(
        stringResource(R.string.hinagi_folder_new),
        iconsR.drawable.mozac_ic_folder_add_24,
        onClick = then { actions.addFolder(spaceId, entry) },
    )
    if (entry.folderId != null) {
        MenuRow(
            stringResource(R.string.hinagi_folder_leave),
            iconsR.drawable.mozac_ic_append_up_left_24,
            onClick = then { actions.moveToFolder(entry, null) },
        )
    }
}

@Composable
private fun PinRows(entry: Entry, then: (() -> Unit) -> () -> Unit, actions: SidebarActions) {
    if (entry.isAway) {
        MenuRow(
            stringResource(R.string.hinagi_pin_return),
            iconsR.drawable.mozac_ic_append_up_left_24,
            onClick = then { actions.returnToPin(entry) },
        )
        MenuRow(stringResource(R.string.hinagi_pin_here), iconsR.drawable.mozac_ic_pin_fill_24, onClick = then { actions.repin(entry) })
    }
    if (!entry.isEssential) {
        MenuRow(
            stringResource(R.string.hinagi_essential_add),
            iconsR.drawable.mozac_ic_grid_add_24,
            onClick = then { actions.pin(entry, essential = true) },
        )
    }
    if (entry.pinId == null) {
        MenuRow(stringResource(R.string.hinagi_pin), iconsR.drawable.mozac_ic_pin_24, onClick = then { actions.pin(entry, essential = false) })
    } else {
        MenuRow(
            stringResource(if (entry.isEssential) R.string.hinagi_essential_remove else R.string.hinagi_unpin),
            iconsR.drawable.mozac_ic_pin_slash_24,
            onClick = then { actions.unpin(entry) },
        )
        // Essentials show no name.
        if (!entry.isEssential) {
            MenuRow(
                stringResource(R.string.hinagi_rename),
                iconsR.drawable.mozac_ic_edit_24,
                onClick = then { actions.rename(entry) },
            )
        }
    }
}
