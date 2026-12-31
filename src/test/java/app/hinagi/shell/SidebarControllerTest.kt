/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.navigation.NavController
import app.hinagi.feed.Feeds
import app.hinagi.feed.Finding
import app.hinagi.feed.Issue
import app.hinagi.feed.Story
import app.hinagi.sidebar.Entry
import app.hinagi.sidebar.Line
import app.hinagi.sidebar.Place
import app.hinagi.sidebar.Slot
import app.hinagi.space.ArchivedTab
import app.hinagi.space.Feed
import app.hinagi.space.Folder
import app.hinagi.space.Layout
import app.hinagi.space.SavedSpaces
import app.hinagi.space.Space
import app.hinagi.space.SpaceMiddleware
import app.hinagi.space.Spaces
import app.hinagi.update.Updates
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.MediaSessionAction
import mozilla.components.browser.state.action.RecentlyClosedAction
import mozilla.components.browser.state.action.TabListAction.AddTabAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.state.recover.RecoverableTab
import mozilla.components.browser.state.state.recover.TabState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineSessionStateStorage
import mozilla.components.concept.engine.mediasession.MediaSession
import mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState
import mozilla.components.feature.recentlyclosed.RecentlyClosedTabsStorage
import mozilla.components.feature.session.middleware.undo.UndoMiddleware
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.lib.state.Middleware
import mozilla.components.support.utils.ClipboardHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.FenixApplication
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.NavGraphDirections
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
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
    private val feeds = mockk<Feeds>(relaxed = true)
    private val shell = mockk<Shell>(relaxed = true)
    private val clipboard = mockk<ClipboardHandler>(relaxed = true)
    private val closedTabs = mockk<RecentlyClosedTabsStorage>(relaxed = true)
    private val activity = mockk<HomeActivity>(relaxed = true)
    private val navController = mockk<NavController>(relaxed = true)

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
        every { components.feeds } returns feeds
        every { components.clipboardHandler } returns clipboard
        every { components.core.recentlyClosedTabsStorage } returns lazyOf(closedTabs)
        every { shell.isPrivate } returns false
        every { components.core.geckoRuntime.storageController } returns storage
        every { components.useCases.tabsUseCases } returns TabsUseCases(store)
        val application = mockk<FenixApplication>()
        every { application.components } returns components
        every { activity.applicationContext } returns application
        every { activity.browserWindow } returns null
        every { activity.getString(any()) } returns "New folder"
        controller = SidebarController(activity, navController, shell)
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

    private fun addFolder(id: String) = spaces.edit { addFolder(Folder(id, "home", id = id)) }

    private val pinnedTabs
        get() = spaces.current.pinsIn("home").map { it.tabId }

    @Test
    fun `a pair goes into a folder together`() {
        addFolder("news")
        val line = Line(listOf(open("a"), open("b")))
        controller.pin(open("c"), essential = false)
        controller.drop(line, Slot.Inside("news", first = true))

        assertEquals(listOf("a", "b", "c"), pinnedTabs)
        assertEquals(listOf("news", "news", null), spaces.current.pinsIn("home").map { it.folderId })
    }

    @Test
    fun `a pair becomes two tabs again and stays together`() {
        val pair = listOf(open("a"), open("b"))
        val other = open("c")
        pair.forEach { controller.pin(it, essential = false) }
        val pinned = pair.map { it.copy(pinId = spaces.current.pinOf(it.key)?.id) }
        controller.drop(Line(pinned), Slot.Beside(other, below = true))

        assertTrue(spaces.current.pins.isEmpty())
        // The sidebar shows them from the last to the first.
        assertEquals(listOf("b", "a", "c"), store.state.tabs.map { it.id })
    }

    @Test
    fun `a site leaves its folder for the end of what is pinned`() {
        addFolder("news")
        controller.moveToFolder(open("a"), "news")
        controller.pin(open("b"), essential = false)
        val pin = spaces.current.pinOf("a")
        controller.moveToFolder(Entry("a", pin?.id, "a", "https://a.example", folderId = "news"), null)

        assertEquals(listOf("b", "a"), pinnedTabs)
        assertNull(spaces.current.pinOf("a")?.folderId)
    }

    @Test
    fun `a new folder takes the site along and asks for its name`() {
        controller.addFolder("home", open("a"))

        val folder = spaces.current.folders.single()
        assertEquals(folder.id, spaces.current.pinOf("a")?.folderId)
        verify { shell.rename(folder.id) }
        controller.toggleFolder(folder.id)
        assertEquals(false, spaces.current.folders.single().isOpen)
    }

    @Test
    fun `pinning another page keeps the name, but not as the title of the page`() {
        controller.pin(open("a"), essential = false)
        val pin = spaces.current.pins.single()
        spaces.edit { updatePin(pin.id) { it.copy(name = "Mine", title = "old", url = "https://old.example") } }
        controller.repin(Entry("a", pin.id, "Mine", "https://a.example", isAway = true))

        val repinned = spaces.current.pins.single()
        assertEquals(listOf("Mine", "a", "https://a.example"), listOf(repinned.name, repinned.title, repinned.url))
    }

    @Test
    fun `an archived tab goes back to its Space and gets its logins`() {
        val archived = ArchivedTab("https://a.example/page", "a", "work", seenAt = 1)
        spaces.edit { putAway(listOf(archived)) }
        open("b")
        controller.reopen(archived)

        val tab = store.state.selectedTab!!
        assertEquals("https://a.example/page", tab.content.url)
        assertEquals("hinagi-work", tab.contextId)
        assertEquals("work", spaces.current.homeOf(tab.id))
        assertEquals("work", spaces.current.activeId)
        assertTrue(spaces.current.archive.isEmpty())
        verify { shell.showPage() }
    }

    @Test
    fun `what is opened from the archive or a live folder stays in the Space, even if its site is at home elsewhere`() {
        val archived = ArchivedTab("https://a.example/page", "a", "home", seenAt = 1)
        spaces.edit { openSiteIn("work", "https://a.example").putAway(listOf(archived)) }
        controller.reopen(archived)
        controller.openStory("news", Story("7", "https://a.example/pier", "New pier"))

        assertEquals(listOf("home", "home"), store.state.tabs.map { spaces.current.homeOf(it.id) })
        assertEquals(listOf(null, null), store.state.tabs.map { it.contextId })
    }

    @Test
    fun `a site is tied to a Space and let go again`() {
        val entry = open("a")
        controller.openSiteIn("work", entry)
        assertEquals(mapOf("a.example" to "work"), spaces.current.sites)

        controller.openSiteIn(null, entry)
        assertTrue(spaces.current.sites.isEmpty())
    }

    @Test
    fun `the archive opens on top of the page`() {
        controller.visit(Place.ARCHIVE)

        verify(exactly = 1) { shell.showArchive() }
    }

    @Test
    fun `muting tells the page as well as the sidebar`() {
        val entry = open("a")
        val media = mockk<MediaSession.Controller>(relaxed = true)
        store.dispatch(MediaSessionAction.ActivatedMediaSessionAction("a", media))

        controller.toggleMute(entry)
        verify(exactly = 1) { media.muteAudio(true) }
        assertEquals(true, store.state.findTab("a")?.mediaSessionState?.muted)

        controller.toggleMute(entry)
        verify(exactly = 1) { media.muteAudio(false) }
        assertEquals(false, store.state.findTab("a")?.mediaSessionState?.muted)
    }

    @Test
    fun `what plays is paused, and goes on after that`() {
        val entry = open("a")
        val media = mockk<MediaSession.Controller>(relaxed = true)
        store.dispatch(MediaSessionAction.ActivatedMediaSessionAction("a", media))
        store.dispatch(MediaSessionAction.UpdateMediaPlaybackStateAction("a", PlaybackState.PLAYING))
        controller.togglePlaying(entry)
        verify(exactly = 1) { media.pause() }
        verify(exactly = 0) { media.play() }

        store.dispatch(MediaSessionAction.UpdateMediaPlaybackStateAction("a", PlaybackState.PAUSED))
        controller.togglePlaying(entry)
        verify(exactly = 1) { media.play() }
    }

    @Test
    fun `the menu of a new tab only offers what there is`() {
        assertEquals(listOf(NewTabChoice.PRIVATE), controller.newTabChoices())

        every { clipboard.containsURL() } returns true
        controller.close(open("a"))
        assertEquals(NewTabChoice.entries.toList(), controller.newTabChoices())

        // The closed tab was not a private one.
        every { shell.isPrivate } returns true
        assertEquals(listOf(NewTabChoice.COPIED_LINK), controller.newTabChoices())
    }

    @Test
    fun `a tab closed a moment ago comes back to the front`() {
        open("a")
        open("b")
        // It was not on screen, so nothing else would select it.
        controller.close(Entry(tabId = "a", pinId = null, title = "a", url = "https://a.example"))
        controller.choose(NewTabChoice.REOPEN)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("a", store.state.selectedTabId)
        verify { shell.showPage() }
    }

    @Test
    fun `a tab closed long ago comes back with the logins of its Space`() {
        val lifecycle = LifecycleRegistry.createUnsafe(mockk(relaxed = true))
        every { activity.lifecycle } returns lifecycle
        lifecycle.currentState = Lifecycle.State.RESUMED
        spaces.edit { adopt("late").moveTab("late", "work") }
        val states = mockk<EngineSessionStateStorage>()
        coEvery { states.read(any()) } returns null
        every { closedTabs.engineStateStorage() } returns states
        val closed =
            listOf("early", "late").mapIndexed { i, id ->
                RecoverableTab(null, TabState(id = id, url = "https://$id.example", lastAccess = i.toLong()))
            }
        store.dispatch(RecentlyClosedAction.AddClosedTabsAction(closed))
        controller.choose(NewTabChoice.REOPEN)
        // It is read from the disk on another thread.
        repeat(100) {
            shadowOf(Looper.getMainLooper()).idle()
            if (store.state.selectedTabId == null) Thread.sleep(20)
        }

        assertEquals("late", store.state.selectedTabId)
        assertEquals("hinagi-work", store.state.selectedTab?.contextId)
        assertEquals("work", spaces.current.active.id)
        assertEquals(listOf("early"), store.state.closedTabs.map { it.id })
    }

    @Test
    fun `a copied link opens in a tab of its own`() {
        every { clipboard.extractURL() } returns "coast.example/ferry"
        controller.choose(NewTabChoice.COPIED_LINK)

        assertEquals("http://coast.example/ferry", store.state.selectedTab?.content?.url)
        verify { shell.showPage() }
    }

    @Test
    fun `a new private tab leaves ordinary browsing before it asks for an address`() {
        controller.choose(NewTabChoice.PRIVATE)

        verifyOrder {
            activity.browsingModeManager.mode = BrowsingMode.Private
            navController.navigate(NavGraphDirections.actionGlobalHome(focusOnAddressBar = true))
        }
    }

    @Test
    fun `a live folder is named after its feed and filled at once`() {
        val issue = Issue("Harbour News", emptyList())
        controller.addLiveFolder("home", Finding.Found("https://harbour.example/feed", issue))
        controller.addLiveFolder("home", Finding.Found("https://quiet.example/feed", Issue("", emptyList())))

        val (named, nameless) = spaces.current.foldersIn("home")
        assertEquals("Harbour News", named.name)
        assertEquals(Feed("https://harbour.example/feed"), named.feed)
        assertEquals("quiet.example", nameless.name)
        verify { feeds.fill(named.id, issue) }
    }

    @Test
    fun `a story opens in a tab with the logins of the Space, and counts as opened`() {
        spaces.edit { activate("work") }
        controller.openStory("news", Story("7", "https://harbour.example/pier", "New pier"))

        assertEquals("https://harbour.example/pier", store.state.selectedTab?.content?.url)
        assertEquals("hinagi-work", store.state.selectedTab?.contextId)
        verify { feeds.open("news", "7") }
        verify { shell.showPage() }
    }

    @Test
    fun `a story in Peek opens no tab, and counts as opened`() {
        controller.peekAtStory("news", Story("7", "https://harbour.example/pier", "New pier"))

        assertTrue(store.state.tabs.isEmpty())
        verify { feeds.open("news", "7") }
        verify { shell.peekFromSidebar("https://harbour.example/pier") }
    }

    @Test
    fun `what was in a live folder is forgotten with it, or with its Space`() {
        controller.addLiveFolder("trips", Finding.Found("https://harbour.example/feed", Issue("Harbour", emptyList())))
        controller.removeFolder(spaces.current.folders.single().id)
        controller.removeSpace("trips")

        verify(exactly = 2) { feeds.keepOnly(emptyList()) }
    }
}
