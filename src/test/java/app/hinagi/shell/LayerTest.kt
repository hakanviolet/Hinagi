/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.ui.platform.compositionContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Newer versions of Android give the outermost view of the window to the next activity, with all that is on it. */
@RunWith(RobolectricTestRunner::class)
class LayerTest {
    @Test
    fun `the next activity finds nothing in the window`() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).create()
        val activity = controller.get()
        activity.setContentView(View(activity))
        val decor = activity.window.decorView as ViewGroup
        val before = decor.childCount
        var frames = 0
        val layer = activity.addLayer({ frames++ }) { Text("Hinagi") }
        controller.start().resume().visible()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(layer.hasComposition)
        assertTrue(frames > 0)
        assertNull(decor.compositionContext)

        controller.pause().stop().destroy()
        assertEquals(before, decor.childCount)
        frames = 0
        decor.viewTreeObserver.dispatchOnPreDraw()
        assertEquals(0, frames)
    }

    @Test
    fun `the back key goes to the layer first in a window passed on`() {
        val activity = Robolectric.buildActivity(Successor::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals("layer", activity.closed)
    }

    /** Has its window on the screen from the beginning. */
    class Successor : ComponentActivity() {
        var closed: String? = null

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContentView(View(this))
            windowManager.addView(window.decorView, window.attributes)
            shadowOf(Looper.getMainLooper()).idle()
            check(window.decorView.isAttachedToWindow)
            addLayer({}) { BackHandler { closed = "layer" } }
            onBackPressedDispatcher.addCallback(this) { closed = "page" }
        }
    }
}
