/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.archive

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.screens.stage
import app.hinagi.space.ArchivedTab
import app.hinagi.space.Space
import app.hinagi.ui.FloatingPanel
import app.hinagi.ui.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class ArchivePanelTest {
    @get:Rule val compose = createComposeRule()

    private val space = Space("Personal", "SUN", Preset.DAWN.field, id = "personal")
    private val soup = ArchivedTab("https://www.kitchen.example/soup", "Lentil soup", space.id, seenAt = 0)
    private val pier = ArchivedTab("https://harbour.example/pier", "The old pier", space.id, seenAt = 0)
    private var tabs by mutableStateOf(listOf(soup, pier))
    private var after by mutableStateOf(0)
    private val opened = mutableListOf<ArchivedTab>()

    private fun show() =
        compose.stage(Look(space.field, isDark = false)) {
            FloatingPanel(PaddingValues(), {}) {
                ArchivePanel(
                    tabs = tabs,
                    spaces = listOf(space),
                    after = after,
                    onChoose = { after = it },
                    onOpen = { opened += it },
                    onRemove = { tabs = tabs - it },
                    onClear = { tabs = emptyList() },
                    onDone = {},
                    now = 3 * 24 * 3_600_000L,
                )
            }
        }

    @Test
    fun `a tab says where it leads and when it was seen, and a tap opens it`() {
        show()
        compose.onNodeWithText("kitchen.example · 3 days ago").assertExists()
        compose.onNodeWithText("Lentil soup").performClick()

        assertEquals(listOf(soup), opened)
    }

    @Test
    fun `a time can be chosen`() {
        show()
        compose.onNodeWithText("Off").assertIsSelected()
        compose.onNodeWithText("12 hours").performClick()

        assertEquals(12, after)
        compose.onNodeWithText("12 hours").assertIsSelected()
        compose.onNodeWithText("Off").assertIsNotSelected()
        compose.onNodeWithText("7 days").performClick()
        assertEquals(168, after)
    }

    @Test
    fun `one tab can be removed without opening it`() {
        show()
        compose.onNodeWithContentDescription("Remove Lentil soup from the archive").performClick()

        assertEquals(listOf(pier), tabs)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `emptying the archive takes a second tap`() {
        show()
        compose.onNodeWithText("Clear").performClick()
        assertEquals(2, tabs.size)
        compose.onNodeWithText("Delete all archived tabs").performClick()

        compose.onNodeWithText("Nothing in the archive").assertExists()
        compose.onNodeWithText("Clear").assertDoesNotExist()
    }
}
