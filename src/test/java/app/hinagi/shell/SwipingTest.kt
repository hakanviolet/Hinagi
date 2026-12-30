/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import app.hinagi.color.Preset
import app.hinagi.sidebar.SidebarModel
import app.hinagi.space.Layout
import app.hinagi.space.Space
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import org.junit.Assert.assertEquals
import org.junit.Test

class SwipingTest {
    private val spaces =
        listOf(Space("Home", "SUN", Preset.DAWN.field, id = "home"), Space("Work", "WORK", Preset.TIDE.field, id = "work"))
    private val layout =
        Layout(spaces, activeId = "work").adopt("elsewhere").activate("home").adopt("old").adopt("new").adopt("wiki")
            .pin("wiki", "https://wiki.org", "Wiki", essential = false)

    private val state =
        BrowserState(
            tabs =
                listOf("old", "elsewhere", "wiki", "new").map { createTab("https://example.com/$it", id = it) } +
                    listOf("first", "second").map { createTab("https://example.com/$it", private = true, id = it) },
            selectedTabId = "new",
        )

    private fun swipe(state: BrowserState, partnerId: String? = null) =
        tabsToSwipe(state, layout, partnerId).map { it.id }

    @Test
    fun `a swipe follows the sidebar and stays in the Space`() {
        assertEquals(listOf("wiki", "new", "old"), swipe(state))
    }

    @Test
    fun `private tabs come in the order of the sidebar as well`() {
        val hidden = state.copy(selectedTabId = "first")
        val model = SidebarModel.of(hidden, layout, isPrivate = true, isPageVisible = true)

        assertEquals(listOf("second", "first"), swipe(hidden))
        assertEquals(model.privateTabs.map { it.tabId }, swipe(hidden))
    }

    @Test
    fun `a swipe skips the page that is on screen already`() {
        assertEquals(listOf("wiki", "new"), swipe(state, partnerId = "old"))
    }
}
