/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.extension

import android.app.Activity
import android.graphics.Rect
import android.view.ActionMode
import android.view.View
import org.mozilla.geckoview.BasicSelectionActionDelegate
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.SelectionActionDelegate.Selection

/**
 * Offers to copy, paste and so on next to selected text on a [page] in a dialog. The engine puts that into the window of
 * the activity, which lies behind the dialog.
 */
internal class SelectionBar(activity: Activity, private val page: View) : BasicSelectionActionDelegate(activity) {
    private val callback =
        object : ActionMode.Callback2(), ActionMode.Callback by this {
            override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
                val origin = IntArray(2)
                view.getLocationOnScreen(origin)
                mSelection?.screenRect?.roundOut(outRect)
                outRect.offset(-origin[0], -origin[1])
            }
        }

    override fun onShowActionRequest(session: GeckoSession, selection: Selection) {
        mSession = session
        mSelection = selection
        val bar = mActionMode
        when {
            bar == null -> mActionMode = page.startActionMode(callback, ActionMode.TYPE_FLOATING)
            isActionAvailable() -> bar.invalidate()
            else -> bar.finish()
        }
    }
}
