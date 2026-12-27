/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.os.Looper
import app.hinagi.sidebar.Entry
import app.hinagi.space.Layout
import app.hinagi.space.Space
import app.hinagi.space.SpaceMiddleware
import app.hinagi.space.SavedSpaces
import app.hinagi.space.Spaces
import app.hinagi.update.Updates
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.TabListAction.AddTabAction
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.feature.session.middleware.undo.UndoMiddleware
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.lib.state.Middleware
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.FenixApplication
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.components.Components
import org.mozilla.geckoview.StorageController
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Moving tabs between Spaces that keep their logins apart. */
@RunWith(RobolectricTestRunner::class)
class SidebarControllerTest {
    private val job = Job()
    private lateinit var file: File
    private lateinit var spaces: Spaces
    private lateinit var store: BrowserStore
    private lateinit var controller: SidebarController
    private val storage = mockk<StorageController>(relaxed = true)
    private val updates = mockk<Updates>(relaxed = true)

    @Before
    fun setUp() {
        file = File.createTempFile("spaces", null).apply { delete() }
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        spaces =
            SavedSpaces(file, scope) {
                Layout(
                    spaces =
                        listOf(
                            Space("Home", "SUN", id = "home"),
                            Space("Trips", "SPARK", id = "trips"),
                            Space("Work", "WORK", ownLogins = true, id = "work"),
                        ),
                    activeId = "home",
                )
            }
        // There is no engine here that could load anything.
        val noEngine: Middleware<BrowserState, BrowserAction> = { _, next, action ->
            if (action !is EngineAction.LoadUrlAction) next(action)
        }
        store =
            BrowserStore(
                middleware = listOf(UndoMiddleware(waitScope = scope), SpaceMiddleware(spaces), noEngine)
            )
        val components = mockk<Components>(relaxed = true)
        every { components.spaces } returns spaces
        every { components.core.store } returns store
        every { components.updates } returns updates
        every { components.core.geckoRuntime.storageController } returns storage
        every { components.useCases.tabsUseCases } returns TabsUseCases(store)
        val application = mockk<FenixApplication>()
        every { application.components } returns components
        val activity = mockk<HomeActivity>(relaxed = true)
        every { activity.applicationContext } returns application
        every { activity.browserWindow } returns null
        controller = SidebarController(activity, mockk(relaxed = true), mockk(relaxed = true))
    }

    @After
    fun tearDown() {
        job.cancel()
        file.delete()
    }

    private fun open(id: String): Entry {
        store.dispatch(AddTabAction(createTab("https://$id.example", id = id, title = id), select = true))
        return Entry(tabId = id, pinId = null, title = id, url = "https://$id.example", isSelected = true)
    }

    @Test
    fun `a tab starts over in a Space with logins of its own`() {
        controller.moveToSpace(open("a"), "work")

        val tab = store.state.tabs.single()
        assertEquals("https://a.example", tab.content.url)
        assertEquals("hinagi-work", tab.contextId)
        assertEquals("work", spaces.current.homeOf(tab.id))
        assertEquals(tab.id, store.state.selectedTabId)
    }

    @Test
    fun `a new version leads to its page`() {
        every { updates.newVersion } returns MutableStateFlow("0.2.0")
        every { updates.pageOf("0.2.0") } returns "https://releases.example/0.2.0"
        open("a")
        controller.showNewVersion()

        assertEquals("https://releases.example/0.2.0", store.state.selectedTab?.content?.url)
        assertEquals(2, store.state.tabs.size)
    }

    @Test
    fun `a tab that starts over does not count as closed`() {
        controller.moveToSpace(open("a"), "work")

        assertTrue(store.state.undoHistory.tabs.isEmpty())
    }

    @Test
    fun `a tab stays as it is between Spaces that share their logins`() {
        controller.moveToSpace(open("a"), "trips")

        assertEquals("a", store.state.tabs.single().id)
        assertEquals("trips", spaces.current.homeOf("a"))
    }

    @Test
    fun `an Essential leaves the logins of its Space behind`() {
        spaces.edit { activate("work") }
        controller.pin(open("a"), essential = true)

        val tab = store.state.tabs.single()
        assertNull(tab.contextId)
        assertEquals(tab.id, spaces.current.pins.single().tabId)
        assertNull(spaces.current.pins.single().spaceId)
    }

    @Test
    fun `an unpinned Essential takes on the logins of the Space it goes to`() {
        controller.pin(open("a"), essential = true)
        spaces.edit { activate("work") }
        controller.unpin(Entry("a", spaces.current.pins.single().id, "a", "https://a.example", isEssential = true))

        val tab = store.state.tabs.single()
        assertEquals("hinagi-work", tab.contextId)
        assertEquals("work", spaces.current.homeOf(tab.id))
        assertTrue(spaces.current.pins.isEmpty())
    }

    @Test
    fun `a Space takes its logins along when it goes`() {
        spaces.edit { activate("work") }
        open("a")
        controller.removeSpace("work")
        shadowOf(Looper.getMainLooper()).idle()

        verify(exactly = 1) { storage.clearDataForSessionContext("hinagi-work") }
        assertTrue(store.state.tabs.isEmpty())
        assertTrue(store.state.undoHistory.tabs.isEmpty())
    }

    @Test
    fun `the last Space keeps its logins, too`() {
        spaces.edit { removeSpace("home").removeSpace("trips") }
        controller.removeSpace("work")
        shadowOf(Looper.getMainLooper()).idle()

        verify(exactly = 0) { storage.clearDataForSessionContext(any()) }
    }
}
