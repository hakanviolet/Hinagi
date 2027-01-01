/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private val home = Space("Home", "SUN", id = "home")
    private val work = Space("Work", "WORK", id = "work")
    private val trip = Space("Trip", "🧳", id = "trip")
    private val layout = Layout(spaces = listOf(home, work, trip), activeId = "home")

    @Test
    fun `a new tab goes to the active Space`() {
        assertEquals("work", layout.activate("work").adopt("a").homeOf("a"))
    }

    @Test
    fun `a new tab goes where its parent is, even if that is not the active Space`() {
        val result = layout.adopt("parent").activate("work").adopt("child", parentId = "parent")

        assertEquals("home", result.homeOf("child"))
    }

    @Test
    fun `a page opened from an Essential goes to the active Space`() {
        val result =
            layout.adopt("mail").pin("mail", "https://mail.example", "Mail", essential = true).activate("work").adopt("a", "mail")

        assertEquals("work", result.homeOf("a"))
    }

    @Test
    fun `adopting twice changes nothing`() {
        val once = layout.adopt("a")

        assertSame(once, once.activate("home").adopt("a").let { if (it == once) once else it })
        assertEquals("home", once.activate("work").adopt("a").homeOf("a"))
    }

    @Test
    fun `visiting a tab brings its Space forward and remembers the tab there`() {
        val result = layout.adopt("a").activate("work").visit("a")

        assertEquals("home", result.activeId)
        assertEquals("a", result.recent["home"])
    }

    @Test
    fun `visiting an Essential stays in the active Space`() {
        val result = layout.adopt("mail").pin("mail", "u", "Mail", essential = true).activate("work").visit("mail")

        assertEquals("work", result.activeId)
        assertEquals("mail", result.recent["work"])
    }

    @Test
    fun `visiting a tab nobody knows changes nothing`() {
        assertSame(layout, layout.visit("stranger"))
    }

    @Test
    fun `an Essential shows in every Space and a pinned tab only in its own`() {
        val result =
            layout
                .adopt("mail")
                .adopt("wiki")
                .pin("mail", "u", "Mail", essential = true)
                .pin("wiki", "u", "Wiki", essential = false)

        assertTrue(result.isIn("home", "mail") && result.isIn("work", "mail"))
        assertTrue(result.isIn("home", "wiki"))
        assertFalse(result.isIn("work", "wiki"))
    }

    @Test
    fun `pinning a tab again moves the pin instead of adding one`() {
        val pinned = layout.adopt("a").pin("a", "u", "A", essential = false)
        val result = pinned.pin("a", "u", "A", essential = true)

        assertEquals(1, result.pins.size)
        assertEquals(pinned.pins.single().id, result.pins.single().id)
        assertTrue(result.pins.single().isEssential)
    }

    @Test
    fun `an unpinned site that is open stays as a tab in the Space where it was`() {
        val pinned = layout.adopt("a").pin("a", "u", "A", essential = false).activate("work")
        val result = pinned.unpin(pinned.pins.single().id)

        assertTrue(result.pins.isEmpty())
        assertEquals("home", result.homeOf("a"))
    }

    @Test
    fun `an Essential that is no longer one stays in the Space in front`() {
        val pinned = layout.adopt("a").pin("a", "u", "A", essential = true).activate("trip")

        assertEquals("trip", pinned.unpin(pinned.pins.single().id).homeOf("a"))
    }

    @Test
    fun `the order runs from Essentials over pinned sites to tabs, newest first`() {
        val result =
            layout
                .adopt("old")
                .adopt("new")
                .adopt("wiki")
                .adopt("mail")
                .pin("wiki", "u", "Wiki", essential = false)
                .pin("mail", "u", "Mail", essential = true)
                .activate("work")
                .adopt("elsewhere")
                .activate("home")

        assertEquals(
            listOf("mail", "wiki", "new", "old"),
            result.inOrder(listOf("old", "new", "wiki", "mail", "elsewhere")),
        )
        assertEquals(listOf("mail", "elsewhere"), result.activate("work").inOrder(listOf("old", "mail", "elsewhere")))
    }

    @Test
    fun `a pin can be placed above or below another one and joins it there`() {
        val pins = listOf(Pin("1", "1", "home", id = "1"), Pin("2", "2", "home", id = "2"), Pin("3", "3", "work", id = "3"))
        val pinned = layout.copy(pins = pins)

        assertEquals(listOf("2", "1", "3"), pinned.placePin("1", "2", below = true).pins.map { it.id })
        assertEquals(listOf("3", "1", "2"), pinned.placePin("3", "1", below = false).pins.map { it.id })
        assertEquals("home", pinned.placePin("3", "1", below = false).pins.first().spaceId)
        assertSame(pinned, pinned.placePin("1", "1", below = true))
        assertSame(pinned, pinned.placePin("1", "gone", below = true))
    }

    @Test
    fun `moving a tab takes its pin along and forgets that it was looked at`() {
        val result = layout.adopt("a").pin("a", "u", "A", essential = false).visit("a").moveTab("a", "work")

        assertEquals("work", result.homeOf("a"))
        assertNull(result.recent["home"])
        assertSame(layout, layout.moveTab("a", "gone"))
    }

    @Test
    fun `Spaces trade places but never leave the row`() {
        assertEquals(listOf("work", "home", "trip"), layout.moveSpace("home", 1).spaces.map { it.id })
        assertSame(layout, layout.moveSpace("home", -1))
        assertSame(layout, layout.moveSpace("trip", 1))
        assertSame(layout, layout.moveSpace("gone", 1))
    }

    @Test
    fun `removing a Space takes everything in it and brings a neighbour forward`() {
        val full =
            layout.adopt("a").visit("a").pin("a", "u", "A", essential = false).activate("trip").adopt("b").visit("b")
        val result = full.removeSpace("trip")

        assertEquals("work", result.activeId)
        assertNull(result.homeOf("b"))
        assertEquals(setOf("home"), result.recent.keys)
        assertEquals(1, result.pins.size)
        assertTrue(full.removeSpace("home").pins.isEmpty())
        assertEquals("trip", full.removeSpace("home").activeId)
    }

    @Test
    fun `the last Space stays`() {
        val one = Layout(spaces = listOf(home), activeId = "home")

        assertSame(one, one.removeSpace("home"))
    }

    @Test
    fun `editing a Space cannot change its id`() {
        val result = layout.updateSpace("work") { it.copy(name = "Büro", id = "other") }

        assertEquals("Büro", result.space("work")?.name)
        assertNull(result.space("other"))
    }

    @Test
    fun `ids of closed tabs go, pins stay`() {
        val result =
            layout.adopt("a").adopt("b").visit("a").pin("b", "u", "B", essential = false).prune(openTabs = setOf("b"))

        assertNull(result.homes["a"])
        assertTrue(result.recent.isEmpty())
        assertEquals(1, result.prune(emptySet()).pins.size)
    }

    @Test
    fun `an active Space that does not exist falls back to the first one`() {
        val broken = layout.copy(activeId = "gone")

        assertEquals("home", broken.active.id)
        assertEquals(0, broken.activeIndex)
    }

    @Test
    fun `only Spaces with their own logins have a cookie jar`() {
        assertNull(home.contextId)
        assertEquals("hinagi-home", home.copy(ownLogins = true).contextId)
    }

    private fun pin(id: String, spaceId: String?, folderId: String? = null) = Pin(id, id, spaceId, id = id, folderId = folderId)

    private val filed =
        layout.copy(
            folders = listOf(Folder("News", "home", id = "news"), Folder("Food", "home", id = "food"), Folder("Job", "work", id = "job")),
            pins =
                listOf(
                    pin("loose", "home"),
                    pin("soup", "home", "food"),
                    pin("paper", "home", "news"),
                    pin("mail", null),
                    pin("radio", "home", "news"),
                    pin("lost", "home", "gone"),
                ),
        )

    private fun Layout.pinned(spaceId: String = "home") = pinsIn(spaceId).map { it.id }

    @Test
    fun `what is in folders comes before what is in none`() {
        assertEquals(listOf("paper", "radio", "soup", "loose", "lost"), filed.pinned())
        assertEquals(listOf("loose", "lost"), filed.loosePinsIn("home").map { it.id })
        assertTrue(filed.pinsIn("work").isEmpty())
    }

    @Test
    fun `a site goes into a folder as the first or the last one, and out again`() {
        assertEquals(listOf("paper", "radio", "loose", "soup", "lost"), filed.putInside("news", "loose").pinned())
        assertEquals(listOf("loose", "paper", "radio", "soup", "lost"), filed.putInside("news", "loose", first = true).pinned())
        assertEquals(listOf("radio", "soup", "loose", "lost", "paper"), filed.putInside(null, "paper").pinned())
        assertSame(filed, filed.putInside("gone", "loose"))
        val live = filed.updateFolder("news") { it.copy(feed = Feed("https://news.example/feed")) }
        assertSame(live, live.putInside("news", "loose"))
    }

    @Test
    fun `a site joins the folder of the one it is placed next to`() {
        assertEquals("news", filed.placePin("loose", "paper", below = true).pins.first { it.id == "loose" }.folderId)
        assertNull(filed.placePin("paper", "loose", below = true).pins.first { it.id == "paper" }.folderId)
    }

    @Test
    fun `a site leaves its folder when it leaves the Space`() {
        val open = filed.adopt("tab").updatePin("paper") { it.copy(tabId = "tab") }

        for (moved in listOf(open.filePin("paper", "work"), open.filePin("paper", null), open.moveTab("tab", "work"))) {
            assertNull(moved.pins.first { it.id == "paper" }.folderId)
        }
        assertEquals(listOf("paper"), open.moveTab("tab", "work").pinned("work"))
        assertEquals("news", open.moveTab("tab", "home").pins.first { it.id == "paper" }.folderId)
    }

    @Test
    fun `without its folder a site stays pinned`() {
        val result = filed.removeFolder("news")

        assertEquals(listOf("food", "job"), result.folders.map { it.id })
        assertEquals(listOf("soup", "paper", "radio", "loose", "lost"), result.pinned())
        assertSame(result, result.removeFolder("news"))
    }

    @Test
    fun `folders trade places within their Space`() {
        assertEquals(listOf("food", "news", "job"), filed.placeFolder("news", "food", below = true).folders.map { it.id })
        assertEquals(listOf("food", "news", "job"), filed.placeFolder("food", "news", below = false).folders.map { it.id })
        assertSame(filed, filed.placeFolder("news", "job", below = true))
        assertSame(filed, filed.placeFolder("news", "news", below = true))
    }

    @Test
    fun `folders go with their Space, and there is none without one`() {
        assertEquals(listOf("news", "food"), filed.removeSpace("work").folders.map { it.id })
        assertSame(filed, filed.addFolder(Folder("Lost", "gone")))
    }

    @Test
    fun `editing a folder cannot move it`() {
        val result = filed.updateFolder("news") { it.copy(name = "Papers", spaceId = "work", id = "other") }

        assertEquals(Folder("Papers", "home", id = "news"), result.folder("news"))
    }

    private fun archived(id: String, seenAt: Long, url: String = "https://$id.example", spaceId: String = "home") =
        ArchivedTab(url, id, spaceId, seenAt, id)

    @Test
    fun `the archive starts with what was seen last and keeps a page once in each Space`() {
        val layout =
            layout
                .putAway(listOf(archived("a", 1), archived("b", 3)))
                .putAway(listOf(archived("c", 2, url = "https://a.example"), archived("d", 1, "https://b.example", "work")))

        assertEquals(listOf("b", "c", "d"), layout.archive.map { it.id })
        assertEquals(listOf("b", "d"), layout.takeOut("c").archive.map { it.id })
    }

    @Test
    fun `the archive does not grow without end`() {
        val layout = layout.putAway(List(Layout.MAX_ARCHIVED + 5) { archived("$it", it.toLong()) })

        assertEquals(Layout.MAX_ARCHIVED, layout.archive.size)
        assertEquals("5", layout.archive.last().id)
    }

    @Test
    fun `archived tabs go with their Space`() {
        val layout = layout.putAway(listOf(archived("a", 1), archived("b", 2, spaceId = "work")))

        assertEquals(listOf("a"), layout.removeSpace("work").archive.map { it.id })
    }

    private val tied = layout.openSiteIn("work", "https://www.Tracker.example:8080/7").openSiteIn("trip", "http://sea.example")

    @Test
    fun `a site is tied to a Space with everything below it`() {
        assertEquals(mapOf("tracker.example" to "work", "sea.example" to "trip"), tied.sites)
        assertEquals(work, tied.spaceFor("https://tracker.example/8"))
        assertEquals(work, tied.spaceFor("HTTPS://Docs.Tracker.example./"))
        assertNull(tied.spaceFor("https://nottracker.example"))
        assertNull(tied.spaceFor("https://example"))
        assertNull(tied.spaceFor("about:blank#https://tracker.example"))
        assertNull(tied.spaceFor("https://tracker.example@other.example"))
        assertSame(tied, tied.openSiteIn("work", "about:blank"))
        assertSame(tied, tied.openSiteIn("gone", "https://a.example"))
    }

    @Test
    fun `the closest host counts`() {
        val result = tied.openSiteIn("home", "https://wiki.tracker.example")

        assertEquals(home, result.spaceFor("https://wiki.tracker.example"))
        assertEquals(work, result.spaceFor("https://tracker.example"))
        assertEquals(tied, result.openSiteIn(null, "https://wiki.tracker.example"))
    }

    @Test
    fun `a site is let go from any page of it`() {
        assertEquals(setOf("sea.example"), tied.openSiteIn(null, "https://docs.tracker.example/a").sites.keys)
        assertEquals(tied, tied.openSiteIn(null, "https://other.example"))
    }

    @Test
    fun `sites go with their Space`() {
        assertEquals(listOf("tracker.example"), tied.sitesOf("work"))
        assertEquals(setOf("sea.example"), tied.removeSpace("work").sites.keys)
    }
}
