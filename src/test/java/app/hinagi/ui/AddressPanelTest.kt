/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.compose.browser.toolbar.BrowserEditToolbar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Typing is faster than the round trip of what was typed through the store, above all on a slow phone. */
@RunWith(AndroidJUnit4::class)
class AddressPanelTest {
    @get:Rule val compose = createComposeRule()

    private var query by mutableStateOf("")
    private val edits = mutableListOf<String>()
    private val field = compose.onNode(hasSetTextAction())

    private fun show() =
        compose.setContent {
            HinagiTheme(Look.Private) {
                BrowserEditToolbar(query = query, hint = "", onUrlEdit = { edits += it.current }, onInteraction = {})
            }
        }

    private fun type(text: String) = text.forEach { field.performTextInput(it.toString()) }

    private fun answer(text: String) {
        query = text
        compose.waitForIdle()
    }

    @Test
    fun `late answers do not take back what was typed since`() {
        show()
        type("erik")
        for (late in edits.toList()) {
            answer(late)
            field.assertTextEquals("erik")
        }

        assertEquals(listOf("e", "er", "eri", "erik"), edits)
    }

    @Test
    fun `answers may be left out`() {
        show()
        type("eri")
        answer("er")
        type("k")
        answer("erik")

        field.assertTextEquals("erik")
    }

    @Test
    fun `text from elsewhere still replaces what was typed`() {
        show()
        type("er")
        answer("er")
        answer("erik ağacı")

        field.assertTextEquals("erik ağacı")
    }
}
