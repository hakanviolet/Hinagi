/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.runtime.Immutable
import app.hinagi.feed.Shelf
import app.hinagi.feed.Story
import app.hinagi.space.Folder
import app.hinagi.space.Layout
import app.hinagi.space.Pin
import app.hinagi.space.Space
import app.hinagi.split.Split
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.normalTabs
import mozilla.components.browser.state.selector.privateTabs
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.concept.engine.mediasession.MediaSession.Feature
import mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState

/**
 * A line in the sidebar: an open tab, a pinned site, or both at once.
 *
 * @property tabId The tab behind it, null for a pinned site that is not open.
 * @property isEssential Whether it shows up in every Space.
 * @property isAsleep Whether opening it means loading the page.
 * @property isMuted Whether what plays there cannot be heard. Known for as long as the page has something to play.
 * @property isAway Whether a pinned site was navigated away from the address it is pinned at.
 * @property folderId The folder a pinned site is in, if any.
 * @property partner The page it shares the screen with whenever one of them is opened.
 * @property isSiteAtHome Whether its site always opens in the Space it is in. Null where that is no choice.
 */
@Immutable
data class Entry(
    val tabId: String?,
    val pinId: String?,
    val title: String,
    val url: String,
    val iconUrl: String = url,
    val isEssential: Boolean = false,
    val isSelected: Boolean = false,
    val isAsleep: Boolean = false,
    val isPlaying: Boolean = false,
    val isMuted: Boolean = false,
    val isAway: Boolean = false,
    val split: SplitChoice? = null,
    val folderId: String? = null,
    val partner: Partner? = null,
    val isSiteAtHome: Boolean? = null,
) {
    /** Whether it is on screen next to the selected tab. */
    val isBeside: Boolean
        get() = partner?.isSelected == true

    val isOnScreen: Boolean
        get() = isSelected || isBeside

    val hasSound: Boolean
        get() = isPlaying || isMuted

    val key: String
        get() = pinId ?: tabId.orEmpty()
}

/**
 * What an [Entry] has to know about the other page of a split view.
 *
 * @property key The key of its entry, wherever that is.
 * @property isFirst Whether it is the page at the top, or at the start of a window that is wider than it is high.
 */
@Immutable
data class Partner(
    val key: String,
    val title: String,
    val iconUrl: String,
    val isFirst: Boolean,
    val isSelected: Boolean = false,
)

/**
 * What stands together in a list: one entry, or two that share the screen.
 *
 * @property entries From top to bottom, the way the pages are.
 * @property anchor The one of them that comes first in the list. It decides where both of them are.
 */
@Immutable
data class Line(val entries: List<Entry>, val anchor: Entry = entries.first()) {
    val isPair: Boolean
        get() = entries.size > 1

    val key: String
        get() = anchor.key
}

/** Brings those together that share the screen, as far as both are in this list. */
fun List<Entry>.lines(): List<Line> {
    val byKey = associateBy { it.key }
    val done = mutableSetOf<String>()
    return mapNotNull { entry ->
        if (entry.key in done) return@mapNotNull null
        val partner = entry.partner?.let { byKey[it.key] } ?: return@mapNotNull Line(listOf(entry))
        done += partner.key
        Line(if (entry.partner.isFirst) listOf(partner, entry) else listOf(entry, partner), anchor = entry)
    }
}

/** What can be done with an entry about having two pages on screen. */
enum class SplitChoice {
    OPEN,
    CLOSE,
}

/** A [story] in a live folder. */
@Immutable data class StoryEntry(val story: Story, val isOpened: Boolean = false)

/** @property stories What a live folder has instead of [entries]. */
@Immutable
data class FolderEntries(val folder: Folder, val entries: List<Entry>, val stories: List<StoryEntry> = emptyList()) {
    /** What the folder shows. A closed one only keeps the pages on screen in view. */
    val visible: List<Entry>
        get() = if (folder.isOpen) entries else entries.filter { it.isOnScreen }
}

/** @property pinned What is pinned and in no folder. */
@Immutable
data class SpaceEntries(
    val space: Space,
    val pinned: List<Entry>,
    val tabs: List<Entry>,
    val folders: List<FolderEntries> = emptyList(),
)

/**
 * The page on screen.
 *
 * @property label Its site, or what was searched for.
 * @property isSite Whether [label] is the name of a site.
 * @property progress 0 to 1 while it loads, null otherwise.
 */
@Immutable
data class PageState(
    val label: String,
    val url: String,
    val isSecure: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val progress: Float?,
    val isSite: Boolean = true,
)

/**
 * What plays in a tab that is not on screen, or was playing there until it was paused.
 *
 * @property entry The tab it comes from.
 * @property detail Who it is by, or the site it is on.
 */
@Immutable
data class Media(
    val entry: Entry,
    val title: String,
    val detail: String,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
)

/** Everything the sidebar shows. */
@Immutable
data class SidebarModel(
    val spaces: List<SpaceEntries>,
    val activeIndex: Int,
    val essentials: List<Entry>,
    val privateTabs: List<Entry>,
    val isPrivate: Boolean,
    val page: PageState?,
    val media: Media? = null,
) {
    val active: SpaceEntries
        get() = spaces[activeIndex]

    companion object {
        /**
         * @param isPageVisible Whether a page is on screen. The browser keeps a tab selected even when there is not,
         *   but the sidebar should not point at it then.
         */
        fun of(
            state: BrowserState,
            layout: Layout,
            isPrivate: Boolean,
            isPageVisible: Boolean,
            splits: List<Split> = emptyList(),
            shelves: Map<String, Shelf> = emptyMap(),
        ): SidebarModel {
            val selected = state.selectedTab?.takeIf { isPageVisible }
            val open = state.normalTabs.associateBy { it.id }

            fun partnerOf(tabId: String?): Partner? {
                val split = splits.firstOrNull { tabId != null && tabId in it } ?: return null
                val tab = state.findTab(split.partnerOf(tabId.orEmpty())) ?: return null
                val pin = layout.pinOf(tab.id)
                return Partner(
                    key = pin?.id ?: tab.id,
                    title = pin?.name ?: tab.displayTitle(),
                    iconUrl = pin?.url ?: tab.content.url,
                    isFirst = tab.id == split.first,
                    isSelected = tab.id == selected?.id,
                )
            }

            fun splitChoice(tabId: String?, partner: Partner?) =
                when {
                    partner != null -> SplitChoice.CLOSE
                    selected == null || tabId == selected.id -> null
                    else -> SplitChoice.OPEN
                }

            /** With a single Space there is nothing to choose from. */
            fun isSiteAtHome(url: String, spaceId: String?): Boolean? {
                if (spaceId == null || layout.spaces.size == 1 || siteOf(url) == null) return null
                return layout.spaceFor(url)?.id == spaceId
            }

            fun entry(tab: TabSessionState): Entry {
                val partner = partnerOf(tab.id)
                return tab.toEntry(selected, splitChoice(tab.id, partner), partner)
                    .copy(isSiteAtHome = isSiteAtHome(tab.content.url, layout.homes[tab.id]))
            }

            fun entry(pin: Pin): Entry {
                val tab = pin.tabId?.let(open::get)
                val partner = partnerOf(tab?.id)
                return Entry(
                    tabId = tab?.id,
                    pinId = pin.id,
                    title = pin.name ?: tab?.displayTitle() ?: pin.title.ifBlank { siteLabel(pin.url) },
                    url = tab?.content?.url ?: pin.url,
                    iconUrl = pin.url,
                    isEssential = pin.isEssential,
                    isSelected = tab != null && tab.id == selected?.id,
                    isAsleep = tab?.isAsleep ?: true,
                    isPlaying = tab?.isPlaying ?: false,
                    isMuted = tab?.isMuted ?: false,
                    isAway = tab != null && !samePage(tab.content.url, pin.url),
                    split = splitChoice(tab?.id, partner),
                    folderId = pin.folderId,
                    partner = partner,
                    isSiteAtHome = isSiteAtHome(tab?.content?.url ?: pin.url, pin.spaceId),
                )
            }

            fun storiesIn(folder: Folder): List<StoryEntry> {
                val shelf = shelves[folder.id]
                if (folder.feed == null || shelf == null) return emptyList()
                return shelf.visible(folder.feed).map { StoryEntry(it, isOpened = it.id in shelf.opened) }
            }

            // Tabs of the other kind of browsing stay out of this one.
            val audible = if (isPrivate) state.privateTabs else state.normalTabs
            val media =
                audible
                    .filter { it.hasMedia && it.id != selected?.id && partnerOf(it.id)?.isSelected != true }
                    // Pausing the one shown must not bring up another.
                    .maxWithOrNull(compareBy({ it.isPlaying }, { it.lastMediaAccessState.lastMediaAccess }))

            return SidebarModel(
                spaces =
                    layout.spaces.map { space ->
                        SpaceEntries(
                            space = space,
                            pinned = layout.loosePinsIn(space.id).map { entry(it) },
                            // The tab opened last is on top, right below the button that opened it.
                            tabs =
                                state.normalTabs
                                    .filter { layout.pinOf(it.id) == null && layout.homes[it.id] == space.id }
                                    .asReversed()
                                    .map { entry(it) },
                            folders =
                                layout.foldersIn(space.id).map { folder ->
                                    FolderEntries(folder, layout.pinsInside(folder).map { entry(it) }, storiesIn(folder))
                                },
                        )
                    },
                activeIndex = layout.activeIndex,
                essentials = layout.essentials.map { entry(it) },
                privateTabs = state.privateTabs.asReversed().map { entry(it) },
                isPrivate = isPrivate,
                page = selected?.toPageState(),
                media = media?.toMedia(),
            )
        }
    }
}

private val TabSessionState.isAsleep: Boolean
    get() = engineState.engineSession == null

internal val TabSessionState.isPlaying: Boolean
    get() = mediaSessionState?.playbackState == PlaybackState.PLAYING

private val TabSessionState.isMuted: Boolean
    get() = mediaSessionState?.muted == true

/** Whether there is something to play or pause. */
private val TabSessionState.hasMedia: Boolean
    get() = !isAsleep && (isPlaying || mediaSessionState?.playbackState == PlaybackState.PAUSED)

private fun TabSessionState.toMedia(): Media {
    val metadata = mediaSessionState?.metadata
    val features = mediaSessionState?.features ?: Feature()
    return Media(
        entry = toEntry(selected = null, split = null, partner = null),
        title = metadata?.title?.ifBlank { null } ?: displayTitle(),
        detail = metadata?.artist?.ifBlank { null } ?: siteLabel(content.url),
        hasPrevious = features.contains(Feature.PREVIOUS_TRACK),
        hasNext = features.contains(Feature.NEXT_TRACK),
    )
}

private fun TabSessionState.toEntry(selected: TabSessionState?, split: SplitChoice?, partner: Partner?) =
    Entry(
        tabId = id,
        pinId = null,
        title = displayTitle(),
        url = content.url,
        isSelected = id == selected?.id,
        isAsleep = isAsleep,
        isPlaying = isPlaying,
        isMuted = isMuted,
        split = split,
        partner = partner,
    )

private fun TabSessionState.toPageState() =
    PageState(
        label = content.searchTerms.ifBlank { siteLabel(content.url) },
        url = content.url,
        isSecure = content.securityInfo.isSecure,
        canGoBack = content.canGoBack,
        canGoForward = content.canGoForward,
        progress = if (content.loading) content.progress / 100f else null,
        isSite = content.searchTerms.isBlank() && siteOf(content.url) != null,
    )

internal fun TabSessionState.displayTitle() = content.title.ifBlank { siteLabel(content.url) }

/** The part of [url] people know a site by, or all of it if there is no such part. */
fun siteLabel(url: String): String = siteOf(url) ?: url.trim()

/**
 * The host [url] leads to, or null if it is not the address of a site.
 *
 * Only this part of an address is out of a page's hands. Whatever comes after it, and all of an address like
 * "about:blank#bank.example", can name any other site.
 */
fun siteOf(url: String): String? {
    val authority = WEB_ADDRESS.find(url.trim())?.groupValues?.get(1)?.substringAfterLast('@') ?: return null
    val host = if (authority.startsWith('[')) authority.substringBefore(']') + "]" else authority.substringBefore(':')
    return host.removePrefix("www.").ifBlank { null }
}

/** A page made by a script has the address of the site it came from after "blob:". A backslash counts as a slash. */
private val WEB_ADDRESS = Regex("""^(?:blob:)?https?://([^/\\?#]*)""", RegexOption.IGNORE_CASE)

/** Whether two addresses lead to the same page, give or take a trailing slash and the place on it. */
private fun samePage(first: String, second: String): Boolean {
    fun normalize(url: String) = url.substringBefore('#').removeSuffix("/").substringAfter("://").removePrefix("www.")
    return normalize(first) == normalize(second)
}
