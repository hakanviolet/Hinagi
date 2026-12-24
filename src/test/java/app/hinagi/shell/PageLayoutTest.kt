/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.makeMeasureSpec
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PageLayoutTest {
    @Test
    fun `a page that was a card before fills the screen`() {
        val screen = FrameLayout(RuntimeEnvironment.getApplication())
        val page = View(screen.context)
        screen.addView(
            page,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
                marginStart = 9
                marginEnd = 9
                bottomMargin = 40
            },
        )
        screen.layOut()
        assertEquals(582 to 960, page.width to page.height)

        spread(page)
        screen.layOut()
        assertEquals(600 to 1000, page.width to page.height)
    }

    private fun View.layOut() {
        measure(makeMeasureSpec(600, EXACTLY), makeMeasureSpec(1000, EXACTLY))
        layout(0, 0, 600, 1000)
    }
}
