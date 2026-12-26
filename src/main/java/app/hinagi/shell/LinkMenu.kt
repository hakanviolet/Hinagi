/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.content.Context
import mozilla.components.concept.engine.HitResult
import mozilla.components.feature.contextmenu.ContextMenuCandidate
import mozilla.components.feature.contextmenu.isHttpLink
import mozilla.components.feature.contextmenu.isUrlSchemeAllowed
import org.mozilla.fenix.R

/** What Hinagi adds to the menu of a link. */
fun Shell.linkMenu(context: Context): List<ContextMenuCandidate> {
    fun candidate(id: String, label: Int, open: (url: String, parentId: String) -> Unit) =
        ContextMenuCandidate(
            id = "app.hinagi.contextmenu.$id",
            label = context.getString(label),
            showFor = { tab, hit -> hit.link?.let { tab.isUrlSchemeAllowed(it) } == true && hit.isHttpLink() },
            action = { tab, hit -> hit.link?.let { open(it, tab.id) } },
        )
    return listOf(
        candidate("peek", R.string.hinagi_peek, ::peek),
        candidate("split", R.string.hinagi_split, ::openBeside),
        candidate("window", R.string.hinagi_window_open, ::openInWindow),
    )
}

/** Where a tap would lead, null for things that are not a link. */
private val HitResult.link: String?
    get() =
        when (this) {
            is HitResult.UNKNOWN -> src
            is HitResult.IMAGE_SRC -> uri
            else -> null
        }
