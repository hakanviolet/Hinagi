/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.peek

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.EngineSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PeekTest {
    private val calls = mutableListOf<String>()
    private val observer = slot<EngineSession.Observer>()
    private val engine = mockk<Engine>()
    private lateinit var peek: Peek

    private val host =
        object : PeekHost {
            override fun outgrow(event: PageEvent) {
                calls += "outgrow"
            }

            override fun handBack(event: PageEvent) {
                calls += "handBack"
            }

            override fun end() {
                calls += "end"
            }
        }

    @Before
    fun setUp() {
        val session = mockk<EngineSession>(relaxed = true)
        every { session.register(capture(observer)) } answers {}
        every { engine.createSession(any(), any()) } returns session
        peek = Peek(engine, "https://a.example/", "parent", isPrivate = false, contextId = null, host = host)
    }

    @Test
    fun `a search is known by its words until a result is opened`() {
        val url = "https://search.example/?q=stone+pier"
        val search = Peek(engine, url, "parent", isPrivate = false, contextId = null, host = host, query = "stone pier")
        observer.captured.onNavigationStateChange(canGoBack = false)
        assertEquals("stone pier", search.searchTerms)

        observer.captured.onNavigationStateChange(canGoBack = true)
        assertEquals("", search.searchTerms)

        observer.captured.onNavigationStateChange(canGoBack = false)
        assertEquals("stone pier", search.searchTerms)
    }

    @Test
    fun `a link to a file is left to the page it is on`() {
        observer.captured.onExternalResource("https://a.example/file.pdf", response = null)

        assertEquals(listOf("handBack"), calls)
    }

    @Test
    fun `a page that offers a file does so in a tab of its own`() {
        observer.captured.onLocationChange("https://a.example/", hasUserGesture = false)
        observer.captured.onExternalResource("https://a.example/file.pdf", response = null)

        assertEquals(listOf("outgrow"), calls)
    }

    @Test
    fun `nothing is said about a connection before it stands`() {
        assertNull(peek.isSecure)

        observer.captured.onLocationChange("https://www.a.example/", hasUserGesture = false)
        observer.captured.onSecurityChange(secure = true)
        assertEquals(true, peek.isSecure)

        observer.captured.onLocationChange("https://a.example/#there", hasUserGesture = true)
        assertEquals(true, peek.isSecure)

        observer.captured.onLocationChange("http://b.example/", hasUserGesture = true)
        assertNull(peek.isSecure)

        observer.captured.onSecurityChange(secure = false)
        assertEquals(false, peek.isSecure)
    }
}
