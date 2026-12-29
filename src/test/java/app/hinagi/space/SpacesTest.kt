/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import app.hinagi.color.ColorField
import app.hinagi.color.Texture
import app.hinagi.color.Tint
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SpacesTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var file: File
    private val first = Layout(spaces = listOf(Space("Home", "SUN", id = "home")), activeId = "home")

    @Before
    fun setUp() {
        file = File(folder.root, "hinagi/spaces.json")
    }

    private fun TestScope.spaces() = SavedSpaces(file, backgroundScope, StandardTestDispatcher(testScheduler)) { first }

    @Test
    fun `a fresh install starts with the first layout`() = runTest {
        assertEquals(first, spaces().current)
        assertFalse(file.exists())
    }

    @Test
    fun `everything is there again after a restart`() = runTest {
        val field = ColorField(listOf(Tint(20f, 0.5f), Tint(200f, 0.3f)), depth = 0.7f, texture = Texture.WASHI)
        val before = spaces()
        testScheduler.advanceTimeBy(1)
        before.edit {
            updateSpace("home") { it.copy(name = "Gezi", symbol = "🧳", field = field, ownLogins = true) }
                .adopt("a")
                .visit("a")
                .pin("a", "https://a.example", "A", essential = true)
                .addFolder(Folder("News", "home", isOpen = false, id = "news"))
                .run { putInside("news", pins.single().id).updatePin(pins.single().id) { it.copy(name = "Post") } }
                .putAway(listOf(ArchivedTab("https://b.example", "B", "home", seenAt = 1_000)))
                .copy(archiveAfter = 12)
        }
        testScheduler.advanceTimeBy(1_000)
        advanceUntilIdle()

        assertEquals(before.current, spaces().current)
    }

    @Test
    fun `a broken file does not keep the browser from starting`() = runTest {
        for (broken in listOf("", "{", "[]", """{"spaces":[],"activeId":""}""", """{"spaces":[{"name":1}]}""")) {
            file.parentFile!!.mkdirs()
            file.writeText(broken)

            assertEquals(broken, first, spaces().current)
        }
    }

    @Test
    fun `a file from a newer version can still be read`() = runTest {
        file.parentFile!!.mkdirs()
        file.writeText("""{"spaces":[{"name":"Home","symbol":"SUN","id":"home","scent":"cedar"}],"activeId":"home"}""")

        assertEquals("Home", spaces().current.active.name)
    }
}
