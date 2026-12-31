/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.CustomTabListAction.AddCustomTabAction
import mozilla.components.browser.state.action.CustomTabListAction.TurnCustomTabIntoNormalTabAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.TabListAction.AddTabAction
import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.state.selector.findCustomTab
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.SessionState.Source
import mozilla.components.browser.state.state.createCustomTab
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.feature.search.SearchUseCases
import mozilla.components.feature.session.SessionUseCases
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.lib.state.Middleware
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.components.AppStore
import org.mozilla.fenix.components.usecases.FenixBrowserUseCases
import org.robolectric.RobolectricTestRunner

/** Sites that always open in the same Space, by the ways that lead to them. */
@RunWith(RobolectricTestRunner::class)
class SitesTest {
    private val job = Job()
    private lateinit var file: File
    private lateinit var spaces: Spaces
    private lateinit var store: BrowserStore
    private lateinit var tabs: TabsUseCases
    private lateinit var browser: FenixBrowserUseCases
    private val loads = mutableListOf<EngineAction.LoadUrlAction>()

    private val engine =
        SearchEngine(
            id = "tracker",
            name = "Tracker",
            icon = mockk(relaxed = true),
            type = SearchEngine.Type.CUSTOM,
            resultUrls = listOf("https://tracker.example/search?q={searchTerms}"),
        )

    @Before
    fun setUp() {
        file = File.createTempFile("spaces", null).apply { delete() }
        spaces =
            SavedSpaces(file, CoroutineScope(job + Dispatchers.Unconfined)) {
                Layout(
                    spaces = listOf(Space("Home", "SUN", id = "home"), Space("Work", "WORK", ownLogins = true, id = "work")),
                    activeId = "home",
                    sites = mapOf("tracker.example" to "work"),
                )
            }
        // There is no engine here that could load anything.
        val noEngine: Middleware<BrowserState, BrowserAction> = { _, next, action ->
            if (action is EngineAction.LoadUrlAction) loads += action else next(action)
        }
        store = BrowserStore(middleware = listOf(SpaceMiddleware(spaces), noEngine))
        tabs = TabsUseCases(store, canReuse = { url, tab -> !spaces.current.leadsAway(url, tab) })
        val session = SessionUseCases(store)
        browser =
            FenixBrowserUseCases(
                appStore = AppStore(),
                tabsUseCases = tabs,
                loadUrlUseCase = session.loadUrl,
                searchUseCases = SearchUseCases(store, tabs, session),
                homepageTitle = "",
                profiler = null,
                leadsAway = { url -> spaces.current.leadsAway(url, store.state.selectedTab!!) },
            )
    }

    @After
    fun tearDown() {
        job.cancel()
        file.delete()
    }

    private fun follow(url: String) = tabs.selectOrAddTab(url, source = Source.External.ActionView(null))

    private fun open(id: String, url: String = "https://$id.example", parent: String? = null, private: Boolean = false) =
        store.dispatch(AddTabAction(createTab(url, private, id, parent?.let(store.state::findTab)), select = true))

    @Test
    fun `a link from another app opens in the Space of its site, with the logins there`() {
        open("news")
        val id = follow("https://tracker.example/7")

        assertEquals("work", spaces.current.homeOf(id))
        assertEquals("work", spaces.current.activeId)
        assertEquals("hinagi-work", store.state.findTab(id)?.contextId)

        // Any other goes where the user is.
        val other = follow("https://other.example")
        assertEquals("work", spaces.current.homeOf(other))
    }

    @Test
    fun `a page that is open elsewhere does not stand in for it`() {
        open("news")
        open("here", "https://tracker.example/7", parent = "news")
        val id = follow("https://tracker.example/7")

        assertEquals("home", spaces.current.homeOf("here"))
        assertEquals("work", spaces.current.homeOf(id))
        // The one that is in place does.
        assertEquals(id, follow("https://tracker.example/7"))
    }

    @Test
    fun `links on a page stay in its Space`() {
        open("news")
        open("child", "https://tracker.example/7", parent = "news")

        assertEquals("home", spaces.current.homeOf("child"))
        assertNull(store.state.findTab("child")?.contextId)
    }

    @Test
    fun `private tabs do not care`() {
        open("secret", "https://tracker.example", private = true)

        assertNull(store.state.findTab("secret")?.contextId)
        assertEquals("home", spaces.current.activeId)
    }

    @Test
    fun `an address entered over a page of another Space leaves that page alone`() {
        open("news")
        browser.loadUrlOrSearch("tracker.example/7", newTab = false, private = false)

        assertEquals(2, store.state.tabs.size)
        assertEquals("work", spaces.current.homeOf(store.state.selectedTabId!!))
        assertEquals("news", store.state.tabs.first().id)

        // From here on the page is in place, and another address goes into the same tab.
        browser.loadUrlOrSearch("tracker.example/8", newTab = false, private = false)
        browser.loadUrlOrSearch("other.example", newTab = false, private = false)
        assertEquals(2, store.state.tabs.size)
        assertEquals(store.state.selectedTabId, loads.last().tabId)
    }

    @Test
    fun `an address entered for a new tab opens in the Space of its site`() {
        browser.loadUrlOrSearch("tracker.example", newTab = true, private = false)

        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `the results of a search stay where it was started, whoever finds them`() {
        open("news")
        browser.loadUrlOrSearch("ferry", newTab = true, private = false, searchEngine = engine)

        assertEquals("https://tracker.example/search?q=ferry", store.state.selectedTab?.content?.url)
        assertEquals("home", spaces.current.homeOf(store.state.selectedTabId!!))
    }

    private fun custom(url: String, source: Source = Source.External.CustomTab(null), private: Boolean = false): String {
        val tab = createCustomTab(url, source = source, private = private)
        store.dispatch(AddCustomTabAction(tab))
        return tab.id
    }

    @Test
    fun `a page shown in another app has the logins of its Space and goes there`() {
        val id = custom("https://tracker.example/7")
        assertEquals("hinagi-work", store.state.findCustomTab(id)?.contextId)
        assertEquals("home", spaces.current.activeId)

        store.dispatch(TurnCustomTabIntoNormalTabAction(id))
        tabs.selectTab(id)
        assertEquals("work", spaces.current.homeOf(id))
        assertEquals("work", spaces.current.activeId)
    }

    @Test
    fun `a page of another app never lands among logins that are not its own`() {
        val id = custom("https://other.example")
        assertNull(store.state.findCustomTab(id)?.contextId)

        spaces.edit { activate("work") }
        store.dispatch(TurnCustomTabIntoNormalTabAction(id))
        assertEquals("home", spaces.current.homeOf(id))
    }

    @Test
    fun `installed sites and private pages keep their logins`() {
        val installed = custom("https://tracker.example", source = Source.Internal.HomeScreen)
        val secret = custom("https://tracker.example", private = true)

        assertNull(store.state.findCustomTab(installed)?.contextId)
        assertNull(store.state.findCustomTab(secret)?.contextId)
        store.dispatch(TurnCustomTabIntoNormalTabAction(secret))
        assertNull(spaces.current.homeOf(secret))
    }
}
