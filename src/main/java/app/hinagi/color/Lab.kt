/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.color

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A colour in OKLab, where equal steps look like equal steps.
 *
 * Everything Hinagi paints is mixed in this space so that two hues blend without the grey band sRGB produces.
 */
data class Lab(val l: Float, val a: Float, val b: Float) {
    val chroma: Float
        get() = hypot(a, b)

    /** Hue in degrees, 0 until 360. */
    val hue: Float
        get() = ((atan2(b, a) * DEGREES) + FULL_TURN) % FULL_TURN

    fun withLightness(value: Float) = copy(l = value)

    fun withChroma(value: Float): Lab {
        val current = chroma
        return if (current < 1e-5f) this else copy(a = a * value / current, b = b * value / current)
    }

    /** Opaque ARGB. Colours sRGB cannot show lose chroma, never lightness or hue. */
    fun toArgb(): Int = displayable().toLinearRgb().encode()

    /** This colour, or the most colourful one of the same lightness and hue that sRGB can show. */
    fun displayable(): Lab {
        if (toLinearRgb().isDisplayable()) return this
        var low = 0f
        var high = 1f
        repeat(GAMUT_STEPS) {
            val middle = (low + high) / 2
            if (scaled(middle).toLinearRgb().isDisplayable()) low = middle else high = middle
        }
        return scaled(low)
    }

    private fun scaled(factor: Float) = Lab(l, a * factor, b * factor)

    private fun toLinearRgb(): FloatArray {
        val x = (l + 0.3963377774f * a + 0.2158037573f * b).cubed()
        val y = (l - 0.1055613458f * a - 0.0638541728f * b).cubed()
        val z = (l - 0.0894841775f * a - 1.2914855480f * b).cubed()
        return floatArrayOf(
            4.0767416621f * x - 3.3077115913f * y + 0.2309699292f * z,
            -1.2684380046f * x + 2.6097574011f * y - 0.3413193965f * z,
            -0.0041960863f * x - 0.7034186147f * y + 1.7076147010f * z,
        )
    }

    companion object {
        private const val DEGREES = (180.0 / PI).toFloat()
        private const val FULL_TURN = 360f
        private const val GAMUT_STEPS = 14

        fun fromLch(lightness: Float, chroma: Float, hue: Float): Lab {
            val angle = hue / DEGREES
            return Lab(lightness, chroma * cos(angle), chroma * sin(angle))
        }

        fun fromArgb(argb: Int): Lab {
            val r = decode(argb shr 16 and 0xff)
            val g = decode(argb shr 8 and 0xff)
            val b = decode(argb and 0xff)
            val x = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
            val y = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
            val z = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
            return Lab(
                0.2104542553f * x + 0.7936177850f * y - 0.0040720468f * z,
                1.9779984951f * x - 2.4285922050f * y + 0.4505937099f * z,
                0.0259040371f * x + 0.7827717662f * y - 0.8086757660f * z,
            )
        }
    }
}

fun mix(from: Lab, to: Lab, amount: Float) =
    Lab(
        from.l + (to.l - from.l) * amount,
        from.a + (to.a - from.a) * amount,
        from.b + (to.b - from.b) * amount,
    )

/** WCAG contrast ratio of two opaque colours, 1 to 21. */
fun contrast(first: Int, second: Int): Float {
    val a = luminance(first) + 0.05f
    val b = luminance(second) + 0.05f
    return if (a > b) a / b else b / a
}

fun luminance(argb: Int): Float =
    0.2126f * decode(argb shr 16 and 0xff) + 0.7152f * decode(argb shr 8 and 0xff) + 0.0722f * decode(argb and 0xff)

private fun Float.cubed() = this * this * this

private fun FloatArray.isDisplayable() = all { it > -0.0005f && it < 1.0005f }

private fun FloatArray.encode(): Int {
    fun channel(value: Float): Int {
        val linear = value.coerceIn(0f, 1f)
        val encoded = if (linear <= 0.0031308f) 12.92f * linear else 1.055f * linear.pow(1 / 2.4f) - 0.055f
        return (encoded * 255).roundToInt()
    }
    return (0xff shl 24) or (channel(this[0]) shl 16) or (channel(this[1]) shl 8) or channel(this[2])
}

private fun decode(channel: Int): Float {
    val value = channel / 255f
    return if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
}
