/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.color

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorsTest {
    private val fields =
        Preset.entries.map { it.name to it.field } +
            listOf(0f, 0.5f, 1f).flatMap { depth ->
                (0 until 360 step 15).flatMap { hue ->
                    Harmony.entries.map { harmony ->
                        "$harmony at $hue, depth $depth" to
                            ColorField(harmonize(Tint(hue.toFloat(), 1f), harmony), depth = depth)
                    }
                }
            } +
            ("no colour" to ColorField())

    private fun eachLook(check: (String, ColorField, Scheme, Boolean) -> Unit) {
        for ((name, field) in fields) {
            for (isDark in listOf(false, true)) check("$name, dark $isDark", field, Scheme.of(field, isDark), isDark)
        }
    }

    @Test
    fun `text can be read on every Space, whatever its colours`() = eachLook { name, field, scheme, isDark ->
        for (x in 0..4) {
            for (y in 0..4) {
                val ground = field.colorAt(x / 4f, y / 4f, if (isDark) Tone.INK else Tone.PAPER).toArgb()
                assertContrast("$name: text", 7.0, scheme.ink, ground)
                assertContrast("$name: muted text", 4.5, scheme.inkMuted, ground)
                assertContrast("$name: faint icon", 2.9, scheme.inkFaint, ground)
                assertContrast("$name: muted text on a button", 4.5, scheme.inkMuted, toArgb(over(scheme.pebble, ground)))
            }
        }
    }

    @Test
    fun `text can be read on panels and buttons`() = eachLook { name, _, scheme, _ ->
        assertContrast("$name: panel", 7.0, scheme.onPanel, scheme.panel)
        assertContrast("$name: raised panel", 7.0, scheme.onPanel, scheme.panelRaised)
        assertContrast("$name: muted on panel", 4.5, scheme.onPanelMuted, scheme.panel)
        assertContrast("$name: accent on panel", 4.5, scheme.accent, scheme.panel)
        assertContrast("$name: on accent", 4.5, scheme.onAccent, scheme.accent)
    }

    @Test
    fun `a harmony is recognised again`() {
        for (harmony in Harmony.entries) assertEquals(harmony, harmonyOf(harmonize(Tint(350f, 0.6f), harmony)))
        assertNull(harmonyOf(emptyList()))
        assertNull(harmonyOf(listOf(Tint(0f, 0.5f), Tint(77f, 0.5f))))
    }

    @Test
    fun `hues are close across the seam of the wheel`() {
        assertEquals(20f, hueDistance(350f, 10f), 0.01f)
        assertEquals(180f, hueDistance(0f, 180f), 0.01f)
    }

    /** [foreground] may be translucent. */
    private fun assertContrast(what: String, atLeast: Double, foreground: Int, ground: Int) {
        val contrast = contrast(over(foreground, ground), ground)
        assertTrue("$what has a contrast of only ${"%.2f".format(contrast)}", contrast >= atLeast)
    }

    private fun channels(color: Int) = listOf(16, 8, 0).map { (color shr it and 0xFF).toDouble() }

    private fun over(foreground: Int, ground: Int): List<Double> {
        val alpha = (foreground ushr 24) / 255.0
        return channels(foreground).zip(channels(ground)) { a, b -> a * alpha + b * (1 - alpha) }
    }

    private fun toArgb(channels: List<Double>) =
        channels.fold(0xff) { color, channel -> (color shl 8) or channel.roundToInt() }

    private fun contrast(first: List<Double>, second: Int): Double {
        val a = luminance(first)
        val b = luminance(channels(second))
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    private fun luminance(channels: List<Double>): Double {
        val (r, g, b) = channels.map { (it / 255).let { v -> if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) } }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
