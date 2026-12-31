/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.feed.Finding
import app.hinagi.ui.LocalLook
import app.hinagi.ui.Type
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.mozilla.fenix.R

/**
 * One line for the address a new live folder is for.
 *
 * @param find Looks for a feed at an address.
 * @param onFound Called once there is one. Until then the panel stays, so that a typo can be corrected.
 */
@Composable
fun FeedEditor(find: suspend (String) -> Finding, onFound: (Finding.Found) -> Unit) {
    val look = LocalLook.current
    val label = stringResource(R.string.hinagi_feed_address)
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var search by remember { mutableStateOf<Job?>(null) }
    // What to say about the address. Null before anything was looked for, and as soon as it changes.
    var note by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val start = {
        if (text.isNotBlank() && search?.isActive != true) {
            note = R.string.hinagi_feed_looking
            search =
                scope.launch {
                    when (val finding = find(text)) {
                        is Finding.Found -> onFound(finding)
                        Finding.Nothing -> note = R.string.hinagi_feed_none
                        Finding.Unreachable -> note = R.string.hinagi_feed_no_connection
                    }
                }
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = {
                if (it != text) {
                    // What is being looked for is no longer what was meant.
                    search?.cancel()
                    note = null
                }
                text = it
            },
            modifier =
                Modifier.weight(1f).padding(end = 10.dp).focusRequester(focus).semantics { contentDescription = label },
            singleLine = true,
            textStyle = Type.question.copy(color = look.onPanel),
            cursorBrush = SolidColor(look.accent),
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
            keyboardActions = KeyboardActions(onGo = { start() }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) {
                        Text(
                            text = label,
                            color = look.onPanelMuted,
                            style = Type.question,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
        Text(
            text = stringResource(R.string.hinagi_feed_look),
            modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(look.accent)
                    .clickable(role = Role.Button, onClick = start)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            color = look.onAccent,
            style = Type.heading,
        )
    }
    Text(
        text = stringResource(note ?: R.string.hinagi_feed_address_note),
        modifier =
            Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 14.dp).semantics {
                liveRegion = LiveRegionMode.Polite
            },
        color = look.onPanelMuted,
        style = Type.label,
    )
}
