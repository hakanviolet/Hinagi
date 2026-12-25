/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.extension

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.ui.unit.dp
import androidx.core.animation.doOnEnd
import app.hinagi.frame.geckoView
import app.hinagi.frame.pixels
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineView
import org.mozilla.fenix.ext.asActivity
import org.mozilla.geckoview.onPanelHeight

/**
 * What an extension shows when its icon is tapped, on a card that is as high as that needs.
 *
 * The [page] always gets all the room there is, and this shows the upper part of it. If the card made it smaller, a page
 * that adapts to its window would only ask for yet another height.
 *
 * @param extensionId The extension most likely needs as much as it did the last time.
 */
@SuppressLint("ViewConstructor")
internal class ExtensionPanel(context: Context, private val extensionId: String, private val page: EngineView) :
    ViewGroup(context) {
    private var shown = lastHeights[extensionId] ?: context.pixels(USUAL)
    private var change: ValueAnimator? = null
    private var isMeasured = false

    init {
        addView(page.asView())
        // The engine has to know where on the screen the page is, but only takes a look when its surface changes.
        viewTreeObserver.addOnGlobalLayoutListener { page.geckoView?.gatherTransparentRegion(null) }
    }

    fun render(session: EngineSession) {
        page.render(session)
        page.geckoView?.session?.apply {
            onPanelHeight(::onMeasured)
            selectionActionDelegate = context.asActivity()?.let { SelectionBar(it, page.asView()) }
        }
        session.register(
            object : EngineSession.Observer {
                override fun onFirstContentfulPaint() {
                    // Better too much of a page than a part of it that cannot be reached.
                    postDelayed({ if (!isMeasured) fit(Int.MAX_VALUE) }, PATIENCE)
                }
            },
            this,
        )
    }

    /** What is on the page takes [height] pixels. */
    fun onMeasured(height: Int) {
        isMeasured = true
        lastHeights[extensionId] = height
        fit(height)
    }

    /** Shows the upper [height] pixels of the page, or all of it if it has less. */
    private fun fit(height: Int) {
        change?.cancel()
        if (!isLaidOut) {
            shown = height
            requestLayout()
            return
        }
        change =
            ValueAnimator.ofInt(this.height, height.coerceAtMost(page.asView().height)).apply {
                duration = CHANGE
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    shown = it.animatedValue as Int
                    requestLayout()
                }
                doOnEnd { shown = height }
                start()
            }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val room = roomIn(MeasureSpec.getSize(heightMeasureSpec))
        page.asView()
            .measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(room, MeasureSpec.EXACTLY),
            )
        setMeasuredDimension(width, shown.coerceAtMost(room))
    }

    /** Leaves some of what lies behind in view, unless [height] is little to begin with. */
    private fun roomIn(height: Int): Int {
        val room = (height - context.pixels(BEHIND)).coerceAtMost(context.pixels(TALLEST))
        return height.coerceAtMost(context.pixels(SHORT)).coerceAtLeast(room)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) =
        page.asView().run { layout(0, 0, measuredWidth, measuredHeight) }

    private companion object {
        const val CHANGE = 180L
        const val PATIENCE = 3000L

        val USUAL = 240.dp
        val SHORT = 400.dp
        val TALLEST = 640.dp
        val BEHIND = 56.dp

        val lastHeights = mutableMapOf<String, Int>()
    }
}

/** Makes this the dialog for an [ExtensionPanel]. A finger that moves on it scrolls the page, not the card. */
internal fun BottomSheetDialog.holdPanel() {
    behavior.isDraggable = false
    behavior.skipCollapsed = true
    behavior.state = BottomSheetBehavior.STATE_EXPANDED
    @Suppress("DEPRECATION") window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    fitPanelWidth()
}

/** Has to be called again when the size of the window changes. */
internal fun BottomSheetDialog.fitPanelWidth() {
    val width = context.resources.configuration.screenWidthDp.dp
    // Pages for this place are made for phones, and look lost on anything wider.
    behavior.maxWidth = context.pixels(if (width < WIDEST_PHONE) width else PANEL_WIDTH)
}

private val WIDEST_PHONE = 480.dp

/** With the margins of the card. */
private val PANEL_WIDTH = 420.dp
