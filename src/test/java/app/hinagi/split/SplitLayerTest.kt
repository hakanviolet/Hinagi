/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.ui.Look
import app.hinagi.ui.HinagiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SplitLayerTest {
    @get:Rule val compose = createComposeRule()

    private val shares = mutableListOf<Float>()
    private val taps = mutableListOf<Offset>()
    private var swaps = 0
    private var ends = 0
    private val handle = compose.onNodeWithContentDescription("Split view options")

    private fun show(front: IntRect, side: IntRect) =
        compose.setContent {
            HinagiTheme(Look.Private) {
                SplitLayer(front, side, { shares += it }, { taps += it }, { swaps++ }, { ends++ })
            }
        }

    private fun drag(by: Offset) =
        handle.performTouchInput {
            down(center)
            repeat(10) { moveBy(by / 10f) }
            up()
        }

    @Test
    fun `dragging the handle down makes the upper page larger, whichever is in use`() {
        show(front = IntRect(0, 205, 300, 400), side = IntRect(0, 0, 300, 195))

        drag(Offset(0f, 80f))

        assertTrue("$shares", shares.single() in 0.55f..0.72f)
    }

    @Test
    fun `next to each other pages are resized sideways`() {
        show(front = IntRect(0, 0, 145, 300), side = IntRect(155, 0, 300, 300))

        drag(Offset(-60f, 0f))

        assertTrue("$shares", shares.single() in 0.28f..0.45f)
    }

    @Test
    fun `about half is half`() {
        show(front = IntRect(0, 0, 300, 215), side = IntRect(0, 225, 300, 400))

        drag(Offset(0f, -36f))

        assertEquals(listOf(0.5f), shares)
    }

    @Test
    fun `the handle has a menu`() {
        show(front = IntRect(0, 0, 300, 195), side = IntRect(0, 205, 300, 400))

        handle.performClick()
        compose.onNodeWithText("Swap pages").performClick()
        handle.performClick()
        compose.onNodeWithText("Close split view").performClick()

        assertEquals(1, swaps)
        assertEquals(1, ends)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `a tap next to the handle is for the page`() {
        show(front = IntRect(0, 0, 145, 300), side = IntRect(155, 0, 300, 300))

        compose.onRoot().performTouchInput { click(Offset(130f, 140f)) }
        compose.onRoot().performTouchInput { click(Offset(170f, 160f)) }

        assertEquals(listOf(Offset(130f, 140f), Offset(170f, 160f)), taps)
        compose.onNodeWithText("Swap pages").assertDoesNotExist()
    }

    @Test
    fun `the handle can be taken hold of on the edge of a page`() {
        show(front = IntRect(0, 0, 145, 300), side = IntRect(155, 0, 300, 300))

        compose.onRoot().performTouchInput {
            down(Offset(130f, 150f))
            repeat(10) { moveBy(Offset(-6f, 0f)) }
            up()
        }

        assertTrue("$shares", shares.single() in 0.28f..0.45f)
        assertTrue(taps.isEmpty())
    }

    @Test
    fun `the inactive page shows its origin`() {
        compose.setContent {
            HinagiTheme(Look.Private) {
                SplitLayer(
                    front = IntRect(0, 0, 300, 195),
                    side = IntRect(0, 205, 300, 400),
                    onResize = {},
                    onTapPage = {},
                    onSwap = {},
                    onEnd = {},
                    sideUrl = "https://other.example/there",
                    isSideSecure = true,
                )
            }
        }

        compose.onNodeWithText("other.example").assertExists()
        compose.onNodeWithContentDescription("Secure connection").assertExists()
    }
}
