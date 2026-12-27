/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.update

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.MutableHeaders
import mozilla.components.concept.fetch.Request
import mozilla.components.concept.fetch.isSuccess
import mozilla.components.support.base.log.logger.Logger
import org.json.JSONException
import org.json.JSONObject

/**
 * Knows whether there is a newer version than the one installed. It does not download anything.
 *
 * GitHub is asked once a day, without cookies and without a word about who is asking.
 *
 * @param switch Key of the setting that turns this off.
 * @param repository Where the versions are published, as "owner/name".
 * @param installed The version of this app.
 */
class Updates(
    private val preferences: SharedPreferences,
    private val switch: String,
    private val repository: String,
    private val installed: String,
    private val client: () -> Client,
    private val now: () -> Long,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val logger = Logger("Updates")
    private val turn = Mutex()
    private val found = MutableStateFlow(read())

    /** The version to tell about, or null if there is none. */
    val newVersion: StateFlow<String?> = found.asStateFlow()

    // The preferences do not hold on to it themselves.
    private val listener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == switch) found.value = read() }

    init {
        preferences.registerOnSharedPreferenceChangeListener(listener)
    }

    private val isOn: Boolean
        get() = preferences.getBoolean(switch, true)

    /** Asks for the newest version, unless that has been done within a day. */
    suspend fun look() =
        turn.withLock {
            val time = now()
            // A clock that was set back must not put this off for longer.
            if (!isOn || time - preferences.getLong(LOOKED, 0) in 0 until DAY) return@withLock
            try {
                val version = withContext(io) { ask() }
                preferences.edit {
                    putLong(LOOKED, time)
                    if (version != null) putString(FOUND, version)
                }
                found.value = read()
            } catch (e: IOException) {
                // Without a connection it does not count.
                logger.info("Could not ask for the newest version", e)
            }
        }

    /** Says no more about the version found, only about later ones. */
    fun dismiss() {
        val version = found.value ?: return
        preferences.edit { putString(DISMISSED, version) }
        found.value = read()
    }

    /** Where to read about a version and get it. Not taken from the answer, which could name any address. */
    fun pageOf(version: String) = "https://github.com/$repository/releases/tag/v$version"

    private fun read(): String? =
        preferences.getString(FOUND, null)?.takeIf {
            isOn && isNewer(it, installed) && it != preferences.getString(DISMISSED, null)
        }

    private fun ask(): String? {
        val request =
            Request(
                url = "https://api.github.com/repos/$repository/releases/latest",
                headers = MutableHeaders("Accept" to "application/vnd.github+json"),
                connectTimeout = TIMEOUT to TimeUnit.SECONDS,
                readTimeout = TIMEOUT to TimeUnit.SECONDS,
                cookiePolicy = Request.CookiePolicy.OMIT,
                useCaches = false,
            )
        client().fetch(request).use { response ->
            if (!response.isSuccess) return null
            return try {
                JSONObject(response.body.string()).getString("tag_name").removePrefix("v").takeIf(VERSION::matches)
            } catch (e: JSONException) {
                logger.warn("Could not understand the answer", e)
                null
            }
        }
    }

    private companion object {
        const val LOOKED = "hinagi_update_looked"
        const val FOUND = "hinagi_update_found"
        const val DISMISSED = "hinagi_update_dismissed"
        const val TIMEOUT = 20L
        val DAY = TimeUnit.DAYS.toMillis(1)
    }
}

private val VERSION = Regex("""\d{1,6}(\.\d{1,6}){0,3}""")

/** Compares versions such as 0.1.9 and 0.1.10. Whatever is not a version is not newer than anything. */
internal fun isNewer(version: String, than: String): Boolean {
    if (!VERSION.matches(version) || !VERSION.matches(than)) return false
    val a = version.split('.').map(String::toInt)
    val b = than.split('.').map(String::toInt)
    val place = (0 until maxOf(a.size, b.size)).firstOrNull { a.getOrElse(it) { 0 } != b.getOrElse(it) { 0 } }
    return place != null && a.getOrElse(place) { 0 } > b.getOrElse(place) { 0 }
}
