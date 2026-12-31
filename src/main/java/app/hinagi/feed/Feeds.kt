/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.feed

import android.util.AtomicFile
import app.hinagi.peek.isWebAddress
import app.hinagi.space.Feed
import app.hinagi.space.Folder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.Request
import mozilla.components.concept.fetch.isSuccess
import mozilla.components.support.base.log.logger.Logger

/**
 * What a live folder got from its feed.
 *
 * @property stories From new to old, more than the folder shows.
 * @property opened Ids of those that were opened.
 * @property nextLook When it is time to ask again, in milliseconds since 1970.
 */
@Serializable
data class Shelf(val stories: List<Story> = emptyList(), val opened: Set<String> = emptySet(), val nextLook: Long = 0) {
    /** What a folder shows of it. */
    fun visible(feed: Feed): List<Story> =
        // What was opened makes no room for older ones. A folder is empty once everything new was read.
        stories.take(feed.count).filter { feed.keepsOpened || it.id !in opened }
}

/** What came of looking for a feed. */
sealed interface Finding {
    data class Found(val url: String, val issue: Issue) : Finding

    /** There is a page, but it has no feed. */
    data object Nothing : Finding

    data object Unreachable : Finding
}

/**
 * Fetches what is in live folders and remembers it, together with what was opened.
 *
 * Nobody is told who is asking: requests go out without cookies, and only when there is a sidebar to look at.
 */
class Feeds(
    file: File,
    private val scope: CoroutineScope,
    private val client: () -> Client,
    private val now: () -> Long,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val logger = Logger("Feeds")
    private val storage = AtomicFile(file)
    private val writeLock = Mutex()
    private val turn = Mutex()
    private val shelves = MutableStateFlow(load())

    /** Folder id to what is in it. */
    val state: StateFlow<Map<String, Shelf>> = shelves.asStateFlow()

    /** Finds the feed of a site, of a repository on GitHub, or the one [address] leads to by itself. */
    suspend fun find(address: String): Finding =
        withContext(io) {
            val url = toWebAddress(address) ?: return@withContext Finding.Nothing
            try {
                feedsOnGitHub(url).firstNotNullOfOrNull { read(it)?.takeIf { found -> found.issue.stories.isNotEmpty() } }
                    ?: search(url)
            } catch (e: IOException) {
                logger.info("Could not look for a feed", e)
                Finding.Unreachable
            }
        }

    private fun search(url: String): Finding {
        val page = fetch(url) ?: return Finding.Nothing
        readFeed(page.content, page.url)?.let { return Finding.Found(url, it) }
        findFeed(page.content.decodeToString(), page.url)?.let(::read)?.let { return it }
        // Many sites have a feed and do not say so. It tends to be in one of a few places.
        val site = SITE.find(page.url)?.value ?: return Finding.Nothing
        return USUAL_PLACES.firstNotNullOfOrNull { place ->
            try {
                read("$site/$place")
            } catch (e: IOException) {
                logger.info("Could not look for a feed at $place", e)
                null
            }
        } ?: Finding.Nothing
    }

    private fun read(url: String): Finding.Found? =
        fetch(url)?.let { readFeed(it.content, it.url) }?.let { Finding.Found(url, it) }

    /** Fills a new folder with what was found for it. */
    fun fill(folderId: String, issue: Issue) = change { it + (folderId to Shelf().with(issue)) }

    /** Asks for news of those [folders] that were not looked at for a while. */
    suspend fun look(folders: List<Folder>) {
        // Whoever waited here for another window finds everything done.
        turn.withLock { coroutineScope { folders.filter(::isDue).map { async { refresh(it) } }.awaitAll() } }
    }

    /** Asks for news of a folder now. Returns whether there was an answer. */
    suspend fun refresh(folder: Folder): Boolean {
        val feed = folder.feed ?: return false
        var pause = INTERVAL
        val issue =
            try {
                withContext(io) { read(feed.url)?.issue }
            } catch (e: IOException) {
                logger.info("Could not get a feed", e)
                // The connection may be back in a moment.
                pause = RETRY
                null
            }
        change { all ->
            val shelf = all[folder.id] ?: Shelf()
            all + (folder.id to if (issue != null) shelf.with(issue) else shelf.copy(nextLook = now() + pause))
        }
        return issue != null
    }

    private fun isDue(folder: Folder): Boolean {
        if (folder.feed == null) return false
        // A clock that was set back must not put this off for longer.
        return (shelves.value[folder.id]?.nextLook ?: 0) - now() !in 1..INTERVAL
    }

    private fun Shelf.with(issue: Issue): Shelf {
        val known = issue.stories.mapTo(HashSet()) { it.id }
        return Shelf(issue.stories.take(KEPT), opened.filterTo(HashSet()) { it in known }, now() + INTERVAL)
    }

    /** Remembers that a story was opened. */
    fun open(folderId: String, storyId: String) = change { all ->
        val shelf = all[folderId] ?: return@change all
        all + (folderId to shelf.copy(opened = shelf.opened + storyId))
    }

    /** Forgets about folders that are gone. */
    fun keepOnly(folders: List<Folder>) = change { all -> all.filterKeys { id -> folders.any { it.id == id } } }

    private fun change(change: (Map<String, Shelf>) -> Map<String, Shelf>) {
        val before = shelves.value
        shelves.update(change)
        if (shelves.value != before) scope.launch { save() }
    }

    private class Page(val url: String, val content: ByteArray)

    /** Gets what is at [url], or null if the site says no. */
    private fun fetch(url: String): Page? {
        val request =
            Request(
                url = url,
                connectTimeout = TIMEOUT to TimeUnit.SECONDS,
                readTimeout = TIMEOUT to TimeUnit.SECONDS,
                cookiePolicy = Request.CookiePolicy.OMIT,
                useCaches = false,
            )
        return client().fetch(request).use { response ->
            if (response.isSuccess) Page(response.url, response.body.useStream { it.readAtMost(LARGEST) }) else null
        }
    }

    private fun load(): Map<String, Shelf> =
        try {
            json.decodeFromString(storage.readFully().decodeToString())
        } catch (_: FileNotFoundException) {
            emptyMap()
        } catch (e: IOException) {
            logger.error("Could not read what is in live folders", e)
            emptyMap()
        } catch (e: SerializationException) {
            logger.error("Could not understand what is in live folders", e)
            emptyMap()
        }

    private suspend fun save() =
        writeLock.withLock {
            withContext(io) {
                storage.baseFile.parentFile?.mkdirs()
                try {
                    val stream = storage.startWrite()
                    try {
                        // Read here, so that the last one to write has the latest.
                        stream.write(json.encodeToString(shelves.value).encodeToByteArray())
                        storage.finishWrite(stream)
                    } catch (e: IOException) {
                        storage.failWrite(stream)
                        throw e
                    }
                } catch (e: IOException) {
                    logger.error("Could not save what is in live folders", e)
                }
            }
        }

    private companion object {
        const val TIMEOUT = 20L
        const val LARGEST = 4 * 1024 * 1024
        const val KEPT = 20
        val SITE = Regex("""^https?://[^/?#]+""", RegexOption.IGNORE_CASE)
        val USUAL_PLACES = listOf("feed", "rss.xml", "feed.xml", "atom.xml", "index.xml")
        val INTERVAL = TimeUnit.MINUTES.toMillis(30)
        val RETRY = TimeUnit.MINUTES.toMillis(2)
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** The address someone typed, or null if it cannot be one. */
internal fun toWebAddress(typed: String): String? {
    val text = typed.trim()
    val url = if ("://" in text) text else "https://$text"
    val host = url.substringAfter("://").substringBefore('/')
    return url.takeIf { it.isWebAddress() && it.none(Char::isWhitespace) && ('.' in host || ':' in host) }
}

/** Where a repository on GitHub tells about itself: its versions or, if it has none, its changes. */
internal fun feedsOnGitHub(url: String): List<String> {
    val (owner, name) = REPOSITORY.matchEntire(url)?.destructured ?: return emptyList()
    return listOf("releases", "commits").map { "https://github.com/$owner/${name.removeSuffix(".git")}/$it.atom" }
}

private val REPOSITORY =
    Regex("""https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+?)/?(?:[?#].*)?""", RegexOption.IGNORE_CASE)

private fun InputStream.readAtMost(limit: Int): ByteArray {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (content.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - content.size()))
        if (count < 0) break
        content.write(buffer, 0, count)
    }
    return content.toByteArray()
}
