/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.graphics.createBitmap
import androidx.fragment.app.DialogFragment
import app.hinagi.color.Preset
import app.hinagi.frame.floatAsCard
import app.hinagi.frame.lend
import app.hinagi.frame.pixels
import app.hinagi.frame.wearCard
import app.hinagi.ui.Backdrop
import app.hinagi.ui.Look
import app.hinagi.ui.Sizes
import java.io.File
import java.util.concurrent.TimeUnit
import mozilla.components.compose.base.theme.Theme
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.FirefoxTheme
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/** Shows what Firefox does not draw with Compose where Hinagi puts it, and takes pictures of it. */
abstract class Windows {
    @get:Rule val folder = TemporaryFolder()

    protected val day = Look(Preset.DAWN.field, isDark = false)
    protected val night = Look(Preset.DAWN.field, isDark = true)

    /** A window with nothing but the ground that everything in Hinagi lies on. */
    protected fun ground(look: Look): AppCompatActivity {
        Host.dress = { it.lend(look, folder.newFile()) }
        val controller = Robolectric.buildActivity(Host::class.java)
        val activity = controller.get()
        activity.setTheme(R.style.NormalTheme)
        controller.setup()
        val density = activity.resources.displayMetrics.density
        activity.window.setBackgroundDrawable(
            Backdrop(density).apply {
                show(look.field, look.tone)
                edge = look.scheme.hairline
            }
        )
        return activity
    }

    /** What this window shows on a screen that it has for itself. */
    protected fun Window.picture(): Bitmap {
        shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
        val screen = context.resources.displayMetrics
        val bitmap = createBitmap(screen.widthPixels, screen.heightPixels)
        PixelCopy.request(this, bitmap, {}, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        return bitmap
    }

    protected fun save(name: String, picture: Bitmap) {
        val folder = System.getProperty("hinagi.screens") ?: return
        File(folder).mkdirs()
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Takes a picture of a screen where it stands: on the card that otherwise shows the page. */
    protected fun shootOnCard(name: String, look: Look, content: (ViewGroup) -> View) {
        val activity = ground(look)
        val margin = activity.pixels(Sizes.pageMargin)
        val card = FrameLayout(activity)
        activity.setContentView(card)
        (card.layoutParams as FrameLayout.LayoutParams).setMargins(margin, activity.pixels(STATUS_BAR), margin, margin)
        card.wearCard(look, Sizes.pageCorner)
        card.addView(content(card))
        save(name, activity.window.picture())
    }

    protected val ViewGroup.inflater: LayoutInflater
        get() = LayoutInflater.from(context)

    protected fun shoot(name: String, look: Look, dialog: DialogFragment) {
        val activity = ground(look)
        dialog.showNow(activity.supportFragmentManager, "dialog")
        dialog.requireDialog().floatAsCard(look)
        val card = dialog.requireDialog().window!!.picture()
        val picture = activity.window.picture()
        Canvas(picture).apply {
            drawColor(Color.argb(92, 0, 0, 0))
            // Its window is only as high as it has to be, and sits at the lower edge.
            drawBitmap(card, 0f, (height - dialog.requireDialog().window!!.decorView.height).toFloat(), null)
        }
        save(name, picture)
    }

    /** Takes a picture of a window that stands in the middle of the screen. */
    protected fun shootWindow(name: String, look: Look, open: (AppCompatActivity) -> Unit) {
        val activity = ground(look)
        open(activity)
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        val window = ShadowDialog.getLatestDialog().window!!
        val content = window.picture()
        val picture = activity.window.picture()
        Canvas(picture).apply {
            drawColor(Color.argb(92, 0, 0, 0))
            val size = window.decorView
            drawBitmap(content, (width - size.width) / 2f, (height - size.height) / 2f, null)
        }
        save(name, picture)
    }

    /** Opens what a page can ask for. These windows are internal to Firefox's components, so their names have to do. */
    protected fun ask(name: String, vararg values: Any?): (AppCompatActivity) -> Unit = { activity ->
        sheet(name, *values).showNow(activity.supportFragmentManager, name)
    }

    protected fun sheet(name: String, vararg values: Any?): DialogFragment {
        val companion =
            listOf("dialog", "creditcard", "identitycredential")
                .firstNotNullOf { runCatching { Class.forName("mozilla.components.feature.prompts.$it.$name") }.getOrNull() }
                .getField("Companion")
                .get(null)
        return companion.javaClass.methods.first { it.name == "newInstance" }.invoke(companion, *values) as DialogFragment
    }

    protected fun shootDrawnWindow(name: String, look: Look, content: @Composable () -> Unit) =
        shootWindow(name, look) { activity ->
            activity.setContent {
                // Without the app around it, the theme has no Space to take its colours from.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    FirefoxTheme(if (look === night) Theme.Dark else Theme.Light, content = content)
                }
            }
        }

    /** Has its colours from the start. The test environment cannot give them to a theme that is in use already. */
    class Host : AppCompatActivity() {
        override fun attachBaseContext(newBase: Context) =
            super.attachBaseContext(newBase.createConfigurationContext(newBase.resources.configuration).also(dress))

        companion object {
            lateinit var dress: (Context) -> Unit
        }
    }
}
