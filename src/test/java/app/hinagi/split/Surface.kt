/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.core.view.OnApplyWindowInsetsListener as InsetsListener
import kotlinx.coroutines.flow.emptyFlow
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.engine.selection.SelectionActionDelegate

/** A pretend view of a page. Like Gecko's views, it insists that a page is shown in one place at a time, of [all]. */
internal class Surface(context: Context, private val all: List<Surface>) : View(context), EngineView {
    var session: EngineSession? = null
    var moves = 0

    override fun render(session: EngineSession) {
        if (session === this.session) return
        check(all.none { it.session === session }) { "Display already acquired" }
        this.session = session
        moves++
    }

    override fun release() {
        session = null
    }

    override val verticalScrollPosition = emptyFlow<Float>()
    override val verticalScrollDelta = emptyFlow<Float>()
    override var selectionActionDelegate: SelectionActionDelegate? = null

    override fun captureThumbnail(onFinish: (Bitmap?) -> Unit) = Unit

    override fun setVerticalClipping(clippingHeight: Int) = Unit

    override fun setDynamicToolbarMaxHeight(height: Int) = Unit

    override fun setActivityContext(context: Context?) = Unit

    override fun addWindowInsetsListener(key: String, listener: InsetsListener?) = Unit

    override fun removeWindowInsetsListener(key: String) = Unit
}
