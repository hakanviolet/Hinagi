/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.content.Context
import android.content.res.Configuration
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.ui.Look
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mozilla.fenix.R

/** Lends the colours of [look] to this screen. On a phone, the table never touches the disk. */
internal fun Context.lend(look: Look, file: File) {
    val colors = colorsOf(look).map { (id, value) -> NamedColor(id, resources.getResourceEntryName(id), value) }
    file.writeBytes(colorTable(packageName, colors))
    val provider =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { ResourcesProvider.loadFromTable(it, null) }
    resources.addLoaders(ResourcesLoader().apply { addProvider(provider) })
}

/** Lets the system read the table, the way it does on a phone. */
@RunWith(AndroidJUnit4::class)
class ColorTableTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val look = Look(Preset.TIDE.field, isDark = false)

    private fun Context.at(night: Int): Context =
        createConfigurationContext(Configuration(resources.configuration).apply { uiMode = night })

    @Test
    fun `gives colours new values by day and by night`() {
        for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
            val screen = context.at(night)
            val untouched = screen.getColor(R.color.fx_mobile_private_surface)
            assertNotEquals(look.panel.toArgb(), screen.getColor(R.color.fx_mobile_surface))

            screen.lend(look, folder.newFile())

            for ((id, value) in colorsOf(look)) {
                assertEquals(screen.resources.getResourceEntryName(id), value, screen.getColor(id))
            }
            assertEquals(untouched, screen.getColor(R.color.fx_mobile_private_surface))
        }
    }

    @Test
    fun `leaves everything else to the app`() {
        val screen = context.at(Configuration.UI_MODE_NIGHT_NO)
        val name = screen.getString(R.string.app_name)

        screen.lend(look, folder.newFile())

        assertEquals(name, screen.getString(R.string.app_name))
        assertEquals(screen.resources.getDimension(R.dimen.tab_corner_radius), 13 * screen.resources.displayMetrics.density)
    }
}
