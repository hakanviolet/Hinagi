/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.editor.FeedEditor
import app.hinagi.editor.NameEditor
import app.hinagi.feed.Finding
import app.hinagi.feed.Issue
import app.hinagi.feed.Story
import app.hinagi.screens.stage
import app.hinagi.space.Feed
import app.hinagi.space.Folder
import app.hinagi.space.Space
import app.hinagi.ui.Look
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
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

    private val feed = Feed("https://harbour.example/feed")
    private val harbour = Folder("Harbour", "personal", id = "harbour", feed = feed)
    private val pierOpens = Story("7", "https://harbour.example/pier", "New pier opens")
    private val fishIsBack = Story("8", "https://harbour.example/fish", "The fish is back")

    private fun show(
        pinned: List<Entry> = listOf(weather),
        folders: List<Folder> = listOf(news, food),
        stories: List<StoryEntry> = listOf(StoryEntry(pierOpens), StoryEntry(fishIsBack, isOpened = true)),
    ) {
        val inside = mapOf(news to listOf(paper), food to listOf(soup))
        val entries =
            SpaceEntries(
                space,
                pinned,
                listOf(ferry) + pair,
                folders.map {
                    if (it.feed == null) FolderEntries(it, inside.getValue(it)) else FolderEntries(it, emptyList(), stories)
                },
            )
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

    @Test
    fun `a tap on a story opens it, and a long press shows it in Peek`() {
        show(folders = listOf(harbour))
        compose.onNodeWithContentDescription("1 new").assertExists()
        node("New pier opens").performClick()
        verify(exactly = 1) { actions.openStory("harbour", pierOpens) }
        node("The fish is back").performTouchInput { longClick() }
        verify(exactly = 1) { actions.peekAtStory("harbour", fishIsBack) }
    }

    @Test
    fun `a closed live folder shows no stories, and an empty one says so`() {
        show(folders = listOf(harbour.copy(isOpen = false), harbour.copy(id = "quiet")), stories = emptyList())
        node("Nothing new").assertIsDisplayed()
        node("New pier opens").assertDoesNotExist()
    }

    @Test
    fun `nothing can be dropped into a live folder`() {
        show(folders = listOf(news, harbour))
        carry("Ferry", to = "New pier opens")
        carry("Ferry", to = "Harbour")
        verify(exactly = 0) { actions.drop(any(), match { it is Slot.Inside && it.folderId == "harbour" }) }
        node("Ferry").performSemanticsAction(SemanticsActions.OnLongClick)
        node("Move to folder").performClick()
        // Only the row itself, and none in the menu.
        node("Harbour").assertExists()
        compose.onAllNodesWithText("News").assertCountEquals(2)
    }

    @Test
    fun `a live folder can be moved, and others go below its last story`() {
        show(folders = listOf(news, harbour))
        carry("News", to = "The fish is back", by = 0.6f)
        verify(exactly = 1) { actions.placeFolder("news", "harbour", below = true) }
        carry("Harbour", to = "News", by = -0.6f)
        verify(exactly = 1) { actions.placeFolder("harbour", "news", below = false) }
    }

    @Test
    fun `the menu of a live folder changes what it shows`() {
        show(folders = listOf(harbour))
        fun choose(vararg rows: String) {
            node("Harbour").performTouchInput { longClick() }
            rows.forEach { node(it).performClick() }
        }
        choose("Newest 5", "Newest 10")
        verify(exactly = 1) { actions.setFeed("harbour", feed.copy(count = 10)) }
        choose("Keep what I opened")
        verify(exactly = 1) { actions.setFeed("harbour", feed.copy(keepsOpened = true)) }
        choose("Refresh now")
        verify(exactly = 1) { actions.refreshFolder("harbour") }
        choose("Remove live folder")
        verify(exactly = 1) { actions.removeFolder("harbour") }
    }

    @Test
    fun `the address of a live folder can be corrected until there is a feed`() {
        val found = Finding.Found("https://harbour.example/feed", Issue("Harbour", emptyList()))
        val answers = listOf("harbor", "harbour.example").associateWith { CompletableDeferred<Finding>() }
        answers.getValue("harbour.example").complete(found)
        val result = mutableListOf<Finding>()
        compose.stage(Look(space.field, isDark = false)) {
            Column { FeedEditor({ answers.getValue(it).await() }, { result += it }) }
        }
        val field = compose.onNodeWithContentDescription("Site, feed or GitHub repository")
        node("Add").performClick()
        node("Looking for a feed…").assertDoesNotExist()
        field.performTextInput("harbor")
        node("Add").performClick()
        node("Looking for a feed…").assertIsDisplayed()
        answers.getValue("harbor").complete(Finding.Nothing)
        node("There is no feed at this address.").assertIsDisplayed()
        field.performTextClearance()
        node("There is no feed at this address.").assertDoesNotExist()
        field.performTextInput("harbour.example")
        node("Add").performClick()
        compose.runOnIdle { assertEquals(listOf<Finding>(found), result) }
    }
}
