/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.content.Context
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import mozilla.components.compose.browser.toolbar.concept.PageOrigin
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarInteraction.BrowserToolbarEvent
import mozilla.components.lib.publicsuffixlist.PublicSuffixList
import mozilla.components.support.ktx.kotlin.applyRegistrableDomainSpan
import mozilla.components.support.ktx.util.URLStringUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DocksTest {
    private val event = object : BrowserToolbarEvent {}

    private fun origin(text: CharSequence?) = PageOrigin(hint = 0, title = null, url = text, onClick = event)

    /** What Fenix hands over for the address of a page. */
    private fun page(url: String): PageOrigin {
        val suffixes = PublicSuffixList(ApplicationProvider.getApplicationContext<Context>())
        return origin(runBlocking { URLStringUtils.toDisplayUrl(url.applyRegistrableDomainSpan(suffixes)) })
    }

    private fun address(text: String) =
        origin(SpannableString(text).apply { setSpan(ForegroundColorSpan(0), 0, text.length, 0) })

    @Test
    fun `addresses drop paths and userinfo while keeping non-http schemes`() {
        assertEquals("kiyi.example", address("kiyi.example/vapur").label())
        assertEquals("evil.example", address("bank.example@evil.example/login").label())
        assertEquals("evil.example", address("user:pass@evil.example/login").label())
        assertEquals("evil.example", address("https://bank.example@evil.example/login").label())
        assertEquals("evil.example", address("evil.example\\@bank.example").label())
        assertEquals("localhost:8080", address("localhost:8080/test").label())
        assertEquals("data:text/html,<b>hi</b>", address("data:text/html,<b>hi</b>").label())
        assertEquals("file:///sdcard/a.html", address("file:///sdcard/a.html").label())
        assertEquals("about:blank", address("about:blank").label())
        assertEquals("kiyi.example", address("kiyi.example/vapur").site())
    }

    @Test
    fun `a page cannot put another site in place of its own`() {
        val ending = "/".repeat(60) + "https://www.bank.example"

        assertEquals("evil.example", page("blob:https://evil.example/6f0c1e1c#$ending").label())
        assertEquals("a_b.evil.example", page("https://a_b.evil.example$ending").label())
        assertEquals("[2001:db8::1]:8443", page("https://[2001:db8::1]:8443$ending").label())
        // Not a site, so what does not fit is cut off at the end.
        assertNull(page("about:blank#$ending").site())
        assertNull(page("data:text/html,$ending").site())
    }

    @Test
    fun `search terms stay intact and are not treated as addresses`() {
        val search = origin("what is https://example.com")

        assertEquals("what is https://example.com", search.label())
        assertNull(search.site())
        assertNull(origin("   ").label())
        assertNull(origin(null).label())
    }
}
