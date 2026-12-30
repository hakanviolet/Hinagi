/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
class MediaCardTest {
    @get:Rule val compose = createComposeRule()

    private val actions = mockk<SidebarActions>(relaxed = true)
    private val entry = Entry("radio", null, "Radio", "https://radio.example", isPlaying = true)

    private fun show(media: Media?, tabs: List<Entry> = emptyList()) {
        val space = Space("Personal", "SUN", Preset.DAWN.field, id = "personal")
        val model =
            SidebarModel(
                spaces = listOf(SpaceEntries(space, pinned = emptyList(), tabs = tabs)),
                activeIndex = 0,
                essentials = emptyList(),
                privateTabs = emptyList(),
                isPrivate = false,
                page = null,
                media = media,
            )
        compose.stage(Look(space.field, isDark = false)) { Sidebar(model, actions, canUndo = false) }
    }

    private fun press(label: String) = compose.onNodeWithContentDescription(label).performClick()

    @Test
    fun `every button does what it says`() {
        show(Media(entry, "Night song", "The Lanterns", hasPrevious = true, hasNext = true))
        press("Pause")
        press("Previous track")
        press("Next track")
        press("Mute")
        press("Stop playing")
        compose.onNodeWithText("Night song").performClick()

        verify(exactly = 1) {
            actions.togglePlaying(entry)
            actions.playPrevious(entry)
            actions.playNext(entry)
            actions.toggleMute(entry)
            actions.stopPlaying(entry)
            actions.open(entry)
        }
    }

    @Test
    fun `there are no buttons for what cannot be done`() {
        show(Media(entry.copy(isPlaying = false), "Night song", "The Lanterns"))

        compose.onAllNodesWithContentDescription("Play").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Previous track").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Next track").assertCountEquals(0)
    }

    @Test
    fun `the speaker in a row mutes the tab without opening it`() {
        val muted = Entry("video", null, "Video", "https://video.example", isMuted = true)
        show(media = null, tabs = listOf(entry, muted, Entry("quiet", null, "Quiet", "https://quiet.example")))
        press("Mute")
        press("Unmute")

        verify(exactly = 1) {
            actions.toggleMute(entry)
            actions.toggleMute(muted)
        }
        verify(exactly = 0) { actions.open(any()) }
    }
}
