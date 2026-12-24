/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hinagi.space.Space
import app.hinagi.ui.LocalLook
import app.hinagi.ui.SpaceSymbol
import app.hinagi.ui.Type
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components

/** What there is when no page is open: the Space itself. Takes the place of Fenix's home screen. */
@Composable
internal fun Shell.EmptySpace(dock: @Composable () -> Unit) {
    val spaces = LocalContext.current.components.spaces
    val layout by spaces.state.collectAsState()
    EmptySpace(if (isPrivate) null else layout.active, dock)
}

/** @param space The Space in front, null for private browsing. */
@Composable
fun EmptySpace(space: Space?, dock: @Composable () -> Unit) {
    val look = LocalLook.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (space != null) {
                    SpaceSymbol(space.symbol, size = 44.dp, tint = look.inkMuted)
                } else {
                    Icon(
                        painterResource(iconsR.drawable.mozac_ic_private_mode_24),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = look.inkMuted,
                    )
                }
                Text(
                    text = space?.name ?: stringResource(R.string.hinagi_private_tabs),
                    color = look.ink,
                    style = Type.title,
                    textAlign = TextAlign.Center,
                )
            }
        }
        dock()
    }
}
