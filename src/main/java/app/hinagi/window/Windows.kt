/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import app.hinagi.space.SavedSpaces
import java.util.concurrent.CopyOnWriteArrayList
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.store.BrowserStore
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.components.AppStore
import org.mozilla.fenix.components.appstate.AppAction
import org.mozilla.fenix.components.appstate.AppState
import org.mozilla.fenix.components.appstate.AppStoreReducer

/**
 * Every window of the browser.
 *
 * They share tabs and Spaces. Firefox knows of a single selected tab, and it is the one in the window in [front], which
 * is the one used last. So everything that goes to "the selected tab" goes where the user is. The other windows are
 * shown the shared state with their own tab in place of that one, and stay as they are.
 *
 * A page can only be in one place. The window that has it keeps it.
 *
 * All of this happens on the main thread, except that the shared state may change on any.
 */
class Windows(
    private val store: BrowserStore,
    private val appStore: AppStore,
    private val spaces: SavedSpaces,
    /** Brings the task with this id before the others. */
    private val moveToFront: (taskId: Int) -> Unit = {},
    /** Called with the kind of browsing in the window that comes to the front. */
    private val onModeChange: (BrowsingMode) -> Unit = {},
) {
    private val open = CopyOnWriteArrayList<BrowserWindow>()

    /** Windows that are being built anew. */
    private val leaving = HashMap<Int, BrowserWindow>()

    private val tabs = store.observeManually { showTabs() }.apply { resume() }
    private val app = appStore.observeManually { showApp() }.apply { resume() }

    @Volatile
    var front: BrowserWindow? = null
        private set

    val isAnyOpen: Boolean
        get() = open.isNotEmpty()

    init {
        spaces.observe { showSpaces() }
    }

    fun add(taskId: Int) =
        BrowserWindow(
                taskId = taskId,
                windows = this,
                store = WindowBrowserStore(store),
                spaces = WindowSpaces(spaces),
                state = appStore.state,
            )
            .also {
                open += it
                if (open.size == 1 && leaving.isEmpty()) front = it
                refresh()
            }

    /** Tells [window] what to show, and lets it have the attention if it is new. */
    internal fun enter(window: BrowserWindow, start: Start?, isNew: Boolean) {
        val former = leaving.remove(window.taskId)
        // Alone, a window sees everything as it is.
        if (former?.wasFront == true && open.size == 1) front = window
        window.takesRestored = start == null && window == front && !store.state.restoreComplete
        if (window == front) {
            window.awaited = start?.tabId
            return
        }
        window.tabId = if (former != null) former.tabId else start?.tabId
        window.spaceId = former?.spaceId ?: start?.spaceId ?: spaces.current.activeId
        window.state =
            former?.state ?: AppState(mode = BrowsingMode.fromBoolean(start?.isPrivate == true)).let {
                appStore.state.withWindowOf(it)
            }
        if (isNew || front == null) comeForward(window) else refresh()
    }

    internal fun leave(window: BrowserWindow, isComingBack: Boolean) {
        if (!open.remove(window)) return
        if (window == front) {
            window.remember()
            window.wasFront = true
            front = null
        }
        if (isComingBack) leaving[window.taskId] = window
        refresh()
    }

    private fun BrowserWindow.remember() {
        tabId = awaited ?: this@Windows.store.state.selectedTabId
        spaceId = this@Windows.spaces.current.activeId
        state = appStore.state
    }

    internal fun comeForward(window: BrowserWindow) {
        if (window == front || window !in open) return
        front?.remember()
        // Until everything is in place nobody is in front, so that no window gets to see half of it.
        front = null
        appStore.show(appStore.state.withWindowOf(window.state))
        val tabId = window.tabId?.takeIf { store.state.findTab(it) != null && !isElsewhere(it, window) }
        if (tabId != null) store.dispatch(TabListAction.SelectTabAction(tabId)) else selectNone()
        window.spaceId?.let { spaces.edit { activate(it) } }
        window.awaited = window.tabId.takeIf { tabId == null && !store.state.restoreComplete }
        onModeChange(window.state.mode)
        front = window
        refresh()
        window.onComeForward()
    }

    /** Firefox asks for the last kind of browsing whenever it builds a window. That is not always the one of this window. */
    internal fun <T> withModeOf(window: BrowserWindow, build: () -> T): T {
        // Alone, it is.
        if (open.size == 1) return build()
        onModeChange(window.appStore.state.mode)
        return build().also { front?.let { onModeChange(it.appStore.state.mode) } }
    }

    /** Something may have been opened before the last session is back, a link from another app perhaps. It stays. */
    internal fun onRestoring() {
        if (store.state.restoreComplete || store.state.selectedTabId == null) return
        front?.awaited = store.state.selectedTabId
    }

    /**
     * The tabs of the last session are there, and one of them is selected. That is the one of the window the app was
     * started with. Others know themselves what they are waiting for.
     */
    internal fun onRestored() {
        val restored = store.state.selectedTabId
        for (window in open) {
            if (window.takesRestored && window != front && window.tabId == null) window.tabId = restored
        }
        front?.takeIf { !it.takesRestored }?.let { window ->
            val tabId = window.awaited?.takeIf { store.state.findTab(it) != null && !isElsewhere(it, window) }
            if (tabId == null) selectNone() else if (tabId != restored) store.dispatch(TabListAction.SelectTabAction(tabId))
        }
        for (window in open) {
            window.awaited = null
            window.takesRestored = false
        }
        refresh()
    }

    /** Takes the page out of the window in front. */
    fun selectNone() = synchronized(store) { store.show(store.state.copy(selectedTabId = null)) }

    /** Whether a window other than [window] shows this tab. */
    fun isElsewhere(tabId: String, window: BrowserWindow? = front) = open.any { it != window && tabId in shownIn(it) }

    /** Every tab that is on screen in a window other than the one in front. */
    fun elsewhere(): Set<String> = open.filter { it != front }.flatMapTo(HashSet(), ::shownIn)

    /** Whether a tab is on screen anywhere. */
    fun isShown(tabId: String) = open.any { tabId in shownIn(it) }

    /** Every tab that is on screen in a window, or would be if there were no settings or the like in front of it. */
    fun inUse(): Set<String> =
        open.flatMapTo(HashSet()) { window ->
            val selected = if (window == front) store.state.selectedTabId else window.tabId
            shownIn(window) + listOfNotNull(selected, selected?.let(window.partnerOf))
        }

    /** The tabs that this one shares the screen with, in whatever window. */
    fun partnersOf(tabId: String): List<String> = open.mapNotNull { it.partnerOf(tabId) }

    private fun shownIn(window: BrowserWindow) =
        listOfNotNull(window.page, window.partner?.takeIf { canBePartner(it, window) })

    /** Whether [window] may show this tab next to another. Each window has pairs of its own, and they may overlap. */
    internal fun canBePartner(tabId: String, window: BrowserWindow) =
        open.none { it != window && it.page == tabId } &&
            open.takeWhile { it != window }.none { it.partner == tabId }

    /** Goes to the window that shows this tab, unless that is the one in front. */
    fun reveal(tabId: String): Boolean {
        if (front == null) return false
        val window = open.firstOrNull { it != front && tabId in shownIn(it) } ?: return false
        comeForward(window)
        moveToFront(window.taskId)
        return true
    }

    /** The interface of a window in the back changes for that window only, what it shares for all of them. */
    internal fun send(window: BrowserWindow, action: AppAction) {
        if (window == front) return appStore.dispatch(action)
        synchronized(appStore) {
            val before = appStore.state
            window.state = AppStoreReducer.reduce(before.withWindowOf(window.state), action)
            appStore.dispatch(action)
            appStore.show(appStore.state.withWindowOf(before))
        }
        showApp()
    }

    internal fun refresh() {
        showTabs()
        showApp()
        showSpaces()
    }

    private fun showTabs() =
        synchronized(store) {
            val state = store.state
            val wanted = open.associateWith { if (it == front) state.selectedTabId else it.tabId.takeIf(state::has) }
            for ((window, tabId) in wanted) if (!window.isOnPage || window.page != tabId) window.page = null
            for ((window, tabId) in wanted.entries.sortedByDescending { it.key == front }) {
                val isTaken = tabId != null && isElsewhere(tabId, window)
                if (window.isOnPage && !isTaken) window.page = tabId
                val seen = if (window == front) state else state.quiet()
                val selected = tabId.takeUnless { isTaken }
                window.store.show(if (seen.selectedTabId == selected) seen else seen.copy(selectedTabId = selected))
            }
        }

    private fun showApp() =
        synchronized(appStore) {
            for (window in open) {
                window.appStore.show(
                    if (window == front) appStore.state else appStore.state.withWindowOf(window.state)
                )
            }
        }

    private fun showSpaces() {
        for (window in open) {
            val layout = spaces.current
            val spaceId = window.spaceId
            window.spaces.state.value = if (window == front || spaceId == null) layout else layout.activate(spaceId)
        }
    }

    /** What a new window starts with. */
    data class Start(val tabId: String?, val spaceId: String?, val isPrivate: Boolean = false)
}

private fun BrowserState.has(tabId: String?) = tabId != null && findTab(tabId) != null
