// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import WebKit

/// What can be done with tabs now that they have a place.
extension TabManager {
    /// The Spaces, as the window of these tabs shows them.
    var spaces: Spaces { (self as? TabManagerImplementation)?.tabSpaces.spaces ?? .of(windowUUID) }

    /// The tab that shows nothing but the Space in front, or nothing at all in private browsing.
    func blankTab(isPrivate: Bool) -> Tab? {
        let tabs = isPrivate ? privateTabs : TabSpaces(spaces: spaces).inFront(normalTabs)
        return tabs.last { $0.isFxHomeTab }
    }

    /// What a swipe along the address bar goes through: the tabs in the order of the sidebar, no further than the Space
    /// goes, and the empty page after the last one.
    var tabsToSwipe: [Tab] {
        let isPrivate = selectedTab?.isPrivate == true
        let tabs = isPrivate ? privateTabs : normalTabs
        let ids = tabs.map(\.tabUUID)
        let byId = Dictionary(zip(ids, tabs), uniquingKeysWith: { first, _ in first })
        // Two pages that share the screen count as one stop.
        let partner = selectedTab.flatMap { TabSpaces(spaces: spaces).partner(of: $0, among: tabs) }
        let shown = (isPrivate ? ids.reversed() : spaces.layout.inOrder(ids))
            .compactMap { byId[$0] }
            .filter { !$0.isFxHomeTab && $0 !== partner }
        let blank = selectedTab?.isFxHomeTab == true ? selectedTab : blankTab(isPrivate: isPrivate)
        return shown + [blank].compactMap { $0 }
    }

    // MARK: - Spaces

    /// Brings a Space to the front, with the tab that was last looked at there.
    func showSpace(_ spaceId: String) {
        guard spaces.layout.space(spaceId) != nil else { return }
        spaces.edit { $0.activating(spaceId) }
        let layout = spaces.layout
        let last = normalTabs.first { $0.tabUUID == layout.recent[spaceId] }
        let newestId = layout.inOrder(normalTabs.map(\.tabUUID)).first
        selectTab(last ?? normalTabs.first { $0.tabUUID == newestId } ?? addTab())
    }

    /// Closes every tab of a Space that shows a page and is not pinned.
    func closeTabs(in spaceId: String) {
        let layout = spaces.layout
        let tabs = normalTabs.filter {
            !$0.isFxHomeTab && layout.homes[$0.tabUUID] == spaceId && layout.pin(of: $0.tabUUID) == nil
        }
        // What comes after the page on screen is the empty Space, not some other page.
        if let selectedTab, tabs.contains(where: { $0 === selectedTab }) {
            selectTab(blankTab(isPrivate: false) ?? addTab())
        }
        tabs.forEach { removeTab($0.tabUUID) }
    }

    /// Deletes a Space and closes everything in it, here and in `others`, which are the tabs of the other windows.
    func removeSpace(_ spaceId: String, others: [TabManager] = []) {
        let before = spaces.layout
        guard let space = before.space(spaceId), before.spaces.count > 1 else { return }
        let windows = [self] + others.filter { $0 !== self }
        let inside = windows.map { window in
            (window, window.spaces.layout.activeId == spaceId,
             window.normalTabs.filter { before.home(of: $0.tabUUID) == spaceId })
        }
        spaces.edit { $0.removingSpace(spaceId) }
        for (window, wasInFront, tabs) in inside {
            if wasInFront, window.selectedTab?.isPrivate != true { window.showSpace(window.spaces.layout.activeId) }
            tabs.forEach { window.removeTab($0.tabUUID) }
        }
        // Its own jar may have something in it even if it was given up since.
        if let jar = UUID(uuidString: space.id) { TabSpaces.empty(jar) }
    }

    // MARK: - Tabs

    /// Opens a pinned site that is not open.
    @discardableResult
    func wake(_ pin: Pin, select: Bool) -> Tab? {
        guard let url = URL(string: pin.url) else { return nil }
        let tab = spaces.opening(in: .pin(pin.id)) { addTab(URLRequest(url: url), zombie: !select) }
        if select { selectTab(tab) }
        return tab
    }

    /// Changes where things belong. If that gives `tab` other cookies, its page is loaded anew in another tab.
    ///
    /// - Returns: The tab that shows the page now.
    @discardableResult
    func refile(_ tab: Tab?, _ change: (Layout) -> Layout) -> Tab? {
        func jar(_ tab: Tab) -> UUID? { spaces.layout.space(spaces.layout.home(of: tab.tabUUID))?.jar }
        let old = tab.map(jar)
        spaces.edit(change)
        guard let tab, !tab.isPrivate, jar(tab) != old, let url = tab.url?.displayURL else { return tab }

        let layout = spaces.layout
        let isOnScreen = tab === selectedTab
        let destination = layout.pin(of: tab.tabUUID).map { Destination.pin($0.id) }
            ?? .space(layout.home(of: tab.tabUUID) ?? layout.activeId)
        let fresh = spaces.opening(in: destination) { addTab(URLRequest(url: url), zombie: !isOnScreen) }
        fresh.lastTitle = tab.displayTitle
        if isOnScreen { selectTab(fresh) }
        removeTab(tab.tabUUID)
        return fresh
    }

    /// Puts a tab right above or below another one in the sidebar.
    func move(_ tab: Tab, nextTo other: Tab, below: Bool) {
        let tabs = tab.isPrivate ? privateTabs : normalTabs
        let others = tabs.filter { $0 !== tab }
        guard let from = tabs.firstIndex(where: { $0 === tab }),
              let target = others.firstIndex(where: { $0 === other })
        else { return }
        // The sidebar runs from new to old, the tabs behind it from old to new.
        reorderTabs(isPrivate: tab.isPrivate, fromIndex: from, toIndex: below ? target : target + 1)
    }
}
