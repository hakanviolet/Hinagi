/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.shell

import android.animation.ValueAnimator
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.FloatingWindow
import androidx.navigation.NavController
import app.hinagi.archive.ArchivePanel
import app.hinagi.archive.tidy
import app.hinagi.color.ColorField
import app.hinagi.color.Tone
import app.hinagi.editor.FeedEditor
import app.hinagi.editor.NameEditor
import app.hinagi.editor.SpaceEditor
import app.hinagi.frame.clearNavigationBar
import app.hinagi.frame.pixels
import app.hinagi.frame.shedCard
import app.hinagi.frame.wearCard
import app.hinagi.peek.PageEvent
import app.hinagi.peek.Peek
import app.hinagi.peek.PeekCard
import app.hinagi.peek.PeekHost
import app.hinagi.sidebar.SidebarModel
import app.hinagi.sidebar.displayTitle
import app.hinagi.split.Splits
import app.hinagi.ui.Backdrop
import app.hinagi.ui.FloatingPanel
import app.hinagi.ui.Look
import app.hinagi.ui.Sizes
import app.hinagi.window.WindowActivity
import app.hinagi.window.Windows
import kotlin.math.floor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.selectedOrDefaultSearchEngine
import mozilla.components.compose.browser.toolbar.store.BrowserToolbarStore
import mozilla.components.concept.engine.search.SearchRequest
import mozilla.components.feature.search.ext.buildSearchUrl
import mozilla.components.support.ktx.android.view.hideKeyboard
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.NavGraphDirections
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.theme.FirefoxTheme

/** What the fragments of the activity are showing. */
enum class Screen {
    /** No page: the Space itself, with nothing on it. */
    SPACE,
    PAGE,

    /** Settings, history and so on. The shell steps aside for them and puts them on a card. */
    OTHER,
}

/**
 * Everything around the page: the backdrop behind it, the sidebar next to or over it, and the panels on top.
 *
 * Each [HomeActivity] has one, shared by its fragments. Custom tabs do not. They belong to the app that opened them and
 * keep Fenix's own toolbar.
 */
@Stable
class Shell(private val activity: HomeActivity, private val navController: NavController, savedState: Bundle?) {
    private val components = activity.components
    private val spaces = components.spaces
    private val feeds = components.feeds
    private val store = components.core.store
    private val window = activity.window
    private val decor = window.decorView as ViewGroup
    private val isDark =
        activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    val isPrivate = activity.browsingModeManager.mode.isPrivate
    private val tone = if (isDark || isPrivate) Tone.INK else Tone.PAPER
    val backdrop = Backdrop(activity.resources.displayMetrics.density)
    val actions = SidebarController(activity, navController, this)

    private val browserWindow = checkNotNull(activity.browserWindow)

    var screen by mutableStateOf(Screen.OTHER)
        private set

    /** The toolbar of the fragment in front. Commands from the sidebar go through it. */
    var toolbar: BrowserToolbarStore? = null

    val splits = Splits(savedState?.getBundle(STATE)?.getStringArrayList(SPLITS).orEmpty())

    private var metrics by mutableStateOf(Metrics())
    private var isCompact by mutableStateOf(components.settings.hinagiCompactMode)
    private var sheet by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var editedSpace by mutableStateOf(savedState?.getBundle(STATE)?.getString(EDITED_SPACE))

    /** Id of the pinned site or folder that is getting a name. */
    private var renamed by mutableStateOf(savedState?.getBundle(STATE)?.getString(RENAMED))

    /** Id of the Space that is getting a live folder. */
    private var fedSpace by mutableStateOf(savedState?.getBundle(STATE)?.getString(FED_SPACE))

    private var isArchiveOpen by mutableStateOf(savedState?.getBundle(STATE)?.getBoolean(ARCHIVE) ?: false)

    private var peek by mutableStateOf<Peek?>(null)

    /** The floating sidebar, from hidden to shown and back. */
    private val floating = MutableTransitionState(savedState?.getBundle(STATE)?.getBoolean(IS_SHOWN) ?: false)

    val hasRoomForSidebar by derivedStateOf { metrics.width >= 600.dp && metrics.height >= 480.dp }

    /** Whether the sidebar has a place of its own next to the page. Otherwise it floats, and only when called. */
    val isSidebarPinned by derivedStateOf { screen != Screen.OTHER && hasRoomForSidebar && !isCompact }

    /** Whether the sidebar is at the end of the window instead of the start, which is on the right for most languages. */
    var isSidebarAtEnd by mutableStateOf(components.settings.hinagiSidebarAtEnd)
        private set

    val isSidebarShown: Boolean
        get() = isSidebarPinned || floating.targetState

    /** Height of the bar at the bottom of the page. */
    val dockHeight: Dp
        get() = if (isSidebarPinned) 0.dp else Sizes.dock

    private val overlay = activity.addLayer(::measure) { Overlay() }

    private var shownField = activeField()
    private var fading: ValueAnimator? = null

    init {
        window.setBackgroundDrawable(backdrop)
        window.clearNavigationBar()
        backdrop.show(shownField, tone)
        backdrop.edge = look(shownField).scheme.hairline
        measure()
        splits.isFree = browserWindow::canBePartner
        browserWindow.partnerOf = { splits.of(it)?.partnerOf(it) }
        // Pages may ask for screens such as the settings. They belong in the window that is used.
        browserWindow.onComeForward = { components.core.requestInterceptor.setNavigationController(navController) }
        navController.addOnDestinationChangedListener { _, destination, _ ->
            // Dialogs lie on top of a screen that is still there.
            if (destination !is FloatingWindow) {
                screen =
                    when (destination.id) {
                        // The first one only decides which of the others comes next.
                        R.id.startupFragment,
                        R.id.homeFragment -> Screen.SPACE
                        R.id.browserFragment -> Screen.PAGE
                        else -> Screen.OTHER
                    }
                browserWindow.isOnPage = screen == Screen.PAGE
                // It can only change in the settings, and whoever leaves them comes past here.
                isSidebarAtEnd = components.settings.hinagiSidebarAtEnd
                if (screen == Screen.OTHER) {
                    hideSidebar()
                    closePeek()
                }
                layOut()
            }
        }
        activity.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) {
                    spaces.flush()
                }

                override fun onDestroy(owner: LifecycleOwner) = closePeek()
            }
        )
        observe()
    }

    private fun observe() {
        val scope = activity.lifecycleScope
        snapshotFlow { listOf(isSidebarPinned, isSidebarAtEnd, metrics.bars) }.onEach { layOut() }.launchIn(scope)
        snapshotFlow {
                val isSidebarVisible = isSidebarPinned || !floating.isIdle || floating.currentState
                isSidebarVisible || sheet != null || editedSpace != null || fedSpace != null || peek != null || isArchiveOpen
            }
            .onEach { overlay.isVisible = it }
            .launchIn(scope)
        spaces.state.map { it.active.field }.distinctUntilChanged().onEach { fadeTo(it) }.launchIn(scope)
        // Nothing left to look at.
        store.stateFlow
            .map { it.restoreComplete && it.selectedTabId == null }
            .distinctUntilChanged()
            .onEach { isEmpty -> if (isEmpty && screen == Screen.PAGE) showSpace() }
            .launchIn(scope)
        scope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // The page comes first. After that a window may stay open for days.
                delay(LOOK_DELAY)
                while (true) {
                    components.updates.look()
                    delay(LOOK_INTERVAL)
                }
            }
        }
        scope.launch { activity.repeatOnLifecycle(Lifecycle.State.STARTED) { followFeeds() } }
        scope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                store.stateFlow.first { it.restoreComplete }
                // At once, so that nothing moves under a finger later on, and so that a choice shows what it does.
                spaces.state
                    .map { it.archiveAfter }
                    .distinctUntilChanged()
                    .collectLatest {
                        while (true) {
                            tidy(store, spaces, components.windows, System.currentTimeMillis())
                            delay(LOOK_INTERVAL)
                        }
                    }
            }
        }
    }

    /** Keeps live folders fresh, but only while there is a sidebar to see them in. */
    private suspend fun followFeeds() {
        if (isPrivate) return
        val inView = snapshotFlow { isSidebarShown }.combine(spaces.state) { isShown, layout ->
            layout.foldersIn(layout.active.id).filter { it.feed != null }.takeIf { isShown }.orEmpty()
        }
        inView
            // Another name or number does not make a feed any older.
            .distinctUntilChangedBy { folders -> folders.map { it.id } }
            .collectLatest { folders ->
                while (folders.isNotEmpty()) {
                    feeds.keepOnly(spaces.current.folders)
                    feeds.look(folders)
                    delay(FEED_INTERVAL)
                }
            }
    }

    fun save(state: Bundle) =
        state.putBundle(
            STATE,
            Bundle().apply {
                putBoolean(IS_SHOWN, floating.targetState)
                putString(EDITED_SPACE, editedSpace)
                putString(RENAMED, renamed)
                putString(FED_SPACE, fedSpace)
                putBoolean(ARCHIVE, isArchiveOpen)
                putStringArrayList(SPLITS, splits.save())
            },
        )

    /** Opens the editor for a Space, and brings the Space forward to show what it does. */
    fun edit(spaceId: String) {
        hideSidebar()
        actions.showSpace(spaceId)
        editedSpace = spaceId
    }

    /** Asks for the name of a pinned site or a folder. */
    fun rename(id: String) {
        renamed = id
    }

    /** Asks for the address of a feed, for a live folder in a Space. */
    fun askForFeed(spaceId: String) {
        fedSpace = spaceId
    }

    /** Shows the tabs that were put away. */
    fun showArchive() {
        isArchiveOpen = true
    }

    /** Shows a tab next to the selected one. */
    fun split(tabId: String) {
        if (browserWindow.reveal(tabId)) return
        store.state.selectedTabId?.let { splits.join(it, tabId) }
    }

    /** Opens a link in a new tab, next to the page it is on. */
    fun openBeside(url: String, parentId: String) {
        val parent = store.state.findTab(parentId) ?: return
        split(
            components.useCases.tabsUseCases.addTab(
                url = url,
                selectTab = false,
                parentId = parentId,
                contextId = parent.contextId,
                private = parent.content.private,
            )
        )
    }

    /** Opens a link in a window of its own. */
    fun openInWindow(url: String, parentId: String) {
        val parent = store.state.findTab(parentId) ?: return
        val isPrivate = parent.content.private
        val tabId =
            components.useCases.tabsUseCases.addTab(
                url = url,
                selectTab = false,
                parentId = parentId,
                contextId = parent.contextId,
                private = isPrivate,
            )
        openWindow(Windows.Start(tabId, spaces.current.activeId, isPrivate))
    }

    fun openWindow(start: Windows.Start) = WindowActivity.open(activity, start)

    /** Shows where a link goes, without leaving the page it is on. */
    fun peek(url: String, parentId: String) = peek(url, parentId, query = "")

    /** Shows what there is to find about words on a page, without leaving it. */
    fun peekAtSearch(request: SearchRequest, parentId: String, accessPoint: String) {
        val engine = store.state.search.selectedOrDefaultSearchEngine(request.isPrivate) ?: return
        // The words may come from a field that is being filled in.
        decor.hideKeyboard()
        peek(engine.buildSearchUrl(request.query, accessPoint), parentId, request.query)
    }

    /** Shows a page on top of whatever there is, with the logins of the Space in view. */
    fun peekFromSidebar(url: String) {
        closePeek()
        peek = Peek(components.core.engine, url, null, isPrivate, spaces.current.active.contextId, peekHost)
    }

    private fun peek(url: String, parentId: String, query: String) {
        val parent = store.state.findTab(parentId) ?: return
        closePeek()
        peek = Peek(components.core.engine, url, parentId, parent.content.private, parent.contextId, peekHost, query)
    }

    private fun closePeek() {
        val closing = peek ?: return
        peek = null
        closing.close()
    }

    /** Turns the peek into a tab, next to the one it was called from if there is one. */
    private fun keepPeek() {
        val kept = peek ?: return
        peek = null
        kept.release { session ->
            components.useCases.tabsUseCases.addTab(
                url = kept.url,
                title = kept.title,
                parentId = kept.parentId,
                contextId = kept.contextId,
                engineSession = session,
                searchTerms = kept.searchTerms,
                private = kept.isPrivate,
            )
        }
        if (kept.parentId == null) {
            showPage()
            hideSidebar()
        }
    }

    private val peekHost =
        object : PeekHost {
            override fun outgrow(event: PageEvent) {
                keepPeek()
                store.state.selectedTab?.engineState?.engineSession?.notifyObservers(event)
            }

            override fun handBack(event: PageEvent) {
                val current = peek ?: return
                // Without a page below, a file still needs a tab to come from.
                val parentId = current.parentId ?: return outgrow(event)
                closePeek()
                store.state.findTab(parentId)?.engineState?.engineSession?.notifyObservers(event)
            }

            override fun end() = closePeek()
        }

    fun showSidebar() {
        when {
            isSidebarPinned -> Unit
            // With this much room it does not have to cover anything.
            hasRoomForSidebar -> chooseCompact(false)
            else -> floating.targetState = true
        }
    }

    /** Puts the sidebar away, including one that is pinned. */
    fun dismissSidebar() = if (isSidebarPinned) chooseCompact(true) else hideSidebar()

    /** Puts the sidebar away if it is in the way. */
    fun hideSidebar() {
        floating.targetState = false
    }

    /** Puts away whatever would cover a page that another app opens. */
    fun clear() {
        hideSidebar()
        closePeek()
        editedSpace = null
        fedSpace = null
        isArchiveOpen = false
    }

    /** Whether the sidebar stays out of the way even where there is room to pin it. */
    fun chooseCompact(value: Boolean) {
        isCompact = value
        components.settings.hinagiCompactMode = value
    }

    /** Goes back to the Space, without a page. */
    fun showSpace() {
        if (navController.currentDestination?.id != R.id.homeFragment) {
            navController.navigate(NavGraphDirections.actionGlobalHome())
        }
    }

    fun showPage() {
        if (navController.currentDestination?.id != R.id.browserFragment) {
            navController.navigate(NavGraphDirections.actionGlobalBrowser())
        }
    }

    /** Lets the backdrop follow a finger from one Space to the next. */
    fun pull(position: Float) {
        fading?.cancel()
        val all = spaces.current.spaces
        val index = floor(position).toInt().coerceIn(all.indices)
        val from = all[index].field
        val to = all[(index + 1).coerceAtMost(all.lastIndex)].field
        val amount = (position - index).coerceIn(0f, 1f)
        shownField = if (amount < 0.5f) from else to
        backdrop.blend(from, to, amount, tone)
    }

    private fun fadeTo(field: ColorField) {
        if (isPrivate || field == shownField) return
        val from = shownField
        shownField = field
        backdrop.edge = look(field).scheme.hairline
        fading?.cancel()
        fading =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = FADE
                addUpdateListener { backdrop.blend(from, field, it.animatedValue as Float, tone) }
                start()
            }
    }

    private fun activeField() = if (isPrivate) Look.Private.field else spaces.current.active.field

    private fun look(field: ColorField) = if (isPrivate) Look.Private else Look(field, isDark)

    /** Makes room for the sidebar next to the page, and puts screens other than the page on a card of their own. */
    private fun layOut() {
        val root = activity.findViewById<View>(R.id.rootContainer) ?: return
        val isCard = screen == Screen.OTHER
        val margin = if (isCard) activity.pixels(Sizes.pageMargin) else 0
        fun besideSidebar(bar: Dp) = activity.pixels(Sizes.pinnedSidebar + bar)
        root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = if (isSidebarPinned && !isSidebarAtEnd) besideSidebar(metrics.bars.start) else margin
            marginEnd = if (isSidebarPinned && isSidebarAtEnd) besideSidebar(metrics.bars.end) else margin
            bottomMargin = margin
        }
        if (isCard) root.wearCard(look(shownField), Sizes.pageCorner) else root.shedCard()
    }

    private fun measure() {
        val insets = ViewCompat.getRootWindowInsets(decor)
        val bars = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        val next =
            Metrics.of(
                width = decor.width,
                height = decor.height,
                bars = insets?.getInsets(bars) ?: Insets.NONE,
                keyboard = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0,
                density = activity.resources.displayMetrics.density,
                isRtl = decor.layoutDirection == ViewGroup.LAYOUT_DIRECTION_RTL,
            )
        if (next != metrics) metrics = next
    }

    /** Shows [content] above everything else for as long as [visible]. */
    @Composable
    fun Sheet(visible: Boolean, content: @Composable (insets: PaddingValues) -> Unit) {
        val current by rememberUpdatedState(content)
        if (visible) {
            DisposableEffect(this) {
                val shown = @Composable { current(metrics.padding) }
                sheet = shown
                onDispose { if (sheet === shown) sheet = null }
            }
        }
    }

    @Composable
    private fun Overlay() {
        FirefoxTheme {
            Box(Modifier.fillMaxSize()) {
                val side = Modifier.align(if (isSidebarAtEnd) Alignment.TopEnd else Alignment.TopStart)
                if (isSidebarPinned) {
                    PinnedSidebar(rememberModel(), metrics, side)
                } else {
                    BackHandler(enabled = floating.targetState) { hideSidebar() }
                    FloatingSidebar(floating, metrics, side, ::rememberModel)
                }
                peek?.let { PeekLayer(it) }
                sheet?.invoke()
                editedSpace?.let { Editor(it) }
                renamed?.let { Renaming(it) }
                fedSpace?.let { NewFeed(it) }
                if (isArchiveOpen) Archive()
            }
        }
    }

    @Composable
    private fun PeekLayer(peek: Peek) {
        BackHandler { if (peek.canGoBack) peek.goBack() else closePeek() }
        val sidebar = if (isSidebarPinned) Sizes.pinnedSidebar else 0.dp
        val bars =
            metrics.bars.run { if (isSidebarAtEnd) copy(end = end + sidebar) else copy(start = start + sidebar) }
        val insets = metrics.copy(bars = bars).padding
        key(peek) {
            PeekCard(peek.title, peek.url, peek.progress, insets, ::closePeek, ::keepPeek, isSecure = peek.isSecure) {
                AndroidView(factory = { peek.createView(it).asView() }, modifier = Modifier.fillMaxSize())
            }
        }
    }

    @Composable
    private fun Editor(spaceId: String) {
        val layout by spaces.state.collectAsState()
        val close = { editedSpace = null }
        BackHandler(onBack = close)
        val space = layout.space(spaceId) ?: return
        FloatingPanel(metrics.padding, close, scrim = 0.1f) {
            SpaceEditor(
                space = space,
                onChange = { changed -> spaces.edit { updateSpace(spaceId) { changed } } },
                onDone = close,
                sites = layout.sitesOf(spaceId),
                onReleaseSite = { host -> spaces.edit { copy(sites = sites - host) } },
            )
        }
    }

    @Composable
    private fun Renaming(id: String) {
        val layout = remember(id) { spaces.current }
        val close = { renamed = null }
        BackHandler(onBack = close)
        val folder = layout.folder(id)
        val pin = layout.pins.firstOrNull { it.id == id }
        if (folder == null && pin == null) return
        val title = pin?.let { pin -> pin.tabId?.let(store.state::findTab)?.displayTitle() ?: pin.title }.orEmpty()
        FloatingPanel(metrics.padding, close, scrim = 0.1f) {
            NameEditor(
                name = folder?.name ?: pin?.name ?: title,
                hint = folder?.name ?: title,
                onChange = { name ->
                    spaces.edit {
                        updateFolder(id) { it.copy(name = name.ifEmpty { folder?.name ?: it.name }) }
                            // Without a name of its own, a site goes by its title again.
                            .updatePin(id) { it.copy(name = name.ifEmpty { null }) }
                    }
                },
                onDone = close,
            )
        }
    }

    @Composable
    private fun NewFeed(spaceId: String) {
        val close = { fedSpace = null }
        BackHandler(onBack = close)
        FloatingPanel(metrics.padding, close, scrim = 0.1f) {
            FeedEditor(
                find = feeds::find,
                onFound = {
                    actions.addLiveFolder(spaceId, it)
                    close()
                },
            )
        }
    }

    @Composable
    private fun Archive() {
        val layout by spaces.state.collectAsState()
        val close = { isArchiveOpen = false }
        BackHandler(onBack = close)
        FloatingPanel(metrics.padding, close, scrim = 0.1f) {
            ArchivePanel(
                tabs = layout.archive,
                spaces = layout.spaces,
                after = layout.archiveAfter,
                onChoose = { hours -> spaces.edit { copy(archiveAfter = hours) } },
                onOpen = {
                    close()
                    actions.reopen(it)
                },
                onRemove = { spaces.edit { takeOut(it.id) } },
                onClear = { spaces.edit { copy(archive = emptyList()) } },
                onDone = close,
            )
        }
    }

    @Composable
    private fun rememberModel(): SidebarModel {
        val isPageVisible = screen == Screen.PAGE
        val initial =
            remember(isPageVisible) {
                SidebarModel.of(store.state, spaces.current, isPrivate, isPageVisible, splits.all, feeds.state.value)
            }
        val models =
            remember(isPageVisible) {
                combine(store.stateFlow, spaces.state, snapshotFlow { splits.all }, feeds.state) {
                        state,
                        layout,
                        splits,
                        shelves ->
                        SidebarModel.of(state, layout, isPrivate, isPageVisible, splits, shelves)
                    }
                    .distinctUntilChanged()
            }
        return models.collectAsState(initial).value
    }

    private companion object {
        const val STATE = "hinagi"
        const val LOOK_DELAY = 5_000L
        const val LOOK_INTERVAL = 60 * 60 * 1_000L
        const val IS_SHOWN = "isShown"
        const val EDITED_SPACE = "editedSpace"
        const val RENAMED = "renamed"
        const val FED_SPACE = "fedSpace"
        const val FEED_INTERVAL = 5 * 60 * 1_000L
        const val SPLITS = "splits"
        const val ARCHIVE = "archive"
        const val FADE = 320L
    }
}

/** Size of the window and what the system covers of it. */
@Stable
data class Metrics(val width: Dp = 0.dp, val height: Dp = 0.dp, val bars: Edges = Edges(), val keyboard: Dp = 0.dp) {
    /** Room to leave for the system bars and the keyboard. */
    val padding: PaddingValues
        get() = PaddingValues(bars.start, bars.top, bars.end, maxOf(bars.bottom, keyboard))

    data class Edges(val start: Dp = 0.dp, val top: Dp = 0.dp, val end: Dp = 0.dp, val bottom: Dp = 0.dp)

    companion object {
        fun of(width: Int, height: Int, bars: Insets, keyboard: Int, density: Float, isRtl: Boolean): Metrics {
            fun dp(pixels: Int) = (pixels / density).dp
            return Metrics(
                width = dp(width),
                height = dp(height),
                bars =
                    Edges(
                        start = dp(if (isRtl) bars.right else bars.left),
                        top = dp(bars.top),
                        end = dp(if (isRtl) bars.left else bars.right),
                        bottom = dp(bars.bottom),
                    ),
                keyboard = dp(keyboard),
            )
        }
    }
}

/** The shell this context is in, null in custom tabs. */
val Context.shell: Shell?
    get() {
        var context: Context? = this
        while (context is ContextWrapper && context !is HomeActivity) context = context.baseContext
        return (context as? HomeActivity)?.shell
    }
