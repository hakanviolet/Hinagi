/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AlertDialogLayout
import androidx.compose.ui.unit.dp

/**
 * Everything in a window that asks something. On a phone it fills the width that the window can have. Where there is more
 * room, it is as wide as other cards.
 */
@SuppressLint("RestrictedApi")
internal class WindowCard(context: Context, attrs: AttributeSet?) : AlertDialogLayout(context, attrs) {
    private val widest = context.pixels(400.dp)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        // This also tells the window whether it is worth trying again with more of the screen.
        val width = resolveSizeAndState(widest, widthMeasureSpec, 0)
        super.onMeasure(MeasureSpec.makeMeasureSpec(width and MEASURED_SIZE_MASK, MeasureSpec.EXACTLY), heightMeasureSpec)
        setMeasuredDimension(width, measuredHeightAndState)
    }
}
