/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.frame.floatAsCard
import app.hinagi.frame.pixels
import app.hinagi.frame.wearCard
import app.hinagi.ui.Look
import app.hinagi.ui.Sizes
import mozilla.components.compose.base.theme.HostTheme
import mozilla.components.compose.base.theme.Theme
import mozilla.components.concept.storage.Address
import mozilla.components.concept.storage.CreditCardEntry
import mozilla.components.concept.storage.Login
import mozilla.components.feature.prompts.address.AddressSelectBar
import mozilla.components.feature.prompts.creditcard.CreditCardSelectBar
import mozilla.components.feature.prompts.login.LoginSelectBar
import mozilla.components.feature.prompts.login.SuggestStrongPasswordBar
import mozilla.components.feature.readerview.ReaderViewFeature
import mozilla.components.feature.readerview.view.ReaderViewControlsBar
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.translations.TranslationToolbar
import org.robolectric.annotation.Config

/** Takes pictures of the bars that float over a page, right above the dock. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
class BarsTest : Windows() {
    private val before = HostTheme.provider

    @Before
    fun dressComponents() {
        HostTheme.provider = { content ->
            CompositionLocalProvider(LocalInspectionMode provides true) { FirefoxTheme(Theme.Light, content = content) }
        }
    }

    @After
    fun undressComponents() {
        HostTheme.provider = before
    }

    /** Puts a page and the space for the dock on the screen, and whatever [inflate] adds in front of them. */
    private fun shootBar(name: String, look: Look, isCard: Boolean = true, inflate: (LayoutInflater, FrameLayout) -> View) {
        val activity = ground(look)
        val screen = FrameLayout(activity)
        activity.setContentView(screen)
        val margin = activity.pixels(Sizes.pageMargin)
        val dock = activity.pixels(Sizes.dock)
        val page = View(activity)
        screen.addView(page, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        page.wearCard(look, Sizes.pageCorner)
        page.setBackgroundColor(if (look.isDark) Color.rgb(27, 26, 25) else Color.WHITE)
        page.updateLayoutParams<FrameLayout.LayoutParams> { setMargins(margin, activity.pixels(STATUS_BAR), margin, dock) }

        val bar = inflate(LayoutInflater.from(activity), screen)
        if (bar.parent == null) screen.addView(bar)
        if (isCard) bar.floatAsCard(look, Sizes.pageMargin + 10.dp)
        bar.isVisible = true
        bar.updateLayoutParams<FrameLayout.LayoutParams> {
            gravity = Gravity.BOTTOM
            if (isCard) bottomMargin = dock
        }
        save(name, activity.window.picture())
    }

    private fun <T : View> LayoutInflater.bar(layout: Int, parent: FrameLayout, fill: T.() -> Unit): T {
        @Suppress("UNCHECKED_CAST")
        val bar = inflate(layout, parent, false) as T
        return bar.apply(fill)
    }

    private val logins =
        listOf("deniz", "kaan").map { Login(it, it, "gizli", "https://kahvedefteri.example", "https://kahvedefteri.example") }

    @Test
    fun `saved password`() =
        shootBar("bar-login-light", day) { inflater, parent ->
            inflater.bar<LoginSelectBar>(R.layout.login_select_bar, parent) {
                populate(logins)
                showPrompt()
            }
        }

    @Test
    fun `saved passwords`() =
        shootBar("bar-logins-light", day) { inflater, parent ->
            inflater.bar<LoginSelectBar>(R.layout.login_select_bar, parent) {
                populate(logins)
                showPrompt()
                expand()
            }
        }

    @Test
    fun `new password`() =
        shootBar("bar-password-light", day) { inflater, parent ->
            inflater.bar<SuggestStrongPasswordBar>(R.layout.suggest_strong_password_bar, parent) { showPrompt() }
        }

    @Test
    fun addresses() =
        shootBar("bar-addresses-light", day) { inflater, parent ->
            inflater.bar<AddressSelectBar>(R.layout.address_select_bar, parent) {
                showPrompt()
                populate(
                    listOf(
                        address("Deniz Kaya", "Çınar Sokak 14, Daire 3", "Kadıköy"),
                        address("Kahve Defteri", "Liman Caddesi 120", "Mudanya"),
                    )
                )
                expand()
            }
        }

    private fun address(name: String, street: String, town: String) =
        Address(name, name, "", street, "", town, "", "34000", "TR", "", "")

    @Test
    fun cards() =
        shootBar("bar-cards-light", day) { inflater, parent ->
            inflater.bar<CreditCardSelectBar>(R.layout.creditcard_select_bar, parent) {
                showPrompt()
                populate(
                    listOf("4111111111111110" to "visa", "5555555555554444" to "mastercard").map { (number, type) ->
                        CreditCardEntry(number, "Deniz Kaya", number, "05", "2031", type, null)
                    }
                )
                expand()
            }
        }

    private fun find(name: String, look: Look) =
        shootBar(name, look, isCard = false) { inflater, parent ->
            inflater.inflate(R.layout.component_find_in_page_bar, parent, false).apply {
                background = null
                findViewById<EditText>(R.id.find_in_page_query_text).setText("demleme")
                findViewById<TextView>(R.id.find_in_page_result_text).text = "3/12"
            }
        }

    @Test fun `words on a page`() = find("bar-find-light", day)

    @Test @Config(qualifiers = "+night") fun `words on a page by night`() = find("bar-find-dark", night)

    @Test
    @Config(qualifiers = "tr-rTR-w1000dp-h640dp-land-xhdpi")
    fun `words on a wide page`() = find("bar-find-wide", day)

    private fun reader(name: String, look: Look) =
        shootBar(name, look) { _, parent ->
            ReaderViewControlsBar(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                tryInflate()
                setFont(ReaderViewFeature.FontType.SERIF)
                setFontSize(1)
                setColorScheme(ReaderViewFeature.ColorScheme.SEPIA)
            }
        }

    @Test fun `reader view`() = reader("bar-reader-light", day)

    @Test @Config(qualifiers = "+night") fun `reader view by night`() = reader("bar-reader-dark", night)

    @Test
    fun translation() =
        shootBar("bar-translation-light", day) { inflater, parent ->
            inflater.bar<ComposeView>(R.layout.translations_banner, parent) {
                setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        FirefoxTheme(Theme.Light) { TranslationToolbar("Almanca dilinden çevrildi") }
                    }
                }
            }
        }
}
