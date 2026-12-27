/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

/** Places the sidebar leads to besides tabs. */
enum class Place {
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    PASSWORDS,
    EXTENSIONS,
    SYNCED_TABS,
    SETTINGS,
}

/** Where a dragged entry can be let go. */
sealed interface Slot {
    data class Beside(val entry: Entry, val below: Boolean) : Slot

    /** After the last pinned site, also when there is none yet. */
    data object Pinned : Slot

    /** Before the first tab, also when there is none. */
    data object Tabs : Slot
}

/** Everything that can be done from the sidebar. */
interface SidebarActions {
    fun hide()

    fun back()

    fun forward()

    fun reload()

    fun stop()

    fun editAddress()

    fun showSiteInfo()

    fun showPageMenu()

    fun newTab()

    fun open(entry: Entry)

    /** Closes the tab of [entry]. A pinned site stays where it is. */
    fun close(entry: Entry)

    fun undoClose()

    fun pin(entry: Entry, essential: Boolean)

    fun unpin(entry: Entry)

    /** Takes a pinned site back to the address it is pinned at. */
    fun returnToPin(entry: Entry)

    /** Pins the address a pinned site is at now instead of the old one. */
    fun repin(entry: Entry)

    /** Puts [entry] somewhere else in its Space, which may pin or unpin it. */
    fun drop(entry: Entry, slot: Slot)

    fun moveToSpace(entry: Entry, spaceId: String)

    fun duplicate(entry: Entry)

    fun copyLink(entry: Entry)

    fun share(entry: Entry)

    /** Shows [entry] next to the page on screen. */
    fun split(entry: Entry)

    fun endSplit(entry: Entry)

    /** Opens another window with a Space and nothing else in it. */
    fun openWindow(spaceId: String)

    /** Shows [entry] in a window of its own instead of this one. */
    fun moveToWindow(entry: Entry)

    /** Closes every tab of a Space that is not pinned. */
    fun closeTabs(spaceId: String)

    /**
     * Follows a finger that pulls from one Space to the next.
     *
     * @param position Index of the Space in view, with a fraction while in between two.
     */
    fun pullSpaces(position: Float)

    fun showSpace(spaceId: String)

    fun showPrivateTabs()

    fun addSpace()

    fun editSpace(spaceId: String)

    fun moveSpace(spaceId: String, by: Int)

    fun removeSpace(spaceId: String)

    fun visit(place: Place)

    /** Opens the page of the newest version of the app. */
    fun showNewVersion()

    /** Says no more about this version. */
    fun dismissNewVersion()
}
