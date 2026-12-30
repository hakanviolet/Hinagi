/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.media

import io.mockk.mockk
import io.mockk.verify
import mozilla.components.browser.state.action.MediaSessionAction.ActivatedMediaSessionAction
import mozilla.components.browser.state.action.MediaSessionAction.DeactivatedMediaSessionAction
import mozilla.components.browser.state.action.MediaSessionAction.UpdateMediaMutedAction
import mozilla.components.browser.state.action.TabListAction.AddTabAction
import mozilla.components.browser.state.action.TabListAction.RemoveTabAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.mediasession.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MuteMiddlewareTest {
    private val store = BrowserStore(middleware = listOf(MuteMiddleware()))

    private fun open() = store.dispatch(AddTabAction(createTab("https://radio.example", id = "radio")))

    /** The page begins to play something. */
    private fun play() =
        mockk<MediaSession.Controller>(relaxed = true).also {
            store.dispatch(ActivatedMediaSessionAction("radio", it))
        }

    private val isMuted
        get() = store.state.findTab("radio")?.mediaSessionState?.muted

    @Test
    fun `a muted tab stays muted on the next page`() {
        open()
        play()
        store.dispatch(UpdateMediaMutedAction("radio", true))
        store.dispatch(DeactivatedMediaSessionAction("radio"))
        val next = play()

        verify(exactly = 1) { next.muteAudio(true) }
        assertEquals(true, isMuted)
    }

    @Test
    fun `a tab that may be heard again is left alone`() {
        open()
        play()
        store.dispatch(UpdateMediaMutedAction("radio", true))
        store.dispatch(UpdateMediaMutedAction("radio", false))
        val next = play()

        verify(exactly = 0) { next.muteAudio(any()) }
        assertEquals(false, isMuted)
    }

    @Test
    fun `a closed tab is forgotten`() {
        open()
        play()
        store.dispatch(UpdateMediaMutedAction("radio", true))
        store.dispatch(RemoveTabAction("radio"))
        open()
        play()

        assertEquals(false, isMuted)
    }
}
