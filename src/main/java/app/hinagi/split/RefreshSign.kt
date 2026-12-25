/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver.OnPreDrawListener
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/**
 * Lets the sign for pulling to refresh come out of the upper edge of the page that it is for, in the middle of it.
 *
 * [layout] knows nothing of the pages in it. It has the sign in the middle of them all, which is no page's middle once
 * there are two.
 *
 * @param pages The only child of [layout] besides the sign.
 */
internal class RefreshSign(private val layout: SwipeRefreshLayout, private val pages: Panes) :
    View.OnAttachStateChangeListener, OnPreDrawListener {
    private val sign = layout.children.first { it !== pages }
    private var page = pages.frontPlace
    private var wasOut = false

    init {
        layout.addOnAttachStateChangeListener(this)
        if (layout.isAttachedToWindow) onViewAttachedToWindow(layout)
    }

    private val isOut
        get() = sign.isVisible && sign.scaleX > 0 && sign.bottom > 0

    override fun onViewAttachedToWindow(view: View) = view.viewTreeObserver.addOnPreDrawListener(this)

    override fun onViewDetachedFromWindow(view: View) = view.viewTreeObserver.removeOnPreDrawListener(this)

    override fun onPreDraw(): Boolean {
        // Once it is out it stays where it is. Touching the other page only makes it go away.
        val isOut = isOut
        if (!isOut || !wasOut) page = pages.frontPlace
        wasOut = isOut

        sign.translationX = page.exactCenterX() - layout.width / 2f
        sign.translationY = page.top.toFloat()
        // Above the page there may be another one, over which it must not be seen.
        sign.clipBounds = if (page.top > 0) Rect(0, maxOf(0, -sign.top), sign.width, sign.height) else null
        return true
    }
}
