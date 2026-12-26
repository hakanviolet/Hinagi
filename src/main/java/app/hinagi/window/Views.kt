/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import app.hinagi.space.Layout
import app.hinagi.space.Spaces
import kotlinx.coroutines.flow.MutableStateFlow
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.store.BrowserStore
import org.mozilla.fenix.components.AppStore
import org.mozilla.fenix.components.appstate.AppAction
import org.mozilla.fenix.components.appstate.AppState

/** The tabs as one window sees them. Whatever is done to them is done for all windows. */
class WindowBrowserStore(private val all: BrowserStore) : BrowserStore(all.state) {
    override fun dispatch(action: BrowserAction) {
        // The class above dispatches before there is anything here.
        @Suppress("UNNECESSARY_SAFE_CALL") all?.dispatch(action)
    }
}

/** The state of the interface as one window sees it. */
class WindowAppStore(initial: AppState, private val send: (AppAction) -> Unit) : AppStore(initial) {
    override fun dispatch(action: AppAction) = send(action)
}

/** The Spaces as one window sees them. */
class WindowSpaces(private val all: Spaces) : Spaces {
    override val state = MutableStateFlow(all.current)

    override fun edit(change: Layout.() -> Layout) = all.edit(change)

    override fun flush() = all.flush()
}

/** For a window that does not have the attention: nothing in it may ask for something, because all of them would. */
internal fun BrowserState.quiet() =
    copy(
        extensions =
            if (extensions.values.any { it.popupSession != null || it.popupSessionId != null }) {
                extensions.mapValues { (_, it) -> it.copy(popupSession = null, popupSessionId = null) }
            } else {
                extensions
            },
        webExtensionPromptRequest = null,
        pendingExtensionUpdateReviewRequest = null,
        showExtensionsProcessDisabledPrompt = false,
    )

/** This state with everything that belongs to a single window taken from [other]. */
internal fun AppState.withWindowOf(other: AppState) =
    copy(
        mode = other.mode,
        orientation = other.orientation,
        openInFirefoxRequested = other.openInFirefoxRequested,
        standardSnackbarError = other.standardSnackbarError,
        snackbarState = other.snackbarState,
        readerViewState = other.readerViewState,
        showFindInPage = other.showFindInPage,
        webCompatState = other.webCompatState,
        searchState = other.searchState,
        lensState = other.lensState,
        qrScannerState = other.qrScannerState,
        voiceSearchState = other.voiceSearchState,
        isTabsTrayVisible = other.isTabsTrayVisible,
    )
