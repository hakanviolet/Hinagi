// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

/// Shows the sidebar and carries out what is asked of it.
@MainActor
final class SidebarController: TabManagerDelegate {
    /// What was closed last, for as long as it can be brought back.
    private struct Closed {
        let url: URL
        let title: String
        let destination: Destination?
        let isPrivate: Bool
        let wasOnScreen: Bool
    }

    private weak var browser: BrowserViewController?
    private let tabManager: TabManager
    private let spaces: Spaces
    private var view: SidebarViewController?
    private var observations: [NSKeyValueObservation] = []
    private weak var observedTab: Tab?
    private var closed: Closed?
    private var forgetting: Task<Void, Never>?
    private var isRefreshing = false
    /// Something to say for a moment.
    private var note: String?
    private var forgettingNote: Task<Void, Never>?
    /// Asks for news again and again.
    private var following: Task<Void, Never>?
    /// The live folders in view.
    private var followed: [String] = []

    /// Whether the sidebar is next to the page rather than above it.
    private(set) var isDocked = false

    var isShown: Bool { view != nil }

    init(browser: BrowserViewController) {
        self.browser = browser
        tabManager = browser.tabManager
        spaces = browser.tabManager.spaces
        tabManager.addDelegate(self)
        spaces.observe { [weak self] _, _ in self?.refreshSoon() }
        Feeds.shared.observe { [weak self] in self?.refreshSoon() }
        NotificationCenter.default.addObserver(
            forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main
        ) { [weak self] _ in
            // Much may have happened since.
            ensureMainThread {
                self?.followed = []
                self?.refreshSoon()
            }
        }
        NotificationCenter.default.addObserver(forName: .hinagiSidebarPlace, object: nil, queue: .main) { [weak self] _ in
            ensureMainThread { self?.rearrange() }
        }
    }

    // MARK: - Showing it

    /// All of the space goes to the page, even where there would be room for the sidebar next to it.
    private var isCompact: Bool {
        get { UserDefaults.standard.bool(forKey: "hinagi.compact") }
        set { UserDefaults.standard.set(newValue, forKey: "hinagi.compact") }
    }

    private var frame: WindowFrame? { browser?.view.window?.rootViewController as? WindowFrame }

    /// Finds a place for the sidebar once the browser is in its window, and again whenever there is more or less room.
    func settleIn() {
        guard let frame, frame.onRoomChange == nil else { return }
        frame.onRoomChange = { [weak self] in self?.place(animated: true) }
        place(animated: false)
    }

    private func place(animated: Bool) {
        guard let browser, let frame else { return }
        let wantsDock = frame.hasRoom && !isCompact
        guard wantsDock != isDocked else { return }
        if wantsDock {
            // It cannot be in two places.
            if view != nil { return hide { [weak self] in self?.place(animated: animated) } }
            let sidebar = SidebarViewController(model(), page: page(), isDark: isDark, sidebar: self, ground: frame.ground)
            view = sidebar
            isDocked = true
            browser.sidebarWillMove()
            frame.dock(sidebar, animated: animated)
            refresh()
        } else {
            forget()
            isDocked = false
            browser.sidebarWillMove()
            frame.dock(nil, animated: animated)
        }
    }

    /// Puts everything where the settings want it now. Above the page that is done the next time it is shown.
    private func rearrange() {
        browser?.refreshToolbar()
        guard isDocked, let frame else { return }
        forget()
        frame.dock(nil, animated: false)
        isDocked = false
        place(animated: false)
    }

    func show() {
        if isDocked { return }
        if frame?.hasRoom == true {
            isCompact = false
            return place(animated: true)
        }
        guard let browser, view == nil, browser.presentedViewController == nil else { return }
        browser.view.endEditing(true)
        let sidebar = SidebarViewController(model(), page: page(), isDark: isDark, sidebar: self)
        view = sidebar
        // Above everything, as the browser keeps bringing its bars to the front.
        sidebar.modalPresentationStyle = .overFullScreen
        browser.present(sidebar, animated: false)
        refresh()
    }

    /// Takes the sidebar away from above the page. Next to it the sidebar is in nobody's way and stays.
    func hide(then completion: @escaping () -> Void = {}) {
        guard !isDocked, let sidebar = view else { return completion() }
        forget()
        sidebar.slideOut {
            // From below, so that anything above it goes along.
            (sidebar.presentingViewController ?? sidebar).dismiss(animated: false, completion: completion)
        }
    }

    /// Takes the sidebar away wherever it is.
    func putAway() {
        guard isDocked else { return hide() }
        isCompact = true
        place(animated: true)
    }

    private func forget() {
        view = nil
        observations = []
        observedTab = nil
        following?.cancel()
        followed = []
    }

    /// Brings the sidebar up to date a moment later, once for everything that changes now.
    func refreshSoon() {
        guard isShown, !isRefreshing else { return }
        isRefreshing = true
        DispatchQueue.main.async { [weak self] in
            self?.isRefreshing = false
            self?.refresh()
        }
    }

    private func refresh() {
        guard let view else { return }
        observePage()
        followFeeds()
        view.show(model(), page: page(), isDark: isDark, canUndo: closed != nil, note: note)
    }

    private var isDark: Bool {
        switch browser?.currentTheme().type {
        case .light, nil: false
        // Private browsing is always dark, but the Spaces next to it are not.
        case .privateMode: browser?.traitCollection.userInterfaceStyle == .dark
        default: true
        }
    }

    private func model() -> SidebarModel {
        func open(_ tabs: [Tab]) -> [OpenTab] {
            tabs.filter { !$0.isFxHomeTab }.compactMap { tab in
                guard let url = tab.address else { return nil }
                return OpenTab(id: tab.tabUUID, title: tab.displayTitle, url: url, isAsleep: tab.webView == nil, sound: tab.media?.sound)
            }
        }
        let selected = tabManager.selectedTab
        return SidebarModel(
            layout: spaces.layout,
            tabs: open(tabManager.normalTabs),
            privateTabs: open(tabManager.privateTabs),
            selectedId: selected?.isFxHomeTab == true ? nil : selected?.tabUUID,
            isPrivate: selected?.isPrivate == true,
            shelves: Feeds.shared.shelves
        )
    }

    private func page() -> PageState? { tabManager.selectedTab.flatMap { PageState($0) } }

    /// Follows what the page on screen does.
    private func observePage() {
        let tab = tabManager.selectedTab
        guard let page = tab?.webView, observedTab !== tab || observations.isEmpty else { return }
        observedTab = tab
        let refresh: @Sendable () -> Void = { [weak self] in ensureMainThread { self?.refreshSoon() } }
        observations = [
            page.observe(\.title) { _, _ in refresh() },
            page.observe(\.url) { _, _ in refresh() },
            page.observe(\.isLoading) { _, _ in refresh() },
            page.observe(\.estimatedProgress) { _, _ in refresh() },
            page.observe(\.canGoBack) { _, _ in refresh() },
            page.observe(\.canGoForward) { _, _ in refresh() },
        ]
    }

    // MARK: - TabManagerDelegate

    func tabManager(_ tabManager: TabManager, didSelectedTabChange selectedTab: Tab, previousTab: Tab?, isRestoring: Bool) {
        refreshSoon()
    }

    func tabManager(_ tabManager: TabManager, didAddTab tab: Tab, placeNextToParentTab: Bool, isRestoring: Bool) {
        refreshSoon()
    }

    func tabManager(_ tabManager: TabManager, didRemoveTab tab: Tab, isRestoring: Bool) {
        refreshSoon()
    }

    func tabManagerDidRestoreTabs(_ tabManager: TabManager) {
        refreshSoon()
    }

    func tabManagerTabDidFinishLoading() {
        refreshSoon()
    }

    // MARK: - The page

    func goBack() { tabManager.selectedTab?.goBack() }

    func goForward() { tabManager.selectedTab?.goForward() }

    func reload() { tabManager.selectedTab?.reload() }

    func stop() { tabManager.selectedTab?.stop() }

    func editAddress() { hide { [browser] in browser?.selectLocationBarKeyCommand() } }

    func showPageMenu() { hide { [browser] in browser?.didTapOnMenu(button: nil) } }

    func showSiteInfo() {
        hide { [self] in
            guard let browser else { return }
            browser.navigationHandler?.showEnhancedTrackingProtection(sourceView: anchor(in: browser))
        }
    }

    /// Where a card about the page comes from.
    private func anchor(in browser: BrowserViewController) -> UIView {
        isDocked ? view?.anchor ?? browser.addressToolbarContainer : browser.addressToolbarContainer
    }

    // MARK: - Tabs

    func newTab() { hide { [browser] in browser?.startNewTab() } }

    /// Other ways to get to a tab than a new and empty one, as far as there are any at the moment.
    func newTabMenu() -> UIMenu {
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        var items: [UIMenuElement] = []
        // Private tabs are not remembered for longer than they can be brought back with a touch.
        if canReopen(isPrivate) || (!isPrivate && browser?.profile.recentlyClosedTabs.tabs.isEmpty == false) {
            items.append(item(.newTabReopen, Icons.history) { $0.reopenLast() })
        }
        // In private browsing the button itself opens one.
        if !isPrivate { items.append(item(.newTabPrivate, Icons.privateMode) { $0.newPrivateTab() }) }
        let copied = item(.newTabCopied, Icons.clipboard) { $0.openCopiedLink() }
        if UIPasteboard.general.hasURLs {
            items.append(copied)
        } else if UIPasteboard.general.hasStrings, !items.isEmpty {
            // Whether a text is a link can be found out without reading it, which people would be asked about.
            items.append(UIDeferredMenuElement.uncached { show in
                Task { @MainActor in
                    let found = try? await UIPasteboard.general.detectedPatterns(for: [\.probableWebURL])
                    show(found?.isEmpty == false ? [copied] : [])
                }
            })
        }
        return UIMenu(children: items)
    }

    /// Whether what was closed a moment ago belongs here. Otherwise it is of the other kind of browsing.
    private func canReopen(_ isPrivate: Bool) -> Bool { closed?.isPrivate == isPrivate }

    private func reopenLast() {
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        if canReopen(isPrivate) {
            reopen(select: true)
        } else if !isPrivate, let last = browser?.profile.recentlyClosedTabs.popFirstTab() {
            let tab = tabManager.addTab(URLRequest(url: last.url), isPrivate: false)
            tab.lastTitle = last.title
            tabManager.selectTab(tab)
        }
        hide()
    }

    private func newPrivateTab() { hide { [browser] in browser?.openBlankNewTab(focusLocationField: true, isPrivate: true) } }

    private func openCopiedLink() {
        let pasteboard = UIPasteboard.general
        guard let url = pasteboard.url ?? pasteboard.string.flatMap(URIFixup.getURL) else { return }
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        tabManager.selectTab(tabManager.addTab(URLRequest(url: url), isPrivate: isPrivate))
        hide()
    }

    func open(_ entry: Entry) {
        if let tab = tab(of: entry) {
            if tab !== tabManager.selectedTab { tabManager.selectTab(tab) }
        } else if let pin = pin(of: entry) {
            // It may be open in another window.
            let isElsewhere = pin.tabId.map { Windows.reveal($0, from: tabManager.windowUUID) } ?? false
            if !isElsewhere { tabManager.wake(pin, select: true) }
        }
        hide()
    }

    /// Closes the tab of an entry. A pinned site stays where it is.
    func close(_ entry: Entry) {
        guard let tab = tab(of: entry) else { return }
        if let url = tab.url?.displayURL {
            let home = spaces.layout.home(of: tab.tabUUID)
            remember(Closed(
                url: url,
                title: tab.displayTitle,
                destination: entry.pinId.map(Destination.pin) ?? home.map(Destination.space),
                isPrivate: tab.isPrivate,
                wasOnScreen: tab === tabManager.selectedTab
            ))
        }
        tabManager.removeTab(tab.tabUUID)
        refreshSoon()
    }

    func undoClose() { reopen(select: false) }

    /// Brings back what was closed a moment ago.
    private func reopen(select: Bool) {
        guard let closed else { return }
        remember(nil)
        // It is not to be brought back once more from there.
        if let store = browser?.profile.recentlyClosedTabs, !closed.isPrivate, store.tabs.first?.url == closed.url {
            _ = store.popFirstTab()
        }
        let isWanted = select || closed.wasOnScreen
        let open = { [tabManager] in
            tabManager.addTab(URLRequest(url: closed.url), zombie: !isWanted, isPrivate: closed.isPrivate)
        }
        let tab = closed.destination.map { spaces.opening(in: $0, open) } ?? open()
        tab.lastTitle = closed.title
        if isWanted { tabManager.selectTab(tab) }
        refreshSoon()
    }

    /// Offers the way back for a few seconds.
    private func remember(_ closed: Closed?) {
        self.closed = closed
        forgetting?.cancel()
        guard closed != nil else { return }
        forgetting = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 8_000_000_000)
            guard !Task.isCancelled else { return }
            self?.closed = nil
            self?.refreshSoon()
        }
    }

    func closeTabs(in spaceId: String) { tabManager.closeTabs(in: spaceId) }

    func pin(_ entry: Entry, essential: Bool) {
        tabManager.refile(tab(of: entry)) { layout in
            if let pinId = entry.pinId { return layout.filingPin(pinId, in: essential ? nil : layout.active.id) }
            guard let tabId = entry.tabId else { return layout }
            return layout.pinning(tabId, url: entry.url, title: entry.title, essential: essential)
        }
        refreshSoon()
    }

    func unpin(_ entry: Entry) {
        guard let pinId = entry.pinId else { return }
        tabManager.refile(tab(of: entry)) { $0.unpinning(pinId) }
    }

    /// Takes a pinned site back to the address it is pinned at.
    func returnToPin(_ entry: Entry) {
        guard let pin = pin(of: entry), let url = URL(string: pin.url), let tab = tab(of: entry) else { return }
        if tab !== tabManager.selectedTab { tabManager.selectTab(tab) }
        tab.loadRequest(URLRequest(url: url))
        hide()
    }

    /// Pins the address a pinned site is at now instead of the old one.
    func pinHere(_ entry: Entry) {
        guard let pinId = entry.pinId else { return }
        // The entry may go by another name than its page.
        let title = tab(of: entry)?.displayTitle ?? entry.title
        spaces.edit { $0.updatingPin(pinId) { ($0.url, $0.title) = (entry.url, title) } }
    }

    /// Puts all of a line somewhere else in its Space, which may pin or unpin it.
    func drop(_ line: Line, at slot: Slot) {
        defer { refresh() }
        var next = slot
        for entry in line.entries {
            guard let placed = place(entry, at: next) else { return }
            next = .beside(placed, below: true)
        }
    }

    /// Puts an entry into a slot.
    ///
    /// - Returns: The entry the way it is from then on, or nil if it is gone.
    private func place(_ entry: Entry, at slot: Slot) -> Entry? {
        switch slot {
        case .tabs: return turnIntoTab(entry)
        case .beside(let target, let below) where target.pinId == nil:
            guard let moved = turnIntoTab(entry) else { return nil }
            if let tab = tab(of: moved), let other = self.tab(of: target) { tabManager.move(tab, nextTo: other, below: below) }
            return moved
        case .beside, .inside, .pinned: break
        }
        var pinId = entry.pinId
        let tab = tabManager.refile(tab(of: entry)) { layout in
            var layout = layout
            if pinId == nil, let tabId = entry.tabId {
                layout = layout.pinning(tabId, url: entry.url, title: entry.title, essential: false)
                pinId = layout.pin(of: tabId)?.id
            }
            guard let pinId else { return layout }
            switch slot {
            case .beside(let target, let below):
                return target.pinId.map { layout.placingPin(pinId, at: $0, below: below) } ?? layout
            case .inside(let folderId, let first): return layout.puttingPin(pinId, inside: folderId, first: first)
            case .pinned, .tabs: return layout.puttingPin(pinId, inside: nil)
            }
        }
        return pinId.map { entry.moved(tabId: tab?.tabUUID, pinId: $0) }
    }

    /// Makes a pinned site an ordinary tab again. If it was not open there has to be one first.
    private func turnIntoTab(_ entry: Entry) -> Entry? {
        let open = tab(of: entry) ?? pin(of: entry).flatMap { tabManager.wake($0, select: false) }
        let tab = tabManager.refile(open) { layout in entry.pinId.map(layout.unpinning) ?? layout }
        return tab.map { entry.moved(tabId: $0.tabUUID, pinId: nil) }
    }

    /// Asks what a pinned site is to be called. Without a name it goes by the title of its page.
    func rename(_ entry: Entry) {
        guard let pin = pin(of: entry) else { return }
        let title = tab(of: entry)?.displayTitle ?? pin.title
        askForName(pin.name ?? title, hint: title) { [spaces] name in
            spaces.edit { $0.updatingPin(pin.id) { $0.name = name.isEmpty ? nil : name } }
        }
    }

    private func askForName(_ name: String, hint: String, then use: @escaping (String) -> Void) {
        let question = UIAlertController(title: Words.rename.text, message: nil, preferredStyle: .alert)
        question.addTextField { field in
            field.text = name
            field.placeholder = hint
            field.autocapitalizationType = .sentences
            field.clearButtonMode = .whileEditing
            field.accessibilityLabel = Words.editorName.text
        }
        question.addAction(UIAlertAction(title: Words.cancel.text, style: .cancel))
        let done = UIAlertAction(title: Words.editorDone.text, style: .default) { [weak question] _ in
            use(question?.textFields?.first?.text?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "")
        }
        question.addAction(done)
        question.preferredAction = done
        // All of the old name is selected, so that typing replaces it.
        view?.present(question, animated: true) { [weak question] in question?.textFields?.first?.selectAll(nil) }
    }

    // MARK: - Folders

    /// Adds a folder to a Space, with an entry in it if there is one, and asks for its name.
    func addFolder(to spaceId: String, with entry: Entry? = nil) {
        let folder = PinFolder(Words.folderNew.text, spaceId: spaceId)
        spaces.edit { $0.adding(folder) }
        if let entry { put(entry, inside: folder.id) }
        rename(folder)
    }

    func toggle(_ folder: PinFolder) { spaces.edit { $0.updatingFolder(folder.id) { $0.isOpen.toggle() } } }

    func rename(_ folder: PinFolder) {
        askForName(folder.name, hint: folder.name) { [spaces] name in
            guard !name.isEmpty else { return }
            spaces.edit { $0.updatingFolder(folder.id) { $0.name = name } }
        }
    }

    /// Puts a folder right above or below another one.
    func place(_ folder: PinFolder, at targetId: String, below: Bool) {
        spaces.edit { $0.placingFolder(folder.id, at: targetId, below: below) }
        refresh()
    }

    /// Puts an entry into a folder of its Space, which pins it, or out of the one it is in.
    private func put(_ entry: Entry, inside folderId: String?) {
        _ = place(entry, at: folderId.map { .inside(folderId: $0, first: false) } ?? .pinned)
        refreshSoon()
    }

    func move(_ entry: Entry, to spaceId: String) {
        let tab = tab(of: entry)
        let isOnScreen = tab != nil && tab === tabManager.selectedTab
        tabManager.refile(tab) { layout in
            let moved = entry.pinId.map { layout.filingPin($0, in: spaceId) }
                ?? entry.tabId.map { layout.movingTab($0, to: spaceId) } ?? layout
            // The page stays on screen, so its new Space has to come along.
            return isOnScreen ? entry.tabId.map(moved.visiting) ?? moved : moved
        }
    }

    /// Lets the site of an entry always open in the Space it is in, or wherever it is opened.
    private func keepSite(of entry: Entry, here: Bool) {
        let home = pin(of: entry)?.spaceId ?? entry.tabId.flatMap(spaces.layout.home(of:))
        spaces.edit { $0.openingSite(of: entry.url, in: here ? home : nil) }
        refresh()
    }

    func duplicate(_ entry: Entry) {
        guard let tab = tab(of: entry), let url = tab.url?.displayURL else { return }
        tabManager.selectTab(tabManager.addTab(URLRequest(url: url), afterTab: tab, isPrivate: tab.isPrivate))
        hide()
    }

    /// Shows an entry next to the page on screen.
    func split(_ entry: Entry) {
        let tab = tab(of: entry) ?? pin(of: entry).flatMap { tabManager.wake($0, select: false) }
        if let tab { browser?.splitView.join(tab) }
        hide()
    }

    func endSplit(_ entry: Entry) {
        if let tabId = entry.tabId { browser?.splitView.end(tabId) }
        if entry.isOnScreen { hide() }
    }

    func moveToWindow(_ entry: Entry) {
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        let spaceId = pin(of: entry)?.spaceId ?? entry.tabId.flatMap(spaces.layout.home(of:)) ?? spaces.layout.active.id
        let start = Windows.Start(spaceId: spaceId, url: URL(string: entry.url), isPrivate: isPrivate, tabId: entry.tabId)
        hide { Windows.open(start) }
    }

    func copyLink(_ entry: Entry) { UIPasteboard.general.url = URL(string: entry.url) }

    func share(_ entry: Entry) {
        guard let url = URL(string: entry.url) else { return }
        hide { [self] in
            guard let browser else { return }
            browser.navigationHandler?.showShareSheet(
                shareType: .site(url: url),
                shareMessage: nil,
                sourceView: anchor(in: browser),
                sourceRect: nil,
                toastContainer: browser.contentContainer,
                popoverArrowDirection: .any
            )
        }
    }

    // MARK: - What plays

    /// Follows what plays in a tab.
    func listen(to tab: Tab) {
        let media = TabMedia(tab: tab) { [weak self] in self?.refreshSoon() }
        tab.addContentScriptToCustomWorld(media, name: TabMedia.name())
    }

    func toggleMute(_ entry: Entry) { tab(of: entry)?.media?.toggleMute() }

    func togglePlaying(_ entry: Entry) { tab(of: entry)?.media?.toggle() }

    func skip(in entry: Entry, forward: Bool) { tab(of: entry)?.media?.skip(forward: forward) }

    func stopPlaying(_ entry: Entry) { tab(of: entry)?.media?.stop() }

    // MARK: - Live folders

    /// Asks for what is new in the live folders in view, for as long as they are.
    private func followFeeds() {
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        let folders = isPrivate ? [] : spaces.layout.folders(in: spaces.layout.active.id).filter { $0.feed != nil }
        guard folders.map(\.id) != followed else { return }
        followed = folders.map(\.id)
        following?.cancel()
        forgetFeeds()
        guard !folders.isEmpty else { return }
        following = Task {
            while !Task.isCancelled {
                // What was asked for is of use even if nobody waits for it anymore.
                await Task { await Feeds.shared.look(at: folders) }.value
                try? await Task.sleep(nanoseconds: 5 * 60 * 1_000_000_000)
            }
        }
    }

    /// Forgets what was in live folders that are gone.
    private func forgetFeeds() { Feeds.shared.keepOnly(spaces.layout.folders) }

    /// Asks what a new live folder is for.
    func addLiveFolder(to spaceId: String) {
        guard let space = spaces.layout.space(spaceId) else { return }
        let scheme = SpaceTheme.of(space.field, isDark: isDark).scheme
        let editor = FeedEditor(scheme, find: { await Feeds.shared.find($0) }, onFound: { [spaces] url, issue in
            let folder = PinFolder(issue.title.isEmpty ? siteLabel(url) : issue.title, spaceId: spaceId, feed: Feed(url))
            Feeds.shared.fill(folder.id, with: issue)
            spaces.edit { $0.adding(folder) }
        })
        view?.present(editor, animated: false)
    }

    func open(_ entry: StoryEntry) {
        guard let url = entry.story.address else { return }
        Feeds.shared.open(entry.story.id, in: entry.folderId)
        // Wherever its site belongs, a story stays in the Space of its folder.
        let home = spaces.layout.folder(entry.folderId)?.spaceId ?? spaces.layout.activeId
        tabManager.selectTab(spaces.opening(in: .space(home)) { tabManager.addTab(URLRequest(url: url), isPrivate: false) })
        hide()
    }

    /// Shows a story above the page on screen.
    func peek(at entry: StoryEntry) {
        guard let url = entry.story.address else { return }
        Feeds.shared.open(entry.story.id, in: entry.folderId)
        hide { [self] in
            if let tab = tabManager.selectedTab { browser?.peek(at: url, from: tab) }
        }
    }

    private func refreshFeed(of folder: PinFolder) {
        Task {
            let isRead = await Feeds.shared.refresh(folder)
            say(isRead ? .feedRefreshed : .feedUnreachable)
        }
    }

    /// Says something at the bottom of the sidebar for a moment.
    private func say(_ word: Words) {
        note = word.text
        UIAccessibility.post(notification: .announcement, argument: word.text)
        refreshSoon()
        forgettingNote?.cancel()
        forgettingNote = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            guard !Task.isCancelled else { return }
            self?.note = nil
            self?.refreshSoon()
        }
    }

    // MARK: - Finding things

    private func tab(of entry: Entry) -> Tab? { entry.tabId.flatMap(tabManager.getTabForUUID(uuid:)) }

    private func pin(of entry: Entry) -> Pin? { spaces.layout.pins.first { $0.id == entry.pinId } }

    // MARK: - Spaces

    func showSpace(_ spaceId: String) {
        guard tabManager.selectedTab?.isPrivate == true || spaceId != spaces.layout.active.id else { return }
        tabManager.showSpace(spaceId)
        refreshSoon()
    }

    func showPrivateTabs() {
        guard tabManager.selectedTab?.isPrivate != true else { return }
        let last = tabManager.privateTabs.max { $0.lastExecutedTime < $1.lastExecutedTime }
        tabManager.selectTab(last ?? tabManager.addTab(nil, isPrivate: true))
        refreshSoon()
    }

    func addSpace() {
        let space = spaces.layout.nextSpace()
        spaces.edit { $0.adding(space) }
        tabManager.showSpace(space.id)
        editSpace(space.id)
    }

    /// Opens the editor above the Space it is about.
    func editSpace(_ spaceId: String? = nil) {
        let spaceId = spaceId ?? spaces.layout.active.id
        if tabManager.selectedTab?.isPrivate == true || spaceId != spaces.layout.active.id {
            tabManager.showSpace(spaceId)
        }
        hide { [self] in
            guard let browser, browser.presentedViewController == nil else { return }
            browser.view.endEditing(true)
            browser.present(SpaceEditor(spaces.layout.active, of: spaces, isDark: isDark), animated: false)
        }
    }

    private func removeSpace(_ space: Space) {
        // A tab that came back would bring its cookies back, too.
        remember(nil)
        let windows: WindowManager = AppContainer.shared.resolve()
        tabManager.removeSpace(space.id, others: windows.allWindowTabManagers())
        forgetFeeds()
        refreshSoon()
    }

    private func askToRemove(_ space: Space) {
        let warning = space.ownLogins ? Words.spaceRemoveWarningLogins : .spaceRemoveWarning
        let question = UIAlertController(title: nil, message: warning.text(space.name), preferredStyle: .alert)
        question.addAction(UIAlertAction(title: Words.cancel.text, style: .cancel))
        question.addAction(UIAlertAction(title: Words.spaceRemove.text, style: .destructive) { [weak self] _ in
            self?.removeSpace(space)
        })
        view?.present(question, animated: true)
    }

    // MARK: - Menus

    private typealias Icons = StandardImageIdentifiers.Large

    private func item(
        _ word: Words, _ icon: String, isDangerous: Bool = false, _ action: @escaping (SidebarController) -> Void
    ) -> UIAction {
        item(word, UIImage(named: icon)?.withRenderingMode(.alwaysTemplate), isDangerous: isDangerous, action)
    }

    /// For what Firefox has no icon for.
    private func item(
        _ word: Words, systemIcon: String, _ action: @escaping (SidebarController) -> Void
    ) -> UIAction {
        item(word, UIImage(systemName: systemIcon), isDangerous: false, action)
    }

    private func item(
        _ word: Words, _ image: UIImage?, isDangerous: Bool, _ action: @escaping (SidebarController) -> Void
    ) -> UIAction {
        UIAction(
            title: word.text,
            image: image,
            attributes: isDangerous ? .destructive : []
        ) { [weak self] _ in
            if let self { action(self) }
        }
    }

    func menu(for entry: Entry) -> UIMenu {
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        var pinning: [UIMenuElement] = []
        if entry.isAway {
            pinning.append(item(.pinReturn, Icons.appendUpLeft) { $0.returnToPin(entry) })
            pinning.append(item(.pinHere, Icons.pinFill) { $0.pinHere(entry) })
        }
        if !isPrivate, !entry.isEssential {
            pinning.append(item(.essentialAdd, Icons.pinFill) { $0.pin(entry, essential: true) })
        }
        if !isPrivate, entry.pinId == nil {
            pinning.append(item(.pin, Icons.pin) { $0.pin(entry, essential: false) })
        } else if !isPrivate {
            pinning.append(item(entry.isEssential ? .essentialRemove : .unpin, Icons.pinSlash) { $0.unpin(entry) })
            // Essentials show no name.
            if !entry.isEssential { pinning.append(item(.rename, Icons.edit) { $0.rename(entry) }) }
        }

        var others: [UIMenuElement] = []
        if !isPrivate, !entry.isEssential { others.append(folderMenu(for: entry)) }
        let all = spaces.layout.spaces
        if !isPrivate, all.count > 1 {
            let homeId = pin(of: entry)?.spaceId ?? entry.tabId.flatMap(spaces.layout.home(of:))
            let targets = all.filter { $0.id != homeId }.map { space in
                UIAction(title: space.name, image: space.image(size: 17)) { [weak self] _ in
                    self?.move(entry, to: space.id)
                }
            }
            others.append(UIMenu(title: Words.moveToSpace.text, image: UIImage(systemName: "square.stack"), children: targets))
        }
        switch entry.isSiteAtHome {
        case false?: others.append(item(.siteKeep, systemIcon: "mappin") { $0.keepSite(of: entry, here: true) })
        case true?: others.append(item(.siteRelease, systemIcon: "mappin.slash") { $0.keepSite(of: entry, here: false) })
        case nil: break
        }
        switch entry.split {
        case .open: others.append(item(.split, systemIcon: "rectangle.split.2x1") { $0.split(entry) })
        case .close: others.append(item(.splitEnd, systemIcon: "rectangle.split.2x1") { $0.endSplit(entry) })
        case nil: break
        }
        if Windows.areSupported, entry.tabId != nil {
            others.append(item(.windowMove, systemIcon: "macwindow") { $0.moveToWindow(entry) })
        }
        if entry.hasSound {
            others.append(item(entry.muteWord, systemIcon: entry.isMuted ? "speaker.wave.2" : "speaker.slash") {
                $0.toggleMute(entry)
            })
        }
        if entry.tabId != nil { others.append(item(.duplicate, Icons.tab) { $0.duplicate(entry) }) }
        others.append(item(.copyLink, Icons.link) { $0.copyLink(entry) })
        others.append(item(.share, Icons.shareApple) { $0.share(entry) })

        let closing = entry.tabId == nil ? [] : [item(.close, Icons.cross) { $0.close(entry) }]
        return UIMenu(children: [pinning, others, closing].filter { !$0.isEmpty }.map {
            UIMenu(options: .displayInline, children: $0)
        })
    }

    /// Where an entry can go within its Space.
    private func folderMenu(for entry: Entry) -> UIMenu {
        let layout = spaces.layout
        let spaceId = pin(of: entry)?.spaceId ?? entry.tabId.flatMap(layout.home(of:)) ?? layout.active.id
        let folder = UIImage(named: Icons.folder)?.withRenderingMode(.alwaysTemplate)
        var items: [UIMenuElement] = layout.folders(in: spaceId).filter {
            $0.id != entry.folderId && $0.feed == nil
        }.map { target in
            UIAction(title: target.name, image: folder) { [weak self] _ in self?.put(entry, inside: target.id) }
        }
        items.append(item(.folderNew, systemIcon: "folder.badge.plus") { $0.addFolder(to: spaceId, with: entry) })
        if layout.folder(entry.folderId) != nil {
            items.append(item(.folderLeave, Icons.appendUpLeft) { $0.put(entry, inside: nil) })
        }
        return UIMenu(title: Words.folderMove.text, image: folder, children: items)
    }

    func menu(for folder: PinFolder) -> UIMenu {
        if let feed = folder.feed { return menu(for: folder, feed) }
        return UIMenu(children: [
            item(.rename, Icons.edit) { $0.rename(folder) },
            item(.folderRemove, Icons.delete) { $0.spaces.edit { $0.removingFolder(folder.id) } },
        ])
    }

    private func menu(for folder: PinFolder, _ feed: Feed) -> UIMenu {
        func change(_ title: String, isOn: Bool, _ change: @escaping (inout Feed) -> Void) -> UIAction {
            UIAction(title: title, state: isOn ? .on : .off) { [spaces] _ in
                spaces.edit { layout in
                    layout.updatingFolder(folder.id) { folder in
                        guard var feed = folder.feed else { return }
                        change(&feed)
                        folder.feed = feed
                    }
                }
            }
        }
        let counts = [3, 5, 10, 20].map { count in
            change(Words.feedCount.text(String(count)), isOn: feed.count == count) { $0.count = count }
        }
        return UIMenu(children: [
            item(.feedRefresh, Icons.arrowClockwise) { $0.refreshFeed(of: folder) },
            UIMenu(
                title: Words.feedCount.text(String(feed.count)),
                image: UIImage(systemName: "list.bullet"),
                children: counts
            ),
            change(Words.feedKeepOpened.text, isOn: feed.keepsOpened) { $0.keepsOpened.toggle() },
            item(.rename, Icons.edit) { $0.rename(folder) },
            item(.feedRemove, Icons.delete) { sidebar in
                sidebar.spaces.edit { $0.removingFolder(folder.id) }
                sidebar.forgetFeeds()
            },
        ])
    }

    /// - Parameter isInFront: Whether the Space is in view, and with it whatever is added to it.
    func menu(for space: Space, isInFront: Bool = false) -> UIMenu {
        // Where the Space is may change while the menu waits to be opened.
        UIMenu(children: [UIDeferredMenuElement.uncached { [weak self] show in
            show(self?.items(for: space.id, isInFront: isInFront) ?? [])
        }])
    }

    private func items(for spaceId: String, isInFront: Bool) -> [UIMenuElement] {
        let all = spaces.layout.spaces
        guard let index = all.firstIndex(where: { $0.id == spaceId }) else { return [] }
        let space = all[index]
        var items: [UIMenuElement] = [item(.spaceEdit, Icons.edit) { $0.editSpace(spaceId) }]
        if isInFront {
            items.append(item(.folderNew, systemIcon: "folder.badge.plus") { $0.addFolder(to: spaceId) })
            items.append(item(.feedAdd, Icons.newsfeed) { $0.addLiveFolder(to: spaceId) })
        }
        if Windows.areSupported {
            items.append(item(.windowNew, systemIcon: "macwindow.badge.plus") { sidebar in
                sidebar.hide { Windows.open(Windows.Start(spaceId: spaceId)) }
            })
        }
        if index > 0 {
            items.append(item(.spaceMoveBack, Icons.chevronLeft) { $0.spaces.edit { $0.movingSpace(spaceId, by: -1) } })
        }
        if index < all.count - 1 {
            items.append(item(.spaceMoveOn, Icons.chevronRight) { $0.spaces.edit { $0.movingSpace(spaceId, by: 1) } })
        }
        if all.count > 1 {
            items.append(item(.spaceRemove, Icons.delete, isDangerous: true) { $0.askToRemove(space) })
        }
        return items
    }

    func placesMenu() -> UIMenu {
        func place(_ word: Words, _ icon: String, _ visit: @escaping (BrowserViewController) -> Void) -> UIAction {
            item(word, icon) { sidebar in
                sidebar.hide { [weak sidebar] in
                    if let browser = sidebar?.browser { visit(browser) }
                }
            }
        }
        return UIMenu(children: [
            place(.bookmarks, Icons.bookmark) { $0.showLibrary(panel: .bookmarks) },
            place(.history, Icons.history) { $0.showLibrary(panel: .history) },
            place(.downloads, Icons.download) { $0.showLibrary(panel: .downloads) },
            place(.passwords, Icons.login) { $0.navigationHandler?.show(settings: .password, onDismiss: nil) },
            place(.syncedTabs, Icons.syncTabs) { $0.navigationHandler?.showTabTray(selectedPanel: .syncedTabs) },
            place(.settings, Icons.settings) { $0.navigationHandler?.show(settings: .general, onDismiss: nil) },
        ])
    }
}

extension Tab {
    /// The address of the page, as people would write it.
    var address: String? { url.map { ($0.displayURL ?? $0).absoluteString } }
}
