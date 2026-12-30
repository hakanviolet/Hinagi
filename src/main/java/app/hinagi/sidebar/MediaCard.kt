/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.Sizes
import app.hinagi.ui.Type
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/** What plays in another tab, with the buttons for it. A tap goes to the tab. */
@Composable
internal fun MediaCard(media: Media, isPrivate: Boolean, actions: SidebarActions) {
    val look = LocalLook.current
    val entry = media.entry
    Column(
        Modifier.fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(Sizes.controlCorner))
            .background(look.pebble)
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button) { actions.open(entry) }
                    .padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LocalSiteIcon.current(entry.iconUrl, 20.dp, isPrivate)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(top = 9.dp, bottom = 3.dp)) {
                Text(media.title, color = look.ink, style = Type.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(media.detail, color = look.inkMuted, style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconPebble(
                icon = iconsR.drawable.mozac_ic_cross_24,
                label = stringResource(R.string.hinagi_media_stop),
                iconSize = 18.dp,
                tint = look.inkMuted,
            ) {
                actions.stopPlaying(entry)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            if (media.hasPrevious) {
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_play_previous_fill_24,
                    label = stringResource(R.string.hinagi_media_previous),
                    iconSize = 20.dp,
                ) {
                    actions.playPrevious(entry)
                }
            }
            IconPebble(
                icon = if (entry.isPlaying) iconsR.drawable.mozac_ic_pause_fill_24 else iconsR.drawable.mozac_ic_play_fill_24,
                label = stringResource(if (entry.isPlaying) R.string.hinagi_media_pause else R.string.hinagi_media_play),
            ) {
                actions.togglePlaying(entry)
            }
            if (media.hasNext) {
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_play_next_fill_24,
                    label = stringResource(R.string.hinagi_media_next),
                    iconSize = 20.dp,
                ) {
                    actions.playNext(entry)
                }
            }
            Row(Modifier.weight(1f)) {
                Spacer(Modifier.weight(1f))
                MuteButton(entry, actions, size = Sizes.control, iconSize = 18.dp, tint = look.inkMuted)
            }
        }
    }
}

/** Shows whether a tab can be heard, and changes that. */
@Composable
internal fun MuteButton(entry: Entry, actions: SidebarActions, size: Dp, iconSize: Dp, tint: Color) {
    IconPebble(
        icon = entry.soundIcon,
        label = stringResource(if (entry.isMuted) R.string.hinagi_unmute else R.string.hinagi_mute),
        size = size,
        iconSize = iconSize,
        tint = tint,
    ) {
        actions.toggleMute(entry)
    }
}

internal val Entry.soundIcon: Int
    get() = if (isMuted) iconsR.drawable.mozac_ic_audio_muted_24 else iconsR.drawable.mozac_ic_audio_24
