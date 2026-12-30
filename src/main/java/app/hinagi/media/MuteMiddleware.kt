/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.media

import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.MediaSessionAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store

/**
 * Keeps a muted tab muted from one page to the next.
 *
 * Firefox forgets about it whenever a page begins to play something, and the page itself may have moved to another
 * process, where it can be heard again.
 */
class MuteMiddleware : Middleware<BrowserState, BrowserAction> {
    private val muted = mutableSetOf<String>()

    override fun invoke(
        store: Store<BrowserState, BrowserAction>,
        next: (BrowserAction) -> Unit,
        action: BrowserAction,
    ) {
        next(action)
        when (action) {
            is MediaSessionAction.UpdateMediaMutedAction ->
                if (action.muted) muted += action.tabId else muted -= action.tabId
            is MediaSessionAction.ActivatedMediaSessionAction ->
                if (action.tabId in muted) {
                    action.mediaSessionController.muteAudio(true)
                    store.dispatch(MediaSessionAction.UpdateMediaMutedAction(action.tabId, true))
                }
            is TabListAction -> if (muted.isNotEmpty()) muted.retainAll(store.state.tabs.mapTo(HashSet()) { it.id })
            else -> Unit
        }
    }
}
