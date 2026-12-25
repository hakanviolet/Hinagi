/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.color.Preset
import app.hinagi.editor.SpaceEditor
import app.hinagi.extension.Installing
import app.hinagi.menu.PageMenu
import app.hinagi.menu.extension
import app.hinagi.menu.pretendMenu
import app.hinagi.peek.PeekCard
import app.hinagi.shell.DockActions
import app.hinagi.shell.EmptySpace
import app.hinagi.shell.PageDock
import app.hinagi.shell.Scrim
import app.hinagi.shell.SidebarCard
import app.hinagi.shell.SpaceDock
import app.hinagi.sidebar.Entry
import app.hinagi.sidebar.PageState
import app.hinagi.sidebar.Sidebar
import app.hinagi.sidebar.SidebarActions
import app.hinagi.sidebar.SidebarModel
import app.hinagi.sidebar.SpaceEntries
import app.hinagi.space.Space
import app.hinagi.space.Symbol
import app.hinagi.split.SplitLayer
import app.hinagi.ui.Backdrop
import app.hinagi.ui.FloatingPanel
import app.hinagi.ui.Look
import app.hinagi.ui.PageFrame
import app.hinagi.ui.Sizes
import io.mockk.mockk
import mozilla.components.compose.browser.toolbar.concept.Action.ActionButtonRes
import mozilla.components.compose.browser.toolbar.concept.PageOrigin
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarInteraction.BrowserToolbarEvent
import mozilla.components.compose.browser.toolbar.store.DisplayState
import mozilla.components.compose.menu.store.MenuState
import mozilla.components.compose.menu.store.MenuStore
import mozilla.components.compose.menu.ui.MenuItemIcon
import mozilla.components.compose.menu.ui.MenuItemIconBitmap
import mozilla.components.ui.icons.R as iconsR
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.robolectric.annotation.Config

/** Takes pictures of the main screens. They are for looking at. What the parts do is tested elsewhere. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val personal = Space("Kişisel", Symbol.SUN.name, Preset.DAWN.field, id = "personal")
    private val work = Space("İş", Symbol.WORK.name, Preset.TIDE.field, id = "work")
    private val trip = Space("Kapadokya", "🎈", Preset.HARVEST.field, id = "trip")

    private fun entry(title: String, url: String, pin: Boolean = false, tab: Boolean = true, selected: Boolean = false,
        essential: Boolean = false, playing: Boolean = false, away: Boolean = false) =
        Entry(if (tab) "t$url" else null, if (pin) "p$url" else null, title, url, isEssential = essential,
            isSelected = selected, isAsleep = !tab, isPlaying = playing, isAway = away)

    private fun model(active: Int = 0, isPageVisible: Boolean = true) =
        SidebarModel(
            spaces =
                listOf(
                    SpaceEntries(
                        personal,
                        pinned =
                            listOf(
                                entry("Hava durumu", "https://mgm.gov.tr", pin = true, tab = false),
                                entry("Yemek defteri", "https://defne.example/tarif/mercimek", pin = true, away = true),
                            ),
                        tabs =
                            listOf(
                                entry("Sabahın ilk vapuru hâlâ aynı saatte kalkıyor", "https://kiyi.example/vapur", selected = isPageVisible),
                                entry("Radyo Eksen — canlı yayın", "https://radyo.example", playing = true),
                                entry("Kadıköy'de ikinci el plak nereden alınır?", "https://forum.example/plak"),
                                entry("Haritalar: Moda – Karaköy", "https://harita.example"),
                            ),
                    ),
                    SpaceEntries(work, pinned = listOf(entry("Takvim", "https://takvim.example", pin = true)), tabs = listOf(entry("Taslak v3", "https://belge.example/3"))),
                    SpaceEntries(trip, pinned = emptyList(), tabs = emptyList()),
                ),
            activeIndex = active,
            essentials =
                listOf(
                    entry("Posta", "https://posta.example", pin = true, essential = true),
                    entry("Müzik", "https://muzik.example", pin = true, essential = true, tab = false),
                    entry("Vikipedi", "https://vikipedi.example", pin = true, essential = true),
                    entry("Notlar", "https://notlar.example", pin = true, essential = true, tab = false),
                ),
            privateTabs = emptyList(),
            isPrivate = false,
            page =
                if (isPageVisible) PageState("kiyi.example", "https://kiyi.example/vapur", true, true, false, null)
                else null,
        )

    private val event = object : BrowserToolbarEvent {}
    private val dock = DockActions({}, {}, {}, {})
    private val display =
        DisplayState(
            pageActionsStart =
                listOf(ActionButtonRes(iconsR.drawable.mozac_ic_shield_checkmark_24, R.string.hinagi_site_info, onClick = event)),
            pageOrigin =
                PageOrigin(
                    hint = R.string.hinagi_address_hint,
                    title = null,
                    url = SpannableString("kiyi.example/vapur").apply { setSpan(ForegroundColorSpan(0), 0, 12, 0) },
                    onClick = event,
                ),
            browserActionsEnd =
                listOf(ActionButtonRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24, R.string.hinagi_page_menu, onClick = event)),
        )
    private val actions = mockk<SidebarActions>(relaxed = true)

    @Composable
    private fun Page(backdrop: Backdrop) {
        PretendPage(backdrop, pageSpace.fillMaxSize().padding(bottom = GESTURE_BAR + Sizes.dock))
        Box(Modifier.fillMaxSize().padding(bottom = GESTURE_BAR), contentAlignment = Alignment.BottomCenter) {
            PageDock(backdrop, display, dock)
        }
    }

    private fun page(name: String, preset: Preset, isDark: Boolean) {
        compose.stage(Look(preset.field, isDark)) { Page(it) }
        compose.shoot(name)
    }

    @Test fun `page by day`() = page("page-dawn-light", Preset.DAWN, isDark = false)

    @Test fun `page by night`() = page("page-dawn-dark", Preset.DAWN, isDark = true)

    private fun empty(name: String, space: Space?, look: Look) {
        compose.stage(look) { backdrop ->
            Box(Modifier.padding(top = STATUS_BAR, bottom = GESTURE_BAR)) {
                EmptySpace(space) { SpaceDock(backdrop, display, dock) }
            }
        }
        compose.shoot(name)
    }

    @Test fun `empty Space`() = empty("space-trip-light", trip, Look(trip.field, isDark = false))

    @Test fun `empty Space by night`() = empty("space-work-dark", work, Look(work.field, isDark = true))

    @Test fun `private browsing`() = empty("space-private", null, Look.Private)

    private fun sidebar(name: String, look: Look, model: SidebarModel) {
        compose.stage(look) { backdrop ->
            Page(backdrop)
            Scrim({ 1f }, onTap = {})
            SidebarCard(
                backdrop,
                Modifier.padding(top = STATUS_BAR, bottom = GESTURE_BAR).width(Sizes.floatingSidebar),
            ) {
                Sidebar(model, actions, canUndo = false)
            }
        }
        compose.shoot(name)
    }

    @Test fun `sidebar by day`() = sidebar("sidebar-dawn-light", Look(personal.field, isDark = false), model())

    @Test fun `sidebar by night`() = sidebar("sidebar-dawn-dark", Look(personal.field, isDark = true), model())

    @Test fun `sidebar of an empty Space`() =
        sidebar("sidebar-trip-light", Look(trip.field, isDark = false), model(2, isPageVisible = false))

    @Test
    fun editor() {
        compose.stage(Look(personal.field, isDark = false)) { backdrop ->
            Page(backdrop)
            FloatingPanel(PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR), {}, scrim = 0.1f) {
                SpaceEditor(personal, {}, {})
            }
        }
        compose.shoot("editor-light")
    }

    @Test
    fun `editor by night`() {
        compose.stage(Look(work.field, isDark = true)) { backdrop ->
            Page(backdrop)
            FloatingPanel(PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR), {}, scrim = 0.1f) {
                SpaceEditor(work, {}, {})
            }
        }
        compose.shoot("editor-dark")
    }

    @Test
    fun peek() {
        val insets = PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR)
        compose.stage(Look(personal.field, isDark = false)) { backdrop ->
            Page(backdrop)
            PeekCard("Moda iskelesi yeniden açıldı", "https://sehir.example/moda", 0.6f, insets, {}, {}, isSecure = true) {
                PretendPage(backdrop, Modifier.fillMaxSize(), hasFrame = false)
            }
        }
        compose.shoot("peek-light")
    }

    @Test
    fun split() {
        compose.stage(Look(personal.field, isDark = false)) { backdrop ->
            BoxWithConstraints(pageSpace.fillMaxSize().padding(bottom = GESTURE_BAR + Sizes.dock)) {
                val gap = with(LocalDensity.current) { Sizes.splitGap.roundToPx() }
                val cut = (constraints.maxHeight - gap) / 2
                val top = IntRect(0, 0, constraints.maxWidth, cut)
                val bottom = IntRect(0, cut + gap, constraints.maxWidth, constraints.maxHeight)
                Column(verticalArrangement = Arrangement.spacedBy(Sizes.splitGap)) {
                    repeat(2) { PretendPage(backdrop, Modifier.fillMaxWidth().weight(1f).clipToBounds(), hasFrame = false) }
                }
                AndroidView({ PageFrame(it) }, Modifier.fillMaxSize()) {
                    it.show(backdrop)
                    it.divide(listOf(top.toAndroidRect(), bottom.toAndroidRect()))
                }
                SplitLayer(front = bottom, side = top, {}, {}, {}, sideUrl = "https://sehir.example/moda", isSideSecure = true)
            }
            Box(Modifier.fillMaxSize().padding(bottom = GESTURE_BAR), contentAlignment = Alignment.BottomCenter) {
                PageDock(backdrop, display, dock)
            }
        }
        compose.shoot("split-light")
    }

    /** A sheet the way it looks on a phone. There, the window of the dialog makes the card. */
    private fun sheet(name: String, look: Look, content: @Composable () -> Unit) {
        compose.stage(look) { backdrop ->
            Page(backdrop)
            Scrim({ 1f }, onTap = {})
            val shape = RoundedCornerShape(Sizes.panelCorner)
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp + GESTURE_BAR, top = STATUS_BAR)
                    .clip(shape)
                    .background(look.panel)
                    .border(1.dp, look.panelHairline, shape)
            ) {
                content()
            }
        }
        compose.shoot(name)
    }

    private fun picture(color: Color, letter: String): MenuItemIcon {
        val bitmap = createBitmap(72, 72)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
        Canvas(bitmap).apply {
            drawRoundRect(4f, 4f, 68f, 68f, 18f, 18f, paint)
            paint.color = Color.White.toArgb()
            paint.textSize = 44f
            paint.textAlign = Paint.Align.CENTER
            drawText(letter, 36f, 52f, paint)
        }
        return MenuItemIconBitmap(bitmap)
    }

    private fun menu(count: Int): MenuStore {
        val extensions =
            listOf(
                extension("Pusula Engelleyici", picture(Color(0xFFB0202C), "P"), badge = "12"),
                extension("Gece Okuyucu", picture(Color(0xFF2B6A5B), "G")),
                extension("Kasa", picture(Color(0xFF3557A8), "K"), badge = "3"),
                extension("Çeviri Yardımcısı", picture(Color(0xFF8A5A17), "Ç"), needsReview = true),
                extension("Sözlük", picture(Color(0xFF6B3FA0), "S")),
                extension("Kopyala", picture(Color(0xFF44505E), "C")),
            )
        return MenuStore(MenuState(pretendMenu(extensions.take(count))))
    }

    @Test
    fun `page menu`() = menu(4).let { sheet("menu-light", Look(personal.field, isDark = false)) { PageMenu(it) } }

    @Test
    fun `page menu by night with many extensions`() =
        menu(6).let { sheet("menu-dark", Look(work.field, isDark = true)) { PageMenu(it) } }

    @Test
    fun `page menu without extensions`() =
        MenuStore(MenuState(pretendMenu(emptyList()))).let { sheet("menu-private", Look.Private) { PageMenu(it) } }

    @Test
    fun `an extension on its way`() =
        sheet("extension-installing-light", Look(personal.field, isDark = false)) {
            Installing("Pusula Engelleyici", imageUrl = null, onCancel = {})
        }

    @Test
    @Config(qualifiers = "tr-rTR-w1280dp-h800dp-land-hdpi")
    fun tablet() {
        compose.stage(Look(personal.field, isDark = false)) { backdrop ->
            Box(Modifier.padding(top = STATUS_BAR, bottom = GESTURE_BAR).width(Sizes.pinnedSidebar).fillMaxHeight()) {
                Sidebar(model(), actions, canUndo = true)
            }
            PretendPage(
                backdrop,
                Modifier.fillMaxSize()
                    .padding(start = Sizes.pinnedSidebar, end = Sizes.pageMargin, top = STATUS_BAR, bottom = GESTURE_BAR + Sizes.pageMargin),
            )
        }
        compose.shoot("tablet-dawn-light")
    }
}
