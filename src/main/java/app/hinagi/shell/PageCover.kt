/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.hinagi.ui.Look
import mozilla.components.browser.engine.gecko.GeckoEngineView
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.engine.mediaquery.PreferredColorScheme
import org.mozilla.fenix.ext.components

/**
 * Chooses what is seen until a page has been drawn. Pages are asked to be dark when the interface is, so a white sheet
 * in front of them would only flash.
 */
internal fun EngineView.coverPage(isPrivate: Boolean) {
    val components = asView().context.components
    val cover =
        when {
            components.core.getPreferredColorScheme() != PreferredColorScheme.Dark -> Color.White
            isPrivate -> Look.Private.panel
            else -> Look(components.spaces.current.active.field, isDark = true).panel
        }
    (this as? GeckoEngineView)?.coverUntilFirstPaint(cover.toArgb())
}
