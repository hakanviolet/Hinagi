/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import mozilla.components.browser.state.action.RecentlyClosedAction
import mozilla.components.browser.state.action.RestoreCompleteAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.action.TabListAction.AddMultipleTabsAction
import mozilla.components.browser.state.action.TabListAction.AddTabAction
import mozilla.components.browser.state.action.TabListAction.RemoveTabAction
import mozilla.components.browser.state.action.TabListAction.RemoveTabsAction
import mozilla.components.browser.state.action.TabListAction.SelectTabAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.state.recover.RecoverableTab
import mozilla.components.browser.state.state.recover.TabState
import mozilla.components.browser.state.store.BrowserStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpaceMiddlewareTest {
    private val job = Job()
    private lateinit var file: File
    private lateinit var spaces: Spaces
    private lateinit var store: BrowserStore

    @Before
    fun setUp() {
        file = File.createTempFile("spaces", null).apply { delete() }
        spaces =
            SavedSpaces(file, CoroutineScope(job + Dispatchers.Unconfined)) {
                Layout(
                    spaces = listOf(Space("Home", "SUN", id = "home"), Space("Work", "WORK", ownLogins = true, id = "work")),
                    activeId = "home",
                )
            }
        store = BrowserStore(middleware = listOf(SpaceMiddleware(spaces)))
    }

    @After
    fun tearDown() {
        job.cancel()
        file.delete()
    }

    private fun open(id: String, parentId: String? = null, select: Boolean = true) {
        val parent = parentId?.let(store.state::findTab)
        store.dispatch(AddTabAction(createTab("https://$id.example", id = id, parent = parent), select = select))
    }

    private fun showSpace(id: String) = spaces.edit { activate(id) }

    @Test
    fun `tabs are filed in the Space in front`() {
        open("a")
        showSpace("work")
        open("b")

        assertEquals("home", spaces.current.homeOf("a"))
        assertEquals("work", spaces.current.homeOf("b"))
    }

    @Test
    fun `a Space with its own logins gives them to its tabs`() {
        open("a")
        showSpace("work")
        open("b")

        assertNull(store.state.findTab("a")!!.contextId)
        assertEquals("hinagi-work", store.state.findTab("b")!!.contextId)
    }

    @Test
    fun `tabs that arrive together are filed, too`() {
        showSpace("work")
        store.dispatch(AddMultipleTabsAction(listOf(createTab("https://a.example", id = "a"))))

        assertEquals("work", spaces.current.homeOf("a"))
    }

    @Test
    fun `private tabs belong to no Space`() {
        store.dispatch(AddTabAction(createTab("https://a.example", id = "a", private = true), select = true))

        assertNull(spaces.current.homeOf("a"))
        assertTrue(spaces.current.recent.isEmpty())
    }

    @Test
    fun `selecting a tab brings its Space forward`() {
        open("a")
        showSpace("work")
        open("b")
        store.dispatch(SelectTabAction("a"))

        assertEquals("home", spaces.current.activeId)
        assertEquals("a", spaces.current.recent["home"])
        assertEquals("b", spaces.current.recent["work"])
    }

    @Test
    fun `selecting the tab that is selected already brings its Space forward, too`() {
        open("a")
        showSpace("work")
        store.dispatch(SelectTabAction("a"))

        assertEquals("home", spaces.current.activeId)
    }

    @Test
    fun `an empty Space stays in front when a tab opens in the background`() {
        open("a")
        showSpace("work")
        open("b", select = false)

        assertEquals("a", store.state.selectedTabId)
        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `an empty Space stays in front when a custom tab closes`() {
        open("a")
        showSpace("work")
        store.dispatch(RemoveTabAction("custom"))

        assertEquals("a", store.state.selectedTabId)
        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `closing the tab in front selects one from the same Space`() {
        open("a")
        showSpace("work")
        open("b")
        showSpace("home")
        open("c")
        store.dispatch(RemoveTabAction("c"))

        assertEquals("a", store.state.selectedTabId)
        assertEquals("home", spaces.current.activeId)
    }

    @Test
    fun `closing the last tab of a Space does not jump to another Space`() {
        open("a")
        showSpace("work")
        open("b")
        store.dispatch(RemoveTabAction("b"))

        assertNull(store.state.selectedTabId)
        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `the same goes for closing several at once`() {
        open("a")
        showSpace("work")
        open("b")
        open("c")
        store.dispatch(RemoveTabsAction(listOf("b", "c")))

        assertNull(store.state.selectedTabId)
        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `an Essential may take over from any Space`() {
        open("mail")
        spaces.edit { pin("mail", "https://mail.example", "Mail", essential = true) }
        showSpace("work")
        open("b")
        store.dispatch(RemoveTabAction("b"))

        assertEquals("mail", store.state.selectedTabId)
        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `after a restart only the ids of tabs that are back remain`() {
        spaces.edit { adopt("gone").visit("gone") }
        open("a")
        store.dispatch(RestoreCompleteAction)

        assertEquals(setOf("a"), spaces.current.homes.keys)
        assertEquals(mapOf("home" to "a"), spaces.current.recent)
    }

    @Test
    fun `an Essential opened while an isolated Space is active keeps the shared cookie jar`() {
        spaces.edit {
            val withPin = pin("mail", "https://mail.example", "Mail", essential = true)
            withPin.updatePin(withPin.pins.single().id) { it.copy(tabId = "mail-tab") }
        }
        showSpace("work")
        store.dispatch(AddTabAction(createTab("https://mail.example", id = "mail-tab", contextId = null), select = true))

        assertNull(store.state.findTab("mail-tab")!!.contextId)
    }

    @Test
    fun `a tab opened in a Space gets that Space's cookie jar even if it carried an old one`() {
        showSpace("home")
        store.dispatch(
            AddTabAction(createTab("https://a.example", id = "a", contextId = "hinagi-work"), select = true)
        )

        assertNull(store.state.findTab("a")!!.contextId)
    }

    @Test
    fun `deleting the history or all tabs empties the archive, closing them does not`() {
        val archived = listOf(ArchivedTab("https://a.example", "a", "home", seenAt = 1))
        spaces.edit { putAway(archived) }
        store.dispatch(TabListAction.RemoveAllTabsAction(recoverable = true))
        assertEquals(archived, spaces.current.archive)

        store.dispatch(TabListAction.RemoveAllTabsAction(recoverable = false))
        assertTrue(spaces.current.archive.isEmpty())

        spaces.edit { putAway(archived) }
        store.dispatch(RecentlyClosedAction.RemoveAllClosedTabAction)
        assertTrue(spaces.current.archive.isEmpty())
    }

    @Test
    fun `the tab closed last comes first, whenever it was looked at`() {
        val old = RecoverableTab(null, TabState(id = "old", url = "https://old.example", lastAccess = 1))
        store.dispatch(RecentlyClosedAction.AddClosedTabsAction(listOf(old)))

        val closed = store.state.closedTabs.single()
        assertEquals("old", closed.id)
        assertTrue(closed.lastAccess > 1)
    }
}
