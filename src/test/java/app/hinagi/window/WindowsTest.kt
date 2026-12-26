/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import android.os.Bundle
import app.hinagi.space.Layout
import app.hinagi.space.SavedSpaces
import app.hinagi.space.Space
import app.hinagi.space.SpaceMiddleware
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.CrashAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.RestoreCompleteAction
import mozilla.components.browser.state.action.TabListAction.AddTabAction
import mozilla.components.browser.state.action.TabListAction.RemoveTabAction
import mozilla.components.browser.state.action.TabListAction.RestoreAction
import mozilla.components.browser.state.action.TabListAction.SelectTabAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.state.recover.RecoverableTab
import mozilla.components.browser.state.state.recover.TabState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.lib.state.Middleware
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.components.AppStore
import org.mozilla.fenix.components.appstate.AppAction
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WindowsTest {
    private val job = Job()
    private lateinit var file: File
    private lateinit var spaces: SavedSpaces
    private lateinit var store: BrowserStore
    private lateinit var appStore: AppStore
    private lateinit var windows: Windows
    private lateinit var first: BrowserWindow
    private val moved = mutableListOf<Int>()
    private var lastMode: BrowsingMode? = null

    @Before
    fun setUp() {
        file = File.createTempFile("spaces", null).apply { delete() }
        spaces =
            SavedSpaces(file, CoroutineScope(job + Dispatchers.Unconfined)) {
                Layout(
                    spaces = listOf(Space("Home", "SUN", id = "home"), Space("Work", "WORK", id = "work")),
                    activeId = "home",
                )
            }
        store = BrowserStore(middleware = listOf(WindowMiddleware { windows }, SpaceMiddleware(spaces)))
        appStore = AppStore()
        windows = Windows(store, appStore, spaces, { moved += it }) { lastMode = it }
        first = window(1)
        listOf("a", "b", "c").forEach { add(it) }
        store.dispatch(RestoreCompleteAction)
        first.isOnPage = true
    }

    @After
    fun tearDown() {
        job.cancel()
        file.delete()
    }

    private fun window(taskId: Int, start: Windows.Start? = null, saved: Bundle? = null) =
        windows.add(taskId).also { it.enter(start, saved) {} }

    private fun second(tabId: String? = "b") =
        window(2, Windows.Start(tabId, "home")).also { it.isOnPage = tabId != null }

    private fun add(id: String, select: Boolean = true) =
        store.dispatch(AddTabAction(createTab("https://$id.example", id = id), select = select))

    private fun select(id: String) = store.dispatch(SelectTabAction(id))

    private val BrowserWindow.selected
        get() = store.state.selectedTabId

    @Test
    fun `alone, a window sees everything as it is`() {
        assertSame(store.state, first.store.state)
        assertSame(appStore.state, first.appStore.state)
        assertSame(spaces.current, first.spaces.current)
    }

    @Test
    fun `each window keeps its own tab`() {
        val second = second()
        assertEquals("c", first.selected)
        assertEquals("b", second.selected)

        select("a")
        assertEquals("c", first.selected)
        assertEquals("a", second.selected)

        first.comeForward()
        assertEquals("c", store.state.selectedTabId)
        assertEquals("a", second.selected)
        select("b")
        assertEquals("b", first.selected)
        assertEquals("a", second.selected)
    }

    @Test
    fun `windows share what happens to tabs`() {
        val second = second()
        add("d", select = false)

        assertEquals(store.state.tabs, first.store.state.tabs)
        assertEquals(store.state.tabs, second.store.state.tabs)
    }

    @Test
    fun `a page in another window is not opened twice`() {
        second()
        select("c")

        assertEquals("c", store.state.selectedTabId)
        assertEquals(listOf(1), moved)
        assertTrue(first.isFront)
    }

    @Test
    fun `a closed tab leaves its window without a page`() {
        val second = second()
        store.dispatch(RemoveTabAction("c"))

        assertNull(first.selected)
        assertEquals("b", second.selected)
    }

    @Test
    fun `closing a tab does not bring forward one from another window`() {
        val second = second()
        store.dispatch(RemoveTabAction("b"))

        assertEquals("a", second.selected)
        assertEquals("c", first.selected)
        store.dispatch(RemoveTabAction("a"))
        assertNull(second.selected)
        assertEquals("c", first.selected)
    }

    @Test
    fun `an empty window does not show the page of another one`() {
        val second = second(tabId = null)
        assertNull(second.selected)
        second.isOnPage = true
        assertNull(second.selected)
        first.comeForward()
        assertEquals("c", first.selected)
        assertNull(second.selected)
    }

    @Test
    fun `whoever has a page keeps it`() {
        val second = second()
        // The first window goes to its settings, and the second one takes the page.
        first.isOnPage = false
        select("c")
        assertEquals("c", second.selected)

        first.comeForward()
        first.isOnPage = true
        assertNull(first.selected)
        assertEquals("c", second.selected)
    }

    @Test
    fun `a page next to another one counts, too`() {
        first.partnerOf = { if (it == "c") "a" else null }
        val second = second()
        select("a")

        assertTrue(first.isFront)
        assertEquals("b", second.selected)
        second.comeForward()
        second.partnerOf = { "a" }
        assertFalse(second.canBePartner("a"))
        assertTrue(first.canBePartner("a"))
    }

    @Test
    fun `low memory does not empty what is on screen`() {
        val seen = mutableListOf<String>()
        val watch: Middleware<BrowserState, BrowserAction> = { _, next, action ->
            // There is no engine here that could suspend anything.
            if (action is EngineAction.SuspendEngineSessionAction) seen += action.tabId else next(action)
        }
        store = BrowserStore(middleware = listOf(WindowMiddleware { windows }, watch))
        windows = Windows(store, appStore, spaces)
        first = window(1)
        listOf("a", "b", "c", "d").forEach { add(it) }
        first.partnerOf = { "c" }
        first.isOnPage = true
        second()
        listOf("a", "b", "c", "d").forEach { store.dispatch(EngineAction.SuspendEngineSessionAction(it)) }

        assertEquals(listOf("a"), seen)
        store.dispatch(CrashAction.SessionCrashedAction("b"))
        store.dispatch(EngineAction.SuspendEngineSessionAction("b"))
        assertEquals(listOf("a", "b"), seen)
    }

    @Test
    fun `each window has its own Space`() {
        val second = second()
        spaces.edit { activate("work") }
        assertEquals("home", first.spaces.current.activeId)
        assertEquals("work", second.spaces.current.activeId)

        first.comeForward()
        assertEquals("home", spaces.current.activeId)
        assertEquals("work", second.spaces.current.activeId)
    }

    @Test
    fun `each window has its own kind of browsing`() {
        val second = window(2, Windows.Start(null, "home", isPrivate = true))
        assertEquals(BrowsingMode.Normal, first.appStore.state.mode)
        assertEquals(BrowsingMode.Private, second.appStore.state.mode)
        assertEquals(BrowsingMode.Private, lastMode)

        first.comeForward()
        assertEquals(BrowsingMode.Normal, appStore.state.mode)
        assertEquals(BrowsingMode.Normal, lastMode)
        assertEquals(BrowsingMode.Private, second.appStore.state.mode)
    }

    @Test
    fun `a window in the back changes its own interface only`() {
        val second = second()
        first.appStore.dispatch(AppAction.BrowsingModeManagerModeChanged(BrowsingMode.Private))

        assertEquals(BrowsingMode.Private, first.appStore.state.mode)
        assertEquals(BrowsingMode.Normal, second.appStore.state.mode)
        assertEquals(BrowsingMode.Normal, appStore.state.mode)
    }

    @Test
    fun `a window that is built anew is what it was before`() {
        val second = second()
        second.leave(isComingBack = true)
        first.leave(isComingBack = true)
        val firstAgain = window(1, saved = Bundle()).apply { isOnPage = true }
        val secondAgain = window(2, saved = Bundle()).apply { isOnPage = true }
        secondAgain.comeForward()

        assertEquals("c", firstAgain.selected)
        assertEquals("b", secondAgain.selected)
    }

    @Test
    fun `the last window takes over when it is used`() {
        val second = second()
        second.leave(isComingBack = false)
        assertEquals("c", first.selected)
        first.comeForward()

        assertEquals("c", store.state.selectedTabId)
        select("b")
        assertEquals("b", first.selected)
    }

    /** Starts the app anew. [open] opens windows before the tabs are back, of which "c" was the selected one. */
    private fun restart(open: () -> Unit) {
        store = BrowserStore(middleware = listOf(WindowMiddleware { windows }))
        windows = Windows(store, AppStore(), spaces)
        open()
        val tabs = listOf("a", "b", "c").map { RecoverableTab(null, TabState(id = it, url = "https://$it.example")) }
        store.dispatch(RestoreAction(tabs, selectedTabId = "c", RestoreAction.RestoreLocation.BEGINNING))
        store.dispatch(RestoreCompleteAction)
    }

    private fun saved(window: BrowserWindow) = Bundle().also(window::save)

    @Test
    fun `the page of the last session goes to the window the app was started with`() {
        lateinit var second: BrowserWindow
        restart {
            first = window(1)
            second = window(2, Windows.Start(null, "home"))
        }

        assertEquals("c", first.selected)
        assertNull(second.selected)
        first.comeForward()
        assertEquals("c", store.state.selectedTabId)
    }

    @Test
    fun `alone, it is there at once`() {
        restart { first = window(1) }
        assertEquals("c", first.selected)
    }

    @Test
    fun `windows find their own tabs after a restart`() {
        val savedSecond = saved(second())
        first.comeForward()
        select("a")
        val savedFirst = saved(first)
        for (last in listOf(1, 2)) {
            lateinit var second: BrowserWindow
            restart {
                first = window(1, saved = savedFirst)
                second = window(2, saved = savedSecond)
                if (last == 2) second.comeForward()
            }

            assertEquals("a", first.selected)
            assertEquals("b", second.selected)
            assertEquals(if (last == 1) "a" else "b", store.state.selectedTabId)
        }
    }

    @Test
    fun `a link opened during the restart stays`() {
        val saved = saved(first)
        restart {
            first = window(1, saved = saved)
            add("link")
        }
        assertEquals("link", first.selected)
    }

    @Test
    fun `a new window started from the app's icon stays empty`() {
        lateinit var window: BrowserWindow
        restart { window = window(2, Windows.Start(null, null)) }
        assertNull(window.selected)
    }
}
