/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.screens.stage
import app.hinagi.ui.Backdrop
import app.hinagi.ui.Look
import app.hinagi.ui.PageFrame
import io.mockk.every
import io.mockk.mockk
import mozilla.components.compose.browser.toolbar.concept.PageOrigin
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarInteraction.BrowserToolbarEvent
import mozilla.components.compose.browser.toolbar.store.DisplayState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The sidebar at the start of the window, and at the end of it. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class SideTest {
    @get:Rule val compose = createComposeRule()

    private val look = Look(Preset.DAWN.field, isDark = false)
    private val display =
        DisplayState(pageOrigin = PageOrigin(R.string.hinagi_address_hint, null, null, onClick = object : BrowserToolbarEvent {}))

    private fun bounds(label: String) = compose.onNodeWithContentDescription(label).getBoundsInRoot()

    @Test
    fun `the button of the sidebar is on its side`() {
        compose.stage(look) { PageDock(it, display, DockActions({}, {}, {}, {})) }
        assertTrue(bounds("Show the sidebar").right < bounds("New tab").left)
    }

    @Test
    fun `the button changes sides with the sidebar`() {
        compose.stage(look) { PageDock(it, display, DockActions({}, {}, {}, {}), isSidebarAtEnd = true) }
        assertTrue(bounds("New tab").right < bounds("Show the sidebar").left)
    }

    @Test
    fun `a card at the end keeps its distance from that edge`() {
        compose.stage(look) { backdrop ->
            SidebarCard(backdrop, Modifier.align(Alignment.TopEnd).width(340.dp), isAtEnd = true) {
                Box(Modifier.width(400.dp)) { Text("inside") }
            }
        }
        val card = compose.onNodeWithText("inside").getBoundsInRoot()
        assertEquals(72f, card.left.value, 0.5f)
    }

    @Test
    fun `a long press on the button for a new tab offers more`() {
        val chosen = mutableListOf<NewTabChoice>()
        var opened = 0
        val actions =
            DockActions({}, {}, { opened++ }, {}, { listOf(NewTabChoice.REOPEN, NewTabChoice.COPIED_LINK) }, chosen::add)
        compose.stage(look) { PageDock(it, display, actions) }
        compose.onNodeWithContentDescription("New tab").performTouchInput { longClick() }
        compose.onNodeWithText("New private tab").assertDoesNotExist()
        compose.onNodeWithText("Reopen closed tab").performClick()

        assertEquals(listOf(NewTabChoice.REOPEN), chosen)
        assertEquals(0, opened)
        compose.onNodeWithText("Reopen closed tab").assertDoesNotExist()
    }

    /** The margins of the page at its start and its end. */
    private fun margins(isPinned: Boolean, isAtEnd: Boolean): Pair<Int, Int> {
        val context = RuntimeEnvironment.getApplication()
        val shell = mockk<Shell>()
        every { shell.isSidebarPinned } returns isPinned
        every { shell.isSidebarAtEnd } returns isAtEnd
        every { shell.backdrop } returns Backdrop(1f)
        val parent = FrameLayout(context)
        val frame = PageFrame(context)
        val page = View(context)
        parent.addView(frame)
        parent.addView(page)
        layOutCard(shell, 0, frame, page)
        return (page.layoutParams as MarginLayoutParams).run { marginStart to marginEnd }
    }

    @Test
    fun `the page keeps its distance from the edge the sidebar is not at`() {
        val margin = margins(isPinned = false, isAtEnd = false).first
        assertTrue(margin > 0)
        assertEquals(margin to margin, margins(isPinned = false, isAtEnd = true))
        assertEquals(0 to margin, margins(isPinned = true, isAtEnd = false))
        assertEquals(margin to 0, margins(isPinned = true, isAtEnd = true))
    }
}
