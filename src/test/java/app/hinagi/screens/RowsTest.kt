/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.graphics.Color
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.frame.GroupCard
import app.hinagi.frame.SignInRow
import app.hinagi.ui.Look
import com.google.android.material.R as materialR
import io.mockk.every
import io.mockk.mockk
import mozilla.components.browser.state.search.SearchEngine
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.SearchState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.compose.base.theme.Theme
import mozilla.components.concept.ai.controls.AIControllableFeature
import mozilla.components.concept.ai.controls.AIFeatureMetadata.Description
import mozilla.components.concept.ai.controls.AIFeatureMetadata.FeatureId
import mozilla.components.concept.engine.autofill.AddressStructure
import mozilla.components.concept.engine.autofill.AddressStructure.Field
import mozilla.components.concept.engine.translate.ModelState
import mozilla.components.feature.addons.Addon
import mozilla.components.feature.addons.ui.AddonsManagerAdapter
import mozilla.components.feature.addons.ui.AddonsManagerAdapterDelegate
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.addons.AddonDetailsBindingDelegate
import org.mozilla.fenix.addons.ui.AddonPermissionsScreen
import org.mozilla.fenix.databinding.FragmentAddOnDetailsBinding
import org.mozilla.fenix.exceptions.login.ExceptionsFragmentState as LoginExceptionsState
import org.mozilla.fenix.exceptions.login.fakes.FakeLoginException
import org.mozilla.fenix.exceptions.login.fakes.FakeLoginExceptionsInteractor
import org.mozilla.fenix.exceptions.login.ui.LoginExceptionsScreen
import org.mozilla.fenix.exceptions.trackingprotection.ExceptionsFragmentState as TrackingExceptionsState
import org.mozilla.fenix.exceptions.trackingprotection.fakes.FakeTrackingProtectionException
import org.mozilla.fenix.exceptions.trackingprotection.fakes.FakeTrackingProtectionExceptionsInteractor
import org.mozilla.fenix.exceptions.trackingprotection.ui.TrackingProtectionExceptionsScreen
import org.mozilla.fenix.settings.FontSizePreference
import org.mozilla.fenix.settings.address.store.AddressState
import org.mozilla.fenix.settings.address.store.AddressStore
import org.mozilla.fenix.settings.address.store.AddressStructureState
import org.mozilla.fenix.settings.address.ui.edit.EditAddressScreen
import org.mozilla.fenix.settings.address.utils.generateAddress
import org.mozilla.fenix.settings.ai.AIControlsScreen
import org.mozilla.fenix.settings.autofill.ui.AutofillSettingsScreen
import org.mozilla.fenix.settings.autofill.ui.AutofillSettingsState
import org.mozilla.fenix.settings.autofill.ui.AutofillSettingsStore
import org.mozilla.fenix.settings.creditcards.ui.CreditCardEditorScreen
import org.mozilla.fenix.settings.creditcards.ui.CreditCardEditorState
import org.mozilla.fenix.settings.creditcards.ui.CreditCardEditorStore
import org.mozilla.fenix.settings.doh.DohSettingsState
import org.mozilla.fenix.settings.doh.ProtectionLevel
import org.mozilla.fenix.settings.doh.Provider
import org.mozilla.fenix.settings.doh.exceptionslist.ExceptionsListScreen
import org.mozilla.fenix.settings.doh.root.DohSettingsScreen
import org.mozilla.fenix.settings.logins.ui.EditLoginScreen
import org.mozilla.fenix.settings.logins.ui.LoginItem
import org.mozilla.fenix.settings.logins.ui.LoginsEditLoginState
import org.mozilla.fenix.settings.logins.ui.LoginsState
import org.mozilla.fenix.settings.logins.ui.LoginsStore
import org.mozilla.fenix.settings.search.SearchEngineShortcuts
import org.mozilla.fenix.settings.settingssearch.PreferenceFileInformation
import org.mozilla.fenix.settings.settingssearch.SettingsSearchItem
import org.mozilla.fenix.settings.settingssearch.SettingsSearchScreen
import org.mozilla.fenix.settings.settingssearch.SettingsSearchState
import org.mozilla.fenix.settings.settingssearch.SettingsSearchStore
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.theme.ThemeManager
import org.mozilla.fenix.translations.preferences.downloadlanguages.DownloadLanguagesPreference
import org.mozilla.fenix.translations.preferences.downloadlanguages.getLanguageListPreference
import org.mozilla.fenix.translations.settings.TranslationSettings
import org.mozilla.fenix.translations.settings.TranslationsSettingsState
import org.mozilla.fenix.translations.settings.getTranslationSettingsSwitchList
import org.robolectric.annotation.Config

/** Takes pictures of the settings that Firefox draws with Compose. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
class RowsTest : Windows() {
    private fun shootRows(name: String, look: Look, content: @Composable () -> Unit) =
        shootOnCard(name, look) { card ->
            ComposeView(card.context).apply {
                setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        FirefoxTheme(if (look === night) Theme.Dark else Theme.Light, content = content)
                    }
                }
            }
        }

    private fun extension(name: String, summary: String, installed: Addon.InstalledState? = null) =
        Addon(
            id = name,
            author = Addon.Author("Deniz", "https://kahvedefteri.example"),
            version = "2.4.1",
            translatableName = mapOf("en-us" to name),
            translatableSummary = mapOf("en-us" to summary),
            translatableDescription = mapOf("en-us" to summary),
            homepageUrl = "https://kahvedefteri.example",
            rating = Addon.Rating(4.4f, 5943),
            updatedAt = "2026-10-16T09:00:00Z",
            installedState = installed,
            ratingUrl = "https://kahvedefteri.example/puan",
            detailUrl = "https://kahvedefteri.example/ayrinti",
        )

    private fun extensions(name: String, look: Look) =
        shootOnCard(name, look) { card ->
            val colors =
                AddonsManagerAdapter.Style(
                    sectionsTextColor = ThemeManager.resolveAttribute(materialR.attr.colorOnSurfaceVariant, card.context),
                    addonNameTextColor = ThemeManager.resolveAttribute(materialR.attr.colorOnSurface, card.context),
                    addonSummaryTextColor =
                        ThemeManager.resolveAttribute(materialR.attr.colorOnSurfaceVariant, card.context),
                    addonAllowPrivateBrowsingLabelDrawableRes = R.drawable.ic_add_on_private_browsing_label,
                    visibleDividers = false,
                )
            val state = Addon.InstalledState("1", "2.4.1", null, enabled = true, allowedInPrivateBrowsing = true)
            val blocked = state.copy(enabled = false, disabledReason = Addon.DisabledReason.SOFT_BLOCKED)
            val addons =
                listOf(
                    extension("Kahve Defteri", "Denediğiniz kahveleri not alın.", state),
                    extension("Eski Araç ve Kahve Defteri için Uzun Adlı Yardımcı", "Artık bakımı yapılmayan bir araç.", blocked),
                    extension("Koyu Sayfalar", "Her site için koyu görünüm. Gözleriniz gece okurken de rahat eder."),
                    extension("Sessiz Sayfa", "Kendiliğinden çalan sesleri ve görüntüleri siz istemeden başlatmaz."),
                )
            val delegate =
                object : AddonsManagerAdapterDelegate {
                    override fun shouldShowFindMoreAddonsButton() = true
                }
            RecyclerView(card.context).apply {
                layoutManager = LinearLayoutManager(context)
                adapter = AddonsManagerAdapter(delegate, addons, colors, store = BrowserStore())
            }
        }

    @Test fun `extensions to choose from`() = extensions("rows-extensions-light", day)

    @Test @Config(qualifiers = "+night") fun `extensions by night`() = extensions("rows-extensions-dark", night)

    @Test
    fun `an extension on the device`() =
        shootOnCard("rows-extension-light", day) { card ->
            card.inflater.inflate(R.layout.fragment_installed_add_on_details, card, false).apply {
                findViewById<View>(R.id.addon_container).isVisible = true
                findViewById<View>(R.id.add_on_progress_bar).isVisible = false
            }
        }

    @Test
    fun `what is known about an extension`() =
        shootOnCard("rows-details-light", day) { card ->
            val binding = FragmentAddOnDetailsBinding.inflate(card.inflater, card, false)
            val summary = "Denediğiniz kahveleri not alın, sevdiklerinizi yıldızlayın ve listenizi paylaşın."
            AddonDetailsBindingDelegate(binding, mockk()).bind(extension("Kahve Defteri", summary))
            binding.root
        }

    @Test
    fun `what an extension may do`() {
        fun permission(text: String, isGranted: Boolean) = Addon.LocalizedPermission(text, Addon.Permission(text, isGranted))
        shootRows("rows-permissions-light", day) {
            AddonPermissionsScreen(
                permissions = listOf("Tarayıcı sekmelerine erişme", "Gezinti sırasında tarayıcı etkinliğine erişme"),
                optionalPermissions = listOf(permission("Panoya veri yazma", true)),
                originPermissions = listOf(permission("https://kahvedefteri.example", false)),
                isAllSitesSwitchVisible = true,
                isAllSitesEnabled = false,
                onAddOptionalPermissions = {},
                onRemoveOptionalPermissions = {},
                onAddAllSitesPermissions = {},
                onRemoveAllSitesPermissions = {},
                onLearnMoreClick = {},
                learnMoreUrl = "",
                hasNoneDataCollection = true,
            )
        }
    }

    @Test
    fun `addresses and cards`() =
        shootRows("rows-payment-light", day) {
            AutofillSettingsScreen({ AutofillSettingsStore(AutofillSettingsState.default) }, null, isAddressSyncEnabled = true)
        }

    @Test
    fun `nobody is signed in`() = shootRows("rows-sign-in-light", day) { Column(Modifier.padding(top = 14.dp)) { GroupCard { SignInRow {} } } }

    private val sites = listOf("kahvedefteri.example", "yazlik.example", "harita.example")

    @Test
    fun `sites without protection`() =
        shootRows("settings-exceptions-light", day) {
            TrackingProtectionExceptionsScreen(
                TrackingExceptionsState(sites.map { FakeTrackingProtectionException(it) }),
                FakeTrackingProtectionExceptionsInteractor(),
            )
        }

    @Test
    @Config(qualifiers = "+night")
    fun `sites whose passwords are not saved`() =
        shootRows("settings-passwords-dark", night) {
            LoginExceptionsScreen(
                LoginExceptionsState(sites.mapIndexed { index, it -> FakeLoginException(index.toLong(), it) }),
                FakeLoginExceptionsInteractor(),
            )
        }

    private val levels = listOf(ProtectionLevel.Default, ProtectionLevel.Increased, ProtectionLevel.Max, ProtectionLevel.Off)

    @Test
    fun `where addresses are looked up`() {
        val provider = Provider.BuiltIn("https://dns.example", "Kahve DNS", default = true)
        shootRows("rows-dns-light", day) {
            DohSettingsScreen(DohSettingsState(levels, ProtectionLevel.Increased, listOf(provider), provider, emptyList(), true))
        }
    }

    @Test
    @Config(qualifiers = "+night")
    fun `settings for translations`() =
        shootRows("rows-translation-dark", night) {
            TranslationSettings(
                state = TranslationsSettingsState(true, true, true, true, getTranslationSettingsSwitchList()),
                onAutomaticTranslationClicked = {},
                onNeverTranslationClicked = {},
                onDownloadLanguageClicked = {},
            )
        }

    @Test
    fun `languages on the device`() =
        shootRows("rows-languages-light", day) {
            // The picture would never be done if something turned in it.
            val still = listOf(ModelState.DOWNLOADED, ModelState.NOT_DOWNLOADED)
            DownloadLanguagesPreference(
                downloadLanguageItemPreferences = getLanguageListPreference().filter { it.languageModel.status in still },
                learnMoreUrl = "",
                fileSizeFormatter = mockk { every { formatSizeInBytes(any()) } returns "18 MB" },
                onLearnMoreClicked = {},
                onItemClick = {},
            )
        }

    private fun aids(name: String, look: Look, isBlocked: Boolean) =
        shootRows(name, look) {
            fun aid(id: String, title: Int, text: Int) =
                AIControllableFeature.inMemory(FeatureId(id), Description(title, text, 0), initialEnabled = !isBlocked)
            CompositionLocalProvider(LocalInspectionMode provides false) {
                AIControlsScreen(
                    registeredFeatures =
                        listOf(
                            aid("a", R.string.ai_controls_translations_title, R.string.ai_controls_translations_description),
                            aid("b", R.string.ai_controls_voice_search_title, R.string.ai_controls_voice_search_description),
                        ),
                    showDialog = false,
                    isBlocked = isBlocked,
                    onDialogDismiss = {},
                    onDialogConfirm = {},
                    onToggle = {},
                    onFeatureNavLinkClick = { _, _ -> },
                    onBannerLearnMoreClick = {},
                )
            }
        }

    @Test fun `helpers that are on`() = aids("rows-aids-light", day, isBlocked = false)

    @Test @Config(qualifiers = "+night") fun `helpers that are off`() = aids("rows-aids-dark", night, isBlocked = true)

    @Test
    fun `other search engines`() {
        fun engine(name: String, type: SearchEngine.Type = SearchEngine.Type.BUNDLED) =
            SearchEngine(name, name, createBitmap(24, 24).apply { eraseColor(Color.GRAY) }, type = type)
        val engines = listOf(engine("Kahve arama"), engine("Harita"), engine("Defterim", SearchEngine.Type.CUSTOM))
        val search = SearchState(regionSearchEngines = engines, disabledSearchEngineIds = listOf("Harita"))
        shootRows("rows-engines-light", day) {
            SearchEngineShortcuts(
                categoryTitle = stringResource(R.string.preferences_category_engines_in_search_menu),
                store = BrowserStore(BrowserState(search = search)),
                onCheckboxClicked = { _, _ -> },
                onEditEngineClicked = {},
                onDeleteEngineClicked = {},
                onAddEngineClicked = {},
            )
        }
    }

    @Test
    fun `settings that were searched for`() {
        fun found(title: String, group: String) =
            SettingsSearchItem(title, "", title, group, PreferenceFileInformation.PrivateBrowsingPreferences)
        val results =
            listOf(
                found("Araç çubuğunu gizlemek için kaydır", "Genel"),
                found("Bağlantıları gizli sekmede aç", "Gizlilik ve güvenlik"),
                found("Gizli gezintide ekran görüntüsü almaya izin ver", "Gizlilik ve güvenlik"),
            )
        shootRows("rows-search-light", day) {
            SettingsSearchScreen(
                store = SettingsSearchStore(SettingsSearchState.SearchInProgress("giz", results, emptyList())),
                onBackClick = {},
                isSearchFocused = false,
                onSearchFocusChange = {},
                onResultItemClick = { _, _ -> },
            )
        }
    }

    @Test
    @Config(qualifiers = "+night")
    fun `sites that look addresses up elsewhere`() =
        shootRows("rows-dns-sites-dark", night) {
            val sites = listOf("kahvedefteri.example", "yazlik.example")
            ExceptionsListScreen(DohSettingsState(levels, ProtectionLevel.Max, emptyList(), null, sites, true))
        }

    @Test
    fun `a payment card`() {
        val card =
            CreditCardEditorState(
                guid = "1",
                cardNumber = "4111111111111111",
                nameOnCard = "Deniz",
                expiryMonths = listOf("Temmuz (07)"),
                selectedExpiryMonthIndex = 0,
                expiryYears = listOf("2029"),
                selectedExpiryYearIndex = 0,
                inEditMode = true,
                showSecurityCodeField = true,
                securityCode = "123",
            )
        shootRows("rows-card-light", day) { CreditCardEditorScreen(CreditCardEditorStore(card)) }
    }

    @Test
    @Config(qualifiers = "+night")
    fun `a password`() {
        val login = LoginItem("1", "https://kahvedefteri.example", "deniz", "sakin deniz")
        val change = LoginsEditLoginState(login, login.username, login.password, isPasswordVisible = true)
        shootRows("rows-login-dark", night) {
            EditLoginScreen(LoginsStore(LoginsState.default.copy(loginsEditLoginState = change)))
        }
    }

    @Test
    fun `an address`() {
        val fields =
            listOf(
                Field.TextField(Field.ID.Name, Field.LocalizationKey.Name),
                Field.TextField(Field.ID.StreetAddress, Field.LocalizationKey.StreetAddress),
                Field.TextField(Field.ID.Tel, Field.LocalizationKey.Tel),
            )
        val state =
            AddressState.initial(address = generateAddress())
                .copy(structureState = AddressStructureState.Loaded(AddressStructure(fields)))
        shootRows("rows-address-light", day) { EditAddressScreen(AddressStore(state, emptyList())) }
    }

    @Test
    fun `size of the text`() =
        shootRows("rows-text-light", day) {
            Column(Modifier.padding(top = 14.dp)) {
                GroupCard { FontSizePreference(isEnabled = true, value = 120f, onValueChange = {}, onValueChangeFinished = {}) }
            }
        }
}
