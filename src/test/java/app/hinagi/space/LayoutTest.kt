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
}
