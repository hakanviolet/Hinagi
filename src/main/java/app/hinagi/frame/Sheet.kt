/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.app.Dialog
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.hinagi.ui.Look
import com.google.android.material.R as materialR
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Lets what this dialog shows float above the lower edge of the screen, as a card, instead of growing out of it. Dialogs
 * that sit anywhere else stay as they are.
 *
 * The sheets themselves are transparent, see `sheets.xml`.
 */
internal fun Dialog.floatAsCard(look: Look) {
    val sheet = sheet ?: return
    window?.letShineThrough()
    sheet.clipChildren = false
    sheet.clipToPadding = false
    // Most of these windows end where the navigation bar begins, and the shadow of the card has to end before that.
    sheet.getChildAt(0)?.floatAsCard(look, height = if (this is BottomSheetDialog) 8.dp else 4.dp)
}

/** What the content lies on, if this is a dialog at the lower edge of the screen. */
private val Dialog.sheet: ViewGroup?
    get() {
        if (this is BottomSheetDialog) return findViewById(materialR.id.design_bottom_sheet)
        val window = window ?: return null
        if (window.attributes.gravity and Gravity.VERTICAL_GRAVITY_MASK != Gravity.BOTTOM) return null
        window.limitWidth()
        return window.findViewById(android.R.id.content)
    }

/** These windows are as wide as the screen, which is too wide for a card on a tablet. */
private fun Window.limitWidth() {
    val limit = context.pixels(WIDEST)
    if (context.resources.displayMetrics.widthPixels > limit) setLayout(limit, ViewGroup.LayoutParams.WRAP_CONTENT)
}

/** Around a card there is nothing but the page, dimmed. That goes for the navigation bar, too. */
private fun Window.letShineThrough() {
    clearNavigationBar()
    WindowCompat.getInsetsController(this, decorView).isAppearanceLightNavigationBars = false
    setDimAmount(DIM)
}

private const val DIM = 0.36f
private val WIDEST = 560.dp
