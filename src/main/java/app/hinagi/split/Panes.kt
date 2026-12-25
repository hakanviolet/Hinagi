/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.OnApplyWindowInsetsListener as InsetsListener
import app.hinagi.ui.Sizes
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.engine.selection.SelectionActionDelegate

/**
 * The page next to the one of the selected tab.
 *
 * @param session Null as long as the page is not there yet.
 * @param isFirst Whether it comes before the selected tab: above it, or at the start of a wide window.
 * @param share How much of the room goes to whatever comes first.
 */
data class Neighbour(val session: EngineSession?, val isFirst: Boolean, val share: Float)

/**
 * Shows the selected tab and, while the window is split, another one next to it.
 *
 * To the rest of the browser this is an ordinary [EngineView] with the selected tab in it. When the other tab is
 * selected the panes change roles, so that neither page has to move to another surface.
 */
@SuppressLint("ViewConstructor")
@OptIn(ExperimentalCoroutinesApi::class)
class Panes(context: Context, attrs: AttributeSet?, private val createView: () -> EngineView) :
    ViewGroup(context, attrs), EngineView {
    private val gap = (Sizes.splitGap.value * resources.displayMetrics.density).roundToInt()
    private var activityContext: Context? = null

    override var selectionActionDelegate: SelectionActionDelegate? = null
        set(value) {
            field = value
            panes.forEach { it.view.selectionActionDelegate = value }
        }

    /** The pane with the selected tab. */
    private var front = Pane()
    private var side: Pane? = null
    private var isFrontFirst = true
    private var neighbour: Neighbour? = null
    private val frontView = MutableStateFlow(front.view)

    private val panes
        get() = listOfNotNull(front, side)

    /** Called when the page next to the selected tab is touched. */
    var onReach: () -> Unit = {}

    /** Called with the places of the selected tab and of the other page, if that can be seen. */
    var onArrange: (front: Rect, side: Rect?) -> Unit = { _, _ -> }

    val isSplit: Boolean
        get() = side != null

    /** Where the selected tab is. This stays up to date for as long as its pane exists. */
    val frontPlace: Rect
        get() = front.bounds

    /** Whether the selected tab has all of the room for the moment, for a video perhaps. */
    var isAlone = false
        set(value) {
            if (field == value) return
            field = value
            side?.view?.asView()?.visibility = if (value) INVISIBLE else visibility
            requestLayout()
        }

    init {
        // The layout for pulling to refresh only asks its direct child.
        isNestedScrollingEnabled = true
    }

    /** Shows [neighbour] next to the selected tab, or gives the selected tab all of the room if it is null. */
    fun showNextTo(neighbour: Neighbour?) {
        this.neighbour = neighbour
        settle()
    }

    override fun render(session: EngineSession) {
        if (side?.session === session) changeRoles()
        front.show(session)
        settle()
    }

    /** The selected tab and its neighbour are reported separately, in any order. This makes the two fit together. */
    private fun settle() {
        val neighbour = neighbour
        if (neighbour == null) {
            side?.remove()
            side = null
            isFrontFirst = true
        } else {
            // This page is still the selected one here. The one to replace it is on its way.
            if (neighbour.session != null && neighbour.session === front.session) return
            val pane = side ?: Pane().also { side = it }
            if (pane.session !== neighbour.session) pane.show(neighbour.session)
            isFrontFirst = !neighbour.isFirst
        }
        requestLayout()
    }

    private fun changeRoles() {
        val next = side ?: return
        side = front
        front = next
        isFrontFirst = !isFrontFirst
        frontView.value = next.view
        requestLayout()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val isOnSide = !isAlone && side?.bounds?.contains(event.x.toInt(), event.y.toInt()) == true
        if (isOnSide && event.actionMasked == MotionEvent.ACTION_DOWN) {
            changeRoles()
            onReach()
        }
        return super.dispatchTouchEvent(event)
    }

    /** Taps the page that is at this place. This is for taps that hit something above the pages. */
    fun tap(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val (left, top) = IntArray(2).also(::getLocationOnScreen)
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            // Gecko learns from every touch where on the screen the page is.
            val event = MotionEvent.obtain(now, now, action, left + x, top + y, 0)
            event.offsetLocation(-left.toFloat(), -top.toFloat())
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            dispatchTouchEvent(event)
            event.recycle()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(getDefaultSize(0, widthMeasureSpec), getDefaultSize(0, heightMeasureSpec))
        divide(measuredWidth, measuredHeight)
        for (pane in panes) {
            pane.view
                .asView()
                .measure(
                    MeasureSpec.makeMeasureSpec(pane.bounds.width(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(pane.bounds.height(), MeasureSpec.EXACTLY),
                )
        }
    }

    private fun divide(width: Int, height: Int) {
        val side = side
        val share = neighbour?.share
        if (side == null || share == null || isAlone) {
            front.bounds.set(0, 0, width, height)
            return
        }
        val first = if (isFrontFirst) front else side
        val second = if (isFrontFirst) side else front
        if (height > width) {
            val cut = ((height - gap) * share).roundToInt()
            first.bounds.set(0, 0, width, cut)
            second.bounds.set(0, cut + gap, width, height)
        } else {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val cut = ((width - gap) * if (isRtl) 1 - share else share).roundToInt()
            (if (isRtl) second else first).bounds.set(0, 0, cut, height)
            (if (isRtl) first else second).bounds.set(cut + gap, 0, width, height)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        for (pane in panes) with(pane.bounds) { pane.view.asView().layout(this.left, this.top, this.right, this.bottom) }
        onArrange(front.bounds, side?.bounds?.takeUnless { isAlone })
    }

    override fun release() = panes.forEach { it.release() }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        release()
    }

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        // Gecko's views do not notice when only their parent is hidden.
        front.view.asView().visibility = visibility
        if (!isAlone) side?.view?.asView()?.visibility = visibility
    }

    override fun onRequestFocusInDescendants(direction: Int, previous: Rect?) =
        front.view.asView().requestFocus(direction, previous)

    override fun setAccessibilityTraversalAfter(afterId: Int) {
        super.setAccessibilityTraversalAfter(afterId)
        panes.forEach { it.view.asView().accessibilityTraversalAfter = afterId }
    }

    override fun setAccessibilityTraversalBefore(beforeId: Int) {
        super.setAccessibilityTraversalBefore(beforeId)
        panes.forEach { it.view.asView().accessibilityTraversalBefore = beforeId }
    }

    override val verticalScrollPosition = frontView.flatMapLatest { it.verticalScrollPosition }

    override val verticalScrollDelta = frontView.flatMapLatest { it.verticalScrollDelta }

    override fun canClearSelection() = front.view.canClearSelection()

    override fun clearSelection() = front.view.clearSelection()

    override fun canScrollVerticallyUp() = front.view.canScrollVerticallyUp()

    override fun canScrollVerticallyDown() = front.view.canScrollVerticallyDown()

    override fun getInputResultDetail() = front.view.getInputResultDetail()

    override fun captureThumbnail(onFinish: (Bitmap?) -> Unit) = front.view.captureThumbnail(onFinish)

    override fun captureFullPage(onFinish: (Bitmap?) -> Unit) = front.view.captureFullPage(onFinish)

    override fun setVerticalClipping(clippingHeight: Int) = panes.forEach { it.view.setVerticalClipping(clippingHeight) }

    override fun setDynamicToolbarMaxHeight(height: Int) = panes.forEach { it.view.setDynamicToolbarMaxHeight(height) }

    override fun setActivityContext(context: Context?) {
        activityContext = context
        panes.forEach { it.view.setActivityContext(context) }
    }

    override fun addWindowInsetsListener(key: String, listener: InsetsListener?) =
        front.view.addWindowInsetsListener(key, listener)

    override fun removeWindowInsetsListener(key: String) = panes.forEach { it.view.removeWindowInsetsListener(key) }

    private inner class Pane {
        val view = createView()
        val bounds = Rect()
        var session: EngineSession? = null
            private set

        init {
            view.selectionActionDelegate = selectionActionDelegate
            activityContext?.let(view::setActivityContext)
            addView(view.asView())
        }

        fun show(session: EngineSession?) {
            if (session == null) return release()
            view.render(session)
            this.session = session
        }

        fun release() {
            view.release()
            session = null
        }

        fun remove() {
            release()
            view.setActivityContext(null)
            removeView(view.asView())
        }
    }
}
