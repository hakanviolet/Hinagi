/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import app.hinagi.space.Layout
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.normalTabs
import mozilla.components.browser.state.selector.privateTabs
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabSessionState

/**
 * What a swipe along the dock goes through, in the order of the sidebar and no further than the Space goes.
 *
 * @param partnerId The tab that is on screen next to the selected one. There is nowhere to go to get to it.
 */
fun tabsToSwipe(state: BrowserState, layout: Layout, partnerId: String?): List<TabSessionState> {
    val tabs =
        if (state.selectedTab?.content?.private == true) {
            state.privateTabs.asReversed()
        } else {
            layout.inOrder(state.normalTabs.map { it.id }).mapNotNull(state::findTab)
        }
    return tabs.filterNot { it.id == partnerId }
}
