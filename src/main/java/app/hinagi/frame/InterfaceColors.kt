/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.StrictMode
import android.system.Os
import android.system.OsConstants
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import app.hinagi.ui.Look
import org.mozilla.fenix.R

/**
 * Lends the colours of the Space in front to the screens and dialogs that Firefox does not draw with Compose. They look
 * colours up by name, and these names get new values here while the app runs.
 *
 * Older versions of Android cannot do this. There they keep the colours of `interface.xml`.
 */
@RequiresApi(Build.VERSION_CODES.R)
internal class InterfaceColors(private val resources: Resources) {
    private val loader = ResourcesLoader()
    private var provider: ResourcesProvider? = null

    init {
        resources.addLoaders(loader)
    }

    /** Only what is opened from now on takes the colours of [look]. */
    fun wear(look: Look) {
        val colors = colorsOf(look).map { (id, value) -> NamedColor(id, resources.getResourceEntryName(id), value) }
        val packageName = resources.getResourcePackageName(colors.first().id)
        val next = load(colorTable(packageName, colors))
        loader.providers = listOf(next)
        provider?.close()
        provider = next
    }

    private fun load(table: ByteArray): ResourcesProvider {
        // The file is in memory only. Debug builds would take it for one on the disk and stop.
        val policy = StrictMode.allowThreadDiskWrites()
        val file = Os.memfd_create("colors", 0)
        try {
            var written = 0
            while (written < table.size) written += Os.write(file, table, written, table.size - written)
            Os.lseek(file, 0, OsConstants.SEEK_SET)
            return ParcelFileDescriptor.dup(file).use { ResourcesProvider.loadFromTable(it, null) }
        } finally {
            Os.close(file)
            StrictMode.setThreadPolicy(policy)
        }
    }
}

/** What Firefox's colours are in [look], by resource. Private browsing has names of its own, which never change. */
internal fun colorsOf(look: Look): Map<Int, Int> {
    val panel = look.panel.toArgb()
    val raised = look.panelRaised.toArgb()
    val onPanel = look.onPanel.toArgb()
    val muted = look.mutedOnPanel.toArgb()
    val accent = look.accent.toArgb()
    val onAccent = look.onAccent.toArgb()
    val tinted = look.tinted.toArgb()
    return mapOf(
        R.color.fx_mobile_primary to accent,
        R.color.fx_mobile_on_primary to onAccent,
        R.color.fx_mobile_primary_container to tinted,
        R.color.fx_mobile_on_primary_container to onPanel,
        R.color.fx_mobile_primary_inverse to look.inverse.accent.toArgb(),
        R.color.fx_mobile_secondary to muted,
        R.color.fx_mobile_on_secondary to panel,
        R.color.fx_mobile_secondary_container to tinted,
        R.color.fx_mobile_on_secondary_container to onPanel,
        R.color.fx_mobile_tertiary to accent,
        R.color.fx_mobile_on_tertiary to onAccent,
        R.color.fx_mobile_tertiary_container to tinted,
        R.color.fx_mobile_on_tertiary_container to onPanel,
        R.color.fx_mobile_background to panel,
        R.color.fx_mobile_on_background to onPanel,
        R.color.fx_mobile_surface to panel,
        R.color.fx_mobile_on_surface to onPanel,
        R.color.fx_mobile_surface_variant to raised,
        R.color.fx_mobile_on_surface_variant to muted,
        R.color.fx_mobile_surface_inverse to look.inverse.panel.toArgb(),
        R.color.fx_mobile_on_surface_inverse to look.inverse.onPanel.toArgb(),
        R.color.fx_mobile_information to accent,
        R.color.fx_mobile_on_information to onAccent,
        R.color.fx_mobile_information_container to tinted,
        R.color.fx_mobile_on_information_container to onPanel,
        R.color.fx_mobile_outline to look.outline.toArgb(),
        R.color.fx_mobile_outline_variant to look.hairlineOnPanel.toArgb(),
        R.color.fx_mobile_sheet_outline to panel,
        R.color.fx_mobile_surface_bright to panel,
        R.color.fx_mobile_surface_dim to raised,
        R.color.fx_mobile_surface_container to panel,
        R.color.fx_mobile_surface_container_high to panel,
        R.color.fx_mobile_surface_container_highest to raised,
        R.color.fx_mobile_surface_container_low to panel,
        R.color.fx_mobile_surface_container_lowest to panel,
        R.color.fx_mobile_surface_container_selected to tinted,
        R.color.fx_mobile_action_color_primary_disabled to raised,
        R.color.fx_mobile_text_color_action_primary_disabled to
            look.onPanel.copy(alpha = 0.42f).compositeOver(look.panelRaised).toArgb(),
        R.color.fx_mobile_autofill_text to look.accent.copy(alpha = 0.18f).toArgb(),
        R.color.fx_mobile_selected_text to look.accent.copy(alpha = 0.28f).toArgb(),
        R.color.fx_mobile_icon_color_accent_violet to accent,
        R.color.accent_normal_theme to accent,
        R.color.prompt_login_edit_text_cursor_color_normal_theme to accent,
        R.color.protections_dashboard_chip_background to tinted,
        R.color.protections_dashboard_chip_text to onPanel,
        R.color.protections_dashboard_progress_bar to accent,
        R.color.protections_dashboard_gradient_start to raised,
        R.color.protections_dashboard_gradient_end to tinted,
    )
}
