/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.runtime.Immutable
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
import mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState

/**
 * A line in the sidebar: an open tab, a pinned site, or both at once.
 *
 * @property tabId The tab behind it, null for a pinned site that is not open.
 * @property isEssential Whether it shows up in every Space.
 * @property isAsleep Whether opening it means loading the page.
 * @property isAway Whether a pinned site was navigated away from the address it is pinned at.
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
    val isAway: Boolean = false,
    val split: SplitChoice? = null,
) {
    /** Whether it is on screen next to the selected tab. */
    val isBeside: Boolean
        get() = split == SplitChoice.CLOSE && !isSelected

    val key: String
        get() = pinId ?: tabId.orEmpty()
}

/** What can be done with an entry about having two pages on screen. */
enum class SplitChoice {
    OPEN,
    CLOSE,
}

@Immutable data class SpaceEntries(val space: Space, val pinned: List<Entry>, val tabs: List<Entry>)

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

/** Everything the sidebar shows. */
@Immutable
data class SidebarModel(
    val spaces: List<SpaceEntries>,
    val activeIndex: Int,
    val essentials: List<Entry>,
    val privateTabs: List<Entry>,
    val isPrivate: Boolean,
    val page: PageState?,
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
        ): SidebarModel {
            val selected = state.selectedTab?.takeIf { isPageVisible }
            val open = state.normalTabs.associateBy { it.id }
            val split =
                selected?.let { tab ->
                    splits.firstOrNull { tab.id in it }?.takeIf { state.findTab(it.partnerOf(tab.id)) != null }
                }

            fun splitChoice(tabId: String?) =
                when {
                    selected == null -> null
                    split != null && tabId != null && tabId in split -> SplitChoice.CLOSE
                    tabId == selected.id -> null
                    else -> SplitChoice.OPEN
                }

            fun entry(pin: Pin): Entry {
                val tab = pin.tabId?.let(open::get)
                return Entry(
                    tabId = tab?.id,
                    pinId = pin.id,
                    title = tab?.displayTitle() ?: pin.title.ifBlank { siteLabel(pin.url) },
                    url = tab?.content?.url ?: pin.url,
                    iconUrl = pin.url,
                    isEssential = pin.isEssential,
                    isSelected = tab != null && tab.id == selected?.id,
                    isAsleep = tab?.isAsleep ?: true,
                    isPlaying = tab?.isPlaying ?: false,
                    isAway = tab != null && !samePage(tab.content.url, pin.url),
                    split = splitChoice(tab?.id),
                )
            }

            return SidebarModel(
                spaces =
                    layout.spaces.map { space ->
                        SpaceEntries(
                            space = space,
                            pinned = layout.pinsIn(space.id).map(::entry),
                            // The tab opened last is on top, right below the button that opened it.
                            tabs =
                                state.normalTabs
                                    .filter { layout.pinOf(it.id) == null && layout.homes[it.id] == space.id }
                                    .asReversed()
                                    .map { it.toEntry(selected, splitChoice(it.id)) },
                        )
                    },
                activeIndex = layout.activeIndex,
                essentials = layout.essentials.map(::entry),
                privateTabs = state.privateTabs.asReversed().map { it.toEntry(selected, splitChoice(it.id)) },
                isPrivate = isPrivate,
                page = selected?.toPageState(),
            )
        }
    }
}

private val TabSessionState.isAsleep: Boolean
    get() = engineState.engineSession == null

private val TabSessionState.isPlaying: Boolean
    get() = mediaSessionState?.playbackState == PlaybackState.PLAYING

private fun TabSessionState.toEntry(selected: TabSessionState?, split: SplitChoice?) =
    Entry(
        tabId = id,
        pinId = null,
        title = displayTitle(),
        url = content.url,
        isSelected = id == selected?.id,
        isAsleep = isAsleep,
        isPlaying = isPlaying,
        split = split,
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

private fun TabSessionState.displayTitle() = content.title.ifBlank { siteLabel(content.url) }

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
