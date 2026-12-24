/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import androidx.compose.ui.graphics.toArgb
import app.hinagi.color.Preset
import app.hinagi.ui.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorPageColorsTest {
    private fun colors(address: String) =
        address.removePrefix("&").split("&").associate { it.substringBefore("=") to it.substringAfter("=").split(".") }

    @Test
    fun `sends what the page reads, for day and night`() {
        val colors = colors(errorPageColors(Preset.TIDE.field, isPrivate = false))
        assertEquals(setOf("day", "night"), colors.keys)
        for (list in colors.values) {
            assertEquals(6, list.size)
            assertTrue(list.all { Regex("[0-9a-f]{6}").matches(it) })
        }
        val panel = Look(Preset.TIDE.field, isDark = true).panel.toArgb() and 0xFFFFFF
        assertEquals(panel, colors.getValue("night").first().toInt(16))
    }

    @Test
    fun `private browsing is always dark`() {
        val colors = colors(errorPageColors(Preset.TIDE.field, isPrivate = true))
        assertEquals(colors["day"], colors["night"])
    }
}
