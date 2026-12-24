/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout
import org.mozilla.fenix.R

/** The card behind rows that belong together. What a row draws when it is touched stays inside the corners. */
internal class RowCard(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    init {
        orientation = VERTICAL
        setBackgroundResource(R.drawable.hinagi_group)
        clipToOutline = true
    }
}
