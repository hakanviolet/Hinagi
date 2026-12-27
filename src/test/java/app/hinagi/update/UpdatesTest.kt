/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.update

import android.content.Context
import android.os.Looper
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.MutableHeaders
import mozilla.components.concept.fetch.Request
import mozilla.components.concept.fetch.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class UpdatesTest {
    private val preferences =
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val requests = mutableListOf<Request>()
    private var answer: () -> Response = { release("v0.2.0") }
    private var time = 1_000 * DAY
    private var updates = updates("0.1.6")

    private fun updates(installed: String) =
        Updates(
            preferences = preferences,
            switch = "switch",
            repository = "someone/browser",
            installed = installed,
            client = {
                object : Client() {
                    override fun fetch(request: Request): Response {
                        requests += request
                        return answer()
                    }
                }
            },
            now = { time },
            io = Dispatchers.Unconfined,
        )

    private fun respond(status: Int, text: String) =
        Response("https://api.github.com", status, MutableHeaders(), Response.Body(text.byteInputStream()))

    private fun release(tag: String) = respond(200, """{"html_url": "https://elsewhere.example", "tag_name": "$tag"}""")

    private fun look() = runBlocking { updates.look() }

    @Test
    fun `tells about a newer version`() {
        assertNull(updates.newVersion.value)
        look()
        assertEquals("0.2.0", updates.newVersion.value)
    }

    @Test
    fun `says nothing about the version that is installed, or an older one`() {
        for (tag in listOf("v0.1.6", "v0.1.5")) {
            answer = { release(tag) }
            look()
            assertNull(updates.newVersion.value)
            time += DAY
        }
        assertEquals(2, requests.size)
    }

    @Test
    fun `asks without saying who`() {
        look()
        val request = requests.single()
        assertEquals("https://api.github.com/repos/someone/browser/releases/latest", request.url)
        assertEquals(Request.CookiePolicy.OMIT, request.cookiePolicy)
        assertEquals(listOf("Accept"), request.headers?.map { it.name })
        assertNull(request.body)
    }

    @Test
    fun `asks once a day, also after a restart`() {
        look()
        time += DAY - 1
        look()
        updates = updates("0.1.6")
        look()
        assertEquals(1, requests.size)
        assertEquals("0.2.0", updates.newVersion.value)
        time += 1
        look()
        assertEquals(2, requests.size)
    }

    @Test
    fun `several windows ask only once`() {
        runBlocking { List(3) { async { updates.look() } }.awaitAll() }
        assertEquals(1, requests.size)
    }

    @Test
    fun `a clock that was set back does not matter`() {
        look()
        time -= 30 * DAY
        look()
        assertEquals(2, requests.size)
    }

    @Test
    fun `without a connection it tries again next time`() {
        answer = { throw IOException() }
        look()
        assertNull(updates.newVersion.value)
        answer = { release("v0.2.0") }
        look()
        assertEquals("0.2.0", updates.newVersion.value)
    }

    @Test
    fun `an answer that makes no sense changes nothing, and is not asked for again at once`() {
        look()
        val answers =
            listOf(respond(403, "{}"), respond(200, "<html>"), respond(200, "{}"), release("../../evil"), release("nightly"))
        for (next in answers) {
            time += DAY
            answer = { next }
            look()
            look()
            assertEquals("0.2.0", updates.newVersion.value)
        }
        assertEquals(1 + answers.size, requests.size)
    }

    @Test
    fun `a version that is not wanted stays away, the next one does not`() {
        look()
        updates.dismiss()
        assertNull(updates.newVersion.value)
        updates = updates("0.1.6")
        assertNull(updates.newVersion.value)

        time += DAY
        answer = { release("v0.2.1") }
        look()
        assertEquals("0.2.1", updates.newVersion.value)
    }

    @Test
    fun `it is gone once installed`() {
        look()
        updates = updates("0.2.0")
        assertNull(updates.newVersion.value)
    }

    @Test
    fun `nothing is asked or shown when turned off`() {
        look()
        preferences.edit { putBoolean("switch", false) }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(updates.newVersion.value)
        time += DAY
        look()
        assertEquals(1, requests.size)

        preferences.edit { putBoolean("switch", true) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("0.2.0", updates.newVersion.value)
    }

    @Test
    fun `the page is the one of the version`() =
        assertEquals("https://github.com/someone/browser/releases/tag/v0.2.0", updates.pageOf("0.2.0"))

    @Test
    fun `versions are compared by number`() {
        assertTrue(isNewer("0.1.10", "0.1.9"))
        assertTrue(isNewer("1.0", "0.9.9"))
        assertTrue(isNewer("0.2", "0.1.6"))
        assertFalse(isNewer("0.1.9", "0.1.10"))
        assertFalse(isNewer("0.2", "0.2.0"))
        assertFalse(isNewer("", "0.1.0"))
        assertFalse(isNewer("99999999999", "0.1.0"))
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1_000L
    }
}
