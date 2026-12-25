/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.geckoview

/**
 * Calls [onChange] with the number of pixels that the page of an extension needs from top to bottom, whenever that
 * changes. The engine only measures what it shows for the icon of an extension, see `panel.js`.
 *
 * It offers no way to send something else than its own messages, which is why this lies in its package.
 */
internal fun GeckoSession.onPanelHeight(onChange: (Int) -> Unit) =
    eventDispatcher.registerUiThreadListener(
        { _, message, _ -> onChange(message.getInt("height")) },
        "Hinagi:PanelHeight",
    )
