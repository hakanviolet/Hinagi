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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.hinagi.archive.ArchivePanel
import app.hinagi.color.Preset
import app.hinagi.editor.FeedEditor
import app.hinagi.editor.NameEditor
import app.hinagi.editor.SpaceEditor
import app.hinagi.extension.Installing
import app.hinagi.feed.Finding
import app.hinagi.feed.Story
import app.hinagi.menu.PageMenu
import app.hinagi.menu.extension
import app.hinagi.menu.pretendMenu
import app.hinagi.peek.PeekCard
import app.hinagi.shell.DockActions
import app.hinagi.shell.EmptySpace
import app.hinagi.shell.NewTabChoice
import app.hinagi.shell.PageDock
import app.hinagi.shell.Scrim
import app.hinagi.shell.SidebarCard
import app.hinagi.shell.SpaceDock
import app.hinagi.sidebar.Entry
import app.hinagi.sidebar.FolderEntries
import app.hinagi.sidebar.PageState
import app.hinagi.sidebar.Media
import app.hinagi.sidebar.Partner
import app.hinagi.sidebar.Sidebar
import app.hinagi.sidebar.SidebarActions
import app.hinagi.sidebar.SidebarModel
import app.hinagi.sidebar.SpaceEntries
import app.hinagi.sidebar.StoryEntry
import app.hinagi.space.ArchivedTab
import app.hinagi.space.Feed
import app.hinagi.space.Folder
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

/**
 * Takes pictures of the main screens. They are for looking at. What the parts do is tested elsewhere.
 * The README shows those saved with [present]. `scripts/screenshots.sh` draws them again.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w412dp-h892dp-port-xhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val personal = Space("Personal", Symbol.SUN.name, Preset.DAWN.field, id = "personal")
    private val work = Space("Work", Symbol.WORK.name, Preset.TIDE.field, id = "work")
    private val trip = Space("Islands", "⛵", Preset.HARVEST.field, id = "trip")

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
                                entry("Weather", "https://weather.example", pin = true, tab = false),
                                entry("Recipes", "https://kitchen.example/lentil-soup", pin = true, away = true),
                            ),
                        tabs =
                            listOf(
                                entry(ferry.title, "https://coast.example/ferry", selected = isPageVisible),
                                entry("Night radio: live", "https://radio.example", playing = true),
                                entry("Where to buy second-hand records?", "https://vinyl.example/where"),
                                entry(pier.title, "https://harbour.example/pier"),
                            ),
                    ),
                    SpaceEntries(work, pinned = listOf(entry("Calendar", "https://calendar.example", pin = true)), tabs = listOf(entry("Draft 3", "https://documents.example/3"))),
                    SpaceEntries(trip, pinned = emptyList(), tabs = emptyList()),
                ),
            activeIndex = active,
            essentials =
                listOf(
                    entry("Music", "https://music.example", pin = true, essential = true),
                    entry("Photos", "https://photos.example", pin = true, essential = true, tab = false),
                    entry("Notes", "https://notes.example", pin = true, essential = true),
                    entry("Map", "https://map.example", pin = true, essential = true, tab = false),
                ),
            privateTabs = emptyList(),
            isPrivate = false,
            page =
                if (isPageVisible) PageState("coast.example", "https://coast.example/ferry", true, true, false, null)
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
                    url = SpannableString("coast.example/ferry").apply { setSpan(ForegroundColorSpan(0), 0, 13, 0) },
                    onClick = event,
                ),
            browserActionsEnd =
                listOf(ActionButtonRes(iconsR.drawable.mozac_ic_ellipsis_horizontal_24, R.string.hinagi_page_menu, onClick = event)),
        )
    private val actions = mockk<SidebarActions>(relaxed = true)

    @Composable
    private fun Page(backdrop: Backdrop, isSidebarAtEnd: Boolean = false) {
        PretendPage(backdrop, pageSpace.fillMaxSize().padding(bottom = GESTURE_BAR + Sizes.dock))
        Box(Modifier.fillMaxSize().padding(bottom = GESTURE_BAR), contentAlignment = Alignment.BottomCenter) {
            PageDock(backdrop, display, dock, isSidebarAtEnd)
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

    @Composable
    private fun BoxScope.OpenSidebar(
        backdrop: Backdrop,
        model: SidebarModel,
        newVersion: String? = null,
        isToolbarBelow: Boolean = false,
        isAtEnd: Boolean = false,
    ) {
        Page(backdrop, isAtEnd)
        Scrim({ 1f }, onTap = {})
        SidebarCard(
            backdrop,
            Modifier.align(if (isAtEnd) Alignment.TopEnd else Alignment.TopStart)
                .padding(top = STATUS_BAR, bottom = GESTURE_BAR)
                .width(Sizes.floatingSidebar),
            isAtEnd,
        ) {
            val canUndo = newVersion != null
            Sidebar(model, actions, canUndo, Modifier, newVersion, isToolbarBelow, isAtEnd)
        }
    }

    private fun sidebar(
        name: String,
        look: Look,
        model: SidebarModel,
        newVersion: String? = null,
        isToolbarBelow: Boolean = false,
        isAtEnd: Boolean = false,
    ) {
        compose.stage(look) { OpenSidebar(it, model, newVersion, isToolbarBelow, isAtEnd) }
        compose.shoot(name)
    }

    @Test fun `sidebar by night`() = sidebar("sidebar-dawn-dark", Look(personal.field, isDark = true), model())

    @Test fun `a newer version by day`() = sidebar("update-light", Look(personal.field, isDark = false), model(), "0.2.0")

    @Test
    @Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
    fun `a newer version by night`() = sidebar("update-dark", Look(work.field, isDark = true), model(1), "0.2.0")

    @Test
    fun `toolbar below the tabs by day`() =
        sidebar("sidebar-below-light", Look(personal.field, isDark = false), model(), isToolbarBelow = true)

    @Test
    @Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
    fun `toolbar below the tabs with news by night`() =
        sidebar("sidebar-below-dark", Look(work.field, isDark = true), foldersAndPairs(), "0.2.0", isToolbarBelow = true)

    private fun SidebarModel.playing(isPlaying: Boolean, hasTracks: Boolean): SidebarModel {
        val radio = spaces.first().tabs[1].copy(isPlaying = isPlaying, isMuted = !isPlaying)
        val media = Media(radio, "Lanterns over the bay", "The Night Ferry", hasPrevious = hasTracks, hasNext = hasTracks)
        val first = spaces.first().run { copy(tabs = tabs.map { if (it.key == radio.key) radio else it }) }
        return copy(spaces = listOf(first) + spaces.drop(1), media = media)
    }

    @Test
    fun `music from another tab by day`() =
        sidebar("media-light", Look(personal.field, isDark = false), model().playing(isPlaying = true, hasTracks = true))

    @Test
    @Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
    fun `a muted video from another tab by night`() =
        sidebar(
            "media-dark-right",
            Look(personal.field, isDark = true),
            model().playing(isPlaying = false, hasTracks = false),
            isToolbarBelow = true,
            isAtEnd = true,
        )

    @Test
    fun `more ways to a new tab`() {
        val actions = DockActions({}, {}, {}, {}, { NewTabChoice.entries })
        compose.stage(Look(personal.field, isDark = false)) { backdrop ->
            PretendPage(backdrop, pageSpace.fillMaxSize().padding(bottom = GESTURE_BAR + Sizes.dock))
            Box(Modifier.fillMaxSize().padding(bottom = GESTURE_BAR), contentAlignment = Alignment.BottomCenter) {
                PageDock(backdrop, display, actions)
            }
        }
        compose.onNodeWithContentDescription("New tab").performTouchInput { longClick() }
        compose.shoot("new-tab-menu", compose.onNode(isPopup()))
    }

    /** Folders, and pairs that share the screen: in a folder, among the tabs, and with one half somewhere else. */
    private fun foldersAndPairs(): SidebarModel {
        fun Entry.with(other: Entry, isFirst: Boolean) =
            copy(partner = Partner(other.key, other.title, other.iconUrl, isFirst, other.isSelected))
        val base = model()
        val space = base.spaces.first()
        val (ferry, radio, vinyl, pier) = space.tabs
        val soup = space.pinned[1].copy(isAway = false)
        val radioNow = entry("Radio programme", "https://radio.example/now", pin = true)
        val atlas = entry("Atlas", "https://map.example/atlas", pin = true, tab = false)
        val map = base.essentials.last()
        return base.copy(
            essentials = base.essentials.dropLast(1) + map.with(vinyl, isFirst = true),
            spaces =
                listOf(
                    space.copy(
                        pinned = listOf(space.pinned[0]),
                        tabs =
                            listOf(
                                ferry.with(pier, isFirst = false),
                                radio,
                                vinyl.with(map, isFirst = false),
                                pier.with(ferry, isFirst = true),
                            ),
                        folders =
                            listOf(
                                FolderEntries(
                                    Folder("Reading", "personal"),
                                    listOf(
                                        soup.with(radioNow, isFirst = false),
                                        radioNow.with(soup, isFirst = true),
                                        atlas,
                                    ),
                                ),
                                FolderEntries(Folder("Holidays", "personal", isOpen = false), listOf(atlas, atlas, atlas)),
                            ),
                    )
                ) + base.spaces.drop(1),
        )
    }

    @Test fun `folders and pairs by day`() = sidebar("folders-light", Look(personal.field, isDark = false), foldersAndPairs())

    @Test fun `folders and pairs by night`() = sidebar("folders-dark", Look(work.field, isDark = true), foldersAndPairs())

    @Test
    fun `a name for a folder`() {
        compose.stage(Look(personal.field, isDark = false)) {
            OpenSidebar(it, foldersAndPairs())
            FloatingPanel(PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR), {}, scrim = 0.1f) {
                NameEditor("Reading", "Reading", {}, {})
            }
        }
        compose.shoot("name-light")
    }

    /** Two live folders: one that keeps what was opened, and one where everything was read. */
    private fun liveFolders(): SidebarModel {
        val base = model()
        val space = base.spaces.first()
        fun story(title: String, isOpened: Boolean = false) =
            StoryEntry(Story(title, "https://harbour.example/$title", title), isOpened)
        val harbour =
            listOf(
                story("New pier opens to the public after three years of work"),
                story("The fish is back"),
                story("Ferries run later in summer", isOpened = true),
                story("How the old lighthouse got its light"),
            )
        return base.copy(
            spaces =
                listOf(
                    space.copy(
                        folders =
                            listOf(
                                FolderEntries(
                                    Folder("Harbour News", "personal", feed = Feed("https://harbour.example/feed")),
                                    emptyList(),
                                    harbour,
                                ),
                                FolderEntries(
                                    Folder("boat releases", "personal", feed = Feed("https://github.com/someone/boat")),
                                    emptyList(),
                                ),
                            )
                    )
                ) + base.spaces.drop(1)
        )
    }

    @Test fun `live folders by day`() = sidebar("live-light", Look(personal.field, isDark = false), liveFolders())

    @Test fun `live folders by night`() = sidebar("live-dark", Look(work.field, isDark = true), liveFolders())

    @Test
    fun `an address for a live folder`() {
        compose.stage(Look(personal.field, isDark = false)) {
            OpenSidebar(it, liveFolders())
            FloatingPanel(PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR), {}, scrim = 0.1f) {
                FeedEditor({ Finding.Nothing }, {})
            }
        }
        compose.shoot("live-address")
    }

    private fun archive(name: String, look: Look, tabs: List<ArchivedTab>, after: Int) {
        compose.stage(look) {
            OpenSidebar(it, model())
            FloatingPanel(PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR), {}, scrim = 0.1f) {
                ArchivePanel(tabs, listOf(personal, work, trip), after, {}, {}, {}, {}, {})
            }
        }
        compose.shoot(name)
    }

    /** Pages last seen some hours ago. */
    private fun archived(): List<ArchivedTab> {
        fun tab(title: String, url: String, space: Space, hours: Int) =
            ArchivedTab(url, title, space.id, System.currentTimeMillis() - hours * 3_600_000L)
        return listOf(
            tab("Where to buy second-hand records?", "https://vinyl.example/where", personal, 14),
            tab("Meeting notes", "https://documents.example/12", work, 26),
            tab(pier.title, "https://harbour.example/pier", trip, 50),
            tab("A very long title of a page that says more than there is room for", "https://news.example/a", personal, 75),
            tab("Lentil soup", "https://kitchen.example/lentil-soup", personal, 24 * 20),
        )
    }

    @Test fun `archive by day`() = archive("archive-light", Look(personal.field, isDark = false), archived(), after = 12)

    @Test
    @Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
    fun `archive by night`() = archive("archive-dark", Look(work.field, isDark = true), archived(), after = 7 * 24)

    @Test fun `empty archive`() = archive("archive-empty", Look(trip.field, isDark = false), emptyList(), after = 0)

    @Test fun `sidebar of an empty Space`() =
        sidebar("sidebar-trip-light", Look(trip.field, isDark = false), model(2, isPageVisible = false))

    @Composable
    private fun Editor(backdrop: Backdrop, space: Space, sites: List<String> = emptyList()) {
        Page(backdrop)
        FloatingPanel(PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR), {}, scrim = 0.1f) {
            SpaceEditor(space, {}, {}, sites = sites)
        }
    }

    @Test
    fun editor() {
        compose.stage(Look(personal.field, isDark = false)) { Editor(it, personal) }
        compose.shoot("editor-light")
    }

    @Test
    @Config(qualifiers = "tr-rTR-w412dp-h892dp-port-xhdpi")
    fun `editor of a Space with sites`() {
        val sites = listOf("harbour.example", "kitchen.example")
        compose.stage(Look(work.field, isDark = true)) { Editor(it, work, sites) }
        compose.onNodeWithText("kitchen.example").performScrollTo()
        compose.shoot("editor-sites-dark")
    }

    @Composable
    private fun Peek(backdrop: Backdrop) {
        Page(backdrop)
        val insets = PaddingValues(top = STATUS_BAR, bottom = GESTURE_BAR)
        PeekCard(pier.title, "https://harbour.example/pier", null, insets, {}, {}, isSecure = true) {
            PretendPage(backdrop, Modifier.fillMaxSize(), pier, hasFrame = false)
        }
    }

    @Composable
    private fun Split(backdrop: Backdrop) {
        BoxWithConstraints(pageSpace.fillMaxSize().padding(bottom = GESTURE_BAR + Sizes.dock)) {
            val gap = with(LocalDensity.current) { Sizes.splitGap.roundToPx() }
            val cut = (constraints.maxHeight - gap) / 2
            val top = IntRect(0, 0, constraints.maxWidth, cut)
            val bottom = IntRect(0, cut + gap, constraints.maxWidth, constraints.maxHeight)
            Column(verticalArrangement = Arrangement.spacedBy(Sizes.splitGap)) {
                listOf(pier, ferry).forEach {
                    PretendPage(backdrop, Modifier.fillMaxWidth().weight(1f).clipToBounds(), it, hasFrame = false)
                }
            }
            AndroidView({ PageFrame(it) }, Modifier.fillMaxSize()) {
                it.show(backdrop)
                it.divide(listOf(top.toAndroidRect(), bottom.toAndroidRect()))
            }
            SplitLayer(bottom, top, {}, {}, {}, {}, sideUrl = "https://harbour.example/pier", isSideSecure = true)
        }
        Box(Modifier.fillMaxSize().padding(bottom = GESTURE_BAR), contentAlignment = Alignment.BottomCenter) {
            PageDock(backdrop, display, dock)
        }
    }

    /** Two phones side by side. Where there is room, the README shows two such pairs in one line, evenly spaced. */
    private fun pair(
        name: String,
        left: Look,
        right: Look,
        onLeft: @Composable BoxScope.(Backdrop) -> Unit,
        onRight: @Composable BoxScope.(Backdrop) -> Unit,
    ) {
        val size = Modifier.size(412.dp, 892.dp)
        compose.setContent {
            Row(Modifier.padding(horizontal = 7.dp), Arrangement.spacedBy(24.dp)) {
                Phone(left, size, onLeft)
                Phone(right, size, onRight)
            }
        }
        compose.present(name)
    }

    @Test
    @Config(qualifiers = "en-rUS-w862dp-h892dp-port-xhdpi")
    fun `sidebar and Peek`() =
        pair(
            "sidebar-peek",
            Look(personal.field, isDark = false),
            Look(Preset.WISTERIA.field, isDark = false),
            { OpenSidebar(it, model()) },
            { Peek(it) },
        )

    @Test
    @Config(qualifiers = "en-rUS-w862dp-h892dp-port-xhdpi")
    fun `split view and Space editor`() =
        pair(
            "split-editor",
            Look(Preset.MOSS.field, isDark = false),
            Look(work.field, isDark = true),
            { Split(it) },
            { Editor(it, work) },
        )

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
                extension("Compass Blocker", picture(Color(0xFFB0202C), "C"), badge = "12"),
                extension("Night Reader", picture(Color(0xFF2B6A5B), "N")),
                extension("Vault", picture(Color(0xFF3557A8), "V"), badge = "3"),
                extension("Phrase Helper", picture(Color(0xFF8A5A17), "P"), needsReview = true),
                extension("Dictionary", picture(Color(0xFF6B3FA0), "D")),
                extension("Copy", picture(Color(0xFF44505E), "C")),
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
            Installing("Compass Blocker", imageUrl = null, onCancel = {})
        }

    @Test
    @Config(qualifiers = "en-rUS-w1280dp-h800dp-land-hdpi")
    fun tablet() {
        compose.stage(Look(personal.field, isDark = false)) { backdrop ->
            Box(Modifier.padding(top = STATUS_BAR, bottom = GESTURE_BAR).width(Sizes.pinnedSidebar).fillMaxHeight()) {
                Sidebar(model(), actions, canUndo = false)
            }
            PretendPage(
                backdrop,
                Modifier.fillMaxSize()
                    .padding(start = Sizes.pinnedSidebar, end = Sizes.pageMargin, top = STATUS_BAR, bottom = GESTURE_BAR + Sizes.pageMargin),
            )
        }
        compose.shoot("tablet-dawn-light")
        compose.present("tablet")
    }
}
