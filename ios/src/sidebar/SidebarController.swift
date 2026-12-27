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

    /// Whether the sidebar is next to the page rather than above it.
    private(set) var isDocked = false

    var isShown: Bool { view != nil }

    init(browser: BrowserViewController) {
        self.browser = browser
        tabManager = browser.tabManager
        spaces = browser.tabManager.spaces
        tabManager.addDelegate(self)
        spaces.observe { [weak self] _, _ in self?.refreshSoon() }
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
        sidebar.slideOut { sidebar.dismiss(animated: false, completion: completion) }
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
        view.show(model(), page: page(), isDark: isDark, canUndo: closed != nil)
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
                return OpenTab(id: tab.tabUUID, title: tab.displayTitle, url: url, isAsleep: tab.webView == nil)
            }
        }
        let selected = tabManager.selectedTab
        return SidebarModel(
            layout: spaces.layout,
            tabs: open(tabManager.normalTabs),
            privateTabs: open(tabManager.privateTabs),
            selectedId: selected?.isFxHomeTab == true ? nil : selected?.tabUUID,
            isPrivate: selected?.isPrivate == true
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

    func undoClose() {
        guard let closed else { return }
        remember(nil)
        let open = { [tabManager] in
            tabManager.addTab(URLRequest(url: closed.url), zombie: !closed.wasOnScreen, isPrivate: closed.isPrivate)
        }
        let tab = closed.destination.map { spaces.opening(in: $0, open) } ?? open()
        tab.lastTitle = closed.title
        if closed.wasOnScreen { tabManager.selectTab(tab) }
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
        spaces.edit { $0.updatingPin(pinId) { ($0.url, $0.title) = (entry.url, entry.title) } }
    }

    /// Puts an entry somewhere else in its Space, which may pin or unpin it.
    func drop(_ entry: Entry, at slot: Slot) {
        defer { refresh() }
        let (target, below) = switch slot {
        case .beside(let target, let below): (Optional(target), below)
        case .pinned, .tabs: (Entry?.none, false)
        }
        if slot == .pinned || target?.pinId != nil {
            tabManager.refile(tab(of: entry)) { layout in
                var layout = layout
                if entry.pinId == nil, let tabId = entry.tabId {
                    layout = layout.pinning(tabId, url: entry.url, title: entry.title, essential: false)
                }
                guard let pinId = entry.pinId ?? entry.tabId.flatMap({ layout.pin(of: $0)?.id }),
                      let targetId = target?.pinId
                else { return layout }
                return layout.placingPin(pinId, at: targetId, below: below)
            }
        } else {
            // A pinned site turns into a tab again. If it was not open there has to be one first.
            let open = tab(of: entry) ?? pin(of: entry).flatMap { tabManager.wake($0, select: false) }
            let tab = tabManager.refile(open) { layout in entry.pinId.map(layout.unpinning) ?? layout }
            if let tab, let other = target.flatMap(self.tab(of:)) { tabManager.move(tab, nextTo: other, below: below) }
        }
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
        hide()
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
        }

        var others: [UIMenuElement] = []
        let all = spaces.layout.spaces
        if !isPrivate, all.count > 1 {
            let homeId = pin(of: entry)?.spaceId ?? entry.tabId.flatMap(spaces.layout.home(of:))
            let targets = all.filter { $0.id != homeId }.map { space in
                UIAction(title: space.name, image: space.image(size: 17)) { [weak self] _ in
                    self?.move(entry, to: space.id)
                }
            }
            others.append(UIMenu(title: Words.moveToSpace.text, image: UIImage(named: Icons.folder), children: targets))
        }
        switch entry.split {
        case .open: others.append(item(.split, systemIcon: "rectangle.split.2x1") { $0.split(entry) })
        case .close: others.append(item(.splitEnd, systemIcon: "rectangle.split.2x1") { $0.endSplit(entry) })
        case nil: break
        }
        if Windows.areSupported, entry.tabId != nil {
            others.append(item(.windowMove, systemIcon: "macwindow") { $0.moveToWindow(entry) })
        }
        if entry.tabId != nil { others.append(item(.duplicate, Icons.tab) { $0.duplicate(entry) }) }
        others.append(item(.copyLink, Icons.link) { $0.copyLink(entry) })
        others.append(item(.share, Icons.shareApple) { $0.share(entry) })

        let closing = entry.tabId == nil ? [] : [item(.close, Icons.cross) { $0.close(entry) }]
        return UIMenu(children: [pinning, others, closing].filter { !$0.isEmpty }.map {
            UIMenu(options: .displayInline, children: $0)
        })
    }

    func menu(for space: Space) -> UIMenu {
        // Where the Space is may change while the menu waits to be opened.
        UIMenu(children: [UIDeferredMenuElement.uncached { [weak self] show in
            show(self?.items(for: space.id) ?? [])
        }])
    }

    private func items(for spaceId: String) -> [UIMenuElement] {
        let all = spaces.layout.spaces
        guard let index = all.firstIndex(where: { $0.id == spaceId }) else { return [] }
        let space = all[index]
        var items: [UIMenuElement] = [item(.spaceEdit, Icons.edit) { $0.editSpace(spaceId) }]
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
