/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitsTest {
    private val splits = Splits().apply { join("a", "b") }

    @Test
    fun `both tabs know each other`() {
        assertEquals("b", splits.of("a")?.partnerOf("a"))
        assertEquals("a", splits.of("b")?.partnerOf("b"))
        assertNull(splits.of("c"))
        assertNull(splits.of(null))
    }

    @Test
    fun `a new partner takes the place of the old one`() {
        splits.join("c", "d")
        splits.join("b", "c")

        assertEquals(listOf(Split("b", "c")), splits.all)
    }

    @Test
    fun `a tab is no partner of its own`() {
        splits.join("a", "a")

        assertEquals(listOf(Split("a", "b")), splits.all)
    }

    @Test
    fun `pages take their size with them when they change places`() {
        splits.resize("b", 0.7f)
        splits.swap("a")

        val split = splits.of("a")!!
        assertEquals("b", split.first)
        assertEquals(0.3f, split.share, 0.001f)
    }

    @Test
    fun `no page gets too small`() {
        splits.resize("a", 0.02f)
        assertEquals(0.25f, splits.of("a")!!.share, 0f)

        splits.resize("a", 0.98f)
        assertEquals(0.75f, splits.of("a")!!.share, 0f)
    }

    @Test
    fun `ending one split leaves the others alone`() {
        splits.join("c", "d")
        splits.end("b")

        assertEquals(listOf(Split("c", "d")), splits.all)
    }

    @Test
    fun `what was saved comes back`() {
        splits.resize("a", 0.6f)
        splits.join("c", "d")

        assertEquals(splits.all, Splits(splits.save()).all)
        assertEquals(emptyList<Split>(), Splits(listOf("", "a b", "a b half")).all)
    }
}
