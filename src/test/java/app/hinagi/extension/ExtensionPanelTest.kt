/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.extension

import android.os.Looper
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.frame.pixels
import app.hinagi.split.Surface
import com.google.android.material.R as materialR
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.Duration
import mozilla.components.concept.engine.EngineSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer

@RunWith(AndroidJUnit4::class)
class ExtensionPanelTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    private fun pixels(size: Dp) = activity.pixels(size)

    private fun pass(milliseconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(milliseconds))

    /** A panel for the extension [id] in a window that has [room] for it. */
    private inner class Panel(id: String, room: Dp = 1000.dp) {
        private val page = Surface(activity, emptyList())
        private val session = mockk<EngineSession>(relaxed = true)
        val view = ExtensionPanel(activity, id, page)

        val height
            get() = view.height

        val pageHeight
            get() = page.height

        init {
            val window = FrameLayout(activity).apply { addView(view, WIDTH, FrameLayout.LayoutParams.WRAP_CONTENT) }
            activity.setContentView(window, FrameLayout.LayoutParams(WIDTH, pixels(room)))
            view.render(session)
        }

        fun isDrawn() {
            val observer = slot<EngineSession.Observer>()
            verify { session.register(capture(observer), view) }
            observer.captured.onFirstContentfulPaint()
        }

        fun needs(height: Dp) {
            view.onMeasured(pixels(height))
            pass(1000)
        }
    }

    @Test
    fun `The card grows and shrinks with what is on the page, and the page does not notice`() {
        val panel = Panel("a")
        pass(1000)
        val room = panel.pageHeight
        assertTrue(panel.height in 1..<room)

        for (height in listOf(420.dp, 130.dp, 500.dp)) {
            panel.needs(height)
            assertEquals(pixels(height), panel.height)
            assertEquals(room, panel.pageHeight)
        }
    }

    @Test
    fun `The card does not jump`() {
        // Otherwise there is no time between the frames.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val panel = Panel("b")
        pass(1000)
        val heights = mutableListOf(panel.height)

        panel.view.onMeasured(pixels(500.dp))
        repeat(20) {
            pass(16)
            heights += panel.height
        }

        assertEquals(pixels(500.dp), heights.last())
        assertEquals(heights.sorted(), heights)
        assertTrue("$heights", heights.distinct().size > 5)
    }

    @Test
    fun `A long page can be scrolled to its end`() {
        val panel = Panel("c")
        panel.needs(3000.dp)
        assertEquals(panel.pageHeight, panel.height)
    }

    @Test
    fun `All of the page is there if nobody knows how much it needs`() {
        val panel = Panel("d")
        pass(10_000)
        assertTrue("There is nothing on it yet", panel.height < panel.pageHeight)

        panel.isDrawn()
        pass(10_000)
        assertEquals(panel.pageHeight, panel.height)
    }

    @Test
    fun `The card opens the way it was left`() {
        Panel("e").needs(333.dp)

        val again = Panel("e")
        pass(20)

        assertEquals(pixels(333.dp), again.height)
    }

    @Test
    fun `Something of the page behind stays in view where there is room for it`() {
        fun roomIn(window: Dp) = Panel("f", window).also { pass(20) }.pageHeight

        assertEquals(pixels(640.dp), roomIn(1000.dp))
        assertEquals(pixels(544.dp), roomIn(600.dp))
        assertEquals(pixels(400.dp), roomIn(420.dp))
        // A phone on its side, or one with its keyboard open.
        assertEquals(pixels(330.dp), roomIn(330.dp))
    }

    private fun widthOfDialog() =
        BottomSheetDialog(activity, materialR.style.Theme_Material3_Light_BottomSheetDialog)
            .apply { holdPanel() }
            .behavior
            .maxWidth

    @Test
    @Config(qualifiers = "w1205dp-h684dp-land-hdpi")
    fun `The card is no wider than a phone on a tablet`() = assertEquals(pixels(420.dp), widthOfDialog())

    @Test
    @Config(qualifiers = "w448dp-h998dp-xxhdpi")
    fun `The card is as wide as any other on a phone`() = assertEquals(pixels(448.dp), widthOfDialog())

    private companion object {
        const val WIDTH = 600
    }
}
