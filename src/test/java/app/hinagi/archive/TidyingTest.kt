/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.archive

import app.hinagi.space.Layout
import app.hinagi.space.SavedSpaces
import app.hinagi.space.Space
import app.hinagi.space.SpaceMiddleware
import app.hinagi.window.BrowserWindow
import app.hinagi.window.WindowMiddleware
import app.hinagi.window.Windows
import io.mockk.mockk
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import mozilla.components.browser.state.action.MediaSessionAction
import mozilla.components.browser.state.action.RestoreCompleteAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.action.UndoAction
import mozilla.components.feature.session.middleware.LastAccessMiddleware
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.mediasession.MediaSession
import mozilla.components.feature.session.middleware.undo.UndoMiddleware
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.components.AppStore
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TidyingTest {
    private val job = Job()
    private lateinit var file: File
    private lateinit var spaces: SavedSpaces
    private lateinit var store: BrowserStore
    private lateinit var windows: Windows
    private lateinit var window: BrowserWindow
    private val now = System.currentTimeMillis()

    @Before
    fun setUp() {
        file = File.createTempFile("spaces", null).apply { delete() }
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        spaces =
            SavedSpaces(file, scope) {
                Layout(
                    spaces = listOf(Space("Home", "SUN", id = "home"), Space("Work", "WORK", id = "work")),
                    activeId = "home",
                    archiveAfter = 12,
                )
            }
        store =
            BrowserStore(
                middleware =
                    listOf(
                        UndoMiddleware(waitScope = scope),
                        WindowMiddleware { windows },
                        SpaceMiddleware(spaces),
                        LastAccessMiddleware(),
                    )
            )
        windows = Windows(store, AppStore(), spaces)
        window = windows.add(1).also { it.enter(null, null) {} }
        store.dispatch(RestoreCompleteAction)
        window.isOnPage = true
        open("front", hours = 0, select = true)
    }

    @After
    fun tearDown() {
        job.cancel()
        file.delete()
    }

    /** @param hours How long ago the tab was seen last. */
    private fun open(id: String, hours: Int, url: String = "https://$id.example", select: Boolean = false) {
        val time = ago(hours)
        val tab = createTab(url, id = id, title = id, lastAccess = time, createdAt = time)
        store.dispatch(TabListAction.AddTabAction(tab, select))
    }

    private fun ago(hours: Int) = now - TimeUnit.HOURS.toMillis(hours.toLong())

    private fun tidy(time: Long = now) = tidy(store, spaces, windows, time)

    private val open
        get() = store.state.tabs.map { it.id }

    private val archive
        get() = spaces.current.archive.map { it.title }

    @Test
    fun `only tabs that were not opened for long enough go`() {
        open("old", hours = 13)
        open("older", hours = 40)
        open("young", hours = 11)
        tidy()

        assertEquals(listOf("front", "young"), open)
        assertEquals(listOf("old", "older"), archive)
        val old = spaces.current.archive.first()
        assertEquals("https://old.example", old.url)
        assertEquals("home", old.spaceId)
        assertEquals(ago(13), old.seenAt)
    }

    @Test
    fun `without a time everything stays`() {
        spaces.edit { copy(archiveAfter = 0) }
        open("old", hours = 1_000)
        tidy()

        assertEquals(listOf("front", "old"), open)
        assertTrue(archive.isEmpty())
    }

    @Test
    fun `a tab remembers its Space`() {
        open("old", hours = 13)
        spaces.edit { moveTab("old", "work") }
        tidy()

        assertEquals("work", spaces.current.archive.single().spaceId)
    }

    @Test
    fun `pinned sites, Essentials and private tabs stay`() {
        open("pinned", hours = 1_000)
        open("essential", hours = 1_000)
        val private = createTab("https://p.example", id = "private", private = true, createdAt = ago(1_000))
        store.dispatch(TabListAction.AddTabAction(private))
        spaces.edit {
            pin("pinned", "https://pinned.example", "", essential = false)
                .pin("essential", "https://essential.example", "", essential = true)
        }
        tidy()

        assertEquals(listOf("front", "pinned", "essential", "private"), open)
        assertTrue(archive.isEmpty())
    }

    @Test
    fun `what plays sound stays`() {
        open("radio", hours = 13)
        store.dispatch(MediaSessionAction.ActivatedMediaSessionAction("radio", mockk(relaxed = true)))
        store.dispatch(
            MediaSessionAction.UpdateMediaPlaybackStateAction("radio", MediaSession.PlaybackState.PLAYING)
        )
        tidy()

        assertEquals(listOf("front", "radio"), open)
    }

    @Test
    fun `a page that was on screen all day is not old when it is left`() {
        val later = now + TimeUnit.HOURS.toMillis(30)
        tidy(later)
        open("next", hours = 0, select = true)
        tidy(later + 1)

        assertTrue("front" in open)
        assertEquals(later, store.state.findTab("front")!!.lastAccess)
    }

    @Test
    fun `pages in other windows stay, and so do those next to them`() {
        open("b", hours = 13)
        open("beside", hours = 13)
        val second = windows.add(2).also { it.enter(Windows.Start("b", "home"), null) {} }
        second.isOnPage = true
        second.partnerOf = { if (it == "b") "beside" else if (it == "beside") "b" else null }
        window.comeForward()
        store.dispatch(TabListAction.SelectTabAction("front"))
        tidy()

        assertEquals(listOf("front", "b", "beside"), open)
    }

    @Test
    fun `a page behind the settings stays`() {
        val later = now + TimeUnit.HOURS.toMillis(30)
        window.isOnPage = false
        tidy(later)

        assertEquals(listOf("front"), open)
    }

    @Test
    fun `two tabs that share the screen go together or not at all`() {
        val pairs = mapOf("a" to "b", "b" to "a", "c" to "d", "d" to "c", "e" to "gone")
        window.partnerOf = pairs::get
        listOf("a" to 13, "b" to 2, "c" to 13, "d" to 14, "e" to 15).forEach { (id, hours) -> open(id, hours) }
        tidy()

        assertEquals(listOf("front", "a", "b"), open)
        assertEquals(listOf("c", "d", "e"), archive)
    }

    @Test
    fun `an empty page goes without a trace`() {
        open("blank", hours = 13, url = "about:blank")
        tidy()

        assertEquals(listOf("front"), open)
        assertTrue(archive.isEmpty())
    }

    @Test
    fun `closing a tab can still be undone, and archiving one offers no undo`() {
        open("closed", hours = 1)
        open("old", hours = 13)
        store.dispatch(TabListAction.RemoveTabAction("closed"))
        tidy()
        assertEquals("closed", store.state.undoHistory.tabs.single().state.id)
        assertTrue("old" in open)

        store.dispatch(
            UndoAction.ClearRecoverableTabs(store.state.undoHistory.tag)
        )
        tidy()
        assertEquals(listOf("old"), archive)
        assertTrue(store.state.undoHistory.tabs.isEmpty())
    }
}
