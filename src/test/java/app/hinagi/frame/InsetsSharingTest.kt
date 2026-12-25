/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.browser.engine.gecko.InsetsSharingGeckoView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class InsetsSharingTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val window = FrameLayout(activity).also(activity::setContentView)

    private inner class Page {
        var news = 0
        val view =
            InsetsSharingGeckoView(activity).apply {
                addWindowInsetsListener("test") { _, insets -> insets.also { news++ } }
            }
    }

    private fun changeInsets() {
        ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, WindowInsetsCompat.CONSUMED)
    }

    @Test
    fun `Every page on screen hears of the keyboard, no matter which ones come and go`() {
        val page = Page()
        val panel = Page()
        window.addView(page.view)
        changeInsets()
        assertEquals(1 to 0, page.news to panel.news)

        window.addView(panel.view)
        changeInsets()
        assertEquals(2 to 1, page.news to panel.news)

        window.removeView(panel.view)
        changeInsets()
        assertEquals(3 to 1, page.news to panel.news)
    }
}
