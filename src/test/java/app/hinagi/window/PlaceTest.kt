/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaceTest {
    private val screen = Rect(0, 0, 1200, 800)

    private fun next(left: Int, top: Int, right: Int, bottom: Int) =
        placeNextTo(Rect(left, top, right, bottom), screen, step = 30)

    @Test
    fun `beside the window if there is room`() {
        assertEquals(Rect(500, 40, 900, 740), next(100, 40, 500, 740))
        assertEquals(Rect(300, 40, 700, 740), next(700, 40, 1100, 740))
    }

    @Test
    fun `over it otherwise, but not exactly`() {
        assertEquals(Rect(130, 70, 1030, 770), next(100, 40, 1000, 740))
        // Never beyond the edges.
        assertEquals(Rect(0, 90, 900, 790), next(290, 90, 1190, 790))
    }

    @Test
    fun `split screen has its own places`() {
        assertNull(next(0, 0, 600, 800))
        assertNull(next(0, 0, 1200, 400))
        assertNull(next(0, 0, 1200, 800))
    }
}
