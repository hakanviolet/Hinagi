/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import androidx.compose.ui.graphics.toArgb
import app.hinagi.color.ColorField
import app.hinagi.ui.Look

/**
 * What to add to the address of an error page so that it wears the colours of [field], like the card it is shown on. The
 * page reads them with errorPageColors.js.
 */
internal fun errorPageColors(field: ColorField, isPrivate: Boolean): String {
    val day = if (isPrivate) Look.Private else Look(field, isDark = false)
    val night = if (isPrivate) Look.Private else Look(field, isDark = true)
    return "&day=${day.asList()}&night=${night.asList()}"
}

private fun Look.asList() =
    listOf(panel, onPanel, mutedOnPanel, panelRaised, accent, onAccent).joinToString(".") {
        "%06x".format(it.toArgb() and 0xFFFFFF)
    }
