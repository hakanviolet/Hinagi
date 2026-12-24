/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Turns the page below into a card with round corners, or into two of them.
 *
 * Pages are drawn on a surface that cannot be clipped, so the corners are painted over with what is behind the card.
 */
class PageFrame @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val corner = Sizes.pageCorner.value * density
    private val corners = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val edge =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = density
        }
    private var parts = emptyList<Rect>()
    private var cards = emptyList<RectF>()
    private var backdrop: Backdrop? = null
    private var movement: OnMove? = null
    private var windowX = 0f
    private var windowY = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        isFocusable = false
    }

    fun show(backdrop: Backdrop) {
        if (this.backdrop === backdrop) return
        this.backdrop?.unfollow(this)
        this.backdrop = backdrop
        backdrop.follow(this)
        invalidate()
    }

    /** Makes a card of each of [parts] and shows the backdrop between them. Without any, all of it is one card. */
    fun divide(parts: List<Rect>) {
        if (parts == this.parts) return
        this.parts = parts.map(::Rect)
        cut()
        invalidate()
    }

    private fun cut() {
        val whole = RectF(0f, 0f, width.toFloat(), height.toFloat())
        cards = parts.map(::RectF).ifEmpty { listOf(whole) }
        // Not rewind(), that would forget about EVEN_ODD.
        corners.reset()
        corners.addRect(whole, Path.Direction.CW)
        cards.forEach { corners.addRoundRect(it, corner, corner, Path.Direction.CW) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        backdrop?.follow(this)
        movement = OnMove(this) { x, y ->
            windowX = x
            windowY = y
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        movement?.stop()
        backdrop?.unfollow(this)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = cut()

    override fun onDraw(canvas: Canvas) {
        val backdrop = backdrop ?: return
        backdrop.fill(canvas, corners, windowX, windowY)
        edge.color = backdrop.edge
        val inset = edge.strokeWidth / 2
        for (card in cards) {
            canvas.drawRoundRect(
                card.left + inset,
                card.top + inset,
                card.right - inset,
                card.bottom - inset,
                corner - inset,
                corner - inset,
                edge,
            )
        }
    }
}
