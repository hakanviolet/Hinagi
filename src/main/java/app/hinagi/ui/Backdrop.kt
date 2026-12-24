/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import app.hinagi.color.ColorField
import app.hinagi.color.TEXTURE_SIZE
import app.hinagi.color.Tone
import app.hinagi.color.textureTile
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.max

/**
 * The coloured sheet the whole window lies on.
 *
 * It is the window's background, and views in front of the page can [fill] a shape with the part of it that lies
 * behind them. The dock and the corners of the page look like they belong to the backdrop because of that, although
 * the page runs underneath.
 *
 * @param density Pixels per dp, to keep the texture the same size on every screen.
 */
class Backdrop(private val density: Float) : Drawable() {
    private var lower = Sheet(ColorField(), Tone.PAPER)
    private var upper: Sheet? = null
    private var blend = 0f

    /** The line around whatever lies on the backdrop. */
    var edge = Color.TRANSPARENT

    private val sheets = object : LruCache<Pair<ColorField, Tone>, Sheet>(CACHED_SHEETS) {}
    private val followers = Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    /** Changes whenever the backdrop does, so that anything drawing it from Compose is redrawn. */
    private var version by mutableIntStateOf(0)

    fun show(field: ColorField, tone: Tone) = blend(field, field, 0f, tone)

    /** Shows [from], with [to] fading in over it as [amount] goes from 0 to 1. */
    fun blend(from: ColorField, to: ColorField, amount: Float, tone: Tone) {
        val nextLower = sheet(if (amount >= 1f) to else from, tone)
        val nextUpper = if (amount <= 0f || amount >= 1f || from == to) null else sheet(to, tone)
        if (nextLower === lower && nextUpper === upper && amount == blend) return
        lower = nextLower
        upper = nextUpper
        blend = amount
        version++
        invalidateSelf()
        followers.forEach(View::invalidate)
    }

    /** Redraws [view] whenever the backdrop changes. */
    fun follow(view: View) = followers.add(view)

    fun unfollow(view: View) = followers.remove(view)

    /** Paints the inside of [path], whose origin is at [x], [y] in the window. */
    fun fill(canvas: Canvas, path: Path, x: Float, y: Float) {
        version // Read so that Compose knows this drawing depends on it.
        if (bounds.isEmpty) return
        lower.fill(canvas, path, bounds, x, y, 1f)
        upper?.fill(canvas, path, bounds, x, y, blend)
    }

    override fun draw(canvas: Canvas) {
        lower.fill(canvas, bounds, 1f)
        upper?.fill(canvas, bounds, blend)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE

    override fun onBoundsChange(bounds: Rect) {
        version++
    }

    private fun sheet(field: ColorField, tone: Tone): Sheet {
        val key = field to tone
        return sheets.get(key) ?: Sheet(field, tone).also { sheets.put(key, it) }
    }

    /** One field, ready to paint. */
    private inner class Sheet(field: ColorField, tone: Tone) {
        private val color =
            BitmapShader(
                Bitmap.createBitmap(field.render(COLUMNS, ROWS, tone), COLUMNS, ROWS, Bitmap.Config.ARGB_8888),
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        private val texture =
            textureTile(field.texture, field.textureStrength)?.let { tile ->
                BitmapShader(
                    Bitmap.createBitmap(tile, TEXTURE_SIZE, TEXTURE_SIZE, Bitmap.Config.ARGB_8888),
                    Shader.TileMode.REPEAT,
                    Shader.TileMode.REPEAT,
                )
            }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        private val matrix = Matrix()

        fun fill(canvas: Canvas, window: Rect, alpha: Float) =
            paint(window, 0f, 0f, alpha) { canvas.drawRect(window, paint) }

        fun fill(canvas: Canvas, path: Path, window: Rect, x: Float, y: Float, alpha: Float) =
            paint(window, x, y, alpha) { canvas.drawPath(path, paint) }

        private inline fun paint(window: Rect, x: Float, y: Float, alpha: Float, draw: () -> Unit) {
            paint.alpha = (alpha * 255).toInt()
            matrix.setScale(window.width().toFloat() / COLUMNS, window.height().toFloat() / ROWS)
            matrix.postTranslate(window.left - x, window.top - y)
            color.setLocalMatrix(matrix)
            paint.shader = color
            draw()
            if (texture != null) {
                val scale = max(1f, density / TEXTURE_DENSITY)
                matrix.setScale(scale, scale)
                matrix.postTranslate(window.left - x, window.top - y)
                texture.setLocalMatrix(matrix)
                paint.shader = texture
                draw()
            }
        }
    }

    private companion object {
        const val COLUMNS = 36
        const val ROWS = 64
        const val CACHED_SHEETS = 6
        const val TEXTURE_DENSITY = 2f
    }
}

/** Fills the shape that [outline] draws for a given size with whatever part of [backdrop] is behind it. */
fun Modifier.backdrop(
    backdrop: Backdrop,
    outline: ComposePath.(size: Size, direction: LayoutDirection) -> Unit,
): Modifier = composed {
    val view = LocalView.current
    var inView by remember { mutableStateOf(Offset.Zero) }
    var viewInWindow by remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(view) {
        // Views are moved around without being laid out again, for example when the dock scrolls away.
        val listener = OnMove(view) { x, y -> viewInWindow = Offset(x, y) }
        onDispose { listener.stop() }
    }
    onGloballyPositioned { inView = it.positionInRoot() }
        .drawWithCache {
            val path = ComposePath().apply { outline(size, layoutDirection) }.asAndroidPath()
            onDrawBehind {
                val position = viewInWindow + inView
                drawIntoCanvas { backdrop.fill(it.nativeCanvas, path, position.x, position.y) }
            }
        }
}

/** Reports where [view] is in the window, now and before every frame in which that has changed. */
internal class OnMove(private val view: View, private val report: (x: Float, y: Float) -> Unit) :
    ViewTreeObserver.OnPreDrawListener {
    private val location = IntArray(2)
    private var x = Int.MIN_VALUE
    private var y = Int.MIN_VALUE

    init {
        view.viewTreeObserver.addOnPreDrawListener(this)
        onPreDraw()
    }

    override fun onPreDraw(): Boolean {
        view.getLocationInWindow(location)
        if (location[0] != x || location[1] != y) {
            x = location[0]
            y = location[1]
            report(x.toFloat(), y.toFloat())
        }
        return true
    }

    fun stop() = view.viewTreeObserver.removeOnPreDrawListener(this)
}
