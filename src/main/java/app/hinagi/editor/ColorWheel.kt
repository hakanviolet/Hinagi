/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.hinagi.color.Tint
import app.hinagi.color.swatch
import app.hinagi.ui.LocalLook
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * The hue of a tint is its direction from the middle, its strength the distance.
 *
 * Every tint has a handle. The largest one leads: moving it turns the others along, which keeps their harmony.
 */
@Composable
fun ColorWheel(tints: List<Tint>, label: String, onChange: (List<Tint>) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val disc = remember { renderDisc() }
    val current by rememberUpdatedState(tints)
    val change by rememberUpdatedState(onChange)

    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics { contentDescription = label }
            .pointerInput(Unit) {
                val middle = Offset(size.width / 2f, size.height / 2f)
                val radius = min(size.width, size.height) / 2f - HANDLE.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val nearest =
                        current.indices.minByOrNull { (current[it].place(middle, radius) - down.position).getDistance() }
                    val isOnHandle =
                        nearest != null &&
                            (current[nearest].place(middle, radius) - down.position).getDistance() < REACH.toPx()
                    // A touch anywhere else calls the leading tint.
                    val index = if (isOnHandle) nearest else 0
                    if (!isOnHandle) change(current.moved(0, tintAt(down.position - middle, radius)))
                    down.consume()
                    drag(down.id) {
                        it.consume()
                        change(current.moved(index, tintAt(it.position - middle, radius)))
                    }
                }
            }
    ) {
        val radius = size.minDimension / 2 - HANDLE.toPx()
        val rim = Path().apply { addOval(Rect(size.center, radius)) }
        clipPath(rim) {
            drawImage(
                image = disc,
                dstOffset = IntOffset((size.center.x - radius).toInt(), (size.center.y - radius).toInt()),
                dstSize = IntSize((radius * 2).toInt() + 1, (radius * 2).toInt() + 1),
            )
        }
        drawPath(rim, look.panelHairline, style = Stroke(1.dp.toPx()))
        tints.indices.reversed().forEach { index ->
            val tint = tints[index]
            val place = tint.place(size.center, radius)
            if (index > 0) drawLine(Color.White.copy(alpha = 0.6f), size.center, place, 1.5.dp.toPx())
            handle(place, if (index == 0) HANDLE.toPx() else HANDLE.toPx() * 0.72f, Color(tint.swatch().toArgb()))
        }
    }
}

private fun DrawScope.handle(center: Offset, radius: Float, color: Color) {
    drawCircle(Color.Black.copy(alpha = 0.18f), radius + 1.dp.toPx(), center + Offset(0f, 1.dp.toPx()))
    drawCircle(Color.White, radius, center)
    drawCircle(color, radius - 3.dp.toPx(), center)
}

/** Moves one tint. The others follow the first one around the wheel. */
internal fun List<Tint>.moved(index: Int, to: Tint): List<Tint> {
    if (isEmpty()) return listOf(to)
    val turn = to.hue - this[index].hue
    val fade = to.vivid - this[index].vivid
    return mapIndexed { i, tint ->
        when {
            i == index -> to
            index == 0 ->
                Tint(hue = (tint.hue + turn + 720f) % 360f, vivid = (tint.vivid + fade).coerceIn(MIN_VIVID, 1f))
            else -> tint
        }
    }
}

private fun Tint.place(middle: Offset, radius: Float): Offset {
    val angle = hue / 180f * PI.toFloat()
    return middle + Offset(cos(angle), sin(angle)) * (radius * vivid)
}

private fun tintAt(offset: Offset, radius: Float): Tint {
    val hue = (atan2(offset.y, offset.x) / PI.toFloat() * 180f + 360f) % 360f
    return Tint(hue, (offset.getDistance() / radius).coerceIn(MIN_VIVID, 1f))
}

private fun renderDisc(): ImageBitmap {
    val half = DISC / 2f
    val edges = Array(360) { Tint(it.toFloat(), 1f).swatch() }
    val pixels =
        IntArray(DISC * DISC) { index ->
            val x = index % DISC + 0.5f - half
            val y = index / DISC + 0.5f - half
            val edge = edges[((atan2(y, x) / PI.toFloat() * 180f + 360f) % 360f).toInt()]
            edge.withChroma(edge.chroma * min(1f, hypot(x, y) / half)).toArgb()
        }
    return Bitmap.createBitmap(pixels, DISC, DISC, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private const val DISC = 160
private const val MIN_VIVID = 0.08f
private val HANDLE = 14.dp
private val REACH = 30.dp
