/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.feed

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.space.Feed
import app.hinagi.space.Folder
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.MutableHeaders
import mozilla.components.concept.fetch.Request
import mozilla.components.concept.fetch.Response
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedsTest {
    private val file = File.createTempFile("feeds", null).apply { delete() }
    private val requests = mutableListOf<Request>()
    private val pages = mutableMapOf<String, String>()
    private var isOnline = true
    private var time = 1_000_000 * MINUTE
    private var feeds = feeds()
    private val news = Folder("News", "home", id = "news", feed = Feed(FEED, count = 3))

    private fun feeds() =
        Feeds(
            file = file,
            scope = CoroutineScope(Dispatchers.Unconfined),
            client = {
                object : Client() {
                    override fun fetch(request: Request): Response {
                        requests += request
                        if (!isOnline) throw IOException("No connection")
                        val page = pages[request.url]
                        val body = Response.Body(page.orEmpty().byteInputStream())
                        return Response(request.url, if (page == null) 404 else 200, MutableHeaders(), body)
                    }
                }
            },
            now = { time },
            io = Dispatchers.Unconfined,
        )

    private fun publish(vararg names: String, url: String = FEED) {
        val items = names.joinToString("") { "<item><title>$it</title><link>https://news.example/$it</link></item>" }
        pages[url] = "<rss><channel><title>News</title>$items</channel></rss>"
    }

    private fun look(vararg folders: Folder = arrayOf(news)) = runBlocking { feeds.look(folders.toList()) }

    private fun find(address: String) = runBlocking { feeds.find(address) }

    private fun shown(feed: Feed = news.feed!!) = feeds.state.value["news"]?.visible(feed)?.map { it.title }

    private fun open(name: String) = feeds.open("news", "https://news.example/$name")

    @After
    fun tearDown() {
        file.delete()
    }

    @Test
    fun `asks without saying who`() {
        publish("a")
        look()
        val request = requests.single()
        assertEquals(FEED, request.url)
        assertEquals(Request.CookiePolicy.OMIT, request.cookiePolicy)
        assertNull(request.body)
        assertEquals(0, request.headers?.size ?: 0)
    }

    @Test
    fun `asks every half hour at most, also after a restart`() {
        publish("a")
        look()
        time += 30 * MINUTE - 1
        look()
        feeds = feeds()
        look()
        assertEquals(1, requests.size)
        assertEquals(listOf("a"), shown())
        time += 1
        publish("b", "a")
        look()
        assertEquals(listOf("b", "a"), shown())
    }

    @Test
    fun `several windows ask only once`() {
        publish("a")
        runBlocking { List(3) { async { feeds.look(listOf(news)) } }.awaitAll() }
        assertEquals(1, requests.size)
    }

    @Test
    fun `leaves other folders alone`() {
        look(Folder("Plain", "home"))
        assertTrue(requests.isEmpty())
        assertTrue(feeds.state.value.isEmpty())
    }

    @Test
    fun `a clock that was set back does not matter`() {
        publish("a")
        look()
        time -= 300 * MINUTE
        look()
        assertEquals(2, requests.size)
    }

    @Test
    fun `without a connection everything stays, and it asks again soon`() {
        publish("a")
        look()
        time += 30 * MINUTE
        isOnline = false
        look()
        look()
        assertEquals(2, requests.size)
        assertEquals(listOf("a"), shown())
        isOnline = true
        time += 2 * MINUTE
        look()
        assertEquals(3, requests.size)
    }

    @Test
    fun `can be asked to look now`() {
        publish("a")
        look()
        publish("b", "a")
        assertTrue(runBlocking { feeds.refresh(news) })
        assertEquals(listOf("b", "a"), shown())
        pages.clear()
        assertFalse(runBlocking { feeds.refresh(news) })
        assertEquals(listOf("b", "a"), shown())
    }

    @Test
    fun `what was opened goes, and nothing older takes its place`() {
        publish("a", "b", "c", "d")
        look()
        assertEquals(listOf("a", "b", "c"), shown())
        open("b")
        assertEquals(listOf("a", "c"), shown())
        assertEquals(listOf("a", "b", "c"), shown(news.feed!!.copy(keepsOpened = true)))
        assertEquals(listOf("a", "c", "d"), shown(news.feed!!.copy(count = 5)))
    }

    @Test
    fun `remembers what was opened for as long as the feed has it`() {
        publish("a", "b")
        look()
        open("a")
        open("b")
        feeds = feeds()
        time += 30 * MINUTE
        publish("c", "a")
        look()
        assertEquals(listOf("c"), shown())
        assertEquals(setOf("https://news.example/a"), feeds.state.value["news"]?.opened)
    }

    @Test
    fun `forgets about folders that are gone`() {
        publish("a")
        look()
        feeds.keepOnly(emptyList())
        assertTrue(feeds.state.value.isEmpty())
        assertTrue(feeds().state.value.isEmpty())
    }

    @Test
    fun `starts over with a file that makes no sense`() {
        file.writeText("[")
        assertTrue(feeds().state.value.isEmpty())
    }

    @Test
    fun `finds the feed of a site`() {
        publish("a")
        pages["https://news.example"] =
            """<html><head><link rel="alternate" type="application/rss+xml" href="$FEED"></head>"""
        val found = find(" news.example ") as Finding.Found
        assertEquals(FEED, found.url)
        assertEquals("News", found.issue.title)
        feeds.fill("news", found.issue)
        assertEquals(listOf("a"), shown())
        // It is fresh already.
        requests.clear()
        look()
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `finds a feed in one of the usual places when the page does not name it`() {
        pages["https://news.example/today/weather?a=1"] = "<html><head></head></html>"
        publish("a", url = "https://news.example/rss.xml")
        assertEquals("https://news.example/rss.xml", (find("news.example/today/weather?a=1") as Finding.Found).url)
    }

    @Test
    fun `takes the address of a feed as it is`() {
        publish("a")
        assertEquals(FEED, (find(FEED) as Finding.Found).url)
        assertEquals(1, requests.size)
    }

    @Test
    fun `finds the versions of a repository, or its changes if it has none`() {
        val releases = "https://github.com/someone/boat/releases.atom"
        val commits = "https://github.com/someone/boat/commits.atom"
        publish(url = releases)
        publish("fix", url = commits)
        assertEquals(commits, (find("github.com/someone/boat") as Finding.Found).url)
        publish("v1", url = releases)
        assertEquals(releases, (find("https://github.com/someone/boat.git") as Finding.Found).url)
    }

    @Test
    fun `other pages on GitHub are pages like any other`() {
        assertEquals(emptyList<String>(), feedsOnGitHub("https://github.com/someone"))
        assertEquals(emptyList<String>(), feedsOnGitHub("https://github.com/someone/boat/issues"))
        assertEquals(emptyList<String>(), feedsOnGitHub("https://github.com.evil.example/someone/boat"))
        assertEquals(2, feedsOnGitHub("https://www.github.com/someone/boat/?tab=readme#top").size)
    }

    @Test
    fun `says why there is no feed`() {
        pages["https://quiet.example"] = "<html><head></head></html>"
        assertEquals(Finding.Nothing, find("quiet.example"))
        assertEquals(Finding.Nothing, find("gone.example"))
        isOnline = false
        assertEquals(Finding.Unreachable, find("quiet.example"))
    }

    @Test
    fun `does not ask for what is no address`() {
        for (text in listOf("", "news", "two words.example", "file:///sdcard/a.xml", "javascript://a.example")) {
            assertEquals(Finding.Nothing, find(text))
        }
        assertTrue(requests.isEmpty())
        assertEquals("http://192.168.1.2:80/feed", toWebAddress("http://192.168.1.2:80/feed"))
    }

    private companion object {
        const val FEED = "https://news.example/feed.xml"
        const val MINUTE = 60_000L
    }
}
