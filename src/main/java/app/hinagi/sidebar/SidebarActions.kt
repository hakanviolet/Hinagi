/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import app.hinagi.feed.Story
import app.hinagi.space.Feed

/** Places the sidebar leads to besides tabs. */
enum class Place {
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    PASSWORDS,
    EXTENSIONS,
    SYNCED_TABS,
    ARCHIVE,
    SETTINGS,
}

/** Where a dragged entry can be let go. */
sealed interface Slot {
    data class Beside(val entry: Entry, val below: Boolean) : Slot

    /** In a folder, as the first site there or as the last. */
    data class Inside(val folderId: String, val first: Boolean) : Slot

    /** After the last pinned site that is in no folder, also when there is none yet. */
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

    /** Silences the tab of [entry], or lets it be heard again. */
    fun toggleMute(entry: Entry)

    /** Pauses what plays in the tab of [entry], or goes on with it. */
    fun togglePlaying(entry: Entry)

    fun playPrevious(entry: Entry)

    fun playNext(entry: Entry)

    /** Ends what plays in the tab of [entry]. The tab stays. */
    fun stopPlaying(entry: Entry)

    fun pin(entry: Entry, essential: Boolean)

    fun unpin(entry: Entry)

    /** Takes a pinned site back to the address it is pinned at. */
    fun returnToPin(entry: Entry)

    /** Pins the address a pinned site is at now instead of the old one. */
    fun repin(entry: Entry)

    /** Puts all of [line] somewhere else in its Space, which may pin or unpin it. */
    fun drop(line: Line, slot: Slot)

    /** Asks for the name of a pinned site. */
    fun rename(entry: Entry)

    /** Adds a folder to a Space, with [entry] in it if there is one, and asks for its name. */
    fun addFolder(spaceId: String, entry: Entry? = null)

    fun toggleFolder(folderId: String)

    fun renameFolder(folderId: String)

    /** Puts a folder right above or below another one. */
    fun placeFolder(folderId: String, targetId: String, below: Boolean)

    /** Takes a folder away and leaves what was in it pinned. */
    fun removeFolder(folderId: String)

    /** Asks for the address of a feed and adds a live folder with it to a Space. */
    fun addLiveFolder(spaceId: String)

    /** Changes what a live folder shows. */
    fun setFeed(folderId: String, feed: Feed)

    /** Asks for what is new in a live folder now. */
    fun refreshFolder(folderId: String)

    /** Opens a story from a live folder in a tab. */
    fun openStory(folderId: String, story: Story)

    /** Shows a story from a live folder without opening a tab. */
    fun peekAtStory(folderId: String, story: Story)

    /** Puts [entry] into a folder of its Space, which pins it, or out of the one it is in. */
    fun moveToFolder(entry: Entry, folderId: String?)

    fun moveToSpace(entry: Entry, spaceId: String)

    /** Lets the site of [entry] always open in a Space, or wherever it is opened if that is null. */
    fun openSiteIn(spaceId: String?, entry: Entry)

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
