/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import app.hinagi.color.ColorField
import app.hinagi.sidebar.siteOf
import java.util.UUID
import kotlinx.serialization.Serializable
import mozilla.components.browser.state.state.TabSessionState

/**
 * A set of tabs with a look of its own.
 *
 * @property symbol Either the name of a [Symbol] or a single emoji.
 * @property ownLogins Whether sites opened here get their own cookies, separate from every other Space.
 */
@Serializable
data class Space(
    val name: String,
    val symbol: String,
    val field: ColorField = ColorField(),
    val ownLogins: Boolean = false,
    val id: String = UUID.randomUUID().toString(),
) {
    /** The engine's name for this Space's own cookie jar, whether it is in use or not. */
    val jar: String
        get() = "hinagi-$id"

    /** The cookie jar for sites opened here, null for the shared one. */
    val contextId: String?
        get() = if (ownLogins) jar else null
}

/**
 * Holds some of the sites that are pinned in a Space. Folders stand above the sites that are in none.
 *
 * @property feed What fills the folder by itself. No site can be put into such a live folder.
 */
@Serializable
data class Folder(
    val name: String,
    val spaceId: String,
    val isOpen: Boolean = true,
    val id: String = UUID.randomUUID().toString(),
    val feed: Feed? = null,
)

/**
 * Where a live folder gets what is in it.
 *
 * @property url An RSS or Atom feed.
 * @property count How many of the newest stories the folder is for.
 * @property keepsOpened Whether a story stays in the folder once it was opened.
 */
@Serializable data class Feed(val url: String, val count: Int = 5, val keepsOpened: Boolean = false)

/**
 * A site that keeps its place in the sidebar whether it is open or not.
 *
 * @property spaceId The Space it is pinned in, or null for an Essential, which shows up in all of them.
 * @property tabId The tab it was last opened in. That tab may be long gone.
 * @property name What it was called by hand. Without that it goes by the title of its page.
 * @property folderId The folder it is in, if any.
 */
@Serializable
data class Pin(
    val url: String,
    val title: String,
    val spaceId: String? = null,
    val tabId: String? = null,
    val id: String = UUID.randomUUID().toString(),
    val name: String? = null,
    val folderId: String? = null,
) {
    val isEssential: Boolean
        get() = spaceId == null
}

/**
 * A tab that was put away because nobody opened it for a while.
 *
 * @property spaceId The Space it was in, and goes back to.
 * @property seenAt When it was last on screen, in milliseconds since 1970.
 */
@Serializable
data class ArchivedTab(
    val url: String,
    val title: String,
    val spaceId: String,
    val seenAt: Long,
    val id: String = UUID.randomUUID().toString(),
)

/**
 * Which tab belongs where. Holds ids only; the tabs themselves live in the BrowserStore.
 *
 * @property homes Tab id to Space id.
 * @property recent Space id to the tab last looked at there.
 * @property archive What was put away, starting with the tab that was seen last.
 * @property archiveAfter How many hours a tab may go unopened before it is put away. With 0, all of them stay.
 * @property sites Host to the id of the Space it always opens in. A host stands for everything below it as well.
 */
@Serializable
data class Layout(
    val spaces: List<Space>,
    val activeId: String,
    val pins: List<Pin> = emptyList(),
    val homes: Map<String, String> = emptyMap(),
    val recent: Map<String, String> = emptyMap(),
    val folders: List<Folder> = emptyList(),
    val archive: List<ArchivedTab> = emptyList(),
    val archiveAfter: Int = 0,
    val sites: Map<String, String> = emptyMap(),
) {
    val active: Space
        get() = space(activeId) ?: spaces.first()

    val activeIndex: Int
        get() = spaces.indexOfFirst { it.id == activeId }.coerceAtLeast(0)

    val essentials: List<Pin>
        get() = pins.filter { it.isEssential }

    fun space(id: String?) = spaces.firstOrNull { it.id == id }

    fun folder(id: String?) = folders.firstOrNull { it.id == id }

    fun foldersIn(spaceId: String) = folders.filter { it.spaceId == spaceId }

    fun pinsInside(folder: Folder) = pins.filter { it.isInside(folder) }

    /** What is pinned in a Space and in no folder. */
    fun loosePinsIn(spaceId: String): List<Pin> {
        val folders = foldersIn(spaceId)
        return pins.filter { pin -> pin.spaceId == spaceId && folders.none { pin.isInside(it) } }
    }

    /** Everything that is pinned in a Space, from the top of the sidebar to the bottom. */
    fun pinsIn(spaceId: String) = foldersIn(spaceId).flatMap(::pinsInside) + loosePinsIn(spaceId)

    fun pinOf(tabId: String) = pins.firstOrNull { it.tabId == tabId }

    /** The Space [tabId] belongs to, or null if it is an Essential or unknown. */
    fun homeOf(tabId: String): String? {
        val pin = pinOf(tabId)
        return if (pin != null) pin.spaceId else homes[tabId]
    }

    /** Those of [openTabs] that the active Space shows, from the top of the sidebar to the bottom. */
    fun inOrder(openTabs: List<String>): List<String> {
        val pinned = (essentials + pinsIn(active.id)).mapNotNull { it.tabId }.filter { it in openTabs }
        return pinned + openTabs.filter { homes[it] == active.id && pinOf(it) == null }.asReversed()
    }

    /** Whether [tabId] is visible while [spaceId] is active. */
    fun isIn(spaceId: String, tabId: String): Boolean {
        val pin = pinOf(tabId)
        return if (pin != null) pin.isEssential || pin.spaceId == spaceId else homes[tabId] == spaceId
    }

    /** Files a newly opened tab in [spaceId] if that is given, next to its parent, or else in the active Space. */
    fun adopt(tabId: String, parentId: String? = null, spaceId: String? = null): Layout {
        if (tabId in homes || pinOf(tabId) != null) return this
        val home = space(spaceId ?: parentId?.let(::homeOf)) ?: active
        return copy(homes = homes + (tabId to home.id))
    }

    /** The host in [sites] that speaks for [url]. The closest one counts, so "mail.a.example" goes before "a.example". */
    private fun hostFor(url: String): String? {
        val host = siteOf(url.lowercase())?.removeSuffix(".") ?: return null
        return generateSequence(host) { it.substringAfter('.', "").ifEmpty { null } }.firstOrNull { it in sites }
    }

    /** The Space that the site of [url] always opens in, if one was chosen. */
    fun spaceFor(url: String): Space? = space(sites[hostFor(url)])

    fun sitesOf(spaceId: String) = sites.filterValues { it == spaceId }.keys.sorted()

    /** Lets the site of [url] always open in a Space, or wherever it is opened if that is null. */
    fun openSiteIn(spaceId: String?, url: String): Layout {
        if (spaceId == null) return copy(sites = sites - hostFor(url).orEmpty())
        val host = siteOf(url.lowercase())?.removeSuffix(".")
        return if (host == null || space(spaceId) == null) this else copy(sites = sites + (host to spaceId))
    }

    /** Whether [url] must not be shown in [tab], because its site opens in another Space or with other logins. */
    fun leadsAway(url: String, tab: TabSessionState): Boolean {
        val target = spaceFor(url) ?: return false
        return !tab.content.private && (!isIn(target.id, tab.id) || tab.contextId != target.contextId)
    }

    /** Records that [tabId] is on screen and brings its Space forward. */
    fun visit(tabId: String): Layout {
        val pin = pinOf(tabId)
        val home = if (pin?.isEssential == true) active.id else homeOf(tabId) ?: return this
        return copy(activeId = home, recent = recent + (home to tabId))
    }

    fun activate(spaceId: String) = if (space(spaceId) == null) this else copy(activeId = spaceId)

    fun moveTab(tabId: String, spaceId: String): Layout {
        if (space(spaceId) == null) return this
        return copy(
            pins =
                pins.map {
                    if (it.tabId == tabId && !it.isEssential && it.spaceId != spaceId) {
                        it.copy(spaceId = spaceId, folderId = null)
                    } else {
                        it
                    }
                },
            homes = homes + (tabId to spaceId),
            recent = recent.filterValues { it != tabId },
        )
    }

    /** Pins an open tab to the active Space, or to all of them if [essential]. */
    fun pin(tabId: String, url: String, title: String, essential: Boolean): Layout {
        val spaceId = if (essential) null else homeOf(tabId) ?: active.id
        val existing = pinOf(tabId)
        return if (existing != null) {
            copy(pins = pins.filter { it.id != existing.id } + existing.copy(spaceId = spaceId, folderId = null))
        } else {
            copy(pins = pins + Pin(url = url, title = title, spaceId = spaceId, tabId = tabId))
        }
    }

    /** Forgets a pin. If its tab is open it stays, as an ordinary tab. */
    fun unpin(pinId: String): Layout {
        val pin = pins.firstOrNull { it.id == pinId } ?: return this
        val home = pin.spaceId ?: active.id
        return copy(
            pins = pins - pin,
            homes = if (pin.tabId == null) homes else homes + (pin.tabId to home),
        )
    }

    fun updatePin(pinId: String, change: (Pin) -> Pin) =
        copy(pins = pins.map { if (it.id == pinId) change(it) else it })

    /** Files a pin under another Space, or under none to make it an Essential. It goes to the end there. */
    fun filePin(pinId: String, spaceId: String?): Layout {
        val pin = pins.firstOrNull { it.id == pinId } ?: return this
        if (pin.spaceId == spaceId) return this
        return copy(pins = pins - pin + pin.copy(spaceId = spaceId, folderId = null))
    }

    /** Puts a pin into a folder, as the last one there or as the first. Without a folder it leaves the one it is in. */
    fun putInside(folderId: String?, pinId: String, first: Boolean = false): Layout {
        val pin = pins.firstOrNull { it.id == pinId } ?: return this
        val folder = folder(folderId)
        if (folder == null && folderId != null) return this
        if (folder?.feed != null) return this
        val moved = pin.copy(spaceId = folder?.spaceId ?: pin.spaceId, folderId = folderId)
        val rest = pins - pin
        return copy(pins = if (first) listOf(moved) + rest else rest + moved)
    }

    /** Puts a pin right above or below another one, wherever that is. */
    fun placePin(pinId: String, targetId: String, below: Boolean): Layout {
        val pin = pins.firstOrNull { it.id == pinId } ?: return this
        val target = pins.firstOrNull { it.id == targetId } ?: return this
        if (pin == target) return this
        val rest = pins - pin
        val index = rest.indexOf(target) + if (below) 1 else 0
        val moved = pin.copy(spaceId = target.spaceId, folderId = target.folderId)
        return copy(pins = rest.subList(0, index) + moved + rest.drop(index))
    }

    fun addFolder(folder: Folder) = if (space(folder.spaceId) == null) this else copy(folders = folders + folder)

    fun updateFolder(folderId: String, change: (Folder) -> Folder) =
        copy(folders = folders.map { if (it.id == folderId) change(it).copy(id = it.id, spaceId = it.spaceId) else it })

    /** Puts a folder right above or below another one of its Space. */
    fun placeFolder(folderId: String, targetId: String, below: Boolean): Layout {
        val folder = folder(folderId) ?: return this
        val target = folder(targetId) ?: return this
        if (folder == target || folder.spaceId != target.spaceId) return this
        val rest = folders - folder
        val index = rest.indexOf(target) + if (below) 1 else 0
        return copy(folders = rest.subList(0, index) + folder + rest.drop(index))
    }

    /** Takes a folder away. What was in it stays pinned, above everything that was in no folder. */
    fun removeFolder(folderId: String): Layout {
        val folder = folder(folderId) ?: return this
        val inside = pinsInside(folder)
        return copy(folders = folders - folder, pins = inside.map { it.copy(folderId = null) } + (pins - inside.toSet()))
    }

    fun addSpace(space: Space) = copy(spaces = spaces + space, activeId = space.id)

    fun updateSpace(spaceId: String, change: (Space) -> Space) =
        copy(spaces = spaces.map { if (it.id == spaceId) change(it).copy(id = spaceId) else it })

    fun moveSpace(spaceId: String, by: Int): Layout {
        val from = spaces.indexOfFirst { it.id == spaceId }
        val to = from + by
        if (from < 0 || to !in spaces.indices) return this
        return copy(spaces = spaces.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Removes a Space and everything filed under it. The last one always stays. */
    fun removeSpace(spaceId: String): Layout {
        val index = spaces.indexOfFirst { it.id == spaceId }
        if (index < 0 || spaces.size == 1) return this
        val left = spaces.filter { it.id != spaceId }
        return copy(
            spaces = left,
            activeId = if (activeId == spaceId) left[index.coerceAtMost(left.lastIndex)].id else activeId,
            pins = pins.filter { it.spaceId != spaceId },
            folders = folders.filter { it.spaceId != spaceId },
            homes = homes.filterValues { it != spaceId },
            recent = recent - spaceId,
            archive = archive.filter { it.spaceId != spaceId },
            sites = sites.filterValues { it != spaceId },
        )
    }

    /** Remembers tabs that are put away. A page that was already there is not kept twice, and the oldest ones go. */
    fun putAway(tabs: List<ArchivedTab>) =
        copy(
            archive =
                (tabs + archive)
                    .sortedByDescending { it.seenAt }
                    .distinctBy { it.url to it.spaceId }
                    .take(MAX_ARCHIVED)
        )

    fun takeOut(archivedId: String) = copy(archive = archive.filter { it.id != archivedId })

    /**
     * Drops ids of tabs that no longer exist. Only safe once the previous session is restored, and pointless more
     * often than that: ids of closed tabs are kept while the app runs so that "undo" puts a tab back where it was.
     */
    fun prune(openTabs: Set<String>) =
        copy(
            homes = homes.filterKeys { it in openTabs },
            recent = recent.filterValues { it in openTabs },
        )

    private fun Pin.isInside(folder: Folder) = folderId == folder.id && spaceId == folder.spaceId

    companion object {
        /** All of it is written with every change, so there has to be an end. */
        const val MAX_ARCHIVED = 300
    }
}
