/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Two tabs that are on screen together.
 *
 * @param first The tab at the top, or at the start of a window that is wider than it is high.
 * @param share How much of the room goes to [first], from 0 to 1.
 */
data class Split(val first: String, val second: String, val share: Float = 0.5f) {
    operator fun contains(tabId: String) = tabId == first || tabId == second

    fun partnerOf(tabId: String) = if (tabId == first) second else first
}

/**
 * Which tabs belong together. A tab has one partner at most.
 *
 * Pairs are kept when one of their tabs is closed. They mean nothing then, but closing a tab can be undone.
 */
@Stable
class Splits(saved: List<String> = emptyList()) {
    var all by mutableStateOf(saved.mapNotNull(::read))
        private set

    /** Whether a tab can be shown here. Another window may have it. */
    var isFree: (tabId: String) -> Boolean = { true }

    fun of(tabId: String?): Split? = tabId?.let { all.firstOrNull { split -> it in split } }

    /** Shows [second] next to [first]. Both leave the partners they had. */
    fun join(first: String, second: String) {
        if (first == second) return
        all = all.filterNot { first in it || second in it } + Split(first, second)
    }

    fun end(tabId: String) {
        all = all.filterNot { tabId in it }
    }

    fun swap(tabId: String) = update(tabId) { Split(it.second, it.first, 1 - it.share) }

    fun resize(tabId: String, share: Float) =
        update(tabId) { it.copy(share = share.coerceIn(SMALLEST_SHARE, 1 - SMALLEST_SHARE)) }

    private fun update(tabId: String, change: (Split) -> Split) {
        all = all.map { if (tabId in it) change(it) else it }
    }

    fun save() = ArrayList(all.map { "${it.first} ${it.second} ${it.share}" })

    private fun read(text: String): Split? {
        val parts = text.split(' ')
        return if (parts.size == 3) parts[2].toFloatOrNull()?.let { Split(parts[0], parts[1], it) } else null
    }

    companion object {
        const val SMALLEST_SHARE = 0.25f
    }
}
