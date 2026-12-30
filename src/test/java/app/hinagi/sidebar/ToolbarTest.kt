/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.screens.stage
import app.hinagi.space.Space
import app.hinagi.ui.Look
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class ToolbarTest {
    @get:Rule val compose = createComposeRule()

    private val actions = mockk<SidebarActions>(relaxed = true)

    private fun show(isToolbarBelow: Boolean, isAtEnd: Boolean = false) {
        val space = Space("Personal", "SUN", Preset.DAWN.field, id = "personal")
        val tab = Entry("tab", null, "Ferries", "https://coast.example/ferry", isSelected = true)
        val model =
            SidebarModel(
                spaces = listOf(SpaceEntries(space, pinned = emptyList(), tabs = listOf(tab))),
                activeIndex = 0,
                essentials = listOf(Entry(null, "pin", "Music", "https://music.example", isEssential = true)),
                privateTabs = emptyList(),
                isPrivate = false,
                page = PageState("coast.example", "https://coast.example/ferry", true, true, false, null),
            )
        compose.stage(Look(space.field, isDark = false)) {
            Sidebar(model, actions, canUndo = false, isToolbarBelow = isToolbarBelow, isAtEnd = isAtEnd)
        }
    }

    private val tab
        get() = compose.onNodeWithText("Ferries").getBoundsInRoot()

    private val essential
        get() = compose.onNodeWithContentDescription("Music").getBoundsInRoot()

    private val address
        get() = compose.onNodeWithText("coast.example").getBoundsInRoot()

    private val hide
        get() = compose.onNodeWithContentDescription("Hide the sidebar").getBoundsInRoot()

    @Test
    fun `the toolbar and Essentials are above the tabs`() {
        show(isToolbarBelow = false)
        assertTrue(hide.bottom <= address.top)
        assertTrue(address.bottom <= essential.top)
        assertTrue(essential.bottom <= tab.top)
    }

    @Test
    fun `the toolbar and Essentials are between the tabs and the Spaces when they are wanted there`() {
        show(isToolbarBelow = true)
        val spaces = compose.onNodeWithContentDescription("New Space").getBoundsInRoot()
        assertTrue(tab.bottom <= essential.top)
        assertTrue(essential.bottom <= hide.top)
        assertTrue(hide.bottom <= address.top)
        assertTrue(address.bottom <= spaces.top)
        compose.onNodeWithText("coast.example").performClick()
        verify(exactly = 1) { actions.editAddress() }
    }

    @Test
    fun `the button that hides the sidebar is in the outer corner`() {
        show(isToolbarBelow = true, isAtEnd = true)
        val reload = compose.onNodeWithContentDescription("Refresh").getBoundsInRoot()
        assertTrue(reload.right < hide.left)
    }
}
