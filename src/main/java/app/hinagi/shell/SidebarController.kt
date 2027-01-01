/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import app.hinagi.color.Preset
import app.hinagi.feed.Finding
import app.hinagi.feed.Story
import app.hinagi.sidebar.Entry
import app.hinagi.sidebar.Line
import app.hinagi.sidebar.Place
import app.hinagi.sidebar.SidebarActions
import app.hinagi.sidebar.Slot
import app.hinagi.sidebar.displayTitle
import app.hinagi.sidebar.siteLabel
import app.hinagi.space.ArchivedTab
import app.hinagi.space.Feed
import app.hinagi.space.Folder
import app.hinagi.space.Layout
import app.hinagi.space.Space
import app.hinagi.space.Symbol
import app.hinagi.window.Windows
import kotlinx.coroutines.launch
import mozilla.appservices.places.BookmarkRoot
import mozilla.components.browser.state.action.MediaSessionAction
import mozilla.components.browser.state.action.RecentlyClosedAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.action.UndoAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.normalTabs
import mozilla.components.browser.state.selector.privateTabs
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.MediaSessionState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.state.createTab
import mozilla.components.compose.browser.toolbar.store.BrowserEditToolbarAction.SearchQueryUpdated
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarInteraction.BrowserToolbarEvent.Source
import mozilla.components.compose.browser.toolbar.ui.BrowserToolbarQuery
import mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState
import mozilla.components.support.ktx.android.content.share
import mozilla.components.support.ktx.util.URLStringUtils
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.NavGraphDirections
import org.mozilla.fenix.R
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.components.appstate.AppAction.SearchAction.SearchStarted
import org.mozilla.fenix.components.appstate.AppAction.URLCopiedToClipboard
import org.mozilla.fenix.components.toolbar.DisplayActions
import org.mozilla.fenix.components.toolbar.StartPageActions
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.tabstray.redux.state.Page

/** Carries out what is asked of the sidebar. */
class SidebarController(
    private val activity: HomeActivity,
    private val navController: NavController,
    private val shell: Shell,
) : SidebarActions {
    private val components = activity.components
    private val window = activity.browserWindow
    private val spaces = components.spaces
    private val feeds = components.feeds
    private val store = components.core.store
    private val tabs = components.useCases.tabsUseCases
    private val session = components.useCases.sessionUseCases

    override fun hide() = shell.dismissSidebar()

    override fun back() = session.goBack()

    override fun forward() = session.goForward()

    override fun reload() = session.reload()

    override fun stop() = session.stopLoading()

    override fun editAddress() {
        shell.hideSidebar()
        val tab = store.state.selectedTab.takeIf { shell.screen == Screen.PAGE }
        if (tab != null) {
            val text = tab.content.searchTerms.ifBlank { URLStringUtils.toLosslessEditableUrl(tab.content.url) }
            shell.toolbar?.dispatch(SearchQueryUpdated(BrowserToolbarQuery(text), isQueryPrefilled = true))
        }
        components.appStore.dispatch(SearchStarted(tab?.id))
    }

    override fun showSiteInfo() {
        shell.hideSidebar()
        shell.toolbar?.dispatch(StartPageActions.SiteInfoClicked)
    }

    override fun showPageMenu() {
        shell.hideSidebar()
        shell.toolbar?.dispatch(DisplayActions.MenuClicked(Source.AddressBar.BrowserEnd))
    }

    override fun newTab() {
        shell.hideSidebar()
        components.appStore.dispatch(SearchStarted(null))
    }

    override fun open(entry: Entry) {
        val pinId = entry.pinId
        if (entry.tabId != null && window?.reveal(entry.tabId) == true) return shell.hideSidebar()
        when {
            entry.tabId != null -> tabs.selectTab(entry.tabId)
            pinId != null -> wake(pinId, select = true)
        }
        shell.showPage()
        shell.hideSidebar()
    }

    override fun close(entry: Entry) {
        val tabId = entry.tabId ?: return
        val partner = shell.splits.of(tabId)?.partnerOf(tabId)?.let(store.state::findTab)
        // Of two pages on screen the other one stays.
        if (entry.isSelected && partner != null) tabs.selectTab(partner.id)
        tabs.removeTab(tabId)
    }

    override fun undoClose() {
        tabs.undo()
    }

    /** What there is besides an empty tab at the moment. */
    fun newTabChoices(): List<NewTabChoice> = buildList {
        if (hasUndo || lastClosed() != null) add(NewTabChoice.REOPEN)
        // In private browsing the button itself opens one.
        if (!shell.isPrivate) add(NewTabChoice.PRIVATE)
        if (components.clipboardHandler.containsURL()) add(NewTabChoice.COPIED_LINK)
    }

    fun choose(choice: NewTabChoice) =
        when (choice) {
            NewTabChoice.REOPEN -> reopenLast()
            NewTabChoice.PRIVATE -> newPrivateTab()
            NewTabChoice.COPIED_LINK -> openCopiedLink()
        }

    /** Whether what was closed a moment ago belongs here. Otherwise it is of the other kind of browsing. */
    private val hasUndo: Boolean
        get() = store.state.undoHistory.tabs.any { it.state.private == shell.isPrivate }

    /** Private tabs are not remembered for longer than they can be brought back with a tap. */
    private fun lastClosed() = store.state.closedTabs.maxByOrNull { it.lastAccess }?.takeIf { !shell.isPrivate }

    private fun reopenLast() {
        if (hasUndo) {
            val history = store.state.undoHistory
            val tabId = history.selectedTabId ?: history.tabs.last().state.id
            tabs.undo()
            // The tab is back a moment later.
            Handler(Looper.getMainLooper()).post { showReopened(tabId) }
            return
        }
        val closed = lastClosed() ?: return
        // What is remembered of a tab does not say which logins it had. They come with its Space.
        val home = spaces.current.run { space(homeOf(closed.id)) ?: active }
        activity.lifecycleScope.launch {
            val states = components.core.recentlyClosedTabsStorage.value.engineStateStorage()
            tabs.restore(closed.copy(contextId = home.contextId), states, updateSelection = false)
            store.dispatch(RecentlyClosedAction.RemoveClosedTabAction(closed))
            showReopened(closed.id)
        }
    }

    private fun showReopened(tabId: String) {
        if (store.state.findTab(tabId) == null) return
        tabs.selectTab(tabId)
        shell.showPage()
    }

    private fun newPrivateTab() {
        // The activity is built anew for another theme, so the address has to be asked for by the screen that comes then.
        activity.browsingModeManager.mode = BrowsingMode.Private
        navController.navigate(NavGraphDirections.actionGlobalHome(focusOnAddressBar = true))
    }

    private fun openCopiedLink() {
        val url = components.clipboardHandler.extractURL() ?: return
        tabs.addTab(url = URLStringUtils.toNormalizedURL(url), selectTab = true, private = shell.isPrivate)
        shell.showPage()
    }

    /** Lets something be done with what plays in the tab of [entry]. */
    private inline fun withMedia(entry: Entry, block: (MediaSessionState) -> Unit) {
        entry.tabId?.let(store.state::findTab)?.mediaSessionState?.let(block)
    }

    override fun toggleMute(entry: Entry) = withMedia(entry) {
        it.controller.muteAudio(!it.muted)
        // Nobody else tells, not even Firefox itself.
        store.dispatch(MediaSessionAction.UpdateMediaMutedAction(entry.tabId.orEmpty(), !it.muted))
    }

    override fun togglePlaying(entry: Entry) = withMedia(entry) {
        if (it.playbackState == PlaybackState.PLAYING) it.controller.pause() else it.controller.play()
    }

    override fun playPrevious(entry: Entry) = withMedia(entry) { it.controller.previousTrack() }

    override fun playNext(entry: Entry) = withMedia(entry) { it.controller.nextTrack() }

    override fun stopPlaying(entry: Entry) = withMedia(entry) { it.controller.stop() }

    override fun pin(entry: Entry, essential: Boolean) {
        val tab = entry.tabId?.let(store.state::findTab)
        if (essential && tab != null && tab.contextId != null) {
            // Essentials show in every Space and must not carry one Space's isolated cookie jar.
            rehomeTab(entry, tab, targetSpaceId = null, targetContextId = null, asEssential = true)
            return
        }
        val tabId = entry.tabId
        spaces.edit {
            when {
                entry.pinId != null -> filePin(entry.pinId, if (essential) null else active.id)
                tabId != null -> pin(tabId, entry.url, entry.title, essential)
                else -> this
            }
        }
    }

    override fun unpin(entry: Entry) {
        unpinAndRehome(entry)
    }

    private fun unpinAndRehome(entry: Entry): String? {
        val pinId = entry.pinId ?: return entry.tabId
        val pin = spaces.current.pins.firstOrNull { it.id == pinId } ?: return entry.tabId
        val targetSpaceId = pin.spaceId ?: spaces.current.active.id
        val targetContextId = spaces.current.space(targetSpaceId)?.contextId
        val tab = entry.tabId?.let(store.state::findTab)
        if (tab != null && tab.contextId != targetContextId) {
            spaces.edit { unpin(pinId) }
            return rehomeTab(
                entry.copy(pinId = null),
                tab,
                targetSpaceId = targetSpaceId,
                targetContextId = targetContextId,
                asEssential = false,
            )
        }
        spaces.edit { unpin(pinId) }
        return entry.tabId
    }

    override fun returnToPin(entry: Entry) {
        val pin = spaces.current.pins.firstOrNull { it.id == entry.pinId } ?: return
        if (entry.tabId == null) return
        session.loadUrl(pin.url, entry.tabId)
        open(entry)
    }

    override fun repin(entry: Entry) {
        val pinId = entry.pinId ?: return
        // The entry may go by another name than its page.
        val title = entry.tabId?.let(store.state::findTab)?.displayTitle() ?: entry.title
        spaces.edit { updatePin(pinId) { it.copy(url = entry.url, title = title) } }
    }

    override fun drop(line: Line, slot: Slot) {
        var next = slot
        line.entries.forEach { entry ->
            val placed = place(entry, next) ?: return
            next = Slot.Beside(placed, below = true)
        }
    }

    /** Puts [entry] into [slot] and returns it the way it is from then on, or null if it is gone. */
    private fun place(entry: Entry, slot: Slot): Entry? {
        val target = (slot as? Slot.Beside)?.entry
        if (slot == Slot.Tabs || (target != null && target.pinId == null)) {
            // A pinned site turns into a tab again. If it was not open there has to be one first.
            val wokenTabId = entry.tabId ?: entry.pinId?.let { wake(it, select = false) } ?: return null
            val tabId = unpinAndRehome(entry.copy(tabId = wokenTabId)) ?: return null
            // The list runs from new to old, the tabs behind it from old to new.
            if (slot is Slot.Beside && target?.tabId != null) {
                tabs.moveTabs(listOf(tabId), target.tabId, placeAfter = !slot.below)
            }
            return entry.copy(tabId = tabId, pinId = null)
        }
        if (entry.pinId == null) pin(entry, essential = false)
        val pinId = spaces.current.run { entry.pinId ?: entry.tabId?.let(::pinOf)?.id } ?: return null
        spaces.edit {
            when (slot) {
                is Slot.Beside -> slot.entry.pinId?.let { placePin(pinId, it, slot.below) } ?: this
                is Slot.Inside -> putInside(slot.folderId, pinId, slot.first)
                Slot.Pinned,
                Slot.Tabs -> putInside(null, pinId)
            }
        }
        return entry.copy(pinId = pinId)
    }

    override fun rename(entry: Entry) {
        entry.pinId?.let(shell::rename)
    }

    override fun addFolder(spaceId: String, entry: Entry?) {
        val folder = Folder(activity.getString(R.string.hinagi_folder_new), spaceId)
        spaces.edit { addFolder(folder) }
        if (entry != null) moveToFolder(entry, folder.id)
        shell.rename(folder.id)
    }

    override fun toggleFolder(folderId: String) =
        spaces.edit { updateFolder(folderId) { it.copy(isOpen = !it.isOpen) } }

    override fun renameFolder(folderId: String) = shell.rename(folderId)

    override fun placeFolder(folderId: String, targetId: String, below: Boolean) =
        spaces.edit { placeFolder(folderId, targetId, below) }

    override fun removeFolder(folderId: String) {
        spaces.edit { removeFolder(folderId) }
        feeds.keepOnly(spaces.current.folders)
    }

    override fun addLiveFolder(spaceId: String) = shell.askForFeed(spaceId)

    /** Adds a live folder with the feed that was found for it. */
    fun addLiveFolder(spaceId: String, found: Finding.Found) {
        val name = found.issue.title.ifBlank { siteLabel(found.url) }
        val folder = Folder(name, spaceId, feed = Feed(found.url))
        spaces.edit { addFolder(folder) }
        feeds.fill(folder.id, found.issue)
    }

    override fun setFeed(folderId: String, feed: Feed) = spaces.edit { updateFolder(folderId) { it.copy(feed = feed) } }

    override fun refreshFolder(folderId: String) {
        val folder = spaces.current.folder(folderId) ?: return
        activity.lifecycleScope.launch {
            val text = if (feeds.refresh(folder)) R.string.hinagi_feed_refreshed else R.string.hinagi_feed_unreachable
            Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
        }
    }

    override fun openStory(folderId: String, story: Story) {
        feeds.open(folderId, story.id)
        openIn(spaces.current.active, story.url, story.title)
        shell.showPage()
        shell.hideSidebar()
    }

    override fun peekAtStory(folderId: String, story: Story) {
        feeds.open(folderId, story.id)
        shell.peekFromSidebar(story.url)
    }

    override fun moveToFolder(entry: Entry, folderId: String?) {
        place(entry, if (folderId == null) Slot.Pinned else Slot.Inside(folderId, first = false))
    }

    override fun moveToSpace(entry: Entry, spaceId: String) {
        val target = spaces.current.space(spaceId) ?: return
        val tab = entry.tabId?.let(store.state::findTab)
        if (tab != null && tab.contextId != target.contextId) {
            rehomeTab(entry, tab, targetSpaceId = spaceId, targetContextId = target.contextId, asEssential = false)
            return
        }
        val isOnScreen = entry.isSelected
        spaces.edit {
            val moved =
                when {
                    entry.pinId != null -> filePin(entry.pinId, spaceId)
                    entry.tabId != null -> moveTab(entry.tabId, spaceId)
                    else -> this
                }
            // The page stays, so its new Space has to come along.
            if (isOnScreen && entry.tabId != null) moved.visit(entry.tabId) else moved
        }
    }

    override fun openSiteIn(spaceId: String?, entry: Entry) = spaces.edit { openSiteIn(spaceId, entry.url) }

    override fun duplicate(entry: Entry) {
        val tab = entry.tabId?.let(store.state::findTab) ?: return
        tabs.duplicateTab(tab)
        shell.showPage()
        shell.hideSidebar()
    }

    override fun copyLink(entry: Entry) {
        val isPrivate = shell.isPrivate
        with(components.clipboardHandler) { if (isPrivate) sensitiveText = entry.url else text = entry.url }
        // Newer versions of Android say so themselves.
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) components.appStore.dispatch(URLCopiedToClipboard)
    }

    override fun share(entry: Entry) {
        activity.share(entry.url, entry.title)
    }

    override fun split(entry: Entry) {
        val tabId = entry.tabId ?: entry.pinId?.let { wake(it, select = false) } ?: return
        shell.split(tabId)
        shell.hideSidebar()
    }

    override fun openWindow(spaceId: String) {
        shell.hideSidebar()
        shell.openWindow(Windows.Start(tabId = null, spaceId))
    }

    override fun moveToWindow(entry: Entry) {
        shell.hideSidebar()
        val tabId = entry.tabId ?: entry.pinId?.let { wake(it, select = false) } ?: return
        if (window?.reveal(tabId) == true) return
        shell.splits.end(tabId)
        // A page can only be in one place, so it has to go here first.
        if (entry.isSelected) leavePage(tabId)
        shell.openWindow(Windows.Start(tabId, spaces.current.activeId, shell.isPrivate))
    }

    /** Shows the page looked at last before the one of [tabId], or the empty Space if there is none. */
    private fun leavePage(tabId: String) {
        val layout = spaces.current
        val others = if (shell.isPrivate) store.state.privateTabs else store.state.normalTabs
        val next =
            others
                .filter { it.id != tabId && window?.isElsewhere(it.id) != true }
                .filter { shell.isPrivate || layout.isIn(layout.active.id, it.id) }
                .maxByOrNull { it.lastAccess }
        if (next != null) tabs.selectTab(next.id) else window?.selectNone()
    }

    override fun endSplit(entry: Entry) {
        entry.tabId?.let(shell.splits::end)
        if (entry.isOnScreen) shell.hideSidebar()
    }

    override fun closeTabs(spaceId: String) {
        val layout = spaces.current
        tabs.removeTabs(
            store.state.normalTabs.map { it.id }.filter { layout.homes[it] == spaceId && layout.pinOf(it) == null }
        )
    }

    override fun pullSpaces(position: Float) = shell.pull(position)

    override fun showSpace(spaceId: String) {
        if (!shell.isPrivate && spaceId == spaces.current.active.id) return
        spaces.edit { activate(spaceId) }
        // Private browsing has another theme, so leaving it builds the activity anew.
        if (shell.isPrivate) show(store.state.normalTabs, BrowsingMode.Normal) else show(store.state.normalTabs, null)
    }

    override fun showPrivateTabs() {
        if (!shell.isPrivate) show(store.state.privateTabs, BrowsingMode.Private)
    }

    /** Shows the page looked at last among [candidates], or the empty Space if there is none. */
    private fun show(candidates: List<TabSessionState>, mode: BrowsingMode?) {
        val layout = spaces.current
        val candidates = candidates.filterNot { window?.isElsewhere(it.id) == true }
        val tab =
            if (mode == BrowsingMode.Private) {
                candidates.maxByOrNull { it.lastAccess }
            } else {
                candidates.firstOrNull { it.id == layout.recent[layout.active.id] }
            }
        // Switch mode (and FLAG_SECURE / private lock handling) before revealing a private tab.
        if (mode != null) activity.browsingModeManager.mode = mode
        if (tab != null) {
            tabs.selectTab(tab.id)
            shell.showPage()
        } else {
            shell.showSpace()
        }
    }

    override fun addSpace() {
        val space = newSpace()
        spaces.edit { addSpace(space) }
        if (shell.isPrivate) show(store.state.normalTabs, BrowsingMode.Normal) else shell.showSpace()
        shell.edit(space.id)
    }

    private fun newSpace(): Space {
        val taken = spaces.current.spaces
        val preset =
            Preset.entries.firstOrNull { preset -> taken.none { it.field == preset.field } } ?: Preset.entries.random()
        val symbol = Symbol.entries.firstOrNull { symbol -> taken.none { it.symbol == symbol.name } } ?: Symbol.SPARK
        return Space(name = activity.getString(preset.label), symbol = symbol.name, field = preset.field)
    }

    override fun editSpace(spaceId: String) = shell.edit(spaceId)

    override fun moveSpace(spaceId: String, by: Int) = spaces.edit { moveSpace(spaceId, by) }

    override fun removeSpace(spaceId: String) {
        val before = spaces.current
        val space = before.space(spaceId) ?: return
        if (before.spaces.size == 1) return
        val inside = store.state.normalTabs.map { it.id }.filter { before.homeOf(it) == spaceId }
        val wasActive = before.active.id == spaceId
        spaces.edit { removeSpace(spaceId) }
        feeds.keepOnly(spaces.current.folders)
        if (wasActive) show(store.state.normalTabs, null)
        tabs.removeTabs(inside)
        // A tab that came back would bring the cookie jar back, too.
        if (space.ownLogins) store.dispatch(UndoAction.ClearRecoverableTabs(store.state.undoHistory.tag))
        // It may have been in use before. The pages are closed in a moment, and until then they could still fill it.
        Handler(Looper.getMainLooper()).post {
            components.core.geckoRuntime.storageController.clearDataForSessionContext(space.jar)
        }
    }

    override fun visit(place: Place) {
        shell.hideSidebar()
        navController.navigate(
            when (place) {
                Place.ARCHIVE -> return shell.showArchive()
                Place.BOOKMARKS -> NavGraphDirections.actionGlobalBookmarkFragment(BookmarkRoot.Mobile.id)
                Place.HISTORY -> NavGraphDirections.actionGlobalHistoryFragment()
                Place.DOWNLOADS -> NavGraphDirections.actionGlobalDownloadsFragment()
                Place.PASSWORDS -> NavGraphDirections.actionGlobalSavedLoginsAuthFragment()
                Place.EXTENSIONS -> NavGraphDirections.actionGlobalAddonsManagementFragment()
                Place.SYNCED_TABS -> NavGraphDirections.actionGlobalTabManagementFragment(page = Page.SyncedTabs)
                Place.SETTINGS -> NavGraphDirections.actionGlobalSettingsFragment()
            }
        )
    }

    /** Opens a tab from the archive again, in the Space it was in. */
    fun reopen(archived: ArchivedTab) {
        spaces.edit { takeOut(archived.id).activate(archived.spaceId) }
        if (shell.isPrivate) activity.browsingModeManager.mode = BrowsingMode.Normal
        openIn(spaces.current.active, archived.url, archived.title)
        shell.showPage()
        shell.hideSidebar()
    }

    override fun showNewVersion() {
        val version = components.updates.newVersion.value ?: return
        tabs.addTab(url = components.updates.pageOf(version), selectTab = true, private = shell.isPrivate)
        shell.showPage()
        shell.hideSidebar()
    }

    override fun dismissNewVersion() = components.updates.dismiss()

    /** Opens a page in a Space, wherever its site would go otherwise. */
    private fun openIn(space: Space, url: String, title: String) {
        val desktopMode = store.state.desktopMode
        val tab = createTab(url = url, title = title, contextId = space.contextId, desktopMode = desktopMode)
        spaces.edit { adopt(tab.id, spaceId = space.id) }
        store.dispatch(TabListAction.AddTabAction(tab, select = true))
        session.loadUrl(url, tab.id)
    }

    /** Reopens [tab] in [targetContextId] so moving across Space boundaries never leaks cookies. */
    private fun rehomeTab(
        entry: Entry,
        tab: TabSessionState,
        targetSpaceId: String?,
        targetContextId: String?,
        asEssential: Boolean,
    ): String {
        val fresh = createTab(url = tab.content.url, title = tab.content.title, contextId = targetContextId)
        val isOnScreen = entry.isSelected
        spaces.edit {
            val filed =
                when {
                    entry.pinId != null ->
                        filePin(entry.pinId, if (asEssential) null else targetSpaceId).updatePin(entry.pinId) {
                            it.copy(tabId = fresh.id)
                        }
                    asEssential -> pin(fresh.id, entry.url, entry.title, essential = true)
                    targetSpaceId != null -> adopt(fresh.id).moveTab(fresh.id, targetSpaceId)
                    else -> adopt(fresh.id)
                }
            if (isOnScreen) filed.visit(fresh.id) else filed
        }
        shell.splits.end(tab.id)
        store.dispatch(TabListAction.AddTabAction(fresh, select = isOnScreen))
        if (isOnScreen) session.loadUrl(fresh.content.url, fresh.id)
        tabs.removeTab(tab.id)
        // The page is still there, so there is nothing to undo.
        store.dispatch(UndoAction.ClearRecoverableTabs(store.state.undoHistory.tag))
        return fresh.id
    }

    /** Opens a pinned site that is not open, and returns the tab. */
    private fun wake(pinId: String, select: Boolean): String? {
        val pin = spaces.current.pins.firstOrNull { it.id == pinId } ?: return null
        // Essentials are shared across every Space and must never inherit an isolated Space's cookie jar.
        val contextId = pin.spaceId?.let(spaces.current::space)?.contextId
        val tab = createTab(url = pin.url, title = pin.title, contextId = contextId)
        spaces.edit { updatePin(pinId) { it.copy(tabId = tab.id) }.visitIf(select, tab.id) }
        store.dispatch(TabListAction.AddTabAction(tab, select = select))
        if (select) session.loadUrl(pin.url, tab.id)
        return tab.id
    }

    private fun Layout.visitIf(condition: Boolean, tabId: String) = if (condition) visit(tabId) else this
}
