/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.archive

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.sidebar.siteLabel
import app.hinagi.space.ArchivedTab
import app.hinagi.space.Space
import app.hinagi.ui.DoneButton
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.MenuRow
import app.hinagi.ui.PanelMenu
import app.hinagi.ui.SpaceSymbol
import app.hinagi.ui.Type
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/** The hours to choose from. With 0, no tab is put away. */
private val HOURS = listOf(0, 12, 24, 7 * 24, 30 * 24)

/**
 * The tabs that were put away, and after how long that happens.
 *
 * @param after How many hours were chosen.
 */
@Composable
fun ColumnScope.ArchivePanel(
    tabs: List<ArchivedTab>,
    spaces: List<Space>,
    after: Int,
    onChoose: (hours: Int) -> Unit,
    onOpen: (ArchivedTab) -> Unit,
    onRemove: (ArchivedTab) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    now: Long = remember { System.currentTimeMillis() },
) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.hinagi_archive), Modifier.weight(1f), look.onPanel, style = Type.title)
        if (tabs.isNotEmpty()) ClearButton(onClear)
        DoneButton(onDone)
    }
    LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(bottom = 10.dp)) {
        item(key = "hinagi:after") { Times(after, onChoose) }
        if (tabs.isEmpty()) {
            item(key = "hinagi:empty") {
                Text(
                    text = stringResource(R.string.hinagi_archive_empty),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 26.dp),
                    color = look.onPanelMuted,
                    textAlign = TextAlign.Center,
                    style = Type.row,
                )
            }
        }
        items(tabs, key = { it.id }) { tab ->
            Box(Modifier.animateItem()) {
                // With a single Space there is nothing to tell apart.
                TabRow(tab, spaces.takeIf { it.size > 1 }?.firstOrNull { it.id == tab.spaceId }, now, onOpen, onRemove)
            }
        }
    }
}

/** Nothing brings the archive back, so this asks first. */
@Composable
private fun ClearButton(onClear: () -> Unit) {
    val look = LocalLook.current
    var isAsking by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 4.dp)) {
        Text(
            text = stringResource(R.string.hinagi_clear),
            modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { isAsking = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            color = look.onPanelMuted,
            style = Type.heading,
        )
        PanelMenu(isAsking, { isAsking = false }) {
            MenuRow(
                stringResource(R.string.hinagi_archive_clear),
                iconsR.drawable.mozac_ic_delete_24,
                isDangerous = true,
            ) {
                isAsking = false
                onClear()
            }
        }
    }
}

@Composable
private fun Times(chosen: Int, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    Column(Modifier.padding(horizontal = 18.dp)) {
        Text(stringResource(R.string.hinagi_archive_after), color = look.onPanel, style = Type.row)
        Text(stringResource(R.string.hinagi_archive_note), color = look.onPanelMuted, style = Type.label)
        FlowRow(
            modifier = Modifier.padding(top = 10.dp, bottom = 14.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HOURS.forEach { hours ->
                val isChosen = hours == chosen
                Text(
                    text = timeLabel(hours),
                    modifier =
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (isChosen) look.accent else look.panelRaised)
                            .selectable(isChosen, role = Role.RadioButton) { onChoose(hours) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    color = if (isChosen) look.onAccent else look.onPanel,
                    style = Type.row,
                )
            }
        }
        HorizontalDivider(Modifier.padding(bottom = 4.dp), thickness = 1.dp, color = look.panelHairline)
    }
}

@Composable
private fun timeLabel(hours: Int) =
    when {
        hours == 0 -> stringResource(R.string.hinagi_archive_off)
        hours < 24 -> pluralStringResource(R.plurals.hinagi_archive_hours, hours, hours)
        else -> pluralStringResource(R.plurals.hinagi_archive_days, hours / 24, hours / 24)
    }

/** @param space The Space the tab goes back to, or null if that goes without saying. */
@Composable
private fun TabRow(
    tab: ArchivedTab,
    space: Space?,
    now: Long,
    onOpen: (ArchivedTab) -> Unit,
    onRemove: (ArchivedTab) -> Unit,
) {
    val look = LocalLook.current
    val time = DateUtils.getRelativeTimeSpanString(tab.seenAt, now, DateUtils.MINUTE_IN_MILLIS)
    Row(
        modifier =
            Modifier.padding(horizontal = 8.dp)
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { onOpen(tab) }
                .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LocalSiteIcon.current(tab.url, 22.dp, false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Line(tab.title, isFaint = false)
            Line("${siteLabel(tab.url)} · $time", isFaint = true)
        }
        if (space != null) SpaceSymbol(space.symbol, Modifier.padding(start = 8.dp), 16.dp, look.onPanelMuted)
        IconPebble(
            icon = iconsR.drawable.mozac_ic_cross_20,
            label = stringResource(R.string.hinagi_archive_remove, tab.title),
            iconSize = 16.dp,
            tint = look.onPanelMuted,
        ) {
            onRemove(tab)
        }
    }
}

@Composable
private fun Line(text: String, isFaint: Boolean) {
    val look = LocalLook.current
    Text(
        text = text,
        color = if (isFaint) look.onPanelMuted else look.onPanel,
        style = if (isFaint) Type.label else Type.row,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
