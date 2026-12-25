/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.text.Spanned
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
import app.hinagi.sidebar.siteLabel
import app.hinagi.ui.AddressPill
import app.hinagi.ui.Backdrop
import app.hinagi.ui.Dock
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.MenuRow
import app.hinagi.ui.PanelMenu
import app.hinagi.ui.Sizes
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
)

@Composable
internal fun rememberDockActions(shell: Shell, store: BrowserToolbarStore): DockActions =
    remember(shell, store) {
        DockActions(shell::showSidebar, shell.actions::editAddress, shell.actions::newTab) { store.dispatch(it) }
    }

/** The bar below a page. */
@Composable
internal fun PageDock(shell: Shell, store: BrowserToolbarStore) {
    val state = store.observeAsComposableState { it.displayState }.value
    PageDock(shell.backdrop, state, rememberDockActions(shell, store))
}

@Composable
fun PageDock(backdrop: Backdrop, state: DisplayState, actions: DockActions) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Dock(backdrop, carriesPage = true) {
        SidebarButton(actions)
        Box(Modifier.weight(1f)) {
            AddressPill(
                label = state.pageOrigin.label(),
                hint = stringResource(state.pageOrigin.hint),
                progress = state.progressBarConfig?.progress?.takeIf { it in 1..99 }?.let { it / 100f },
                isAddress = state.pageOrigin.isAddress(),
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
        IconPebble(iconsR.drawable.mozac_ic_plus_24, stringResource(R.string.hinagi_new_tab), onClick = actions.newTab)
    }
}

/** The bar below an empty Space. Swiping up on it brings the sidebar, as it does below a page. */
@Composable
internal fun SpaceDock(shell: Shell, store: BrowserToolbarStore) {
    val state = store.observeAsComposableState { it.displayState }.value
    SpaceDock(shell.backdrop, state, rememberDockActions(shell, store))
}

@Composable
fun SpaceDock(backdrop: Backdrop, state: DisplayState, actions: DockActions) {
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
        SidebarButton(actions)
        AddressPill(
            label = null,
            hint = stringResource(R.string.hinagi_address_hint),
            progress = null,
            modifier = Modifier.weight(1f),
            onClick = actions.editAddress,
        )
        MenuButton(state, actions)
    }
}

@Composable
private fun SidebarButton(actions: DockActions) {
    IconPebble(
        icon = R.drawable.hinagi_ic_sidebar_24,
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

/** Fenix marks the domain in addresses. Search terms come without a mark. */
internal fun PageOrigin.isAddress(): Boolean =
    (url as? Spanned)?.run { getSpans(0, length, Any::class.java).isNotEmpty() } == true

/** The host, or the words of a search. Null while there is nothing to show. */
internal fun PageOrigin.label(): String? {
    val text = url?.toString()?.trim()?.ifBlank { null } ?: return null
    if (!isAddress()) return text
    if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) {
        return siteLabel(text)
    }
    val head = text.takeWhile { it != '/' && it != '\\' && it != '?' && it != '#' }
    val schemeIndex = head.indexOf(':')
    val hasScheme =
        schemeIndex > 0 &&
            head[0].isLetter() &&
            head.substring(0, schemeIndex).all { it.isLetterOrDigit() || it == '+' || it == '-' } &&
            (text.startsWith("://", schemeIndex) ||
                ('@' !in head && head.getOrNull(schemeIndex + 1)?.isDigit() != true))
    if (hasScheme) return text
    val authority = head.substringAfterLast('@')
    return authority.ifBlank { text }
}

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
