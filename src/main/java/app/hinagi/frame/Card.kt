/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import android.view.ViewOutlineProvider
import android.view.Window
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.updateLayoutParams
import app.hinagi.ui.Look
import app.hinagi.ui.Sizes
import kotlin.math.roundToInt

/** Makes this view look like a panel, at a [distance] from the edges of whatever it lies on, and [height] above it. */
internal fun View.floatAsCard(look: Look, distance: Dp = 10.dp, height: Dp = 8.dp) {
    val margin = context.pixels(distance)
    updateLayoutParams<MarginLayoutParams> { setMargins(margin, margin, margin, margin) }
    wearCard(look, Sizes.panelCorner)
    elevation = context.pixels(height).toFloat()
}

/** Gives this view the shape and the colours of a panel. */
internal fun View.wearCard(look: Look, corner: Dp) {
    fun shape() = GradientDrawable().apply { cornerRadius = corner.value * resources.displayMetrics.density }
    background = shape().apply { setColor(look.panel.toArgb()) }
    // The line goes on top. What lies on the card often has a background of its own.
    foreground = shape().apply { setStroke(context.pixels(1.dp), look.panelHairline.toArgb()) }
    // Some of Firefox's bars had none.
    outlineProvider = ViewOutlineProvider.BACKGROUND
    clipToOutline = true
}

/** Makes this view an ordinary one again. */
internal fun View.shedCard() {
    background = null
    foreground = null
    clipToOutline = false
}

/** Shows whatever the window shows behind the navigation bar as well, with nothing in between. */
internal fun Window.clearNavigationBar() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isNavigationBarContrastEnforced = false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        @Suppress("DEPRECATION")
        navigationBarColor = Color.TRANSPARENT
    }
}

internal fun Context.pixels(size: Dp): Int = (size.value * resources.displayMetrics.density).roundToInt()
