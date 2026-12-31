/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.feed

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedReaderTest {
    private fun read(xml: String, url: String = "https://harbour.example/feed") = readFeed(xml.toByteArray(), url)

    private fun rss(vararg items: String) =
        """<?xml version="1.0"?>
        <rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/">
        <channel><title>Harbour News</title><link>https://harbour.example/</link>
        <image><title>Logo</title><link>https://harbour.example/logo</link></image>
        ${items.joinToString("") { "<item>$it</item>" }}</channel></rss>"""

    private fun titles(xml: String) = read(xml)?.stories?.map { it.title }

    @Test
    fun `reads RSS`() {
        val issue =
            read(
                rss(
                    """<title>New pier opens</title><link>https://harbour.example/pier</link><guid isPermaLink="false">7</guid>
                    <media:content><media:title>A photo</media:title></media:content><media:title>Photo</media:title>
                    <atom:link href="https://harbour.example/other"/><pubDate>Thu, 31 Dec 2026 08:00:00 GMT</pubDate>""",
                    """<title><![CDATA[Fish &amp; <b>chips</b> &#8211; again]]></title><guid>https://harbour.example/fish</guid>""",
                )
            )
        assertEquals(
            Issue(
                "Harbour News",
                listOf(
                    Story("7", "https://harbour.example/pier", "New pier opens"),
                    Story("https://harbour.example/fish", "https://harbour.example/fish", "Fish & chips – again"),
                ),
            ),
            issue,
        )
    }

    @Test
    fun `reads Atom, such as the versions of a repository`() {
        val issue =
            read(
                """<?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns="http://www.w3.org/2005/Atom"><id>tag:x</id><title>Release notes from boat</title>
                <link type="text/html" rel="alternate" href="https://github.com/someone/boat/releases"/>
                <entry><id>v2</id><updated>2026-12-30T10:00:00Z</updated><title>List&lt;Boat&gt; is faster</title>
                <link rel="replies" href="/comments"/><link rel="alternate" type="text/html" href="/someone/boat/v2"/>
                <content type="html">&lt;p&gt;Text&lt;/p&gt;</content><author><name>someone</name></author></entry>
                <entry><id>v1</id><title type="html">Tom &amp;amp; Ada</title><link href="https://github.com/v1"/>
                <updated>2026-12-01T10:00:00+03:00</updated></entry></feed>""",
                "https://github.com/someone/boat/releases.atom",
            )
        assertEquals(
            Issue(
                "Release notes from boat",
                listOf(
                    Story("v2", "https://github.com/someone/boat/v2", "List<Boat> is faster"),
                    Story("v1", "https://github.com/v1", "Tom & Ada"),
                ),
            ),
            issue,
        )
    }

    @Test
    fun `reads the oldest kind of RSS, where stories are next to the channel`() {
        val rdf =
            """<rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/"
            xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><title>Old</title></channel>
            <item><title>First</title><link>https://old.example/1</link><dc:date>2026-01-01T00:00:00Z</dc:date></item>
            <item><title>Second</title><link>https://old.example/2</link><dc:date>2026-02-01T00:00:00Z</dc:date></item>
            </rdf:RDF>"""
        assertEquals("Old", read(rdf)?.title)
        assertEquals(listOf("Second", "First"), titles(rdf))
    }

    @Test
    fun `puts the newest first only if everything has a date`() {
        fun item(title: String, day: Int?) =
            "<title>$title</title><link>https://a.example/$title</link>" +
                day?.let { "<pubDate>$it Dec 2026 08:00 +0300</pubDate>" }.orEmpty()
        assertEquals(listOf("c", "b", "a"), titles(rss(item("a", 1), item("c", 3), item("b", 2))))
        assertEquals(listOf("a", "c", "b"), titles(rss(item("a", 1), item("c", null), item("b", 2))))
    }

    @Test
    fun `leaves out what leads nowhere or somewhere odd, and what is there twice`() {
        val feed =
            rss(
                "<title>No link</title>",
                "<title>Script</title><link>javascript:alert(1)</link>",
                "<title>File</title><link>file:///sdcard/secret</link>",
                "<title>Good</title><link>/good</link>",
                "<title>Good again</title><link>/good</link>",
            )
        assertEquals(listOf("Good"), titles(feed))
        assertEquals("https://harbour.example/good", read(feed)?.stories?.single()?.url)
    }

    @Test
    fun `a story without a title goes by its text or its address`() {
        val feed =
            rss(
                "<description>&lt;p&gt;Just a   note&lt;/p&gt;</description><link>https://a.example/1</link>",
                "<link>https://a.example/2</link>",
            )
        assertEquals(listOf("Just a note", "https://a.example/2"), titles(feed))
    }

    @Test
    fun `keeps what came before a mistake`() {
        val feed = rss("<title>Whole</title><link>https://a.example/1</link>", "<title>Half")
        assertEquals(listOf("Whole"), titles(feed.substringBefore("Half") + "Ha"))
    }

    @Test
    fun `entities that a feed brings along do not grow`() {
        val lol = (1..9).joinToString("") { """<!ENTITY l$it "${"&l${it - 1};".repeat(10)}">""" }
        val feed = rss("<title>Fine &l9;</title><link>https://a.example/1</link>")
        val bomb = feed.replace("<rss ", """<!DOCTYPE rss [<!ENTITY l0 "lol">$lol]><rss """)
        assertTrue(read(bomb)?.stories.orEmpty().all { it.title.length < 200 })
    }

    @Test
    fun `a page is not a feed`() {
        assertNull(read("<!DOCTYPE html><html><head><title>Hello</title></head><body><br></body></html>"))
        assertNull(read("Not found"))
        assertNull(read(""))
    }

    @Test
    fun `understands the dates that are out there`() {
        val noon = Instant.parse("2026-12-31T12:00:00Z")
        for (text in
            listOf(
                "2026-12-31T12:00:00Z",
                "2026-12-31T15:00:00.000+03:00",
                "Thu, 31 Dec 2026 12:00:00 GMT",
                "Mon, 31 Dec 2026 15:00:00 +0300",
                "31 Dec 2026 07:00 EST",
            )) assertEquals(text, noon, parseTime(text))
        assertNull(parseTime("yesterday"))
        assertNull(parseTime(""))
    }

    @Test
    fun `finds the feed a page names`() {
        val page =
            """<html><head><link rel="stylesheet" href="/style.css">
            <LINK title='News' href='/feed?a=1&amp;b=2' type="application/rss+xml" rel=alternate />
            <link rel="alternate" type="application/atom+xml" href="/comments"></head>"""
        assertEquals("https://harbour.example/feed?a=1&b=2", findFeed(page, "https://harbour.example/news/"))
        assertNull(findFeed("""<link rel="alternate" hreflang="tr" href="/tr">""", "https://harbour.example/"))
        assertNull(
            findFeed("""<link rel="alternate" type="application/rss+xml" href="feed:x">""", "https://harbour.example/")
        )
    }
}
