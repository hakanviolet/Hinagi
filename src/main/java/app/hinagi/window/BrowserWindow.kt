/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import android.os.Bundle
import org.mozilla.fenix.components.Components
import org.mozilla.fenix.components.appstate.AppState

/** One window, and what it sees of all that the windows share. */
class BrowserWindow
internal constructor(
    val taskId: Int,
    private val windows: Windows,
    val store: WindowBrowserStore,
    val spaces: WindowSpaces,
    /** The interface as it was when another window got the attention. */
    @Volatile internal var state: AppState,
) {
    val appStore = WindowAppStore(state) { windows.send(this, it) }

    /** Null in tests, which do without. */
    internal var components: Components? = null

    /** The tab and the Space that were here when another window got the attention. */
    @Volatile internal var tabId: String? = null
    @Volatile internal var spaceId: String? = null

    internal var wasFront = false

    /** A tab that has yet to be restored. */
    internal var awaited: String? = null

    /** Whether the page of the last session belongs here, once it has been restored. */
    internal var takesRestored = false

    /** The tab whose page is on screen here. */
    @Volatile
    internal var page: String? = null

    /** Finds the tab that belongs next to another one. */
    var partnerOf: (tabId: String) -> String? = { null }

    /** Called when this window gets the attention that another one had. */
    var onComeForward: () -> Unit = {}

    /** Whether there is a page on screen, or else the Space, the settings and so on. */
    var isOnPage = false
        set(value) {
            if (field == value) return
            field = value
            windows.refresh()
        }

    val isFront: Boolean
        get() = windows.front == this

    internal val partner: String?
        get() = page?.let(partnerOf)

    /** Whether this tab may be shown next to another one here. */
    fun canBePartner(tabId: String) = windows.canBePartner(tabId, this)

    /** Goes to the window that shows this tab, if it is another one. */
    fun reveal(tabId: String) = windows.reveal(tabId)

    fun isElsewhere(tabId: String) = windows.isElsewhere(tabId, this)

    /** Leaves this window without a page. */
    fun selectNone() = windows.selectNone()

    /**
     * Has to come before anything in the window is built.
     *
     * @param build Builds what depends on the kind of browsing here.
     */
    fun <T> enter(start: Windows.Start?, saved: Bundle?, build: () -> T): T {
        val before = saved?.getBundle(STATE)?.run { Windows.Start(getString(TAB), getString(SPACE)) }
        windows.enter(this, before ?: start, isNew = saved == null)
        return windows.withModeOf(this, build)
    }

    fun comeForward() = windows.comeForward(this)

    /** @param isComingBack Whether the window is only built anew, for another theme perhaps. */
    fun leave(isComingBack: Boolean) = windows.leave(this, isComingBack)

    fun save(state: Bundle) =
        state.putBundle(
            STATE,
            Bundle().apply {
                putString(TAB, store.state.selectedTabId)
                putString(SPACE, spaces.current.activeId)
            },
        )

    private companion object {
        const val STATE = "hinagiWindow"
        const val TAB = "tab"
        const val SPACE = "space"
    }
}
