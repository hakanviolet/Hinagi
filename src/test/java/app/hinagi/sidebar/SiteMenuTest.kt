/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.editor.SpaceEditor
import app.hinagi.screens.stage
import app.hinagi.space.Space
import app.hinagi.ui.Look
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Where a site is tied to a Space, and where it is let go. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class SiteMenuTest {
    @get:Rule val compose = createComposeRule()

    private val actions = mockk<SidebarActions>(relaxed = true)
    private val space = Space("Work", "WORK", Preset.TIDE.field, id = "work")

    private fun show(isSiteAtHome: Boolean?): Entry {
        val entry = Entry("a", null, "Ferry", "https://ferry.example", isSiteAtHome = isSiteAtHome)
        compose.stage(Look(space.field, isDark = false)) {
            EntryMenu(entry, isOpen = true, {}, listOf(space), isPrivate = false, actions, spaceId = "work")
        }
        return entry
    }

    @Test
    fun `the menu of a tab ties its site to the Space`() {
        val entry = show(isSiteAtHome = false)
        compose.onNodeWithText("Always open this site here").performScrollTo().performClick()

        verify(exactly = 1) { actions.openSiteIn("work", entry) }
    }

    @Test
    fun `it lets go of one that is tied already`() {
        val entry = show(isSiteAtHome = true)
        compose.onNodeWithText("Stop always opening it here").performScrollTo().performClick()

        verify(exactly = 1) { actions.openSiteIn(null, entry) }
    }

    @Test
    fun `it says nothing about sites where there is no choice`() {
        show(isSiteAtHome = null)

        compose.onNodeWithText("Always open this site here").assertDoesNotExist()
    }

    @Test
    fun `the editor lists the sites of the Space and lets go of them`() {
        val released = mutableListOf<String>()
        compose.stage(Look(space.field, isDark = false)) {
            SpaceEditor(space, {}, {}, sites = listOf("ferry.example", "pier.example"), onReleaseSite = { released += it })
        }
        compose.onNodeWithText("ferry.example").performScrollTo()
        compose.onNodeWithContentDescription("Remove pier.example").performScrollTo().performClick()

        assertEquals(listOf("pier.example"), released)
    }
}
