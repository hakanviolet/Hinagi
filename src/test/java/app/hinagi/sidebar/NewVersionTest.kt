/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class NewVersionTest {
    @get:Rule val compose = createComposeRule()

    private val actions = mockk<SidebarActions>(relaxed = true)
    private var version by mutableStateOf<String?>("0.2.0")

    private fun show() {
        val space = Space("Personal", "SUN", Preset.DAWN.field, id = "personal")
        val model =
            SidebarModel(
                spaces = listOf(SpaceEntries(space, pinned = emptyList(), tabs = emptyList())),
                activeIndex = 0,
                essentials = emptyList(),
                privateTabs = emptyList(),
                isPrivate = false,
                page = null,
            )
        compose.stage(Look(space.field, isDark = false)) {
            Sidebar(model, actions, canUndo = false, newVersion = version)
        }
    }

    @Test
    fun `a tap leads to the new version`() {
        show()
        compose.onNodeWithText("Hinagi 0.2.0 is out").performClick()
        verify(exactly = 1) { actions.showNewVersion() }
        verify(exactly = 0) { actions.dismissNewVersion() }
    }

    @Test
    fun `it can be sent away`() {
        show()
        compose.onNodeWithContentDescription("Not this version").performClick()
        verify(exactly = 1) { actions.dismissNewVersion() }
        verify(exactly = 0) { actions.showNewVersion() }
        version = null
        compose.waitForIdle()
        compose.onNodeWithText("Hinagi 0.2.0 is out").assertDoesNotExist()
    }
}
