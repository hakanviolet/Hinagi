/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.text.Spanned
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hinagi.sidebar.siteOf
import app.hinagi.ui.AddressPill
import app.hinagi.ui.Backdrop
import app.hinagi.ui.Dock
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.MenuRow
import app.hinagi.ui.PanelMenu
import app.hinagi.ui.Sizes
import app.hinagi.ui.sidebarIcon
import mozilla.components.compose.browser.toolbar.ActionContainer
import mozilla.components.compose.browser.toolbar.concept.Action
import mozilla.components.compose.browser.toolbar.concept.Action.ActionButton.State
import mozilla.components.compose.browser.toolbar.concept.PageOrigin
import mozilla.components.compose.browser.toolbar.concept.PageOrigin.Companion.ContextualMenuOption
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarInteraction.BrowserToolbarEvent
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarStore
import mozilla.components.compose.browser.toolbar.store.DisplayState
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/** What the docks lead to. */
class DockActions(
    val showSidebar: () -> Unit,
    val editAddress: () -> Unit,
    val newTab: () -> Unit,
    val onEvent: (BrowserToolbarEvent) -> Unit,
    /** Asked whenever the menu opens, because it depends on what there is. */
    val newTabChoices: () -> List<NewTabChoice> = { emptyList() },
    val choose: (NewTabChoice) -> Unit = {},
)

/** Other ways to get to a tab than a new and empty one. */
enum class NewTabChoice(@StringRes val label: Int, @DrawableRes val icon: Int) {
    REOPEN(R.string.hinagi_new_tab_reopen, iconsR.drawable.mozac_ic_history_24),
    PRIVATE(R.string.hinagi_new_tab_private, iconsR.drawable.mozac_ic_private_mode_24),
    COPIED_LINK(R.string.hinagi_new_tab_copied, iconsR.drawable.mozac_ic_clipboard_24),
}

@Composable
internal fun rememberDockActions(shell: Shell, store: BrowserToolbarStore): DockActions =
    remember(shell, store) {
        DockActions(
            showSidebar = shell::showSidebar,
            editAddress = shell.actions::editAddress,
            newTab = shell.actions::newTab,
            onEvent = { store.dispatch(it) },
            newTabChoices = shell.actions::newTabChoices,
            choose = shell.actions::choose,
        )
    }

/** The bar below a page. */
@Composable
internal fun PageDock(shell: Shell, store: BrowserToolbarStore) {
    val state = store.observeAsComposableState { it.displayState }.value
    PageDock(shell.backdrop, state, rememberDockActions(shell, store), shell.isSidebarAtEnd)
}

/** @param isSidebarAtEnd Whether the sidebar comes from the end of the window. Its button is on the same side. */
@Composable
fun PageDock(backdrop: Backdrop, state: DisplayState, actions: DockActions, isSidebarAtEnd: Boolean = false) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Dock(backdrop, carriesPage = true) {
        if (isSidebarAtEnd) NewTabButton(actions) else SidebarButton(actions, isAtEnd = false)
        Box(Modifier.weight(1f)) {
            AddressPill(
                label = state.pageOrigin.label(),
                hint = stringResource(state.pageOrigin.hint),
                progress = state.progressBarConfig?.progress?.takeIf { it in 1..99 }?.let { it / 100f },
                isSite = state.pageOrigin.site() != null,
                onClick = actions.editAddress,
                onLongClick = { isMenuOpen = true },
                start = { state.pageActionsStart.forEach { PageAction(it, actions.onEvent) } },
                end = {
                    state.pageActionsEnd.forEach { PageAction(it, actions.onEvent) }
                    MenuButton(state, actions)
                },
            )
            PanelMenu(isMenuOpen, onDismiss = { isMenuOpen = false }) {
                state.pageOrigin.contextualMenuOptions.forEach { option ->
                    MenuRow(stringResource(option.label), option.icon) {
                        isMenuOpen = false
                        actions.onEvent(option.event)
                    }
                }
            }
        }
        if (isSidebarAtEnd) SidebarButton(actions, isAtEnd = true) else NewTabButton(actions)
    }
}

@Composable
private fun NewTabButton(actions: DockActions) {
    var isMenuOpen by remember { mutableStateOf(false) }
    // They stay while the menu fades out.
    var choices by remember { mutableStateOf(emptyList<NewTabChoice>()) }
    Box {
        IconPebble(
            icon = iconsR.drawable.mozac_ic_plus_24,
            label = stringResource(R.string.hinagi_new_tab),
            onLongClick = {
                choices = actions.newTabChoices()
                isMenuOpen = choices.isNotEmpty()
            },
            onClick = actions.newTab,
        )
        PanelMenu(isMenuOpen, onDismiss = { isMenuOpen = false }) {
            choices.forEach { choice ->
                MenuRow(stringResource(choice.label), choice.icon) {
                    isMenuOpen = false
                    actions.choose(choice)
                }
            }
        }
    }
}

/** The bar below an empty Space. Swiping up on it brings the sidebar, as it does below a page. */
@Composable
internal fun SpaceDock(shell: Shell, store: BrowserToolbarStore) {
    val state = store.observeAsComposableState { it.displayState }.value
    SpaceDock(shell.backdrop, state, rememberDockActions(shell, store), shell.isSidebarAtEnd)
}

@Composable
fun SpaceDock(backdrop: Backdrop, state: DisplayState, actions: DockActions, isSidebarAtEnd: Boolean = false) {
    val swipeUp =
        Modifier.pointerInput(actions) {
            var travelled = 0f
            detectVerticalDragGestures(onDragStart = { travelled = 0f }) { change, amount ->
                change.consume()
                travelled += amount
                if (travelled < -24.dp.toPx()) actions.showSidebar()
            }
        }
    Dock(backdrop, carriesPage = false, swipeUp) {
        if (isSidebarAtEnd) MenuButton(state, actions) else SidebarButton(actions, isAtEnd = false)
        AddressPill(
            label = null,
            hint = stringResource(R.string.hinagi_address_hint),
            progress = null,
            modifier = Modifier.weight(1f),
            onClick = actions.editAddress,
        )
        if (isSidebarAtEnd) SidebarButton(actions, isAtEnd = true) else MenuButton(state, actions)
    }
}

@Composable
private fun SidebarButton(actions: DockActions, isAtEnd: Boolean) {
    IconPebble(
        icon = sidebarIcon(isAtEnd),
        label = stringResource(R.string.hinagi_sidebar_show),
        onClick = actions.showSidebar,
    )
}

/** Fenix puts its main menu last. */
@Composable
private fun MenuButton(state: DisplayState, actions: DockActions) {
    val menu = state.browserActionsEnd.lastOrNull() as? Action.ActionButtonRes ?: return
    PageAction(menu.copy(drawableResId = iconsR.drawable.mozac_ic_ellipsis_horizontal_24), actions.onEvent)
}

/** One of Fenix's toolbar buttons, in the manner of the dock. The rare ones with a menu of their own stay as they are. */
@Composable
private fun PageAction(action: Action, onEvent: (BrowserToolbarEvent) -> Unit) {
    val event = (action as? Action.ActionButtonRes)?.onClick as? BrowserToolbarEvent
    if (action !is Action.ActionButtonRes || event == null) {
        ActionContainer(listOf(action), onEvent)
        return
    }
    val look = LocalLook.current
    Box {
        IconPebble(
            icon = action.drawableResId,
            label = stringResource(action.contentDescription),
            size = Sizes.control,
            iconSize = 20.dp,
            tint = if (action.state == State.ACTIVE) look.accent else look.ink,
            enabled = action.state != State.DISABLED,
        ) {
            onEvent(event)
        }
        if (action.highlighted) {
            Spacer(
                Modifier.align(Alignment.TopEnd).padding(11.dp).size(6.dp).background(look.accent, CircleShape)
            )
        }
    }
}

/** The host, or the words of a search. Null while there is nothing to show. */
internal fun PageOrigin.label(): String? = site() ?: url?.toString()?.trim()?.ifBlank { null }

/** The host in an address, with its port if it has one. Null for everything else. */
internal fun PageOrigin.site(): String? {
    // Fenix marks the domain in addresses. Search terms come without a mark.
    val text = (url as? Spanned)?.takeIf { it.getSpans(0, it.length, Any::class.java).isNotEmpty() } ?: return null
    val address = text.trim().toString()
    // Fenix leaves out "https://" at the beginning, but not after "blob:".
    siteOf(address)?.let { return it }
    return AUTHORITY.matchEntire(address.takeWhile { it !in "/\\?#" })?.groupValues?.get(1)
}

/** The host and port an address begins with. "about:blank" has none, for no port is called "blank". */
private val AUTHORITY = Regex("""(?:.*@)?((?:\[[^]]+]|[^:@]+)(?::\d+)?)""")

private val ContextualMenuOption.label: Int
    get() =
        when (this) {
            ContextualMenuOption.CopyURLToClipboard -> R.string.hinagi_copy_link
            ContextualMenuOption.PasteFromClipboard -> R.string.hinagi_paste
            ContextualMenuOption.LoadFromClipboard -> R.string.hinagi_paste_and_go
        }

private val ContextualMenuOption.icon: Int
    get() =
        when (this) {
            ContextualMenuOption.CopyURLToClipboard -> iconsR.drawable.mozac_ic_link_24
            ContextualMenuOption.PasteFromClipboard -> iconsR.drawable.mozac_ic_clipboard_24
            ContextualMenuOption.LoadFromClipboard -> iconsR.drawable.mozac_ic_external_link_24
        }
