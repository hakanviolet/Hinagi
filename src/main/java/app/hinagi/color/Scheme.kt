/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.color

/**
 * Every colour the interface uses in one Space, as ARGB, derived from its [ColorField].
 *
 * Two surfaces exist. The *field* is the coloured backdrop that carries the sidebar and the dock; colours on it are
 * mostly translucent ink so the field shines through. *Panels* float above the page (address bar, menus, dialogs) and
 * are opaque and nearly neutral.
 */
data class Scheme(
    val isDark: Boolean,
    val ink: Int,
    val inkMuted: Int,
    val inkFaint: Int,
    val hairline: Int,
    val pebble: Int,
    val pebblePressed: Int,
    val pebbleSelected: Int,
    val accent: Int,
    val onAccent: Int,
    val page: Int,
    val panel: Int,
    val panelRaised: Int,
    val onPanel: Int,
    val onPanelMuted: Int,
    val panelHairline: Int,
    val shadow: Int,
) {
    companion object {
        const val DANGER = 0xffc8442f.toInt()

        fun of(field: ColorField, dark: Boolean): Scheme {
            val tone = if (dark) Tone.INK else Tone.PAPER
            val samples = field.render(SAMPLES, SAMPLES, tone)
            val darkInk = Lab(0.24f, 0.002f, -0.012f).toArgb()
            val lightInk = Lab(0.965f, 0.001f, 0.004f).toArgb()
            // The ink has to work on the least favourable spot of the field, not on its average.
            val inkIsLight =
                samples.minOf { contrast(it, lightInk) } > samples.minOf { contrast(it, darkInk) }
            val ink = if (inkIsLight) lightInk else darkInk

            val pebble = ink.alpha(if (dark) 0.1f else 0.065f)
            val buttons = samples.map { over(pebble, it) }

            val lead = field.tints.firstOrNull() ?: Tint(hue = 60f, vivid = 0f)
            val panel = mix(if (dark) PANEL_DARK else PANEL_LIGHT, lead.dye(tone), PANEL_DYE)
            val panelColor = panel.toArgb()
            val accent = accent(lead, panelColor, dark)
            val onPanel = if (dark) lightInk else darkInk

            return Scheme(
                isDark = dark,
                ink = ink.alpha(0.94f),
                inkMuted = legible(ink, buttons, from = 0.66f, MIN_TEXT_CONTRAST),
                inkFaint = legible(ink, buttons, from = 0.4f, MIN_ICON_CONTRAST),
                hairline = ink.alpha(0.13f),
                pebble = pebble,
                pebblePressed = ink.alpha(if (dark) 0.18f else 0.13f),
                pebbleSelected = if (dark) lightInk.alpha(0.2f) else WHITE.alpha(0.82f),
                accent = accent,
                onAccent = if (contrast(accent, WHITE) >= contrast(accent, darkInk)) WHITE else darkInk,
                page = if (dark) PAGE_DARK else WHITE,
                panel = panelColor,
                panelRaised = mix(panel, if (dark) Lab(1f, 0f, 0f) else Lab(0f, 0f, 0f), 0.05f).toArgb(),
                onPanel = onPanel,
                onPanelMuted = onPanel.alpha(0.64f),
                panelHairline = onPanel.alpha(0.12f),
                shadow = BLACK.alpha(if (dark) 0.5f else 0.24f),
            )
        }

        /** [ink] as translucent as [from], or as much as can be read on all of [grounds] if that is less. */
        private fun legible(ink: Int, grounds: List<Int>, from: Float, contrast: Float): Int {
            var alpha = from
            while (alpha < 0.94f && grounds.any { contrast(over(ink.alpha(alpha), it), it) < contrast }) alpha += 0.02f
            return ink.alpha(alpha)
        }

        /** The lead tint, moved just far enough in lightness to stand out on panels. */
        private fun accent(lead: Tint, panel: Int, dark: Boolean): Int {
            var lightness = if (dark) 0.74f else 0.56f
            val step = if (dark) 0.02f else -0.02f
            var color: Int
            do {
                color = Lab.fromLch(lightness, 0.14f * lead.vivid, lead.hue).toArgb()
                lightness += step
            } while (contrast(color, panel) < MIN_ACCENT_CONTRAST && lightness in 0.1f..0.97f)
            return color
        }

        private const val SAMPLES = 9
        private const val PANEL_DYE = 0.07f
        private const val MIN_ACCENT_CONTRAST = 4.5f
        private const val MIN_TEXT_CONTRAST = 4.6f
        private const val MIN_ICON_CONTRAST = 3f
        private const val WHITE = 0xffffffff.toInt()
        private const val BLACK = 0xff000000.toInt()
        private const val PAGE_DARK = 0xff1b1b1f.toInt()
        private val PANEL_LIGHT = Lab(0.985f, 0.0005f, 0.003f)
        private val PANEL_DARK = Lab(0.255f, 0.002f, -0.008f)
    }
}

private fun Int.alpha(value: Float): Int = (this and 0xffffff) or ((value * 255 + 0.5f).toInt() shl 24)

/** What [color] looks like on top of an opaque [ground]. */
private fun over(color: Int, ground: Int): Int {
    val alpha = (color ushr 24) / 255f
    fun channel(shift: Int): Int {
        val top = color shr shift and 0xff
        val bottom = ground shr shift and 0xff
        return (bottom + (top - bottom) * alpha + 0.5f).toInt() shl shift
    }
    return (0xff shl 24) or channel(16) or channel(8) or channel(0)
}
