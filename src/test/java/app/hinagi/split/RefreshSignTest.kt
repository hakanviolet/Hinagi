/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View.MeasureSpec
import androidx.activity.ComponentActivity
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.mockk
import mozilla.components.concept.engine.EngineSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class RefreshSignTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val views = mutableListOf<Surface>()
    private val panes = Panes(activity, null) { Surface(activity, views).also { views += it } }
    private val layout = SwipeRefreshLayout(activity).apply { addView(panes) }
    private val sign = layout.children.first { it !== panes }
    private val a = mockk<EngineSession>()
    private val b = mockk<EngineSession>()

    init {
        activity.setContentView(layout)
        RefreshSign(layout, panes)
        panes.render(a)
    }

    private fun layOut(width: Int, height: Int) {
        layout.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        layout.layout(0, 0, width, height)
        draw()
    }

    private fun draw() = layout.viewTreeObserver.dispatchOnPreDraw()

    private fun touch(action: Int, x: Int, y: Int) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x.toFloat(), y.toFloat(), 0)
        layout.dispatchTouchEvent(event)
        event.recycle()
        draw()
    }

    /** Pulls down by [distance] from the middle of the page of [session], and has a look after each step. */
    private fun pull(session: EngineSession, distance: Int, look: () -> Unit = {}) {
        val start = placeOf(session)
        touch(MotionEvent.ACTION_DOWN, start.centerX(), start.centerY())
        for (y in 0..distance step 5) {
            touch(MotionEvent.ACTION_MOVE, start.centerX(), start.centerY() + y)
            look()
        }
    }

    private fun placeOf(session: EngineSession): Rect {
        val view = views.first { it.session === session }
        return Rect(view.left, view.top, view.right, view.bottom)
    }

    /** What can be seen of the sign, null if that is nothing. */
    private fun seen(): Rect? {
        val seen = Rect(0, 0, sign.width, sign.height)
        sign.clipBounds?.let { if (!seen.intersect(it)) return null }
        seen.offset(sign.left + sign.translationX.toInt(), sign.top + sign.translationY.toInt())
        return seen.takeIf { sign.isVisible && sign.scaleX > 0 && it.intersect(0, 0, layout.width, layout.height) }
    }

    @Test
    fun `it is in the middle of a page that is alone`() {
        layOut(400, 800)

        pull(a, 200)

        assertEquals(200, seen()!!.centerX())
        assertNull(sign.clipBounds)
    }

    @Test
    fun `next to another page it is in the middle of the one that is pulled`() {
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))
        layOut(810, 400)
        pull(a, 200)
        assertEquals(placeOf(a).centerX(), seen()!!.centerX())

        layout.isRefreshing = false
        sign.isVisible = false
        pull(b, 200)
        assertEquals(placeOf(b).centerX(), seen()!!.centerX())
    }

    @Test
    fun `it follows when the pages are resized`() {
        panes.showNextTo(Neighbour(b, isFirst = true, share = 0.5f))
        layOut(810, 400)
        pull(a, 200)
        val before = seen()!!.centerX()

        panes.showNextTo(Neighbour(b, isFirst = true, share = 0.3f))
        layOut(810, 400)

        assertTrue(seen()!!.centerX() < before)
        assertEquals(placeOf(a).centerX(), seen()!!.centerX())
    }

    @Test
    fun `below another page it comes out from between them`() {
        panes.showNextTo(Neighbour(b, isFirst = true, share = 0.5f))
        layOut(400, 810)
        val page = placeOf(a)
        assertTrue(page.top > 0)
        val tops = mutableListOf<Int>()

        pull(a, 200) {
            seen()?.let {
                assertTrue("$it reaches into the other page", it.top >= page.top)
                assertEquals(page.centerX(), it.centerX())
                tops += it.bottom
            }
        }

        assertEquals("It should come out bit by bit", tops.sorted(), tops)
        assertTrue(tops.first() < page.top + sign.height)
        assertTrue(seen()!!.top > page.top)
        assertEquals(sign.height, seen()!!.height())
    }

    @Test
    fun `it goes away where it was when the other page is touched`() {
        panes.showNextTo(Neighbour(b, isFirst = false, share = 0.5f))
        layOut(400, 810)
        pull(a, 200)
        touch(MotionEvent.ACTION_UP, 200, 400)
        assertTrue(layout.isRefreshing)
        val place = seen()

        val other = placeOf(b)
        touch(MotionEvent.ACTION_DOWN, other.centerX(), other.centerY())
        touch(MotionEvent.ACTION_UP, other.centerX(), other.centerY())
        layOut(400, 810)
        assertEquals(place, seen())

        layout.isRefreshing = false
        sign.isVisible = false
        draw()
        pull(b, 200)
        assertTrue(seen()!!.top > other.top)
    }

    @Test
    fun `it is in the middle again when one page is left`() {
        panes.showNextTo(Neighbour(b, isFirst = true, share = 0.5f))
        layOut(400, 810)

        panes.showNextTo(null)
        layOut(400, 810)
        pull(a, 200)

        assertEquals(200, seen()!!.centerX())
        assertTrue(seen()!!.bottom < 200)
        assertNull(sign.clipBounds)
        assertFalse(panes.isSplit)
    }
}
