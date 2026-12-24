/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec
import androidx.core.view.OnApplyWindowInsetsListener as InsetsListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import kotlinx.coroutines.flow.emptyFlow
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.engine.selection.SelectionActionDelegate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PanesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val views = mutableListOf<Surface>()
    private val panes = Panes(context, null) { Surface(context).also { views += it } }
    private val a = mockk<EngineSession>()
    private val b = mockk<EngineSession>()
    private val c = mockk<EngineSession>()
    private var reached = 0

    init {
        panes.onReach = { reached++ }
    }

    private fun layOut(width: Int = 400, height: Int = 810) {
        panes.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        panes.layout(0, 0, width, height)
    }

    /** Which pages are on screen, from the top or the start on. */
    private fun shown() =
        (0 until panes.childCount)
            .map { panes.getChildAt(it) as Surface }
            .sortedBy { it.left + it.top }
            .map { it.session }

    private fun touch(x: Float, y: Float) {
        val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0)
        panes.dispatchTouchEvent(event)
        event.recycle()
    }

    @Test
    fun `a single page has all of the room`() {
        panes.render(a)
        layOut()

        assertEquals(listOf(a), shown())
        assertEquals(810, views.single().height)
        assertFalse(panes.isSplit)
    }

    @Test
    fun `two pages share the room`() {
        panes.render(a)
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))
        layOut()

        assertEquals(listOf(a, b), shown())
        assertEquals(views[0].height, views[1].height)
        assertTrue(views[1].top > views[0].bottom)

        layOut(width = 810, height = 400)

        assertEquals(views[0].width, views[1].width)
        assertTrue(views[1].left > views[0].right)
    }

    @Test
    fun `neither page moves to another surface when the other one is selected`() {
        panes.render(a)
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))

        panes.render(b)
        panes.showNextTo(Neighbour(a, isFirst = true, share = 0.5f))
        layOut()
        assertEquals(listOf(a, b), shown())

        // The same the other way around: the neighbour is reported before the selected tab is.
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))
        panes.render(a)
        layOut()
        assertEquals(listOf(a, b), shown())

        assertEquals(listOf(1, 1), views.map { it.moves })
    }

    @Test
    fun `a touch selects the page below it`() {
        panes.render(a)
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))
        layOut()

        touch(200f, 100f)
        assertEquals(0, reached)

        touch(200f, 700f)
        assertEquals(1, reached)

        // From here on it is the page in use.
        touch(200f, 700f)
        assertEquals(1, reached)
        panes.render(b)
        panes.showNextTo(Neighbour(a, isFirst = true, share = 0.5f))
        layOut()
        assertEquals(listOf(a, b), shown())
    }

    @Test
    fun `an unrelated tab gets the room for itself`() {
        panes.render(a)
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))

        panes.render(c)
        panes.showNextTo(null)
        layOut()
        assertEquals(listOf(c), shown())

        // Back to the second one of the two.
        panes.render(b)
        panes.showNextTo(Neighbour(a, isFirst = true, share = 0.5f))
        layOut()
        assertEquals(listOf(a, b), shown())
    }

    @Test
    fun `a page that is not there yet gets its place at once`() {
        panes.render(a)
        panes.showNextTo(Neighbour(null, isFirst = true, share = 0.4f))
        layOut()
        assertEquals(listOf(null, a), shown())
        assertEquals(320, panes.getChildAt(1).height)

        panes.showNextTo(Neighbour(b, isFirst = true, share = 0.4f))
        layOut()
        assertEquals(listOf(b, a), shown())
    }

    @Test
    fun `a tab without a page can be selected before it has one`() {
        panes.render(a)
        panes.showNextTo(Neighbour(null, isFirst = false, share = 0.5f))
        panes.showNextTo(Neighbour(a, isFirst = true, share = 0.5f))

        panes.render(b)
        layOut()

        assertEquals(listOf(a, b), shown())
    }

    @Test
    fun `everything is let go and comes back`() {
        panes.render(a)
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))

        panes.release()
        layOut()
        assertEquals(listOf(null, null), shown())

        panes.render(a)
        layOut()
        assertEquals(listOf(a, b), shown())
    }

    @Test
    fun `a video may have all of the screen`() {
        var places: Pair<Rect, Rect?>? = null
        panes.onArrange = { front, side -> places = Rect(front) to side }
        panes.render(b)
        panes.showNextTo(Neighbour(a, isFirst = true, share = 0.5f))

        panes.isAlone = true
        layOut()
        assertEquals(Rect(0, 0, 400, 810), places?.first)
        assertNull(places?.second)
        assertEquals(View.INVISIBLE, views[1].visibility)

        panes.isAlone = false
        layOut()
        assertEquals(View.VISIBLE, views[1].visibility)
        val (front, side) = places!!
        assertTrue(side!!.top < front.top)
    }

    /** Like Gecko's views, this one insists that a page is shown in one place at a time. */
    private inner class Surface(context: Context) : View(context), EngineView {
        var session: EngineSession? = null
        var moves = 0

        override fun render(session: EngineSession) {
            if (session === this.session) return
            check(views.none { it.session === session }) { "Display already acquired" }
            this.session = session
            moves++
        }

        override fun release() {
            session = null
        }

        override val verticalScrollPosition = emptyFlow<Float>()
        override val verticalScrollDelta = emptyFlow<Float>()
        override var selectionActionDelegate: SelectionActionDelegate? = null

        override fun captureThumbnail(onFinish: (Bitmap?) -> Unit) = Unit

        override fun setVerticalClipping(clippingHeight: Int) = Unit

        override fun setDynamicToolbarMaxHeight(height: Int) = Unit

        override fun setActivityContext(context: Context?) = Unit

        override fun addWindowInsetsListener(key: String, listener: InsetsListener?) = Unit

        override fun removeWindowInsetsListener(key: String) = Unit
    }
}
