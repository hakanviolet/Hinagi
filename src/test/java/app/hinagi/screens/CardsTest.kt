/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceFragmentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.frame.floatAsCard
import app.hinagi.frame.groupOnCards
import app.hinagi.frame.pixels
import app.hinagi.frame.wearCard
import app.hinagi.ui.Look
import app.hinagi.ui.Sizes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.mockk.every
import io.mockk.mockk
import java.util.Date
import mozilla.components.browser.state.state.createTab
import mozilla.components.compose.base.theme.Theme
import mozilla.components.concept.engine.prompt.Choice
import mozilla.components.concept.identitycredential.Account
import mozilla.components.concept.identitycredential.Provider
import mozilla.components.concept.storage.CreditCardEntry
import mozilla.components.concept.storage.LoginEntry
import mozilla.components.feature.addons.Addon
import mozilla.components.feature.addons.ui.AddonInstallationDialogFragment
import mozilla.components.feature.addons.ui.PermissionsDialogFragment
import mozilla.components.feature.contextmenu.ContextMenuFragment
import mozilla.components.feature.prompts.identitycredential.DialogColors
import mozilla.components.ui.widgets.WidgetSiteItemView
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.databinding.FragmentShareBinding
import org.mozilla.fenix.downloads.RenameAndChangeLocationDialogContent
import org.mozilla.fenix.downloads.RenameAndChangeLocationDialogState
import org.mozilla.fenix.downloads.listscreen.DownloadRenameDialog
import org.mozilla.fenix.settings.trustpanel.ui.ClearSiteDataDialog
import org.mozilla.fenix.share.PrintItem
import org.mozilla.fenix.share.SaveToPDFItem
import org.mozilla.fenix.share.ShareInteractor
import org.mozilla.fenix.share.ShareToAccountDevicesView
import org.mozilla.fenix.share.ShareToAppsView
import org.mozilla.fenix.share.listadapters.AppShareOption
import org.mozilla.fenix.share.listadapters.SyncShareOption
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.translations.preferences.downloadlanguages.DownloadLanguageFileDialog
import org.mozilla.fenix.translations.preferences.downloadlanguages.DownloadLanguageFileDialogType
import org.robolectric.annotation.Config

// The same as in TimePickerDialogFragment, where they are internal.
private const val SELECTION_TYPE_DATE = 1
private const val SELECTION_TYPE_TIME = 3
private const val SELECTION_TYPE_MONTH = 4

/** Takes pictures of what Firefox does not draw with Compose, on the cards that Hinagi puts it on. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
class CardsTest : Windows() {
    private val addon =
        Addon(
            id = "blocker",
            translatableName = mapOf(Addon.DEFAULT_LOCALE to "Pusula Engelleyici"),
            icon =
                createBitmap(96, 96).apply {
                    Canvas(this).drawCircle(48f, 48f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(176, 32, 44) })
                },
        )

    private val page = "kahvedefteri.example sayfası diyor ki:"

    @Test
    fun alert() = shootWindow("window-alert-light", day, ask("AlertDialogFragment", "", "", false, page, "Sepetiniz boş.", false))

    @Test
    @Config(qualifiers = "+night")
    fun `question by night, after many others`() =
        shootWindow(
            "window-confirm-dark",
            night,
            ask("ConfirmDialogFragment", "", "", false, page, "Taslak silinsin mi? Bu işlem geri alınamaz.", "Tamam", "İptal", true),
        )

    @Test
    fun `question with a text`() =
        shootWindow(
            "window-prompt-light",
            day,
            ask("TextPromptDialogFragment", "", "", false, page, "Defterin adı ne olsun?", "Sabah demlemeleri", false, false),
        )

    @Test
    fun `list to choose from`() {
        val coffees = listOf("Etiyopya, Yirgacheffe", "Kolombiya, Huila", "Kenya, Nyeri", "Guatemala, Antigua")
        val choices = coffees.mapIndexed { index, name -> Choice(id = "$index", label = name, selected = index == 1) }
        shootWindow("window-list-light", day, ask("ChoiceDialogFragment", choices.toTypedArray(), "", "", false, 0))
    }

    @Test
    fun `name and password`() =
        shootWindow(
            "window-login-light",
            day,
            ask("AuthenticationDialogFragment", "", "", false, "", "Bu site oturum açmanızı istiyor.", "", "", false, "https://kahvedefteri.example"),
        )

    @Test
    fun `what to do with a link`() {
        val choices = listOf("Bağlantıyı yeni sekmede aç", "Göz at", "Bağlantıyı gizli sekmede aç", "Bağlantıyı kopyala")
        val link =
            ContextMenuFragment.create(
                tab = createTab("https://kahvedefteri.example"),
                title = "https://kahvedefteri.example/tarifler/sogukdemleme?kaynak=anasayfa",
                ids = choices,
                labels = choices,
                additionalNote = null,
            )
        shootWindow("window-link-light", day) { link.showNow(it.supportFragmentManager, "link") }
    }

    @Test
    fun `question from the app`() =
        shootDrawnWindow("window-sitedata-light", day) { ClearSiteDataDialog("kahvedefteri.example", {}, {}) }

    @Test
    @Config(qualifiers = "+night")
    fun `question from the app by night`() =
        shootDrawnWindow("window-sitedata-dark", night) { ClearSiteDataDialog("kahvedefteri.example", {}, {}) }

    @Test
    fun `new name for a download`() =
        shootDrawnWindow("window-rename-light", day) {
            DownloadRenameDialog(
                originalFileName = "tarifler.pdf",
                fileNameState = TextFieldValue("tarifler.pdf"),
                onFileNameChange = {},
                onConfirmSave = {},
                onCancel = {},
                onCannotRenameDismiss = {},
            )
        }

    @Test
    fun `a password to keep`() {
        val login = LoginEntry("https://kahvedefteri.example", "https://kahvedefteri.example", null, "", "", "deniz", "çok gizli")
        shoot("save-login-light", day, sheet("SaveLoginDialogFragment", "", "", false, 0, login, null))
    }

    @Test
    fun `a card to keep`() {
        val card = CreditCardEntry(null, "Deniz Kaya", "4111111111111110", "05", "2031", "visa", null)
        shoot("save-card-light", day, sheet("CreditCardSaveDialogFragment", "", "", false, card, false, false))
    }

    @Test
    fun `a passkey for another site`() {
        val question = "giris.example, kahvedefteri.example için bir geçiş anahtarı oluşturmak istiyor."
        shoot("passkey-light", day, sheet("WebAuthnRelatedOriginDialogFragment", "", "", question))
    }

    @Test fun colour() = shootWindow("window-color-light", day, ask("ColorPickerDialogFragment", "", "", false, "#8a5a2b"))

    private fun time(selection: Int, step: String? = null) =
        ask("TimePickerDialogFragment", "", "", false, Date(1_790_000_000_000), null, null, selection, step)

    @Test fun date() = shootWindow("window-date-light", day, time(SELECTION_TYPE_DATE))

    @Test @Config(qualifiers = "+night") fun `date by night`() = shootWindow("window-date-dark", night, time(SELECTION_TYPE_DATE))

    @Test fun `time of day`() = shootWindow("window-time-light", day, time(SELECTION_TYPE_TIME))

    @Test fun month() = shootWindow("window-month-light", day, time(SELECTION_TYPE_MONTH))

    @Test
    @Config(qualifiers = "tr-rTR-w892dp-h412dp-land-xhdpi")
    fun `date on its side`() = shootWindow("window-date-wide", day, time(SELECTION_TYPE_DATE))

    @Test
    @Config(qualifiers = "tr-rTR-w892dp-h412dp-land-xhdpi")
    fun `time on its side`() = shootWindow("window-time-wide", day, time(SELECTION_TYPE_TIME))

    @Test
    fun download() =
        shootWindow("window-download-light", day) { activity ->
            val content = ComposeView(activity)
            content.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    FirefoxTheme(Theme.Light) {
                        RenameAndChangeLocationDialogContent(
                            dialogState = RenameAndChangeLocationDialogState("tarifler.pdf", "/storage/emulated/0/Download"),
                            friendlyPath = "~/Download",
                            title = "Dosya indirilsin mi?",
                            size = "4,2 MB",
                            onFileNameChange = {},
                            onDirectorySelect = {},
                            onConfirm = {},
                            onCancel = {},
                        )
                    }
                }
            }
            MaterialAlertDialogBuilder(activity).setView(content).show()
        }

    @Test
    fun `languages for translations`() =
        shootDrawnWindow("window-language-light", day) {
            DownloadLanguageFileDialog(
                downloadLanguageDialogType = DownloadLanguageFileDialogType.TranslationRequest,
                fileSizeFormatter = mockk { every { formatSizeInBytes(any()) } returns "31 MB" },
                fileSize = 31_000_000,
                isCheckBoxEnabled = true,
                onSavingModeStateChange = {},
                onConfirmDownload = {},
                onCancel = {},
            )
        }

    private val kahve = Provider(0, null, "Kahve Defteri", "giris.kahvedefteri.example")

    @Test
    fun `who to sign in with`() {
        val providers = listOf(kahve, Provider(1, null, "Örnek Kimlik", "kimlik.example"))
        shootWindow("window-provider-light", day, ask("SelectProviderDialogFragment", "", "", providers, false, DialogColors.defaultProvider()))
    }

    @Test
    @Config(qualifiers = "+night")
    fun `which account to sign in with`() {
        val accounts = listOf(Account(0, "deniz@kahvedefteri.example", "Deniz", null), Account(1, "kaan@kahvedefteri.example", "Kaan", null))
        shootWindow("window-account-dark", night, ask("SelectAccountDialogFragment", "", "", accounts, kahve, false, DialogColors.defaultProvider()))
    }

    @Test
    fun `what the sign-in shares`() {
        val text = "Kahve Defteri adınızı ve e-posta adresinizi görecek. <a href=\"https://kahvedefteri.example\">Gizlilik ilkeleri</a>"
        shootWindow("window-policy-light", day, ask("PrivacyPolicyDialogFragment", "", "", false, "Kahve Defteri ile giriş", text, null))
    }

    private fun shootLayout(name: String, look: Look, layout: Int, fill: (View) -> Unit) {
        val activity = ground(look)
        val margin = activity.pixels(Sizes.pageMargin)
        val card = FrameLayout(activity)
        activity.setContentView(card)
        (card.layoutParams as FrameLayout.LayoutParams)
            .setMargins(margin, activity.pixels(STATUS_BAR), margin, activity.pixels(Sizes.dock))
        card.wearCard(look, Sizes.pageCorner)
        fill(activity.layoutInflater.inflate(layout, card))
        save(name, activity.window.picture())
    }

    private fun crash(name: String, look: Look) =
        shootLayout(name, look, R.layout.view_crash_reporter) { screen ->
            screen.findViewById<TextView>(R.id.title).text = "Hinagi bu sayfayı yükleyemedi."
            screen.findViewById<View>(R.id.sendCrashCheckbox).isVisible = false
        }

    @Test fun `a page that crashed`() = crash("crash-light", day)

    @Test @Config(qualifiers = "+night") fun `a page that crashed by night`() = crash("crash-dark", night)

    @Test
    fun `extensions that crashed`() =
        shootWindow("window-extensions-light", day) { activity ->
            val content = activity.layoutInflater.inflate(R.layout.crash_extension_dialog, null, false)
            content.findViewById<TextView>(R.id.message).setText(R.string.extension_process_crash_dialog_message)
            MaterialAlertDialogBuilder(activity).setTitle(R.string.extension_process_crash_dialog_title).setView(content).show()
        }

    private fun row(isSelected: Boolean, title: String, url: String): (ViewGroup) -> View = { list ->
        val row = LayoutInflater.from(list.context).inflate(R.layout.site_list_item, list, false) as WidgetSiteItemView
        row.setText(title, url)
        row.isSelected = isSelected
        row.setBackgroundResource(R.drawable.hinagi_row)
        row
    }

    @Test
    fun `where a tab has been`() =
        shootLayout("tab-history-light", day, R.layout.component_tabhistory) { screen ->
            val list = LinearLayout(screen.context).apply { orientation = LinearLayout.VERTICAL }
            (screen as ViewGroup).addView(list)
            listOf(
                    row(false, "Tarifler", "kahvedefteri.example/tarifler"),
                    row(true, "Soğuk demleme", "kahvedefteri.example/tarifler/sogukdemleme"),
                    row(false, "Kahve Defteri", "kahvedefteri.example"),
                )
                .forEach { list.addView(it(list)) }
        }

    /** Stands for the icon of an app. */
    private fun dot(color: Int) =
        ShapeDrawable(OvalShape()).apply {
            paint.color = color
            intrinsicWidth = 80
            intrinsicHeight = 80
        }

    private fun share(name: String, look: Look) {
        val activity = ground(look)
        val screen = FragmentShareBinding.inflate(activity.layoutInflater)
        screen.closeSharingScrim.alpha = 0.36f
        activity.setContentView(screen.root)
        screen.sharingLayout.floatAsCard(look)
        val nothing = mockk<ShareInteractor>()
        ShareToAccountDevicesView(screen.devicesShareLayout, nothing).setShareTargets(listOf(SyncShareOption.SignIn))
        ShareToAppsView(screen.appsShareLayout, nothing).apply {
            val apps =
                listOf("Mesajlar" to 0xFF2F6FDE, "Notlar" to 0xFFE0A02A, "E-posta" to 0xFFC2453B, "Takvim" to 0xFF2C8A67)
                    .map { (name, color) -> AppShareOption(name, dot(color.toInt()), name, name) }
            setRecentShareTargets(apps.take(2))
            val copy = AppCompatResources.getDrawable(activity, R.drawable.ic_share_clipboard)!!
            setShareTargets(listOf(AppShareOption("Panoya kopyala", copy, "", "")) + apps + apps.reversed())
        }
        val theme = if (look === night) Theme.Dark else Theme.Light
        screen.savePdf.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { FirefoxTheme(theme) { SaveToPDFItem {} } }
        }
        screen.print.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) { FirefoxTheme(theme) { PrintItem {} } }
        }
        save(name, activity.window.picture())
    }

    @Test fun sharing() = share("share-light", day)

    @Test @Config(qualifiers = "+night") fun `sharing by night`() = share("share-dark", night)

    private fun permissions() =
        PermissionsDialogFragment.newInstance(
            addon = addon,
            permissions = listOf("<all_urls>", "privacy", "tabs", "webNavigation", "clipboardWrite"),
            origins = emptyList(),
            dataCollectionPermissions = listOf("technicalAndInteraction"),
        )

    @Test fun `permissions of an extension`() = shoot("extension-permissions-light", day, permissions())

    @Test
    @Config(qualifiers = "+night")
    fun `permissions of an extension by night`() = shoot("extension-permissions-dark", night, permissions())

    @Test
    fun `an extension was added`() =
        shoot("extension-added-light", day, AddonInstallationDialogFragment.newInstance(addon))

    private fun shoot(name: String, look: Look, screen: Fragment) {
        val activity = ground(look)
        val margin = activity.pixels(Sizes.pageMargin)
        val card = FrameLayout(activity).apply { id = View.generateViewId() }
        activity.setContentView(card)
        (card.layoutParams as FrameLayout.LayoutParams).setMargins(margin, activity.pixels(STATUS_BAR), margin, margin)
        card.wearCard(look, Sizes.pageCorner)
        activity.supportFragmentManager.beginTransaction().replace(card.id, screen).commitNow()
        (screen as? PreferenceFragmentCompat)?.groupOnCards(look)
        save(name, activity.window.picture())
    }

    @Test fun settings() = shoot("settings-light", day, AllSettings())

    @Test @Config(qualifiers = "+night") fun `settings by night`() = shoot("settings-dark", night, AllSettings())

    /** The first screen of Firefox's settings, with everything that is ever shown there. */
    class AllSettings : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) =
            setPreferencesFromResource(R.xml.preferences, rootKey)
    }
}
