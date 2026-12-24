/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.color

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

const val TEXTURE_SIZE = 192

/**
 * A seamless [TEXTURE_SIZE] square tile of [texture], as translucent black and white pixels to lay over a [ColorField].
 *
 * The random seed is fixed: the paper looks the same every time the browser starts.
 */
fun textureTile(texture: Texture, strength: Float): IntArray? {
    val relief =
        when (texture) {
            Texture.NONE -> return null
            Texture.GRAIN -> grain()
            Texture.WASHI -> washi()
            Texture.LINEN -> linen()
        }
    val reach = MAX_ALPHA * strength.coerceIn(0f, 1f)
    if (reach == 0f) return null
    return IntArray(relief.size) { index ->
        val height = relief[index].coerceIn(-1f, 1f)
        val alpha = (abs(height) * reach).toInt()
        if (height > 0) (alpha shl 24) or 0xffffff else alpha shl 24
    }
}

/** Fine film grain: independent, normally distributed specks. */
private fun grain(): FloatArray {
    val random = Random(SEED)
    return FloatArray(TEXTURE_SIZE * TEXTURE_SIZE) { random.nextNormal() * 0.42f }
}

/** Handmade paper: long, faintly curved fibres pressed into a soft pulp. */
private fun washi(): FloatArray {
    val random = Random(SEED)
    val tile = FloatArray(TEXTURE_SIZE * TEXTURE_SIZE) { random.nextNormal() * 0.14f }
    repeat(FIBRES) {
        var x = random.nextFloat() * TEXTURE_SIZE
        var y = random.nextFloat() * TEXTURE_SIZE
        var heading = random.nextFloat() * 2 * PI.toFloat()
        val bend = random.nextNormal() * 0.022f
        val length = 24 + random.nextInt(72)
        val height = if (random.nextInt(3) == 0) -0.4f else 0.55f
        repeat(length) { step ->
            // Fibres thin out towards both ends.
            val body = sin(PI.toFloat() * step / length)
            tile.stamp(x, y, height * body)
            x += cos(heading)
            y += sin(heading)
            heading += bend
        }
    }
    return tile
}

/** Woven cloth: warp over weft, each thread slightly uneven. */
private fun linen(): FloatArray {
    val random = Random(SEED)
    val threads = TEXTURE_SIZE / THREAD
    val warp = FloatArray(threads) { 0.75f + random.nextFloat() * 0.5f }
    val weft = FloatArray(threads) { 0.75f + random.nextFloat() * 0.5f }
    return FloatArray(TEXTURE_SIZE * TEXTURE_SIZE) { index ->
        val x = index % TEXTURE_SIZE
        val y = index / TEXTURE_SIZE
        val column = x / THREAD
        val row = y / THREAD
        val across = sin(PI.toFloat() * (x % THREAD + 0.5f) / THREAD)
        val along = sin(PI.toFloat() * (y % THREAD + 0.5f) / THREAD)
        val crossing = if ((column + row) % 2 == 0) across * warp[column] else along * weft[row]
        crossing * 0.9f - 0.55f + random.nextNormal() * 0.08f
    }
}

/** Adds [height] around a point between pixels, wrapping around the edges so the tile stays seamless. */
private fun FloatArray.stamp(x: Float, y: Float, height: Float) {
    val left = kotlin.math.floor(x).toInt()
    val top = kotlin.math.floor(y).toInt()
    val fx = x - left
    val fy = y - top
    fun add(column: Int, row: Int, share: Float) {
        this[row.mod(TEXTURE_SIZE) * TEXTURE_SIZE + column.mod(TEXTURE_SIZE)] += height * share
    }
    add(left, top, (1 - fx) * (1 - fy))
    add(left + 1, top, fx * (1 - fy))
    add(left, top + 1, (1 - fx) * fy)
    add(left + 1, top + 1, fx * fy)
}

private fun Random.nextNormal(): Float {
    val radius = sqrt(-2 * ln(1 - nextFloat()))
    return radius * cos(2 * PI.toFloat() * nextFloat())
}

private const val SEED = 26
private const val FIBRES = 130
private const val THREAD = 4
private const val MAX_ALPHA = 58f
