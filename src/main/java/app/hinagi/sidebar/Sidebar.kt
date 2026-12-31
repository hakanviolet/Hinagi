/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.space.Space
import app.hinagi.ui.AddressPill
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.MenuRow
import app.hinagi.ui.PanelMenu
import app.hinagi.ui.Sizes
import app.hinagi.ui.SpaceSymbol
import app.hinagi.ui.Type
import app.hinagi.ui.beside
import app.hinagi.ui.halo
import app.hinagi.ui.sidebarIcon
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transformWhile
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/**
 * The sidebar: where the tabs are, and nearly everything else.
 *
 * It has no background of its own, because it is meant to lie on the backdrop.
 *
 * @param canUndo Whether to offer bringing back what was closed last.
 * @param newVersion A version of the app that is newer than this one.
 * @param isToolbarBelow Whether the address, its buttons and the Essentials come after the tabs, where a thumb gets to
 *   them.
 * @param isAtEnd Whether it is on the far side of the window. The button that hides it is in the outer corner.
 */
@Composable
fun Sidebar(
    model: SidebarModel,
    actions: SidebarActions,
    canUndo: Boolean,
    modifier: Modifier = Modifier,
    newVersion: String? = null,
    isToolbarBelow: Boolean = false,
    isAtEnd: Boolean = false,
) {
    Column(modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        if (!isToolbarBelow) {
            Toolbar(model.page, actions, isAtEnd)
            if (!model.isPrivate) Essentials(model.essentials, actions)
        }
        Spacer(Modifier.height(8.dp))

        val pager = rememberPagerState(model.activeIndex) { model.spaces.size }
        if (model.isPrivate) {
            PrivateTabs(model.privateTabs, actions, Modifier.weight(1f))
        } else {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                pageSpacing = 20.dp,
                beyondViewportPageCount = 1,
                key = { model.spaces.getOrNull(it)?.space?.id ?: it },
            ) { index ->
                model.spaces.getOrNull(index)?.let { SpacePage(it, model.spaces.map(SpaceEntries::space), actions) }
            }

            val spaces by rememberUpdatedState(model.spaces)
            val isDragged by pager.interactionSource.collectIsDraggedAsState()
            LaunchedEffect(pager) {
                // The colours follow a finger. Called up in any other way, a Space brings its own along.
                snapshotFlow { isDragged }
                    .filter { it }
                    .collect {
                        snapshotFlow { pager.position to (isDragged || pager.isBetweenPages) }
                            .transformWhile { (position, isMoving) ->
                                emit(position)
                                isMoving
                            }
                            .collect(actions::pullSpaces)
                    }
            }
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }
                    .drop(1)
                    .collect { page -> spaces.getOrNull(page)?.let { actions.showSpace(it.space.id) } }
            }
            LaunchedEffect(model.activeIndex) {
                if (pager.targetPage != model.activeIndex) pager.animateScrollToPage(model.activeIndex)
            }
        }

        AnimatedContent(model.media, contentKey = { it?.entry?.tabId }, label = "media") { media ->
            if (media != null) MediaCard(media, model.isPrivate, actions)
        }
        AnimatedContent(newVersion, label = "new version") { version ->
            if (version != null) NewVersion(version, actions)
        }
        AnimatedVisibility(
            visible = canUndo,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            UndoOffer(actions::undoClose)
        }
        if (isToolbarBelow) {
            if (!model.isPrivate) Essentials(model.essentials, actions)
            Toolbar(model.page, actions, isAtEnd)
        }
        SpaceBar(
            spaces = model.spaces.map { it.space },
            position = { if (model.isPrivate) null else pager.position },
            isPrivate = model.isPrivate,
            actions = actions,
        )
    }
}

/** The Space in front, with a fraction on the way to the next one. */
private val PagerState.position: Float
    get() = currentPage + currentPageOffsetFraction

private val PagerState.isBetweenPages: Boolean
    get() = isScrollInProgress || currentPageOffsetFraction != 0f

@Composable
private fun Toolbar(page: PageState?, actions: SidebarActions, isAtEnd: Boolean) {
    Column {
        Controls(page, actions, isAtEnd)
        Address(page, actions)
    }
}

@Composable
private fun Controls(page: PageState?, actions: SidebarActions, isAtEnd: Boolean) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!isAtEnd) {
            HideButton(actions, isAtEnd = false)
            Spacer(Modifier.weight(1f))
        }
        IconPebble(
            icon = iconsR.drawable.mozac_ic_back_24,
            label = stringResource(R.string.browser_menu_back),
            enabled = page?.canGoBack == true,
            onClick = actions::back,
        )
        IconPebble(
            icon = iconsR.drawable.mozac_ic_forward_24,
            label = stringResource(R.string.browser_menu_forward),
            enabled = page?.canGoForward == true,
            onClick = actions::forward,
        )
        if (page?.progress != null) {
            IconPebble(iconsR.drawable.mozac_ic_cross_24, stringResource(R.string.browser_menu_stop), onClick = actions::stop)
        } else {
            IconPebble(
                icon = iconsR.drawable.mozac_ic_arrow_clockwise_24,
                label = stringResource(R.string.browser_menu_refresh),
                enabled = page != null,
                onClick = actions::reload,
            )
        }
        if (isAtEnd) {
            Spacer(Modifier.weight(1f))
            HideButton(actions, isAtEnd = true)
        }
    }
}

@Composable
private fun HideButton(actions: SidebarActions, isAtEnd: Boolean) {
    IconPebble(sidebarIcon(isAtEnd), stringResource(R.string.hinagi_sidebar_hide), onClick = actions::hide)
}

@Composable
private fun Address(page: PageState?, actions: SidebarActions) {
    AddressPill(
        label = page?.label,
        hint = stringResource(R.string.hinagi_address_hint),
        progress = page?.progress,
        modifier = Modifier.fillMaxWidth(),
        isSite = page?.isSite == true,
        onClick = actions::editAddress,
        start = {
            if (page != null) {
                IconPebble(
                    icon =
                        if (page.isSecure) {
                            iconsR.drawable.mozac_ic_shield_checkmark_24
                        } else {
                            iconsR.drawable.mozac_ic_shield_slash_24
                        },
                    label = stringResource(R.string.hinagi_site_info),
                    iconSize = 20.dp,
                    onClick = actions::showSiteInfo,
                )
            }
        },
        end = {
            if (page != null) {
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_ellipsis_horizontal_24,
                    label = stringResource(R.string.hinagi_page_menu),
                    iconSize = 20.dp,
                    onClick = actions::showPageMenu,
                )
            }
        },
    )
}

/** Sites that are at hand in every Space, as tiles. */
@Composable
private fun Essentials(entries: List<Entry>, actions: SidebarActions) {
    val columns = entries.size.coerceIn(1, ESSENTIAL_COLUMNS)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        entries.chunked(columns).forEachIndexed { index, row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = if (index == 0) 10.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { EssentialTile(it, actions, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun EssentialTile(entry: Entry, actions: SidebarActions, modifier: Modifier) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(Sizes.controlCorner)
    var isMenuOpen by remember { mutableStateOf(false) }
    val partner = entry.partner?.let { stringResource(R.string.hinagi_split_with, it.title) }
    Box(modifier) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(48.dp)
                    .then(if (entry.isSelected) Modifier.halo(Sizes.controlCorner, look.shadow) else Modifier)
                    .clip(shape)
                    .background(if (entry.isSelected) look.pebbleSelected else look.pebble)
                    .then(if (entry.isBeside) Modifier.beside(RoundedCornerShape(Sizes.controlCorner)) else Modifier)
                    .combinedClickable(role = Role.Tab, onLongClick = { isMenuOpen = true }) { actions.open(entry) }
                    .semantics {
                        contentDescription = entry.title
                        selected = entry.isSelected
                        // The icon of the other page says this, but not to everyone.
                        partner?.let { stateDescription = it }
                    },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.alpha(if (entry.isAsleep) ASLEEP else 1f)) {
                LocalSiteIcon.current(entry.iconUrl, 22.dp, false)
            }
            entry.partner?.let { PartnerSign(it, isPrivate = false, Modifier.align(Alignment.BottomEnd).padding(3.dp)) }
        }
        EntryMenu(entry, isMenuOpen, { isMenuOpen = false }, emptyList(), isPrivate = false, actions)
    }
}

/** The way back, for a few seconds after something was closed. */
@Composable
private fun UndoOffer(onUndo: () -> Unit) {
    val look = LocalLook.current
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(vertical = 4.dp)
                .height(Sizes.control)
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .background(look.pebble)
                .clickable(role = Role.Button, onClick = onUndo)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.hinagi_closed), Modifier.weight(1f), look.inkMuted, style = Type.row)
        Text(stringResource(R.string.hinagi_undo), color = look.ink, style = Type.heading)
    }
}

/** Tells that there is a newer version of the app, until it is installed or not wanted. */
@Composable
private fun NewVersion(version: String, actions: SidebarActions) {
    val look = LocalLook.current
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(Sizes.controlCorner))
                .background(look.pebble)
                .clickable(role = Role.Button, onClick = actions::showNewVersion)
                .padding(start = 14.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
            Text(stringResource(R.string.hinagi_update, version), color = look.ink, style = Type.heading)
            Text(stringResource(R.string.hinagi_update_note), color = look.inkMuted, style = Type.label)
        }
        IconPebble(
            icon = iconsR.drawable.mozac_ic_cross_24,
            label = stringResource(R.string.hinagi_update_dismiss),
            iconSize = 18.dp,
            tint = look.inkMuted,
            onClick = actions::dismissNewVersion,
        )
    }
}

/**
 * The bottom of the sidebar: every Space at a glance.
 *
 * @param position Which Space is in view, with a fraction while in between two, or null if none is.
 */
@Composable
private fun SpaceBar(spaces: List<Space>, position: () -> Float?, isPrivate: Boolean, actions: SidebarActions) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        PlacesButton(actions)
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(spaces, key = { _, space -> space.id }) { index, space ->
                Box {
                    var isMenuOpen by remember { mutableStateOf(false) }
                    Box(
                        modifier =
                            Modifier.size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .combinedClickable(role = Role.Tab, onLongClick = { isMenuOpen = true }) {
                                    actions.showSpace(space.id)
                                }
                                .graphicsLayer {
                                    // Lights up as its Space comes closer.
                                    val distance = position()?.let { abs(it - index) } ?: 1f
                                    alpha = 1f - (1f - DISTANT) * distance.coerceAtMost(1f)
                                }
                                .semantics { contentDescription = space.name },
                        contentAlignment = Alignment.Center,
                    ) {
                        SpaceSymbol(space.symbol, size = 21.dp)
                    }
                    SpaceMenu(space, index, spaces.size, isMenuOpen, { isMenuOpen = false }, actions)
                }
            }
            item(key = "private") {
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_private_mode_24,
                    label = stringResource(R.string.hinagi_private_tabs),
                    size = 38.dp,
                    iconSize = 21.dp,
                    tint = look.ink.copy(alpha = if (isPrivate) 1f else DISTANT),
                    onClick = actions::showPrivateTabs,
                )
            }
        }
        IconPebble(iconsR.drawable.mozac_ic_plus_24, stringResource(R.string.hinagi_space_add), onClick = actions::addSpace)
    }
}

@Composable
private fun PlacesButton(actions: SidebarActions) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconPebble(iconsR.drawable.mozac_ic_bookmark_tray_24, stringResource(R.string.hinagi_places)) { isOpen = true }
        PanelMenu(isOpen, onDismiss = { isOpen = false }) {
            Place.entries.forEach { place ->
                MenuRow(stringResource(place.label), place.icon) {
                    isOpen = false
                    actions.visit(place)
                }
            }
        }
    }
}

private val Place.label: Int
    get() =
        when (this) {
            Place.BOOKMARKS -> R.string.library_bookmarks
            Place.HISTORY -> R.string.library_history
            Place.DOWNLOADS -> R.string.library_downloads
            Place.PASSWORDS -> R.string.hinagi_passwords
            Place.EXTENSIONS -> R.string.hinagi_extensions
            Place.SYNCED_TABS -> R.string.hinagi_synced_tabs
            Place.ARCHIVE -> R.string.hinagi_archive
            Place.SETTINGS -> R.string.settings_title
        }

private val Place.icon: Int
    get() =
        when (this) {
            Place.BOOKMARKS -> iconsR.drawable.mozac_ic_bookmark_24
            Place.HISTORY -> iconsR.drawable.mozac_ic_history_24
            Place.DOWNLOADS -> iconsR.drawable.mozac_ic_download_24
            Place.PASSWORDS -> iconsR.drawable.mozac_ic_login_24
            Place.EXTENSIONS -> iconsR.drawable.mozac_ic_extension_24
            Place.SYNCED_TABS -> iconsR.drawable.mozac_ic_sync_tabs_24
            Place.ARCHIVE -> R.drawable.hinagi_ic_archive_24
            Place.SETTINGS -> iconsR.drawable.mozac_ic_settings_24
        }

@Composable
internal fun Rule(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = 1.dp, color = LocalLook.current.hairline)
}

@Composable
internal fun RowTitle(text: String, modifier: Modifier = Modifier, isFaint: Boolean = false, lines: Int = 1) {
    val look = LocalLook.current
    Text(
        text = text,
        modifier = modifier,
        color = if (isFaint) look.inkMuted else look.ink,
        style = Type.row,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

internal const val ASLEEP = 0.55f
private const val DISTANT = 0.38f
private const val ESSENTIAL_COLUMNS = 4
