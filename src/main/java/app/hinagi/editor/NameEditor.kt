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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.hinagi.ui.LocalLook
import app.hinagi.ui.Type
import org.mozilla.fenix.R

/**
 * One line for a name. As in the editor for Spaces, what is typed shows at once.
 *
 * @param hint What it is called when the line is empty.
 * @param onChange Called with what was typed, without spaces around it. That may be nothing.
 */
@Composable
fun NameEditor(name: String, hint: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    val look = LocalLook.current
    val label = stringResource(R.string.hinagi_editor_name)
    // All of the old name is selected, so that typing replaces it.
    var text by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                val before = text.text
                // The title of a page may be longer than a name that is typed.
                val room = maxOf(MAX_NAME, before.length)
                text = if (typed.text.length > room) typed.copy(text = typed.text.take(room)) else typed
                if (text.text != before) onChange(text.text.trim())
            },
            modifier =
                Modifier.weight(1f).padding(end = 10.dp).focusRequester(focus).semantics { contentDescription = label },
            singleLine = true,
            textStyle = Type.title.copy(color = look.onPanel),
            cursorBrush = SolidColor(look.accent),
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            decorationBox = { field ->
                Box {
                    if (text.text.isEmpty()) {
                        Text(
                            text = hint,
                            color = look.onPanelMuted,
                            style = Type.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
        Text(
            text = stringResource(R.string.hinagi_editor_done),
            modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(look.accent)
                    .clickable(role = Role.Button, onClick = onDone)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            color = look.onAccent,
            style = Type.heading,
        )
    }
}
