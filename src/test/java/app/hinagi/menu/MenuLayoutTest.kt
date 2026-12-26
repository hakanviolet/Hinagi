/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.menu

import mozilla.components.compose.base.text.Text
import mozilla.components.compose.menu.data.BannerMenuItem
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuItemSummary
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.compose.menu.ui.MenuItemState
import mozilla.components.ui.icons.R as iconsR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.store.MenuAction
import org.mozilla.fenix.components.menu.store.MenuAction.Navigate

class MenuLayoutTest {
    private val icon = MenuItemIconRes(iconsR.drawable.mozac_ic_extension_24)
    private val blocker = extension("Engelleyici", icon, badge = "12")
    private val reader = extension("Okuyucu", icon)

    private val MenuLayout.groupIds
        get() = groups.map { it.id }

    private val MenuLayout.events
        get() = groups.flatMap { it.items }.map { it.onClickEvent }

    @Test
    fun `puts what Firefox keeps at the bottom where it belongs on a card`() {
        val layout = MenuLayout.of(pretendMenu(listOf(blocker, reader)))

        assertEquals(Navigate.Back(viewHistory = false), layout.controls.first().onClickEvent)
        assertEquals(4, layout.controls.size)
        assertEquals(listOf(SignIn, Navigate.Settings), layout.footer.map { it.onClickEvent })
        assertEquals(listOf("tools", "library"), layout.groupIds)
    }

    @Test
    fun `shows extensions on their own instead of inside a row`() {
        val layout = MenuLayout.of(pretendMenu(listOf(blocker, reader)))

        assertEquals(listOf(blocker, reader), layout.extensions)
        assertTrue(layout.canManage)
        assertFalse(MenuAction.OnExtensionsMenuClicked in layout.events)
    }

    @Test
    fun `keeps the row that leads to the first extension`() {
        val layout = MenuLayout.of(pretendMenu(extensions = emptyList()))

        assertTrue(layout.extensions.isEmpty())
        assertFalse(layout.canManage)
        assertTrue(MenuAction.OnExtensionsMenuClicked in layout.events)
    }

    @Test
    fun `passes on what an extension needs, but not how many there are`() {
        val warning = MenuItemSummary(Text.String("Güncellemeyi incele"), MenuItemState.WARNING)
        val count = MenuItemSummary(Text.String("2 uzantı"))

        assertEquals(warning, MenuLayout.of(pretendMenu(listOf(blocker), warning)).notice)
        assertNull(MenuLayout.of(pretendMenu(listOf(blocker), count)).notice)
    }

    @Test
    fun `shows extensions in custom tabs, where they cannot be changed`() {
        val shown = StandardMenuItem(MenuItemTitle(Text.String("Engelleyici")), onClickEvent = null, icon = icon)
        val group =
            MenuItemsGroup.Row(
                "tools",
                listOf(
                    ExpandableMenuItem(
                        title = MenuItemTitle(Text.Resource(R.string.browser_menu_extensions)),
                        onClickEvent = MenuAction.OnExtensionsMenuClicked,
                        subMenuItems = listOf(shown),
                    )
                ),
            )

        val layout = MenuLayout.of(listOf(group))

        assertEquals(listOf(shown), layout.extensions)
        assertFalse(layout.canManage)
        assertTrue(layout.groups.isEmpty())
        assertTrue(layout.footer.isEmpty())
    }

    @Test
    fun `leaves out banners and the space they would take`() {
        val banner =
            BannerMenuItem(
                title = MenuItemTitle(Text.String("Varsayılan yap")),
                summary = MenuItemSummary(Text.String("Şimdi")),
                icon = icon,
                onClickEvent = Click,
                actionButtonText = Text.String("Tamam"),
                onDismissEvent = Click,
            )
        val menu = listOf(MenuItemsGroup.Row("banner", listOf(banner))) + pretendMenu(listOf(blocker))

        assertEquals(listOf("tools", "library"), MenuLayout.of(menu).groupIds)
    }

    @Test
    fun `needs nothing to be there`() {
        assertEquals(MenuLayout(), MenuLayout.of(emptyList()))
    }

    private object Click : MenuEvent
}
