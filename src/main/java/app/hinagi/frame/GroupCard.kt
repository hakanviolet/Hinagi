/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Settings that belong together, on a card of their own. The older screens have theirs from [groupOnCards].
 *
 * @param title What they are about. It stands above the card.
 * @param rows The settings.
 */
@Composable
fun GroupCard(@StringRes title: Int? = null, rows: @Composable ColumnScope.() -> Unit) {
    title?.let { GroupHeading(stringResource(it)) }
    Column(Modifier.sliceOfCard(isFirst = true, isLast = true), content = rows)
}

/** The same for a list, with [rows] that are only drawn when they are on screen. */
fun LazyListScope.groupCard(@StringRes title: Int? = null, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    title?.let { item { GroupHeading(stringResource(it)) } }
    slices(rows)
}

/** The same with a [title] that is not one of the app's own texts. */
fun LazyListScope.groupCard(title: String, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    item { GroupHeading(title) }
    slices(rows)
}

private fun LazyListScope.slices(rows: List<@Composable () -> Unit>) {
    itemsIndexed(rows) { index, row ->
        Column(Modifier.sliceOfCard(isFirst = index == 0, isLast = index == rows.lastIndex)) { row() }
    }
}

@Composable
private fun GroupHeading(title: String) {
    Text(
        text = title,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 34.dp)
                .wrapContentHeight(Alignment.Bottom)
                .padding(start = SIDE + 6.dp, end = SIDE, bottom = 7.dp)
                .semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = FirefoxTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
    )
}

@Composable
private fun Modifier.sliceOfCard(isFirst: Boolean, isLast: Boolean): Modifier {
    val top = if (isFirst) CORNER else 0.dp
    val bottom = if (isLast) CORNER else 0.dp
    return fillMaxWidth()
        .padding(start = SIDE, end = SIDE, bottom = if (isLast) GAP else 0.dp)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
}

private val SIDE = 12.dp
private val GAP = 14.dp
private val CORNER = 16.dp
