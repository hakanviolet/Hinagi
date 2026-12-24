/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.color

import androidx.annotation.StringRes
import org.mozilla.fenix.R

/** Ready-made fields, named after hours and weather. The first ones are handed out to new Spaces in order. */
enum class Preset(@get:StringRes val label: Int, val field: ColorField) {
    DAWN(R.string.hinagi_preset_dawn, ColorField(listOf(Tint(52f, 0.92f), Tint(18f, 0.7f), Tint(300f, 0.55f)), 0.72f)),
    TIDE(R.string.hinagi_preset_tide, ColorField(listOf(Tint(205f, 0.8f), Tint(168f, 0.6f)), 0.66f)),
    MOSS(R.string.hinagi_preset_moss, ColorField(listOf(Tint(128f, 0.72f), Tint(95f, 0.62f)), 0.62f, Texture.WASHI, 0.5f)),
    WISTERIA(R.string.hinagi_preset_wisteria, ColorField(listOf(Tint(296f, 0.72f), Tint(262f, 0.72f)), 0.68f)),
    PERSIMMON(R.string.hinagi_preset_persimmon, ColorField(listOf(Tint(44f, 1f)), 0.7f, Texture.LINEN, 0.35f)),
    PLUM(R.string.hinagi_preset_plum, ColorField(listOf(Tint(350f, 0.8f), Tint(318f, 0.65f), Tint(28f, 0.6f)), 0.68f)),
    HARVEST(R.string.hinagi_preset_harvest, ColorField(listOf(Tint(86f, 0.88f), Tint(58f, 0.75f)), 0.66f, Texture.LINEN, 0.3f)),
    LAGOON(R.string.hinagi_preset_lagoon, ColorField(listOf(Tint(184f, 0.85f), Tint(232f, 0.85f), Tint(150f, 0.55f)), 0.7f)),
    DUSK(R.string.hinagi_preset_dusk, ColorField(listOf(Tint(268f, 0.85f), Tint(338f, 0.72f), Tint(54f, 0.7f)), 0.76f)),
    MIST(R.string.hinagi_preset_mist, ColorField(listOf(Tint(236f, 0.25f), Tint(150f, 0.18f)), 0.5f, Texture.WASHI, 0.45f)),
    INK(R.string.hinagi_preset_ink, ColorField(emptyList(), 0f, Texture.WASHI, 0.55f)),
}
