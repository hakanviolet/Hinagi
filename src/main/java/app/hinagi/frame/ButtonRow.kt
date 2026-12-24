/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import androidx.core.view.isVisible
import kotlin.math.ceil

/**
 * The buttons of a window that asks something. They share its width if what they say fits. Otherwise each gets a line of
 * its own, the main one on top.
 *
 * It is a [LinearLayout] only because Android expects one around the buttons of a window.
 */
internal class ButtonRow(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val gap = context.pixels(8.dp)
    private var isRow = true

    /** The main one comes first. */
    private val buttons: List<TextView>
        get() = children.filter { it.isVisible }.map { it as TextView }.toList()

    private val TextView.neededWidth: Int
        get() = ceil(paint.measureText(text.toString())).toInt() + paddingLeft + paddingRight

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val buttons = buttons
        val widest = buttons.maxOfOrNull { it.neededWidth } ?: 0
        val gaps = gap * (buttons.size - 1).coerceAtLeast(0)
        val sides = paddingLeft + paddingRight
        val width = resolveSize(widest * buttons.size + gaps + sides, widthMeasureSpec)
        val inside = width - sides
        val share = (inside - gaps) / buttons.size.coerceAtLeast(1)
        isRow = widest <= share
        for (button in buttons) {
            button.measure(
                MeasureSpec.makeMeasureSpec(if (isRow) share else inside, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
        }
        val height =
            if (isRow) buttons.maxOfOrNull { it.measuredHeight } ?: 0 else buttons.sumOf { it.measuredHeight } + gaps
        setMeasuredDimension(width, height + paddingTop + paddingBottom)
        // However long the text above them is, the window leaves room for them.
        if (minimumHeight != measuredHeight) minimumHeight = measuredHeight
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var x = paddingLeft
        var y = paddingTop
        val isMainLast = isRow && layoutDirection == LAYOUT_DIRECTION_LTR
        for (button in if (isMainLast) buttons.asReversed() else buttons) {
            button.layout(x, y, x + button.measuredWidth, y + button.measuredHeight)
            if (isRow) x += button.measuredWidth + gap else y += button.measuredHeight + gap
        }
    }
}
