/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class PartsTest {
    private class Group(private val parts: Parts = Parts()) {
        private fun <T> lazy(create: () -> T) = parts.lazy(create)

        val shared by lazy { Any() }
        val seen: Any by lazy { "all" }
        val both by lazy { listOf(shared, seen) }
        val later = parts.lazy("later") { Any() }

        fun from(own: Any) = Group(Parts(parts, mapOf("seen" to own)))
    }

    @Test
    fun `a window has the same parts, whoever asks first`() {
        val all = Group()
        val window = all.from("window")

        assertSame(window.shared, all.shared)
        assertSame(all.later.value, window.later.value)
        assertNotSame(all.shared, Group().shared)
    }

    @Test
    fun `only what is its own is different`() {
        val all = Group()
        val window = all.from("window")

        assertEquals("window", window.seen)
        assertEquals("all", all.seen)
        // Everything shared works with what is shared.
        assertEquals(listOf(all.shared, "all"), window.both)
    }
}
