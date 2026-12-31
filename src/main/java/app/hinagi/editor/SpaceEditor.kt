/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.hinagi.color.ColorField
import app.hinagi.color.Harmony
import app.hinagi.color.Preset
import app.hinagi.color.Texture
import app.hinagi.color.Tint
import app.hinagi.color.harmonize
import app.hinagi.space.Space
import app.hinagi.space.Symbol
import app.hinagi.ui.DoneButton
import app.hinagi.ui.IconPebble
import app.hinagi.ui.LocalLook
import app.hinagi.ui.LocalSiteIcon
import app.hinagi.ui.SpaceSymbol
import app.hinagi.ui.Toggle
import app.hinagi.ui.Type
import app.hinagi.ui.shortening
import java.text.BreakIterator
import kotlin.random.Random
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R

/**
 * Name, symbol and colours of a Space. There is nothing to confirm: every change shows on the whole browser at once.
 *
 * @param sites The hosts that always open in this Space.
 */
@Composable
fun SpaceEditor(
    space: Space,
    onChange: (Space) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    sites: List<String> = emptyList(),
    onReleaseSite: (String) -> Unit = {},
) {
    val look = LocalLook.current
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpaceSymbol(space.symbol, size = 24.dp, tint = look.onPanel)
            Spacer(Modifier.width(12.dp))
            NameField(space.name, { onChange(space.copy(name = it)) }, onDone, Modifier.weight(1f))
            DoneButton(onDone)
        }
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Symbols(space.symbol) { onChange(space.copy(symbol = it)) }
            Colors(space.field) { onChange(space.copy(field = it)) }
            Textures(space.field) { onChange(space.copy(field = it)) }
            Logins(space.ownLogins) { onChange(space.copy(ownLogins = it)) }
            if (sites.isNotEmpty()) Sites(sites, onReleaseSite)
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    val look = LocalLook.current
    val label = stringResource(R.string.hinagi_editor_name)
    // The Space may not go without a name, but the field may be empty while a new one is typed.
    var text by remember { mutableStateOf(name) }
    BasicTextField(
        value = text,
        onValueChange = {
            text = it.take(MAX_NAME)
            if (text.isNotBlank()) onChange(text.trim())
        },
        modifier = modifier.padding(end = 10.dp).semantics { contentDescription = label },
        singleLine = true,
        textStyle = Type.title.copy(color = look.onPanel),
        cursorBrush = SolidColor(look.accent),
        keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

@Composable
private fun Symbols(selected: String, onSelect: (String) -> Unit) {
    val look = LocalLook.current
    val focus = LocalFocusManager.current
    val emojiLabel = stringResource(R.string.hinagi_editor_emoji)
    Section(stringResource(R.string.hinagi_editor_symbol)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val isDrawn = Symbol.find(selected) != null
            var emoji by remember { mutableStateOf(if (isDrawn) "" else selected) }
            Tile(isSelected = !isDrawn) {
                BasicTextField(
                    value = emoji,
                    onValueChange = { typed ->
                        // Whatever was typed last replaces what was there.
                        emoji = typed.removePrefix(emoji).ifEmpty { typed }.firstSymbol()
                        if (emoji.isNotEmpty()) {
                            onSelect(emoji)
                            focus.clearFocus()
                        }
                    },
                    modifier = Modifier.width(26.dp).semantics { contentDescription = emojiLabel },
                    singleLine = true,
                    textStyle = Type.title.copy(color = look.onPanel, fontSize = Type.heading.fontSize * 1.35f),
                    cursorBrush = SolidColor(look.accent),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.Center) {
                            if (emoji.isEmpty()) SpaceSymbol("🙂", size = 22.dp, tint = look.onPanelMuted)
                            field()
                        }
                    },
                )
            }
            Symbol.entries.forEach { symbol ->
                Tile(
                    isSelected = symbol.name == selected,
                    modifier =
                        Modifier.selectable(symbol.name == selected, role = Role.RadioButton) {
                                emoji = ""
                                onSelect(symbol.name)
                            }
                            .semantics { contentDescription = symbol.name.lowercase() },
                ) {
                    SpaceSymbol(symbol.name, size = 21.dp, tint = look.onPanel)
                }
            }
        }
    }
}

@Composable
private fun Tile(isSelected: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier =
            Modifier.size(42.dp)
                .clip(shape)
                .background(if (isSelected) look.accent.copy(alpha = 0.16f) else look.panelRaised)
                .border(1.5.dp, if (isSelected) look.accent else Color.Transparent, shape)
                .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun Colors(field: ColorField, onChange: (ColorField) -> Unit) {
    val look = LocalLook.current
    Section(stringResource(R.string.hinagi_editor_colors)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Preset.entries.forEach { preset ->
                Swatch(preset.field, stringResource(preset.label), preset.field == field) { onChange(preset.field) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ColorWheel(
                tints = field.tints,
                label = stringResource(R.string.hinagi_editor_colors),
                onChange = { onChange(field.copy(tints = it, depth = field.depth.coerceAtLeast(MIN_DEPTH))) },
                modifier = Modifier.widthIn(max = 236.dp).weight(1f, fill = false),
            )
            Spacer(Modifier.width(8.dp))
            Column {
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_plus_24,
                    label = stringResource(R.string.hinagi_editor_color_add),
                    enabled = field.tints.size < ColorField.MAX_TINTS,
                    tint = look.onPanel,
                ) {
                    onChange(field.withOneMore())
                }
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_subtract_24,
                    label = stringResource(R.string.hinagi_editor_color_remove),
                    enabled = field.tints.isNotEmpty(),
                    tint = look.onPanel,
                ) {
                    onChange(field.copy(tints = field.tints.dropLast(1)))
                }
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_sparkle_24,
                    label = stringResource(R.string.hinagi_editor_shuffle),
                    tint = look.onPanel,
                ) {
                    onChange(field.shuffled())
                }
            }
        }
        LabelledSlider(stringResource(R.string.hinagi_editor_depth), field.depth) { onChange(field.copy(depth = it)) }
    }
}

/** A preset as a small sheet of its own paper. */
@Composable
private fun Swatch(field: ColorField, label: String, isSelected: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val tone = look.tone
    val brush =
        remember(field, tone) {
            Brush.linearGradient(
                listOf(0.12f to 0.1f, 0.5f to 0.5f, 0.88f to 0.9f).map { (x, y) ->
                    Color(field.colorAt(x, y, tone).toArgb())
                }
            )
        }
    Box(
        Modifier.size(42.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(brush) }
            .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) look.accent else look.panelHairline, CircleShape)
            .selectable(isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
    )
}

@Composable
private fun Textures(field: ColorField, onChange: (ColorField) -> Unit) {
    val look = LocalLook.current
    Section(stringResource(R.string.hinagi_editor_texture)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Texture.entries.forEach { texture ->
                val isSelected = texture == field.texture
                Text(
                    text = stringResource(texture.label),
                    modifier =
                        Modifier.clip(RoundedCornerShape(11.dp))
                            .background(if (isSelected) look.accent.copy(alpha = 0.16f) else look.panelRaised)
                            .selectable(isSelected, role = Role.RadioButton) { onChange(field.copy(texture = texture)) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    color = if (isSelected) look.accent else look.onPanel,
                    style = Type.row,
                )
            }
        }
        if (field.texture != Texture.NONE) {
            LabelledSlider(null, field.textureStrength) { onChange(field.copy(textureStrength = it)) }
        }
    }
}

private val Texture.label: Int
    get() =
        when (this) {
            Texture.NONE -> R.string.hinagi_texture_none
            Texture.GRAIN -> R.string.hinagi_texture_grain
            Texture.WASHI -> R.string.hinagi_texture_washi
            Texture.LINEN -> R.string.hinagi_texture_linen
        }

@Composable
private fun Logins(isOn: Boolean, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth()
            .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.hinagi_editor_logins), color = look.onPanel, style = Type.row)
            Text(stringResource(R.string.hinagi_editor_logins_note), color = look.onPanelMuted, style = Type.label)
        }
        Toggle(isOn)
    }
}

/** They are added in the menu of a tab, where the site is at hand. */
@Composable
private fun Sites(sites: List<String>, onRelease: (String) -> Unit) {
    val look = LocalLook.current
    Column {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            Text(stringResource(R.string.hinagi_editor_sites), color = look.onPanel, style = Type.row)
            Text(stringResource(R.string.hinagi_editor_sites_note), color = look.onPanelMuted, style = Type.label)
        }
        sites.forEach { host ->
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LocalSiteIcon.current("https://$host", 20.dp, false)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = host,
                    modifier = Modifier.weight(1f),
                    color = look.onPanel,
                    style = Type.row,
                    maxLines = 1,
                    overflow = shortening(isSite = true),
                )
                IconPebble(
                    icon = iconsR.drawable.mozac_ic_cross_20,
                    label = stringResource(R.string.hinagi_editor_site_remove, host),
                    iconSize = 16.dp,
                    tint = look.onPanelMuted,
                ) {
                    onRelease(host)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(horizontal = 18.dp), LocalLook.current.onPanelMuted, style = Type.label)
        content()
    }
}

@Composable
private fun LabelledSlider(label: String?, value: Float, onChange: (Float) -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (label != null) {
            Text(label, color = look.onPanel, style = Type.row)
            Spacer(Modifier.width(14.dp))
        }
        @OptIn(ExperimentalMaterial3Api::class)
        Slider(
            value = value,
            onValueChange = onChange,
            thumb = {
                // The same handle as on the wheel.
                Box(
                    Modifier.size(24.dp)
                        .shadow(2.dp, CircleShape)
                        .background(Color.White, CircleShape)
                        .padding(3.dp)
                        .background(look.accent, CircleShape)
                )
            },
            track = {
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(look.panelRaised).drawBehind {
                        drawRect(look.accent, size = size.copy(width = size.width * value))
                    }
                )
            },
        )
    }
}

/** Adds the colour that goes best with those already there. */
internal fun ColorField.withOneMore(): ColorField {
    val lead = tints.firstOrNull()
    val next =
        when {
            lead == null -> listOf(Tint(52f, 0.85f))
            tints.size == 1 -> harmonize(lead, Harmony.NEIGHBOUR)
            else -> tints + lead.copy(hue = (tints[1].hue + 200f) % 360f)
        }
    return copy(tints = next, depth = depth.coerceAtLeast(MIN_DEPTH))
}

internal fun ColorField.shuffled(random: Random = Random.Default): ColorField {
    val lead = Tint(random.nextFloat() * 360f, 0.55f + random.nextFloat() * 0.42f)
    return copy(tints = harmonize(lead, Harmony.entries.random(random)), depth = 0.58f + random.nextFloat() * 0.22f)
}

/** The first thing in the text that is drawn as one symbol, however many characters it takes. */
internal fun String.firstSymbol(): String {
    if (isBlank()) return ""
    val boundaries = BreakIterator.getCharacterInstance().also { it.setText(trim()) }
    return trim().substring(0, boundaries.next())
}

internal const val MAX_NAME = 32
private const val MIN_DEPTH = 0.35f
