/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.sidebar.siteLabel
import app.hinagi.sidebar.siteOf
import mozilla.components.browser.state.state.SecurityInfo
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/**
 * Whose page it is, and whether the connection to it is secure.
 *
 * @param isSecure Null as long as nobody knows.
 */
@Composable
fun Origin(url: String, isSecure: Boolean?, color: Color, style: TextStyle, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Icon(
            painter =
                painterResource(
                    when (isSecure) {
                        true -> iconsR.drawable.mozac_ic_shield_checkmark_24
                        false -> iconsR.drawable.mozac_ic_shield_slash_24
                        null -> iconsR.drawable.mozac_ic_globe_24
                    }
                ),
            contentDescription =
                when (isSecure) {
                    true -> stringResource(R.string.connection_security_panel_secure)
                    false -> stringResource(R.string.connection_security_panel_not_secure)
                    null -> null
                },
            modifier = Modifier.size(with(LocalDensity.current) { style.fontSize.toDp() }),
            tint = if (isSecure == false) look.danger else look.onPanelMuted,
        )
        Text(siteLabel(url), color = color, style = style, maxLines = 1, overflow = shortening(siteOf(url) != null))
    }
}

/** Null until the connection stands. */
internal fun SecurityInfo.isSecureIfKnown(): Boolean? = if (this is SecurityInfo.Unknown) null else isSecure

/**
 * How to shorten a label that is too long. The end of a site's name tells whose it is, so that stays. In anything else
 * the end is up to the page, which could put the name of another site there.
 */
internal fun shortening(isSite: Boolean) = if (isSite) TextOverflow.StartEllipsis else TextOverflow.Ellipsis
