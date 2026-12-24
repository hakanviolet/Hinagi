/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import android.content.Context
import app.hinagi.color.Preset
import org.mozilla.fenix.R

/** What a new installation starts with. Two Spaces, because with only one there is nothing to discover. */
fun firstLayout(context: Context): Layout {
    val personal = Space(context.getString(R.string.hinagi_space_personal), Symbol.SUN.name, Preset.DAWN.field)
    val work = Space(context.getString(R.string.hinagi_space_work), Symbol.WORK.name, Preset.TIDE.field)
    return Layout(spaces = listOf(personal, work), activeId = personal.id)
}
