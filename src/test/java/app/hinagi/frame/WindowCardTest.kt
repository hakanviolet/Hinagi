/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.view.View
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.R as appcompatR
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class WindowCardTest {
    private fun open(ask: MaterialAlertDialogBuilder.() -> Unit): AlertDialog {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        controller.get().setTheme(R.style.NormalTheme)
        val dialog = MaterialAlertDialogBuilder(controller.setup().get()).apply(ask).show()
        ShadowLooper.idleMainLooper()
        return dialog
    }

    private fun question(yes: String = "Tamam", no: String = "İptal") = open {
        setTitle("Taslak silinsin mi?")
        setMessage("Bu işlem geri alınamaz. ".repeat(12))
        setPositiveButton(yes, null)
        setNegativeButton(no, null)
    }

    /** The window has to end where the card in it does, or it would show from behind it. */
    private fun assertWidth(dp: Int, dialog: AlertDialog) {
        val density = dialog.context.resources.displayMetrics.density
        val card = dialog.findViewById<View>(appcompatR.id.parentPanel)!!
        val window = dialog.window!!.decorView
        assertEquals(dp, (card.width / density).toInt())
        assertEquals(window.width - window.paddingLeft - window.paddingRight, card.width)
        assertEquals(window.height - window.paddingTop - window.paddingBottom, card.height)
    }

    @Test @Config(qualifiers = "w360dp-h740dp") fun `leaves a margin on a small phone`() = assertWidth(312, question())

    @Test @Config(qualifiers = "w412dp-h892dp") fun `leaves a margin on a phone`() = assertWidth(364, question())

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `is as wide with nothing but a short text`() = assertWidth(364, open { setMessage("Bitti") })

    @Test @Config(qualifiers = "w892dp-h412dp-land") fun `stays a card in landscape`() = assertWidth(400, question())

    @Test @Config(qualifiers = "w800dp-h1280dp") fun `stays a card on a tablet`() = assertWidth(400, question())

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `short buttons share a row, the main one last`() {
        val dialog = question()
        val yes = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val no = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(yes.top, no.top)
        assertEquals(yes.width, no.width)
        assertTrue(no.right < yes.left)
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp")
    fun `long buttons get a line each, the main one first`() {
        val dialog = question(yes = "Sayfadan ayrıl ve değişiklikleri kaydetme", no = "Sayfada kal")
        val yes = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val no = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        assertEquals(yes.left, no.left)
        assertEquals(yes.width, no.width)
        assertTrue(yes.bottom < no.top)
    }

    @Test
    @Config(qualifiers = "w412dp-h400dp")
    fun `a long text leaves room for the buttons`() {
        val dialog = open {
            setMessage("Bu işlem geri alınamaz. ".repeat(200))
            setPositiveButton("Tamam", null)
        }
        val button: Button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val row = button.parent as View
        assertTrue(button.height > 0)
        assertTrue(row.bottom <= (row.parent as View).height)
    }
}
