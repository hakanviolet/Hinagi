/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.space.Space
import app.hinagi.space.Symbol
import app.hinagi.ui.HinagiTheme
import app.hinagi.ui.Look
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Every step of a finger on a slider goes out as a new Space, and comes back a little later. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w412dp-h892dp-port-xhdpi")
class SpaceEditorTest {
    @get:Rule val compose = createComposeRule()

    private var space by mutableStateOf(Space("Kişisel", Symbol.SUN.name, Preset.DAWN.field.copy(depth = 0.9f)))
    private var latest = space
    private val slider =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))[0]

    private fun dragToMiddle(movesPerFrame: Int = 1, answer: () -> Unit) {
        compose.setContent {
            HinagiTheme(Look(space.field, isDark = false)) { SpaceEditor(space, { latest = it }, {}) }
        }
        slider.performTouchInput { down(Offset(width * 0.9f, centerY)) }
        repeat(20 / movesPerFrame) {
            slider.performTouchInput { repeat(movesPerFrame) { moveBy(Offset(-width * 0.02f, 0f)) } }
            answer()
            compose.waitForIdle()
        }
        slider.performTouchInput { up() }
        space = latest
        compose.waitForIdle()
    }

    @Test
    fun `a slider follows the finger all the way`() {
        dragToMiddle { space = latest }

        assertEquals(0.5f, space.field.depth, 0.06f)
    }

    @Test
    fun `late answers do not hold a slider back`() {
        val sent = ArrayDeque(listOf(space, space, space))
        dragToMiddle {
            sent += latest
            space = sent.removeFirst()
        }

        assertEquals(0.5f, space.field.depth, 0.06f)
    }

    @Test
    fun `a slow phone does not hold a slider back`() {
        dragToMiddle(movesPerFrame = 5) { space = latest }

        assertEquals(0.5f, space.field.depth, 0.06f)
    }

    @Test
    fun `nor do late answers on a slow phone`() {
        val sent = ArrayDeque(listOf(space))
        dragToMiddle(movesPerFrame = 5) {
            sent += latest
            space = sent.removeFirst()
        }

        assertEquals(0.5f, space.field.depth, 0.06f)
    }
}
