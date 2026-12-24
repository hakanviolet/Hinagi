/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.extension

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.ui.LocalLook
import app.hinagi.ui.Sizes
import app.hinagi.ui.Type
import org.mozilla.fenix.compose.Favicon
import mozilla.components.feature.addons.R as addonsR
import mozilla.components.ui.icons.R as iconsR

/** Shown while an extension is on its way: which one it is, that something is happening, and a way out. */
@Composable
fun Installing(name: String?, imageUrl: String?, onCancel: () -> Unit) {
    val look = LocalLook.current
    val progress = stringResource(addonsR.string.mozac_extension_install_progress_caption)
    val tile = RoundedCornerShape(Sizes.controlCorner)

    Column(Modifier.fillMaxWidth().padding(18.dp)) {
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).background(look.panelRaised, tile), contentAlignment = Alignment.Center) {
                if (imageUrl.isNullOrBlank()) {
                    Icon(painterResource(iconsR.drawable.mozac_ic_extension_24), null, Modifier.size(24.dp), look.onPanel)
                } else {
                    Favicon(url = "", size = 28.dp, imageUrl = imageUrl)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (!name.isNullOrBlank()) {
                    Text(name, color = look.onPanel, style = Type.question, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(progress, color = look.onPanelMuted, style = if (name.isNullOrBlank()) Type.row else Type.label)
            }
        }
        LinearProgressIndicator(
            modifier = Modifier.padding(top = 16.dp, bottom = 16.dp).fillMaxWidth().height(4.dp).clip(CircleShape),
            color = look.accent,
            trackColor = look.panelRaised,
        )
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(tile)
                    .background(look.panelRaised)
                    .clickable(role = Role.Button, onClick = onCancel)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(addonsR.string.mozac_feature_addons_install_addon_dialog_cancel),
                color = look.onPanel,
                style = Type.row,
            )
        }
    }
}
