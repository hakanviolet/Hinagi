/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.menu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.ui.Look
import app.hinagi.ui.HinagiTheme
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.store.MenuState
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.ui.icons.R as iconsR
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.components.menu.store.MenuAction
import org.mozilla.fenix.components.menu.store.MenuAction.Navigate

@RunWith(AndroidJUnit4::class)
class PageMenuTest {
    @get:Rule val compose = createComposeRule()

    private val sent = mutableListOf<MenuEvent>()
    private val blocker = extension("Blocker", MenuItemIconRes(iconsR.drawable.mozac_ic_extension_24), badge = "12")

    @Before
    fun show() {
        val store =
            MenuStore(
                initialState = MenuState(pretendMenu(listOf(blocker))),
                middleware =
                    listOf { _, next, action ->
                        if (action is MenuEvent) sent += action
                        next(action)
                    },
            )
        compose.setContent { HinagiTheme(Look.Private) { PageMenu(store) } }
    }

    @Test
    fun `sends what is chosen`() {
        compose.onNodeWithContentDescription("Share").performClick()
        compose.onNodeWithText("Find in page").performClick()
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()

        assertEquals(listOf(Navigate.Share, MenuAction.FindInPage, Navigate.History, Navigate.Settings), sent)
    }

    @Test
    fun `opens an extension on a tap and its settings on a long press`() {
        val button = compose.onNodeWithContentDescription("Blocker, 12")

        button.performClick()
        button.performSemanticsAction(SemanticsActions.OnLongClick)

        assertEquals(listOf(MenuAction.WebExtensionActionClicked("Blocker", false), Settings("Blocker")), sent)
    }

    @Test
    fun `leads to all extensions and to more of them`() {
        compose.onNodeWithContentDescription("Manage extensions").performClick()
        compose.onNodeWithContentDescription("Discover more extensions").performClick()

        assertEquals(listOf(Navigate.ManageExtensions, Navigate.DiscoverMoreExtensions), sent)
    }

    @Test
    fun `replaces the last row by what is behind it`() {
        compose.onNodeWithText("Print").assertDoesNotExist()

        compose.onNodeWithText("More").performClick()

        compose.onNodeWithText("More").assertDoesNotExist()
        compose.onNodeWithText("Print").performClick()
        assertEquals(listOf(MenuAction.OnMoreMenuClicked, MenuAction.PrintRequested), sent)
    }

    @Test
    fun `tells what is on and what is not possible`() {
        compose.onNodeWithText("Desktop site").assertIsOn()
        compose.onNodeWithContentDescription("Forward").assertIsNotEnabled()
    }
}
