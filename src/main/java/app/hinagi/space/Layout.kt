/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import app.hinagi.color.ColorField
import java.util.UUID
import kotlinx.serialization.Serializable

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
 * A site that keeps its place in the sidebar whether it is open or not.
 *
 * @property spaceId The Space it is pinned in, or null for an Essential, which shows up in all of them.
 * @property tabId The tab it was last opened in. That tab may be long gone.
 */
@Serializable
data class Pin(
    val url: String,
    val title: String,
    val spaceId: String? = null,
    val tabId: String? = null,
    val id: String = UUID.randomUUID().toString(),
) {
    val isEssential: Boolean
        get() = spaceId == null
}

/**
 * Which tab belongs where. Holds ids only; the tabs themselves live in the BrowserStore.
 *
 * @property homes Tab id to Space id.
 * @property recent Space id to the tab last looked at there.
 */
@Serializable
data class Layout(
    val spaces: List<Space>,
    val activeId: String,
    val pins: List<Pin> = emptyList(),
    val homes: Map<String, String> = emptyMap(),
    val recent: Map<String, String> = emptyMap(),
) {
    val active: Space
        get() = space(activeId) ?: spaces.first()

    val activeIndex: Int
        get() = spaces.indexOfFirst { it.id == activeId }.coerceAtLeast(0)

    val essentials: List<Pin>
        get() = pins.filter { it.isEssential }

    fun space(id: String?) = spaces.firstOrNull { it.id == id }

    fun pinsIn(spaceId: String) = pins.filter { it.spaceId == spaceId }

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

    /** Files a newly opened tab next to its parent, or else in the active Space. */
    fun adopt(tabId: String, parentId: String? = null): Layout {
        if (tabId in homes || pinOf(tabId) != null) return this
        val home = parentId?.let(::homeOf)?.takeIf { space(it) != null } ?: active.id
        return copy(homes = homes + (tabId to home))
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
            pins = pins.map { if (it.tabId == tabId && !it.isEssential) it.copy(spaceId = spaceId) else it },
            homes = homes + (tabId to spaceId),
            recent = recent.filterValues { it != tabId },
        )
    }

    /** Pins an open tab to the active Space, or to all of them if [essential]. */
    fun pin(tabId: String, url: String, title: String, essential: Boolean): Layout {
        val spaceId = if (essential) null else homeOf(tabId) ?: active.id
        val existing = pinOf(tabId)
        return if (existing != null) {
            copy(pins = pins.filter { it.id != existing.id } + existing.copy(spaceId = spaceId))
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
        return copy(pins = pins - pin + pin.copy(spaceId = spaceId))
    }

    /** Puts a pin right above or below another one, wherever that is. */
    fun placePin(pinId: String, targetId: String, below: Boolean): Layout {
        val pin = pins.firstOrNull { it.id == pinId } ?: return this
        val target = pins.firstOrNull { it.id == targetId } ?: return this
        if (pin == target) return this
        val rest = pins - pin
        val index = rest.indexOf(target) + if (below) 1 else 0
        return copy(pins = rest.subList(0, index) + pin.copy(spaceId = target.spaceId) + rest.drop(index))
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
            homes = homes.filterValues { it != spaceId },
            recent = recent - spaceId,
        )
    }

    /**
     * Drops ids of tabs that no longer exist. Only safe once the previous session is restored, and pointless more
     * often than that: ids of closed tabs are kept while the app runs so that "undo" puts a tab back where it was.
     */
    fun prune(openTabs: Set<String>) =
        copy(
            homes = homes.filterKeys { it in openTabs },
            recent = recent.filterValues { it in openTabs },
        )
}
