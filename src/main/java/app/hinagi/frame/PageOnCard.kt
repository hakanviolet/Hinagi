/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.content.Context
import android.view.ViewGroup
import androidx.core.view.children
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.EngineView
import org.mozilla.geckoview.GeckoView

/**
 * Creates a view for a page that lies on a card. The usual surface can neither be clipped to a card nor be put in front
 * of the one of the page below.
 */
internal fun Engine.createViewOnCard(context: Context): EngineView =
    createView(context).apply { geckoView?.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW) }

/** What the engine itself brings along, null in tests. */
internal val EngineView.geckoView: GeckoView?
    get() = (asView() as? ViewGroup)?.children?.firstNotNullOfOrNull { it as? GeckoView }
