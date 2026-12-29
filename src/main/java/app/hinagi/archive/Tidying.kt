/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.archive

import app.hinagi.sidebar.displayTitle
import app.hinagi.sidebar.isPlaying
import app.hinagi.space.ArchivedTab
import app.hinagi.space.Spaces
import app.hinagi.window.Windows
import java.util.concurrent.TimeUnit
import mozilla.components.browser.state.action.LastAccessAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.action.UndoAction
import mozilla.components.browser.state.selector.normalTabs
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.store.BrowserStore

/**
 * Puts tabs away that nobody has opened for as long as was chosen.
 *
 * What is pinned stays, and so does what is on screen in some window or plays sound. Of two tabs that share the screen,
 * neither goes before the other. Has to be called from time to time, whether anything was chosen or not: a page that is
 * just being looked at would seem to be as old as the tap that opened it.
 */
fun tidy(store: BrowserStore, spaces: Spaces, windows: Windows, now: Long) {
    val inUse = windows.inUse()
    store.state.normalTabs
        .filter { it.id in inUse || it.seenAt <= 0 }
        .forEach { store.dispatch(LastAccessAction.UpdateLastAccessAction(it.id, now)) }

    val layout = spaces.current
    if (layout.archiveAfter <= 0) return
    // Something was closed just now. The way back is only there for the last thing that was, so this can wait.
    if (store.state.undoHistory.tabs.isNotEmpty()) return

    val limit = now - TimeUnit.HOURS.toMillis(layout.archiveAfter.toLong())
    val tabs = store.state.normalTabs
    val forgotten = tabs.filter { it.id !in inUse && !it.isPlaying && it.seenAt < limit }.mapTo(HashSet()) { it.id }
    val open = tabs.mapTo(HashSet()) { it.id }
    val old =
        tabs.filter { tab ->
            tab.id in forgotten &&
                layout.pinOf(tab.id) == null &&
                windows.partnersOf(tab.id).all { it in forgotten || it !in open }
        }
    if (old.isEmpty()) return

    spaces.edit {
        putAway(
            old.filterNot { it.content.url in EMPTY_PAGES }
                .map { ArchivedTab(it.content.url, it.displayTitle(), homeOf(it.id) ?: active.id, it.seenAt) }
        )
    }
    store.dispatch(TabListAction.RemoveTabsAction(old.map { it.id }))
    // They are in the archive, so the sidebar need not offer to bring them back.
    store.dispatch(UndoAction.ClearRecoverableTabs(store.state.undoHistory.tag))
}

/** A tab that was opened in the background has never been in front. */
private val TabSessionState.seenAt: Long
    get() = maxOf(lastAccess, createdAt)

/** Nobody would look for these. */
private val EMPTY_PAGES = setOf("", "about:blank", "about:home")
