/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.menu

import mozilla.components.compose.menu.data.BannerMenuItem
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemSummary
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.ui.MenuItemState
import org.mozilla.fenix.components.menu.store.MenuAction

/**
 * Where the entries of one of Firefox's menus go on the card.
 *
 * @property controls What moves through pages. Firefox keeps these next to its toolbar, wherever that is. Here they are
 *   always on top.
 * @property extensions What the installed extensions offer for this page.
 * @property notice What one of the extensions needs from the user.
 * @property canManage Whether the extensions can be changed from this menu. Custom tabs only show them.
 * @property groups Everything else, in Firefox's order.
 * @property footer The account and the settings.
 */
internal data class MenuLayout(
    val controls: List<MenuItem> = emptyList(),
    val extensions: List<StandardMenuItem> = emptyList(),
    val notice: MenuItemSummary? = null,
    val canManage: Boolean = false,
    val groups: List<MenuItemsGroup> = emptyList(),
    val footer: List<MenuItem> = emptyList(),
) {
    companion object {
        fun of(groups: List<MenuItemsGroup>): MenuLayout {
            val controls = groups.firstOrNull { it.isSticky && it is MenuItemsGroup.Grid }
            val footer = groups.lastOrNull { group -> group.items.any { it.onClickEvent == MenuAction.Navigate.Settings } }
            val extensions = groups.firstNotNullOfOrNull { group -> group.items.firstOrNull { it.listsExtensions } }
            val entries = (extensions as? ExpandableMenuItem)?.subMenuItems.orEmpty()
            return MenuLayout(
                controls = controls?.items.orEmpty(),
                extensions = entries.filter { it.isExtension },
                notice = extensions?.summary?.takeIf { it.state == MenuItemState.WARNING },
                canManage = entries.any { !it.isExtension },
                groups =
                    (groups - setOfNotNull(controls, footer)).mapNotNull { group ->
                        // Banners ask for something. This menu only answers.
                        group.with(group.items.filter { it != extensions && it !is BannerMenuItem })
                    },
                footer = footer?.items.orEmpty(),
            )
        }

        /** Whether this leads to extensions that are there. It leads to recommended ones as long as there are none. */
        private val MenuItem.listsExtensions: Boolean
            get() =
                this is ExpandableMenuItem &&
                    onClickEvent == MenuAction.OnExtensionsMenuClicked &&
                    subMenuItems.any { it.isExtension }

        /** In custom tabs, extensions are shown but do nothing. */
        private val StandardMenuItem.isExtension: Boolean
            get() = onClickEvent == null || onClickEvent is MenuAction.WebExtensionActionClicked

        private fun MenuItemsGroup.with(items: List<MenuItem>): MenuItemsGroup? =
            when {
                items.isEmpty() -> null
                this is MenuItemsGroup.Grid -> copy(items = items)
                this is MenuItemsGroup.Row -> copy(items = items)
                else -> null
            }
    }
}
