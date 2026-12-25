/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.menu

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.menu.data.ExpandableMenuItem
import mozilla.components.compose.menu.data.MenuItemActionButton
import mozilla.components.compose.menu.data.MenuItemBadge
import mozilla.components.compose.menu.data.MenuItemSummary
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.MenuItemsGroup
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIcon
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.compose.menu.ui.MenuItemState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.store.MenuAction
import org.mozilla.fenix.components.menu.store.MenuAction.Navigate

/** The menu of a page as Firefox puts it together, with [extensions]. */
internal fun pretendMenu(extensions: List<StandardMenuItem>, notice: MenuItemSummary? = null): List<MenuItemsGroup> =
    listOf(
        MenuItemsGroup.Row(
            "tools",
            listOf(
                item(R.string.browser_menu_bookmark_this_page_2, iconsR.drawable.mozac_ic_bookmark_24, MenuAction.AddBookmark),
                item(R.string.browser_menu_find_in_page, iconsR.drawable.mozac_ic_search_24, MenuAction.FindInPage),
                StandardMenuItem(
                    title = MenuItemTitle(Text.Resource(R.string.browser_menu_desktop_site)),
                    onClickEvent = MenuAction.RequestDesktopSite,
                    role = Role.Switch,
                    icon = MenuItemIconRes(iconsR.drawable.mozac_ic_device_desktop_24),
                    badge = MenuItemBadge(Text.Resource(R.string.browser_feature_desktop_site_on), MenuItemState.ACTIVE),
                    state = MenuItemState.ACTIVE,
                ),
                ExpandableMenuItem(
                    title = MenuItemTitle(Text.Resource(R.string.browser_menu_extensions)),
                    onClickEvent = MenuAction.OnExtensionsMenuClicked,
                    subMenuItems =
                        extensions +
                            item(R.string.browser_menu_manage_extensions, iconsR.drawable.mozac_ic_settings_24, Navigate.ManageExtensions),
                    summary = notice,
                    icon = MenuItemIconRes(iconsR.drawable.mozac_ic_extension_24),
                ),
                ExpandableMenuItem(
                    title = MenuItemTitle(Text.Resource(R.string.browser_menu_more_settings)),
                    onClickEvent = MenuAction.OnMoreMenuClicked,
                    subMenuItems =
                        listOf(
                            item(R.string.browser_menu_translate_page_2, iconsR.drawable.mozac_ic_translate_24, Navigate.Translate),
                            item(R.string.browser_menu_print_2, iconsR.drawable.mozac_ic_print_24, MenuAction.PrintRequested),
                        ),
                    hideOnExpand = true,
                    icon = MenuItemIconRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24),
                ),
            ),
        ),
        MenuItemsGroup.Grid(
            "library",
            listOf(
                item(R.string.library_history, iconsR.drawable.mozac_ic_history_24, Navigate.History),
                item(R.string.library_bookmarks, iconsR.drawable.mozac_ic_bookmark_tray_fill_24, Navigate.Bookmarks),
                item(R.string.library_downloads, iconsR.drawable.mozac_ic_download_24, Navigate.Downloads),
                item(R.string.browser_menu_passwords, iconsR.drawable.mozac_ic_login_24, Navigate.Passwords),
            ),
        ),
        MenuItemsGroup.Row(
            "accounts_and_settings",
            listOf(
                item(R.string.browser_menu_sign_in, iconsR.drawable.mozac_ic_avatar_circle_24, SignIn),
                item(R.string.browser_menu_settings, iconsR.drawable.mozac_ic_settings_24, Navigate.Settings),
            ),
        ),
        MenuItemsGroup.Grid(
            "page_controls",
            listOf(
                item(R.string.browser_menu_back, iconsR.drawable.mozac_ic_back_24, Navigate.Back(viewHistory = false)),
                item(
                    R.string.browser_menu_forward,
                    iconsR.drawable.mozac_ic_forward_24,
                    Navigate.Forward(viewHistory = false),
                    MenuItemState.DISABLED,
                ),
                item(R.string.browser_menu_share, iconsR.drawable.mozac_ic_share_android_24, Navigate.Share),
                item(R.string.browser_menu_refresh, iconsR.drawable.mozac_ic_arrow_clockwise_24, Navigate.Reload(bypassCache = false)),
            ),
            isSticky = true,
        ),
    )

internal fun item(
    @StringRes title: Int,
    @DrawableRes icon: Int,
    event: MenuEvent?,
    state: MenuItemState = MenuItemState.DEFAULT,
) = StandardMenuItem(MenuItemTitle(Text.Resource(title)), event, icon = MenuItemIconRes(icon), state = state)

/** The button of an extension called [name], and the way to its settings. */
internal fun extension(name: String, icon: MenuItemIcon, badge: String? = null, needsReview: Boolean = false) =
    StandardMenuItem(
        title = MenuItemTitle(Text.String(name)),
        onClickEvent = MenuAction.WebExtensionActionClicked(name, isPageAction = false),
        summary = if (needsReview) MenuItemSummary(Text.String("Waiting for an update"), MenuItemState.WARNING) else null,
        icon = icon,
        badge = badge?.let { MenuItemBadge(Text.String(it)) },
        actionButton =
            MenuItemActionButton(
                icon = iconsR.drawable.mozac_ic_settings_24,
                contentDescription = Text.Resource(R.string.browser_menu_manage_extensions),
                onClickEvent = Settings(name),
            ),
    )

internal data class Settings(val extension: String) : MenuEvent

internal data object SignIn : MenuEvent
