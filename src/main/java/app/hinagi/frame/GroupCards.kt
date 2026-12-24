/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.marginLeft
import androidx.core.view.marginRight
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroupAdapter
import androidx.recyclerview.widget.RecyclerView
import app.hinagi.ui.Look

/** Puts settings that belong together on a card of their own. What they are about stays above it. */
internal fun PreferenceFragmentCompat.groupOnCards(look: Look) {
    setDivider(null)
    listView.putRowsOnCards(look) { position ->
        @SuppressLint("RestrictedApi")
        val preference = (adapter as? PreferenceGroupAdapter)?.getItem(position)
        preference != null && preference !is PreferenceCategory
    }
}

/** Puts rows that follow each other on one card. [isRow] tells them from headings and buttons. */
internal fun RecyclerView.putRowsOnCards(look: Look, isRow: RecyclerView.(Int) -> Boolean) {
    addItemDecoration(GroupCards(look, this, isRow))
}

/** Draws one card behind every run of rows between two headings. */
private class GroupCards(look: Look, list: RecyclerView, private val belongsOnCard: RecyclerView.(Int) -> Boolean) :
    RecyclerView.ItemDecoration() {
    private val side = list.context.pixels(12.dp)
    private val gap = list.context.pixels(14.dp)
    private val corner = list.context.pixels(16.dp).toFloat()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.panelRaised.toArgb() }

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return
        val isRow = parent.isRow(position)
        val isFirst = isRow && !parent.isRow(position - 1)
        val isLast = isRow && !parent.isRow(position + 1)
        // The distance below a card belongs to what follows it. That is measured again if the last row goes away.
        val isBelowCard = !isRow && parent.isRow(position - 1)
        val isEnd = isRow && position + 1 == parent.adapter?.itemCount
        outRect.set(side, if (isBelowCard || (isFirst && position == 0)) gap else 0, side, if (isEnd) gap else 0)
        // A row is as wide as its card, even if it brings margins of its own.
        if (isRow) {
            outRect.left -= view.marginLeft
            outRect.right -= view.marginRight
        }
        view.outlineProvider = Slice(isFirst, isLast)
        view.clipToOutline = isFirst || isLast
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        var index = 0
        while (index < parent.childCount) {
            val first = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(first)
            if (!parent.isRow(position)) {
                index++
                continue
            }
            var last = first
            while (index + 1 < parent.childCount && parent.isRow(parent.getChildAdapterPosition(parent.getChildAt(index + 1)))) {
                last = parent.getChildAt(++index)
            }
            // A card goes on beyond the edge of the list if its rows do.
            val top = first.top + first.translationY - if (parent.isRow(position - 1)) corner else 0f
            val end = parent.getChildAdapterPosition(last)
            val bottom = last.bottom + last.translationY + if (parent.isRow(end + 1)) corner else 0f
            canvas.drawRoundRect(first.left.toFloat(), top, first.right.toFloat(), bottom, corner, corner, paint)
            index++
        }
    }

    private fun RecyclerView.isRow(position: Int) =
        position in 0 until (adapter?.itemCount ?: 0) && belongsOnCard(position)

    /** Keeps what a row draws when it is touched inside the corners of the card. */
    private inner class Slice(private val isFirst: Boolean, private val isLast: Boolean) : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val top = if (isFirst) 0 else -corner.toInt()
            val bottom = view.height + if (isLast) 0 else corner.toInt()
            outline.setRoundRect(0, top, view.width, bottom, corner)
        }
    }
}
