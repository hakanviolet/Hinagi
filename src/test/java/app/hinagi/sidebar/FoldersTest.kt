/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.editor.NameEditor
import app.hinagi.screens.stage
import app.hinagi.space.Folder
import app.hinagi.space.Space
import app.hinagi.ui.Look
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Folders and pairs under a finger. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class FoldersTest {
    @get:Rule val compose = createComposeRule()

    private val actions = mockk<SidebarActions>(relaxed = true)
    private val space = Space("Personal", "SUN", Preset.DAWN.field, id = "personal")
    private val news = Folder("News", "personal", id = "news")
    private val food = Folder("Food", "personal", isOpen = false, id = "food")
    private val paper = pin("Paper", "news")
    private val soup = pin("Soup", "food")
    private val weather = pin("Weather", null)
    private val ferry = tab("Ferry")
    private val radio = tab("Radio")
    private val pier = tab("Pier")
    private val pair =
        listOf(radio.copy(partner = pier.asPartner(isFirst = false)), pier.copy(partner = radio.asPartner(isFirst = true)))

    private fun pin(title: String, folderId: String?) =
        Entry(null, "pin-$title", title, "https://$title.example", isAsleep = true, folderId = folderId)

    private fun tab(title: String) = Entry("tab-$title", null, title, "https://$title.example")

    private fun Entry.asPartner(isFirst: Boolean) = Partner(key, title, iconUrl, isFirst)

    private fun show(pinned: List<Entry> = listOf(weather), folders: List<Folder> = listOf(news, food)) {
        val inside = mapOf(news to listOf(paper), food to listOf(soup))
        val entries =
            SpaceEntries(space, pinned, listOf(ferry) + pair, folders.map { FolderEntries(it, inside.getValue(it)) })
        val model = SidebarModel(listOf(entries), 0, emptyList(), emptyList(), isPrivate = false, page = null)
        compose.stage(Look(space.field, isDark = false)) { Sidebar(model, actions, canUndo = false) }
    }

    private fun node(title: String) = compose.onNodeWithText(title)

    private val SemanticsNodeInteraction.middle: Offset
        get() = fetchSemanticsNode().boundsInRoot.center

    /** Carries the row with the title [from] to where [to] is, give or take [by] of the height of a row. */
    private fun carry(from: String, to: String, by: Float = 0f) {
        val row = 44 * compose.density.density
        val start = node(from).middle
        val end = Offset(start.x, node(to).middle.y + by * row)
        compose.onRoot().performTouchInput {
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(start + Offset(0f, 1f))
            for (step in 1..10) moveTo(start + (end - start) * (step / 10f))
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun `a closed folder hides its sites, and a tap asks to open it`() {
        show()
        node("Paper").assertIsDisplayed()
        node("Soup").assertDoesNotExist()
        node("Food").performClick()
        verify(exactly = 1) { actions.toggleFolder("food") }
    }

    @Test
    fun `a tab can be dropped into a closed folder`() {
        show()
        carry("Ferry", to = "Food")
        verify(exactly = 1) { actions.drop(Line(listOf(ferry)), Slot.Inside("food", first = false)) }
    }

    @Test
    fun `a tab can be dropped next to a site in a folder`() {
        show()
        carry("Ferry", to = "Paper", by = 0.4f)
        verify(exactly = 1) { actions.drop(Line(listOf(ferry)), Slot.Beside(paper, below = true)) }
    }

    @Test
    fun `below the last folder there is still room outside of it`() {
        show(pinned = emptyList(), folders = listOf(news))
        carry("Ferry", to = "Paper", by = 0.6f)
        verify(exactly = 1) { actions.drop(Line(listOf(ferry)), Slot.Pinned) }
    }

    @Test
    fun `a folder goes between folders and nowhere else`() {
        show()
        carry("News", to = "Weather", by = 1f)
        verify(exactly = 1) { actions.placeFolder("news", "food", below = true) }
        carry("Food", to = "News", by = -0.6f)
        verify(exactly = 1) { actions.placeFolder("food", "news", below = false) }
        verify(exactly = 0) { actions.drop(any(), any()) }
    }

    @Test
    fun `a pair is carried together`() {
        show()
        // The finger is on the lower half, so the middle of the pair is half a row above it.
        carry("Pier", to = "Weather")
        verify(exactly = 1) { actions.drop(Line(pair), Slot.Beside(weather, below = false)) }
    }

    @Test
    fun `a long press on a pair opens the menu of the half below the finger`() {
        show()
        node("Pier").performTouchInput { longClick() }
        node("Close").performClick()
        verify(exactly = 1) { actions.close(pair[1]) }
    }

    @Test
    fun `a tab can be sent to a folder from its menu`() {
        show()
        node("Ferry").performSemanticsAction(SemanticsActions.OnLongClick)
        node("Move to folder").performClick()
        node("New folder").performClick()
        verify(exactly = 1) { actions.addFolder("personal", ferry) }
    }

    @Test
    fun `a new name shows at once, and none is none`() {
        val names = mutableListOf<String>()
        compose.stage(Look(space.field, isDark = false)) { NameEditor("News", "News", { names += it }, {}) }
        node("News").performTextInput("Papers ")
        node("Papers ").performTextClearance()
        assertEquals(listOf("Papers", ""), names)
    }
}
