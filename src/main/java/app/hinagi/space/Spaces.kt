/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.space

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import mozilla.components.support.base.log.logger.Logger

/**
 * Keeps the [Layout] and writes it to [file] shortly after every change.
 *
 * @param initial What a fresh install starts with.
 */
class Spaces(
    file: File,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    initial: () -> Layout,
) {
    private val logger = Logger("Spaces")
    private val storage = AtomicFile(file)
    private val writeLock = Mutex()
    private val layout = MutableStateFlow(read() ?: initial())

    val state: StateFlow<Layout> = layout.asStateFlow()

    val current: Layout
        get() = layout.value

    init {
        @OptIn(FlowPreview::class) layout.drop(1).debounce(WRITE_DELAY).onEach { write(it) }.launchIn(scope)
    }

    fun edit(change: Layout.() -> Layout) = layout.update(change)

    /** Writes right away, for when the app may be about to go. */
    fun flush() {
        scope.launch { write(current) }
    }

    private fun read(): Layout? =
        try {
            json.decodeFromString<Layout>(storage.readFully().decodeToString()).takeIf { it.spaces.isNotEmpty() }
        } catch (_: FileNotFoundException) {
            null
        } catch (e: IOException) {
            logger.error("Could not read the Spaces", e)
            null
        } catch (e: SerializationException) {
            logger.error("Could not understand the saved Spaces", e)
            null
        } catch (e: IllegalArgumentException) {
            logger.error("The saved Spaces are not valid", e)
            null
        }

    private suspend fun write(value: Layout) =
        writeLock.withLock {
            withContext(io) {
                storage.baseFile.parentFile?.mkdirs()
                try {
                    val stream = storage.startWrite()
                    try {
                        stream.write(json.encodeToString(value).encodeToByteArray())
                        storage.finishWrite(stream)
                    } catch (e: IOException) {
                        storage.failWrite(stream)
                        throw e
                    }
                } catch (e: IOException) {
                    logger.error("Could not save the Spaces", e)
                }
            }
        }

    private companion object {
        const val WRITE_DELAY = 400L
        val json = Json { ignoreUnknownKeys = true }
    }
}
