/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.RecentlyClosedAction
import mozilla.components.browser.state.action.RestoreCompleteAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.selector.normalTabs
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store

/**
 * Teaches the [BrowserState] about Spaces, wherever a tab comes from or goes to.
 *
 * New tabs are filed in a Space, and closing a tab never jumps to one in another Space. Has to come first in the list
 * of middlewares, because it changes some of the actions passing through.
 */
class SpaceMiddleware(private val spaces: Spaces) : Middleware<BrowserState, BrowserAction> {
    override fun invoke(
        store: Store<BrowserState, BrowserAction>,
        next: (BrowserAction) -> Unit,
        action: BrowserAction,
    ) {
        val before = store.state.selectedTabId
        when (action) {
            is TabListAction.AddTabAction -> next(action.copy(tab = file(action.tab)))
            is TabListAction.AddMultipleTabsAction -> next(action.copy(tabs = action.tabs.map(::file)))
            is TabListAction.RestoreAction -> {
                action.tabs.filter { !it.state.private }.forEach { tab ->
                    spaces.edit { adopt(tab.state.id, tab.state.parentId) }
                }
                next(action)
            }
            is TabListAction.RemoveTabAction ->
                next(
                    action.copy(
                        excludedFallbackTabIds = action.excludedFallbackTabIds + store.state.outside(action.tabId)
                    )
                )
            is TabListAction.RemoveTabsAction -> {
                val selected = store.state.selectedTabId
                val outside = if (selected in action.tabIds) store.state.outside(selected) else emptySet()
                next(action.copy(excludedFallbackTabIds = action.excludedFallbackTabIds + outside))
            }
            is RestoreCompleteAction -> {
                next(action)
                val open = store.state.normalTabs.mapTo(HashSet()) { it.id }
                spaces.edit { prune(open) }
            }
            // Firefox puts them in the order they were last looked at in. The last one closed has to come first, though.
            is RecentlyClosedAction.AddClosedTabsAction -> {
                val now = System.currentTimeMillis()
                next(
                    action.copy(
                        tabs = action.tabs.mapIndexed { i, tab -> tab.copy(state = tab.state.copy(lastAccess = now + i)) }
                    )
                )
            }
            // Whoever deletes the history or all tabs does not want to find them in the archive.
            is RecentlyClosedAction.RemoveAllClosedTabAction -> {
                next(action)
                spaces.edit { copy(archive = emptyList()) }
            }
            is TabListAction.RemoveAllTabsAction -> {
                next(action)
                if (!action.recoverable) spaces.edit { copy(archive = emptyList()) }
            }
            else -> next(action)
        }

        if (action is TabListAction) {
            val selected = store.state.selectedTabId ?: return
            // A closed custom tab and a tab opened in the background come past here as well. They bring nothing forward.
            if (selected == before && action !is TabListAction.SelectTabAction) return
            if (store.state.normalTabs.any { it.id == selected }) spaces.edit { visit(selected) }
        }
    }

    private fun file(tab: TabSessionState): TabSessionState {
        if (tab.content.private) return tab
        spaces.edit { adopt(tab.id, tab.parentId) }
        val expected = spaces.current.run { space(homeOf(tab.id)) }?.contextId
        return if (tab.engineState.engineSession == null && tab.contextId != expected) {
            tab.copy(contextId = expected)
        } else {
            tab
        }
    }

    /** Every tab that cannot be seen from the Space [tabId] is in. */
    private fun BrowserState.outside(tabId: String?): Set<String> {
        val layout = spaces.current
        val home = tabId?.let(layout::homeOf) ?: layout.active.id
        return normalTabs.filterNot { layout.isIn(home, it.id) }.mapTo(HashSet()) { it.id }
    }
}
