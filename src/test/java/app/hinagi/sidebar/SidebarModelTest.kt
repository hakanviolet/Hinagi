/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import app.hinagi.feed.Shelf
import app.hinagi.feed.Story
import app.hinagi.space.Feed
import app.hinagi.space.Folder
import app.hinagi.space.Layout
import app.hinagi.space.Space
import app.hinagi.split.Split
import io.mockk.mockk
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.LastMediaAccessState
import mozilla.components.browser.state.state.MediaSessionState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.state.createTab
import mozilla.components.concept.engine.mediasession.MediaSession
import mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarModelTest {
    private val spaces = listOf(Space("Home", "SUN", id = "home"), Space("Work", "WORK", id = "work"))
    private val layout =
        Layout(spaces = spaces, activeId = "home")
            .adopt("old")
            .adopt("new")
            .adopt("mail")
            .pin("mail", "https://mail.example/", "Mail", essential = true)
            .activate("work")
            .adopt("doc")
            .activate("home")
    private val state =
        BrowserState(
            tabs =
                listOf(
                    createTab("https://old.example", id = "old", title = "Old"),
                    createTab("https://new.example", id = "new"),
                    createTab("https://mail.example/inbox", id = "mail", title = "Inbox"),
                    createTab("https://doc.example", id = "doc", title = "Doc"),
                    createTab("https://secret.example", id = "secret", title = "Secret", private = true),
                ),
            selectedTabId = "new",
        )

    private fun model(
        state: BrowserState = this.state,
        layout: Layout = this.layout,
        isPrivate: Boolean = false,
        isPageVisible: Boolean = true,
        splits: List<Split> = emptyList(),
        shelves: Map<String, Shelf> = emptyMap(),
    ) = SidebarModel.of(state, layout, isPrivate, isPageVisible, splits, shelves)

    @Test
    fun `any other page can join the one on screen`() {
        val model = model()

        assertNull(model.spaces[0].tabs.first { it.isSelected }.split)
        assertEquals(SplitChoice.OPEN, model.spaces[0].tabs.first { !it.isSelected }.split)
        assertEquals(SplitChoice.OPEN, model.essentials.single().split)
        assertNull(model(isPageVisible = false).essentials.single().split)
    }

    @Test
    fun `both pages on screen are marked`() {
        val model = model(splits = listOf(Split("old", "doc"), Split("mail", "new")))

        assertTrue(model.essentials.single().isBeside)
        assertEquals(SplitChoice.CLOSE, model.spaces[0].tabs.first { it.isSelected }.split)
        assertFalse(model.spaces[0].tabs.first { it.isSelected }.isBeside)
        // This pair is not on screen now, but it still is one.
        assertEquals(SplitChoice.CLOSE, model.spaces[1].tabs.single().split)
        assertFalse(model.spaces[1].tabs.single().isBeside)
    }

    @Test
    fun `two tabs that share the screen stand together, in the order of their pages`() {
        val layout = layout.adopt("late").adopt("later")
        val state =
            state.copy(
                tabs = state.tabs + listOf("late", "later").map { createTab("https://$it.example", id = it) },
            )
        fun lines(vararg splits: Split) =
            model(state, layout, splits = splits.toList()).spaces[0].tabs.lines().map { line -> line.entries.map { it.key } }

        assertEquals(listOf(listOf("later"), listOf("late"), listOf("new"), listOf("old")), lines())
        assertEquals(listOf(listOf("later"), listOf("old", "late"), listOf("new")), lines(Split("old", "late")))
        assertEquals(listOf(listOf("later", "new"), listOf("late", "old")), lines(Split("late", "old"), Split("later", "new")))
        val line = model(state, layout, splits = listOf(Split("old", "late"))).spaces[0].tabs.lines()[1]
        assertEquals("late", line.anchor.key)
    }

    @Test
    fun `tabs in different places cannot stand together, but know each other`() {
        val model = model(splits = listOf(Split("mail", "old")))
        val old = model.spaces[0].tabs.first { it.tabId == "old" }

        assertFalse(model.spaces[0].tabs.lines().any { it.isPair })
        assertEquals("Inbox", old.partner?.title)
        assertEquals("https://mail.example/", old.partner?.iconUrl)
        assertEquals(model.essentials.single().key, old.partner?.key)
        assertEquals("old", model.essentials.single().partner?.key)
    }

    @Test
    fun `a folder shows its sites, and closed only those on screen`() {
        val filed =
            layout
                .pin("new", "https://new.example", "New", essential = false)
                .pin("old", "https://old.example", "Old", essential = false)
                .addFolder(Folder("News", "home", id = "news"))
                .run { pins.filter { !it.isEssential }.fold(this) { layout, pin -> layout.putInside("news", pin.id) } }
        fun folder(isOpen: Boolean, vararg splits: Split) =
            model(layout = filed.updateFolder("news") { it.copy(isOpen = isOpen) }, splits = splits.toList())
                .spaces[0].folders.single()

        assertTrue(model(layout = filed).spaces[0].pinned.isEmpty())
        assertEquals(listOf("new", "old"), folder(isOpen = true).visible.map { it.tabId })
        assertEquals(listOf("new"), folder(isOpen = false).visible.map { it.tabId })
        assertEquals(listOf("new", "old"), folder(isOpen = false, Split("old", "new")).visible.map { it.tabId })
        assertEquals("news", folder(isOpen = true).entries.first().folderId)
    }

    @Test
    fun `a pinned site goes by the name it was given`() {
        val named = layout.updatePin(layout.pins.single().id) { it.copy(name = "Post") }

        assertEquals("Post", model(layout = named).essentials.single().title)
        assertEquals("Post", model(BrowserState(), named).essentials.single().title)
    }

    @Test
    fun `a split with a closed tab is none`() {
        assertNull(model(splits = listOf(Split("new", "gone"))).spaces[0].tabs.first { it.isSelected }.split)
    }

    @Test
    fun `every tab is in exactly one place`() {
        val model = model()

        assertEquals(listOf("new", "old"), model.spaces[0].tabs.map { it.tabId })
        assertEquals(listOf("doc"), model.spaces[1].tabs.map { it.tabId })
        assertEquals(listOf("mail"), model.essentials.map { it.tabId })
        assertEquals(listOf("secret"), model.privateTabs.map { it.tabId })
    }

    @Test
    fun `a page without a title goes by its site`() {
        assertEquals("new.example", model().spaces[0].tabs.first().title)
    }

    @Test
    fun `the tab on screen is marked, but only while a page is on screen`() {
        assertTrue(model().spaces[0].tabs.first().isSelected)
        assertEquals("new.example", model().page?.label)

        val hidden = model(isPageVisible = false)
        assertFalse(hidden.spaces[0].tabs.first().isSelected)
        assertNull(hidden.page)
    }

    @Test
    fun `a pinned site keeps its icon and says when the page is another one`() {
        val mail = model().essentials.single()

        assertEquals("https://mail.example/", mail.iconUrl)
        assertEquals("Inbox", mail.title)
        assertTrue(mail.isAway)
    }

    @Test
    fun `a pinned site that is not open is still there`() {
        val mail = model(state = BrowserState()).essentials.single()

        assertNull(mail.tabId)
        assertEquals("Mail", mail.title)
        assertTrue(mail.isAsleep)
        assertFalse(mail.isAway)
    }

    @Test
    fun `a slash, a place on the page or www do not make it another page`() {
        for (url in listOf("https://mail.example", "https://www.mail.example/", "https://mail.example/#top", "http://mail.example")) {
            val state = BrowserState(tabs = listOf(createTab(url, id = "mail")))

            assertFalse(url, model(state = state).essentials.single().isAway)
        }
    }

    @Test
    fun `sites go by their host`() {
        assertEquals("example.com", siteLabel("https://www.example.com/path?q=1"))
        assertEquals("example.com", siteLabel("https://user@example.com/a b"))
        assertEquals("sub.example.com", siteLabel("https://sub.example.com:8080/"))
        assertEquals("sub.example.com", siteLabel("https://user:pass@sub.example.com:8080/a b"))
        assertEquals("evil.com", siteLabel("https://evil.com\\@bank.com"))
        assertEquals("about:blank", siteLabel("about:blank"))
        assertEquals("", siteLabel(""))
    }

    @Test
    fun `only what a page cannot choose counts as a site`() {
        val ending = "/https://www.bank.example"

        assertEquals("a_b.evil.example", siteOf("https://a_b.evil.example$ending"))
        assertEquals("evil.example", siteOf("https://www.bank.example@evil.example$ending"))
        assertEquals("evil.example", siteOf("blob:https://evil.example/6f0c1e1c#$ending"))
        assertEquals("[2001:db8::1]", siteOf("https://[2001:db8::1]:8443$ending"))
        assertNull(siteOf("about:blank#$ending"))
        assertNull(siteOf("data://www.bank.example/,$ending"))
        assertNull(siteOf("view-source:https://www.bank.example"))
    }

    private fun playing(
        id: String,
        state: PlaybackState,
        started: Long,
        isPrivate: Boolean = false,
        metadata: MediaSession.Metadata? = null,
        features: MediaSession.Feature = MediaSession.Feature(),
    ): TabSessionState {
        val tab = createTab("https://$id.example", id = id, title = id, private = isPrivate, engineSession = mockk(relaxed = true))
        return tab.copy(
            mediaSessionState = MediaSessionState(mockk(), metadata, playbackState = state, features = features),
            lastMediaAccessState = LastMediaAccessState(lastMediaAccess = started),
        )
    }

    private fun media(vararg tabs: TabSessionState, selected: String? = null, isPrivate: Boolean = false, splits: List<Split> = emptyList()) =
        model(BrowserState(tabs = tabs.toList(), selectedTabId = selected), isPrivate = isPrivate, splits = splits).media

    @Test
    fun `what plays in another tab is on the card`() {
        val features = MediaSession.Feature(MediaSession.Feature.NEXT_TRACK)
        val radio =
            playing("radio", PlaybackState.PLAYING, 1, metadata = MediaSession.Metadata("Night song", "The Lanterns", null, null), features = features)
        val media = media(radio)

        assertEquals("Night song", media?.title)
        assertEquals("The Lanterns", media?.detail)
        assertEquals("radio", media?.entry?.tabId)
        assertEquals(true, media?.hasNext)
        assertEquals(false, media?.hasPrevious)
        assertEquals("video.example", media(playing("video", PlaybackState.PLAYING, 1))?.detail)
    }

    @Test
    fun `the page on screen needs no card, and neither does the one next to it`() {
        val radio = playing("radio", PlaybackState.PLAYING, 1)
        val video = playing("video", PlaybackState.PAUSED, 2)

        assertNull(media(radio, selected = "radio"))
        assertEquals("video", media(radio, video, selected = "radio")?.entry?.tabId)
        assertNull(media(radio, video, selected = "radio", splits = listOf(Split("radio", "video"))))
    }

    @Test
    fun `pausing does not bring up another tab`() {
        val video = playing("video", PlaybackState.PAUSED, 1)

        assertEquals("radio", media(playing("radio", PlaybackState.PLAYING, 2), video)?.entry?.tabId)
        assertEquals("radio", media(playing("radio", PlaybackState.PAUSED, 2), video)?.entry?.tabId)
        // It plays, however long it has been doing so.
        assertEquals("radio", media(playing("radio", PlaybackState.PLAYING, 0), video)?.entry?.tabId)
        assertNull(media(playing("radio", PlaybackState.STOPPED, 2)))
    }

    @Test
    fun `private and other tabs do not see what the others play`() {
        val secret = playing("secret", PlaybackState.PLAYING, 2, isPrivate = true)
        val radio = playing("radio", PlaybackState.PLAYING, 1)

        assertEquals("radio", media(radio, secret)?.entry?.tabId)
        assertEquals("secret", media(radio, secret, isPrivate = true)?.entry?.tabId)
        assertNull(media(secret))
    }

    @Test
    fun `a live folder shows what is new, and what was opened only if asked to`() {
        fun stories(feed: Feed?): List<StoryEntry> {
            val folder = Folder("News", "home", id = "news", feed = feed)
            val stories = listOf("a", "b", "c").map { Story(it, "https://news.example/$it", it) }
            val shelves = mapOf("news" to Shelf(stories, opened = setOf("a")))
            return model(layout = layout.addFolder(folder), shelves = shelves).spaces[0].folders.single().stories
        }
        val feed = Feed("https://news.example/feed", count = 2)

        assertEquals(listOf("b"), stories(feed).map { it.story.id })
        assertEquals(listOf(true, false), stories(feed.copy(keepsOpened = true)).map { it.isOpened })
        assertTrue(stories(null).isEmpty())
    }

    @Test
    fun `an entry knows whether its site is at home`() {
        val layout = layout.pin("old", "https://old.example", "Old", essential = false).openSiteIn("work", "https://doc.example")
        val model = model(layout = layout.openSiteIn("home", "https://old.example").openSiteIn("work", "https://new.example"))

        assertEquals(true, model.spaces[0].pinned.single().isSiteAtHome)
        assertEquals(false, model.spaces[0].tabs.single().isSiteAtHome)
        assertEquals(true, model.spaces[1].tabs.single().isSiteAtHome)
        // These are in no Space, or in all of them.
        assertNull(model.essentials.single().isSiteAtHome)
        assertNull(model(isPrivate = true).privateTabs.single().isSiteAtHome)
        assertNull(model(layout = layout.removeSpace("work")).spaces[0].tabs.single().isSiteAtHome)
    }
}
