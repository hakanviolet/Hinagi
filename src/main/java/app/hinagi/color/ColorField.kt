/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.color

import kotlin.math.abs
import kotlin.math.exp
import kotlinx.serialization.Serializable

/**
 * One colour of a Space, as picked on the colour wheel.
 *
 * @property hue Angle on the wheel in degrees.
 * @property vivid Distance from the centre of the wheel, 0 (grey) to 1 (as colourful as Hinagi goes).
 */
@Serializable data class Tint(val hue: Float, val vivid: Float)

/** How the surface of a Space feels. Every texture is computed, see [textureTile]. */
@Serializable
enum class Texture {
    NONE,
    GRAIN,
    WASHI,
    LINEN,
}

/**
 * The look of a Space: up to [MAX_TINTS] colours that melt into each other over a sheet of paper.
 *
 * The same field renders as light paper or dark ink, so a Space keeps its identity when the system theme changes.
 *
 * @property depth How strongly the tints dye the paper, 0 to 1.
 * @property textureStrength How visible [texture] is, 0 to 1.
 */
@Serializable
data class ColorField(
    val tints: List<Tint> = emptyList(),
    val depth: Float = 0.6f,
    val texture: Texture = Texture.GRAIN,
    val textureStrength: Float = 0.4f,
) {
    /** The colour at [x], [y], both 0 to 1 from the top left corner. */
    fun colorAt(x: Float, y: Float, tone: Tone): Lab {
        val paper = tone.paper
        if (tints.isEmpty()) return paper
        val anchors = ANCHORS[tints.size.coerceAtMost(MAX_TINTS) - 1]
        var l = 0f
        var a = 0f
        var b = 0f
        var total = 0f
        anchors.forEach { anchor ->
            val dx = x - anchor.x
            val dy = y - anchor.y
            val weight = exp(-(dx * dx + dy * dy) / SPREAD)
            val color = tints[anchor.tint].dye(tone, anchor.lift)
            l += color.l * weight
            a += color.a * weight
            b += color.b * weight
            total += weight
        }
        return mix(paper, Lab(l / total, a / total, b / total), MIN_DYE + (1 - MIN_DYE) * depth.coerceIn(0f, 1f))
    }

    /** Pixels of the field, row by row. A few dozen pixels per side are plenty once scaled up smoothly. */
    fun render(width: Int, height: Int, tone: Tone): IntArray =
        IntArray(width * height) { index ->
            val x = (index % width + 0.5f) / width
            val y = (index / width + 0.5f) / height
            colorAt(x, y, tone).toArgb()
        }

    companion object {
        const val MAX_TINTS = 3
        private const val SPREAD = 0.42f
        private const val MIN_DYE = 0.18f

        /**
         * Where each tint sits on the screen. A single tint gets a second, slightly darker anchor so that even a plain
         * Space has some depth to it.
         */
        private val ANCHORS =
            listOf(
                listOf(Anchor(0, 0.1f, 0f, 0.02f), Anchor(0, 0.95f, 1f, -0.04f)),
                listOf(Anchor(0, 0.02f, 0.05f), Anchor(1, 0.98f, 0.95f)),
                listOf(Anchor(0, 0f, 0.02f), Anchor(1, 1.02f, 0.4f), Anchor(2, 0.15f, 1f)),
            )
    }

    private data class Anchor(val tint: Int, val x: Float, val y: Float, val lift: Float = 0f)
}

/** Light paper or dark ink. */
enum class Tone(val paper: Lab, internal val dyeLightness: Float, internal val dyeChroma: Float) {
    PAPER(Lab(0.955f, 0.001f, 0.006f), 0.83f, 0.115f),
    INK(Lab(0.205f, 0.002f, -0.008f), 0.36f, 0.095f),
}

/** The tint as it looks when it soaks into paper or ink. */
fun Tint.dye(tone: Tone, lift: Float = 0f): Lab =
    Lab.fromLch(tone.dyeLightness + lift, tone.dyeChroma * vivid.coerceIn(0f, 1f), hue)

/** The tint at full strength, for swatches and the colour wheel. */
fun Tint.swatch(): Lab {
    val edge = Lab.fromLch(0.74f, 0.155f, hue).displayable()
    return edge.withChroma(edge.chroma * vivid.coerceIn(0f, 1f))
}

/** Fixed relations between the colours of a field; the first tint leads and the others follow. */
enum class Harmony(internal val offsets: List<Float>) {
    SINGLE(emptyList()),
    NEIGHBOUR(listOf(38f)),
    OPPOSITE(listOf(180f)),
    TRIO(listOf(-42f, 42f)),
    SPLIT(listOf(152f, 208f)),
    TRIANGLE(listOf(120f, 240f)),
}

/** The full set of tints [harmony] derives from [lead]. */
fun harmonize(lead: Tint, harmony: Harmony): List<Tint> =
    listOf(lead) + harmony.offsets.map { lead.copy(hue = (lead.hue + it + 720f) % 360f) }

/** The harmony [tints] are in, or null if they were placed by hand. */
fun harmonyOf(tints: List<Tint>): Harmony? {
    val lead = tints.firstOrNull() ?: return null
    return Harmony.entries.firstOrNull { harmony ->
        val expected = harmonize(lead, harmony)
        expected.size == tints.size &&
            expected.zip(tints).all { (a, b) -> hueDistance(a.hue, b.hue) < 1f && abs(a.vivid - b.vivid) < 0.01f }
    }
}

fun hueDistance(first: Float, second: Float): Float {
    val distance = abs(first - second) % 360f
    return if (distance > 180f) 360f - distance else distance
}
