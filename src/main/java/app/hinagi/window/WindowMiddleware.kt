/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */
package app.hinagi.window

import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.RestoreCompleteAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store

/** Keeps a page that is in one window from being shown in another. Has to come before anything that knows of tabs. */
class WindowMiddleware(private val windows: () -> Windows) : Middleware<BrowserState, BrowserAction> {
    override fun invoke(store: Store<BrowserState, BrowserAction>, next: (BrowserAction) -> Unit, action: BrowserAction) {
        when (action) {
            is TabListAction.SelectTabAction -> if (!windows().reveal(action.tabId)) next(action)
            is TabListAction.RemoveTabAction ->
                next(action.copy(excludedFallbackTabIds = action.excludedFallbackTabIds + windows().elsewhere()))
            is TabListAction.RemoveTabsAction ->
                next(action.copy(excludedFallbackTabIds = action.excludedFallbackTabIds + windows().elsewhere()))
            is RestoreCompleteAction -> {
                next(action)
                windows().onRestored()
            }
            else -> next(action)
        }
    }
}
