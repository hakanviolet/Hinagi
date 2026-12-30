/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import androidx.compose.ui.unit.dp
import androidx.core.view.isVisible
import androidx.core.view.marginBottom
import androidx.core.view.marginEnd
import androidx.core.view.marginStart
import androidx.core.view.marginTop
import androidx.core.view.updateLayoutParams
import androidx.core.view.updateMarginsRelative
import app.hinagi.frame.floatAsCard
import app.hinagi.frame.wearCard
import app.hinagi.split.Panes
import app.hinagi.ui.Look
import app.hinagi.ui.PageFrame
import app.hinagi.ui.Sizes
import org.mozilla.fenix.R
import org.mozilla.fenix.databinding.FragmentBrowserBinding

/**
 * Lays the page out as a card on the backdrop.
 *
 * @param dockHeight Room to leave for the dock in pixels, 0 if the page runs underneath it.
 */
internal fun FragmentBrowserBinding.layOutPage(shell: Shell, dockHeight: Int) {
    (engineView as Panes).isAlone = false
    layOutCard(shell, dockHeight, pageFrame, swipeRefresh, tabReloadCover, splitLayer)
    root.findViewById<View>(R.id.crash_reporter_view)?.let(::moveOverPage)
}

/** Puts [screen] on the card of the page. It is shown when there is no page. */
internal fun FragmentBrowserBinding.putOnPage(screen: View, look: Look) {
    moveOverPage(screen)
    screen.wearCard(look, Sizes.pageCorner)
}

private fun FragmentBrowserBinding.moveOverPage(screen: View) {
    screen.updateLayoutParams<MarginLayoutParams> {
        updateMarginsRelative(pageFrame.marginStart, pageFrame.marginTop, pageFrame.marginEnd, pageFrame.marginBottom)
    }
}

/** Lays out a card made of [frame] and the [pages] below it. */
internal fun layOutCard(shell: Shell, dockHeight: Int, frame: PageFrame, vararg pages: View) {
    val margin = (Sizes.pageMargin.value * frame.resources.displayMetrics.density).toInt()
    for (view in listOf(frame, *pages)) {
        view.updateLayoutParams<MarginLayoutParams> {
            // The sidebar keeps its own distance.
            marginStart = if (shell.isSidebarPinned && !shell.isSidebarAtEnd) 0 else margin
            marginEnd = if (shell.isSidebarPinned && shell.isSidebarAtEnd) 0 else margin
            topMargin = 0
            bottomMargin = if (shell.isSidebarPinned) maxOf(margin, dockHeight) else dockHeight
        }
    }
    frame.show(shell.backdrop)
    frame.isVisible = true
}

/** Lets the page have all of the screen, for videos and the like. */
internal fun FragmentBrowserBinding.fillScreen() {
    (engineView as Panes).isAlone = true
    pageFrame.isVisible = false
    spread(swipeRefresh, tabReloadCover)
}

/** Lets the bars that Firefox puts across the page, right above its toolbar, float over the page as cards. */
internal fun FragmentBrowserBinding.floatBars(look: Look) {
    for (id in BARS) root.findViewById<View>(id)?.floatAsCard(look, Sizes.pageMargin + 10.dp)
}

private val BARS =
    listOf(
        R.id.loginSelectBar,
        R.id.addressSelectBar,
        R.id.creditCardSelectBar,
        R.id.suggestStrongPasswordBar,
        R.id.translationsBanner,
        R.id.readerViewControlsBar,
    )

/** Takes the margins of a card away. They were given for start and end, which would win over left and right. */
internal fun spread(vararg pages: View) {
    for (view in pages) view.updateLayoutParams<MarginLayoutParams> { updateMarginsRelative(0, 0, 0, 0) }
}
