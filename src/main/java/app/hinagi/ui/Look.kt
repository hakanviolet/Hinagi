/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.hinagi.color.ColorField
import app.hinagi.color.Scheme
import app.hinagi.color.Tint
import app.hinagi.color.Tone
import mozilla.components.compose.base.theme.AcornColors
import mozilla.components.compose.base.theme.AcornGradient
import mozilla.components.compose.base.theme.AcornGradientScheme
import mozilla.components.compose.base.theme.Theme
import mozilla.components.compose.base.utils.ColorStop
import org.mozilla.fenix.ext.components

/** What the interface wears: the field of the Space in front and every colour derived from it. */
@Immutable
data class Look(val field: ColorField, val isDark: Boolean) {
    val tone = if (isDark) Tone.INK else Tone.PAPER
    val scheme = Scheme.of(field, isDark)

    val ink = Color(scheme.ink)
    val inkMuted = Color(scheme.inkMuted)
    val inkFaint = Color(scheme.inkFaint)
    val hairline = Color(scheme.hairline)
    val pebble = Color(scheme.pebble)
    val pebblePressed = Color(scheme.pebblePressed)
    val pebbleSelected = Color(scheme.pebbleSelected)
    val accent = Color(scheme.accent)
    val onAccent = Color(scheme.onAccent)
    val panel = Color(scheme.panel)
    val panelRaised = Color(scheme.panelRaised)
    val onPanel = Color(scheme.onPanel)
    val onPanelMuted = Color(scheme.onPanelMuted)
    val panelHairline = Color(scheme.panelHairline)
    val shadow = Color(scheme.shadow)
    val danger = Color(Scheme.DANGER)

    /** The same as above, for whoever cannot use translucent colours. */
    val mutedOnPanel = onPanelMuted.compositeOver(panel)
    val hairlineOnPanel = panelHairline.compositeOver(panel)
    val outline = onPanel.copy(alpha = 0.3f).compositeOver(panel)

    /** A panel with a breath of the accent, for whatever is selected. */
    val tinted = accent.copy(alpha = 0.18f).compositeOver(panel)

    /** The same field at the other end of the day, for messages that have to stand out. */
    val inverse by lazy { Look(field, !isDark) }

    /** What dims everything behind a panel. By day it keeps a little of the colour, plain black would look dirty. */
    val scrim = if (isDark) Color.Black else accent.copy(alpha = 0.35f).compositeOver(Color.Black)

    companion object {
        /** Private browsing looks the same everywhere: ink, with a breath of wisteria. */
        val Private = Look(ColorField(listOf(Tint(296f, 0.6f), Tint(268f, 0.45f)), depth = 0.5f), isDark = true)
    }
}

/** What to wear in one of Fenix's themes: the colours of the Space in front, by day or by night. */
@Composable
internal fun currentLook(theme: Theme): Look {
    if (theme == Theme.Private) return Look.Private
    val isDark = theme != Theme.Light
    if (LocalInspectionMode.current) return Look(ColorField(), isDark)
    val layout by LocalContext.current.components.spaces.state.collectAsState()
    val field = layout.active.field
    return remember(field, isDark) { Look(field, isDark) }
}

/** The same for whatever is not drawn with Compose. */
internal fun Context.currentLook(isPrivate: Boolean): Look {
    if (isPrivate) return Look.Private
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return Look(components.spaces.current.active.field, isDark = night == Configuration.UI_MODE_NIGHT_YES)
}

val LocalLook = staticCompositionLocalOf { Look(ColorField(), isDark = false) }

/** Puts [look] on [content], and on any Material component inside it. */
@Composable
fun HinagiTheme(look: Look, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val colors = remember(look, base) { base.wearing(look) }
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLook provides look, LocalContentColor provides look.ink, content = content)
    }
}

/**
 * The Material colours in this look. Fenix's own menus and sheets use them, so they take on the colour of the Space
 * without knowing about it.
 */
fun ColorScheme.wearing(look: Look): ColorScheme =
    copy(
        primary = look.accent,
        onPrimary = look.onAccent,
        primaryContainer = look.tinted,
        onPrimaryContainer = look.onPanel,
        inversePrimary = look.inverse.accent,
        secondary = look.mutedOnPanel,
        onSecondary = look.panel,
        secondaryContainer = look.tinted,
        onSecondaryContainer = look.onPanel,
        tertiary = look.accent,
        onTertiary = look.onAccent,
        tertiaryContainer = look.tinted,
        onTertiaryContainer = look.onPanel,
        surface = look.panel,
        background = look.panel,
        onSurface = look.onPanel,
        onBackground = look.onPanel,
        surfaceVariant = look.panelRaised,
        onSurfaceVariant = look.mutedOnPanel,
        inverseSurface = look.inverse.panel,
        inverseOnSurface = look.inverse.onPanel,
        surfaceTint = Color.Transparent,
        surfaceDim = look.panelRaised,
        surfaceBright = look.panel,
        surfaceContainerLowest = look.panel,
        surfaceContainerLow = look.panel,
        surfaceContainer = look.panel,
        surfaceContainerHigh = look.panel,
        surfaceContainerHighest = look.panelRaised,
        outline = look.outline,
        outlineVariant = look.hairlineOnPanel,
    )

/** The colours Firefox adds to Material's, in this look. Signals such as warnings stay as they are. */
fun AcornColors.wearing(look: Look): AcornColors =
    copy(
        information = look.accent,
        onInformation = look.onAccent,
        informationContainer = look.tinted,
        onInformationContainer = look.onPanel,
        surfaceDimVariant = look.panelRaised,
        surfaceContainerSelected = look.tinted,
        autofillText = look.accent.copy(alpha = 0.18f),
        selectedText = look.accent.copy(alpha = 0.28f),
        iconPrivate = Look.Private.accent,
        sheetOutline = look.panel,
    )

/** Firefox likes its gradients violet. Here they are a change of tone. */
fun AcornGradientScheme.wearing(look: Look): AcornGradientScheme {
    fun AcornGradient.between(from: Color, to: Color) = copy(colorStops = listOf(ColorStop(0f, from), ColorStop(1f, to)))
    val deep = lerp(look.accent, look.onPanel, 0.14f)
    return copy(
        cfr = cfr.between(deep, look.accent),
        accent = accent.between(deep, look.accent),
        accentSubtle = accentSubtle.between(look.panelRaised, look.tinted),
        tabOutline = tabOutline.between(deep, look.accent),
    )
}

/** The few text styles the shell needs. Sizes follow the system font scale. */
object Type {
    val title = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val heading = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val row = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val label = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val question = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val badge = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
}
