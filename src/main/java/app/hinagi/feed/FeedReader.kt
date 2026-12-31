/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.feed

import android.text.Html
import android.util.Xml
import app.hinagi.peek.isWebAddress
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

/**
 * Something a site has published.
 *
 * @property id What the feed knows it by. It stays the same when the title changes.
 */
@Serializable data class Story(val id: String, val url: String, val title: String)

/** What a feed says about itself, and its [stories] from new to old. */
data class Issue(val title: String, val stories: List<Story>)

/**
 * Reads RSS and Atom.
 *
 * @param url Where the feed is. Addresses in it may be relative to that.
 * @return Null if this is not a feed.
 */
internal fun readFeed(content: ByteArray, url: String): Issue? {
    val parser = Xml.newPullParser()
    // Many feeds are not quite right. Entities a feed brings along are left alone, as they can be made to grow forever.
    parser.setFeature(Xml.FEATURE_RELAXED, true)
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    val reader = FeedReader(parser, url)
    try {
        parser.setInput(content.inputStream(), null)
        reader.read()
    } catch (_: XmlPullParserException) {
        // What came before the mistake still counts.
    } catch (_: IOException) {
        // The same goes for a feed that ends too early.
    }
    return reader.issue
}

private class FeedReader(private val parser: XmlPullParser, private val url: String) {
    private class Dated(val story: Story, val time: Instant?)

    private var isFeed = false
    private var title = ""
    private val found = mutableListOf<Dated>()

    val issue: Issue?
        get() {
            if (!isFeed) return null
            // Most feeds are in order already. Without a date for everything there is nothing better to go by.
            val sorted = if (found.any { it.time == null }) found else found.sortedByDescending { it.time }
            return Issue(title, sorted.map { it.story }.distinctBy { it.id })
        }

    fun read() {
        while (parser.next() != XmlPullParser.START_TAG) if (parser.eventType == XmlPullParser.END_DOCUMENT) return
        isFeed = parser.name in ROOTS
        if (!isFeed) return
        children {
            when (parser.name) {
                "channel" -> children { readPart() }
                else -> readPart()
            }
        }
    }

    private fun readPart() {
        when (parser.name) {
            "title" -> if (title.isEmpty()) title = readTitle()
            // Old feeds go on and on. The first ones are the newest.
            "item",
            "entry" -> if (found.size < MOST) readStory()?.let { found += it }
        }
    }

    private fun readStory(): Dated? {
        val namespace = parser.namespace
        var id = ""
        var link = ""
        var title = ""
        var text = ""
        var published: Instant? = null
        var updated: Instant? = null
        children {
            when {
                parser.namespace == DUBLIN_CORE -> if (parser.name == "date") published = published ?: readTime()
                // Others describe pictures, sounds and so on, and call that "title" and "link" as well.
                parser.namespace != namespace -> Unit
                else ->
                    when (parser.name) {
                        "title" -> title = readTitle()
                        "link" -> if (link.isEmpty()) link = readLink().orEmpty()
                        "id" -> id = readText()
                        "guid" -> {
                            val isLink = parser.getAttributeValue(null, "isPermaLink") != "false"
                            id = readText()
                            if (isLink && link.isEmpty() && id.isWebAddress()) link = id
                        }
                        "description",
                        "summary",
                        "content" -> if (text.isEmpty()) text = readText()
                        "pubDate",
                        "published" -> published = readTime()
                        "updated" -> updated = readTime()
                    }
            }
        }
        val address = resolve(url, link)?.takeIf { it.isWebAddress() } ?: return null
        val name = title.ifEmpty { plain(text).take(LONGEST) }.ifEmpty { address }
        return Dated(Story(id.ifEmpty { address }, address, name), published ?: updated)
    }

    /** In RSS the address is the text, in Atom an attribute, and there may be others for comments and the like. */
    private fun readLink(): String? {
        val address = parser.getAttributeValue(null, "href") ?: return readText()
        return address.takeIf { (parser.getAttributeValue(null, "rel") ?: "alternate") == "alternate" }
    }

    private fun readTitle(): String {
        // Only Atom says whether there is markup in it. In RSS there often is.
        val isPlain = parser.namespace == ATOM && parser.getAttributeValue(null, "type") != "html"
        val text = readText()
        return if (isPlain) text.replace(SPACES, " ") else plain(text)
    }

    private fun readTime() = parseTime(readText())

    /** Everything written in the current element, also further inside. */
    private fun readText(): String {
        val end = parser.depth
        return buildString {
                while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == end)) {
                    if (parser.eventType == XmlPullParser.END_DOCUMENT) break
                    if (parser.eventType == XmlPullParser.TEXT) append(parser.text)
                }
            }
            .trim()
    }

    /** Calls [visit] at the start of every element right below the current one, however far it reads into it. */
    private inline fun children(visit: () -> Unit) {
        val depth = parser.depth
        while (true) {
            when (parser.next()) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.END_TAG -> if (parser.depth <= depth) return
                XmlPullParser.START_TAG -> if (parser.depth == depth + 1) visit()
            }
        }
    }

    private companion object {
        val ROOTS = setOf("rss", "feed", "RDF")
        const val ATOM = "http://www.w3.org/2005/Atom"
        const val DUBLIN_CORE = "http://purl.org/dc/elements/1.1/"
        const val MOST = 100
        const val LONGEST = 120
    }
}

private val SPACES = Regex("""\s+""")

/** What is left of [html] without its markup. */
private fun plain(html: String) =
    Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace("\uFFFC", "").replace(SPACES, " ").trim()

/** RSS writes "Thu, 31 Dec 2026 08:00:00 GMT", Atom "2026-12-31T08:00:00Z". */
internal fun parseTime(text: String): Instant? =
    try {
        if (text.getOrNull(4) == '-') {
            OffsetDateTime.parse(text).toInstant()
        } else {
            // The day of the week adds nothing, and is wrong now and then.
            ZonedDateTime.parse(text.substringAfter(',').trim(), RSS_TIME).toInstant()
        }
    } catch (_: DateTimeException) {
        null
    }

private val RSS_TIME = DateTimeFormatter.ofPattern("d MMM yyyy H:mm[:ss] [xx][z]", Locale.US)

/** Where a page says that its feed is, if it has one. */
internal fun findFeed(page: String, url: String): String? =
    LINK.findAll(page)
        .map { link -> ATTRIBUTE.findAll(link.value).associate { it.groupValues[1].lowercase() to it.unquoted } }
        .filter { "alternate" in it["rel"].orEmpty().lowercase().split(' ') && it["type"]?.lowercase() in FEED_TYPES }
        .mapNotNull { link -> link["href"]?.let { resolve(url, it.replace("&amp;", "&")) } }
        .firstOrNull { it.isWebAddress() }

private val LINK = Regex("""<link\s[^>]*>""", RegexOption.IGNORE_CASE)
private val ATTRIBUTE = Regex("""([a-zA-Z-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val FEED_TYPES = setOf("application/rss+xml", "application/atom+xml")

private val MatchResult.unquoted: String
    get() = groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty().trim()

/** The address [link] stands for on [base], or null if it is none. */
private fun resolve(base: String, link: String): String? {
    if (link.isBlank()) return null
    // Whole addresses are taken as they are. They may have letters in them that Java does not expect.
    if (link.isWebAddress()) return link
    return try {
        URI(base).resolve(link).toString()
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: URISyntaxException) {
        null
    }
}
