/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.core.text.HtmlCompat
import androidx.core.view.isVisible
import androidx.preference.R as preferenceR
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.frame.putRowsOnCards
import app.hinagi.ui.Look
import com.google.android.material.button.MaterialButton
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.util.Locale
import mozilla.components.concept.storage.CreditCard
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.settings.advanced.LocaleAdapter
import org.mozilla.fenix.settings.creditcards.view.CreditCardsAdapter
import org.mozilla.fenix.settings.deletebrowsingdata.DeleteBrowsingDataItem
import org.robolectric.annotation.Config

/** Takes pictures of the settings that Firefox keeps in layouts, and of its lists of sites, cards and languages. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
class SettingsTest : Windows() {
    private fun shootLayout(name: String, look: Look, @LayoutRes layout: Int, fill: (View) -> Unit = {}) =
        shootOnCard(name, look) { card -> card.inflater.inflate(layout, card, false).also(fill) }

    private fun RecyclerView.show(rows: RecyclerView.Adapter<*>, look: Look) {
        layoutManager = LinearLayoutManager(context)
        adapter = rows
        isVisible = true
        putRowsOnCards(look) { true }
    }

    @Test
    fun `data to delete`() =
        shootLayout("settings-delete-light", day, R.layout.fragment_delete_browsing_data) { screen ->
            fun item(id: Int, summary: String?) =
                screen.findViewById<DeleteBrowsingDataItem>(id).run {
                    isVisible = true
                    isChecked = id != R.id.downloads_item
                    summary?.let { subtitleView.text = it }
                }
            item(R.id.open_tabs_item, "6 sekme")
            item(R.id.browsing_history_item, "128 adres")
            item(R.id.cookies_and_site_data_item, null)
            item(R.id.cached_files_item, null)
            item(R.id.site_permissions_item, null)
            item(R.id.downloads_item, null)
        }

    @Test
    fun `secure connections only`() {
        mockkStatic("org.mozilla.fenix.ext.ContextKt")
        try {
            shootOnCard("settings-https-dark", night) { card ->
                val stored = card.context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                every { any<Context>().components } returns mockk { every { settings.preferences } returns stored }
                card.inflater.inflate(R.layout.settings_https_only, card, false).apply {
                    findViewById<CompoundButton>(R.id.https_only_switch).isChecked = true
                    findViewById<TextView>(R.id.https_only_summary).text =
                        context.run {
                            val more = getString(R.string.preferences_http_only_learn_more)
                            val text = "${getString(R.string.preferences_https_only_summary)} <a href=\"\">$more</a>"
                            HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_COMPACT)
                        }
                }
            }
        } finally {
            unmockkStatic("org.mozilla.fenix.ext.ContextKt")
        }
    }

    @Test
    fun `what sites may do`() =
        shootLayout("settings-permission-light", day, R.layout.fragment_manage_site_permissions_feature_phone) { screen ->
            screen.findViewById<CompoundButton>(R.id.ask_to_allow_radio).run {
                setText(R.string.preference_option_phone_feature_ask_to_allow)
                isChecked = true
            }
            screen.findViewById<TextView>(R.id.block_radio).setText(R.string.preference_option_phone_feature_blocked)
            screen.findViewById<View>(R.id.third_radio).isVisible = false
            screen.findViewById<View>(R.id.fourth_radio).isVisible = false
            blockedByAndroid(screen)
        }

    @Test
    fun `what one site may do`() =
        shootLayout(
            "settings-permission-dark",
            night,
            R.layout.fragment_manage_site_permissions_exceptions_feature_phone,
        ) { screen ->
            screen.findViewById<CompoundButton>(R.id.block_radio).isChecked = true
            blockedByAndroid(screen)
        }

    private fun blockedByAndroid(screen: View) {
        screen.findViewById<View>(R.id.permissions_blocked_container).isVisible = true
        fun TextView.html(text: String) = setText(HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_COMPACT))
        screen
            .findViewById<TextView>(R.id.blocked_by_android_permissions_label)
            .html(screen.context.getString(R.string.phone_feature_blocked_step_permissions))
        screen
            .findViewById<TextView>(R.id.blocked_by_android_feature_label)
            .html(screen.context.getString(R.string.phone_feature_blocked_step_feature, "Kamera"))
    }

    @Test
    fun `sites with permissions`() =
        shootLayout("settings-sites-dark", night, R.layout.fragment_site_permissions_exceptions) { screen ->
            screen.findViewById<View>(R.id.delete_all_site_permissions_button).isVisible = true
            screen.findViewById<RecyclerView>(R.id.exceptions).show(PermittedSites, night)
        }

    @Test
    fun `payment cards`() =
        shootLayout("settings-cards-light", day, R.layout.component_credit_cards) { screen ->
            val cards = CreditCardsAdapter(mockk(relaxed = true))
            cards.submitList(
                listOf(
                    CreditCard("1", "Deniz", "", "4242", 7, 2029, "visa", cardCvv = null),
                    CreditCard("2", "Deniz", "", "5100", 11, 2028, "mastercard", cardCvv = null),
                )
            )
            screen.findViewById<RecyclerView>(R.id.credit_cards_list).show(cards, day)
        }

    @Test
    fun `no payment cards yet`() = shootLayout("settings-cards-dark", night, R.layout.component_credit_cards)

    @Test
    fun `languages of the app`() =
        shootLayout("settings-languages-light", day, R.layout.component_locale_settings) { screen ->
            val languages = LocaleAdapter(mockk(relaxed = true))
            val turkish = Locale.forLanguageTag("tr")
            languages.updateData(listOf(turkish, Locale.ENGLISH, turkish), Locale.ENGLISH)
            screen.findViewById<RecyclerView>(R.id.locale_list).show(languages, day)
        }

    @Test
    fun `what is blocked`() =
        shootLayout("settings-blocked-light", day, R.layout.fragment_tracking_protection_blocking)

    @Test
    fun `a search engine of one's own`() =
        shootLayout("settings-search-light", day, R.layout.fragment_save_search_engine) { screen ->
            screen.findViewById<TextView>(R.id.edit_engine_name).text = "Kahve arama"
        }

    /** The first list of settings adds its theme to that of the whole window, where it stays. */
    @Test
    fun `buttons keep their font next to settings`() {
        val window = ground(day)
        window.theme.applyStyle(R.style.PreferenceTheme, false)
        val button = window.layoutInflater.inflate(R.layout.layout_clear_permission_button, null) as MaterialButton
        val row = window.layoutInflater.inflate(preferenceR.layout.preference_material, null)
        assertEquals(500, button.typeface?.weight)
        assertEquals(400, row.findViewById<TextView>(android.R.id.title).typeface?.weight)
    }

    private object PermittedSites : RecyclerView.Adapter<PermittedSites.Row>() {
        val NAMES = listOf("kahvedefteri.example", "yazlik.example", "harita.example")

        override fun getItemCount() = NAMES.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Row(
                LayoutInflater.from(parent.context)
                    .inflate(R.layout.fragment_site_permissions_exceptions_item, parent, false)
            )

        override fun onBindViewHolder(holder: Row, position: Int) {
            holder.itemView.findViewById<TextView>(R.id.exception_text).text = NAMES[position]
        }

        class Row(view: View) : RecyclerView.ViewHolder(view)
    }
}
