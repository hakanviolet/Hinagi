// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import WebEngine
import WebKit

/// Teaches the tab manager about Spaces, wherever a tab comes from or goes to. Private tabs belong to no Space.
@MainActor
struct TabSpaces {
    let spaces: Spaces

    /// Files a tab next to its parent, or else in the Space in front. Tabs that have a place keep it.
    func adopt(_ tab: Tab, parent: Tab? = nil) {
        guard !tab.isPrivate else { return }
        spaces.edit { $0.adopting(tab.tabUUID, parentId: parent?.tabUUID) }
    }

    /// Brings the Space of a tab that is on screen now to the front.
    func visit(_ tab: Tab) {
        guard !tab.isPrivate else { return }
        spaces.edit { $0.visiting(tab.tabUUID) }
    }

    /// Forgets where tabs were that are gone for good.
    func prune(openTabs: Set<String>) {
        spaces.edit { $0.pruned(openTabs: openTabs) }
    }

    /// Those of `tabs` that can be seen in the Space in front.
    func inFront(_ tabs: [Tab]) -> [Tab] {
        tabs.filter { isVisible($0, in: spaces.layout.active.id) }
    }

    /// Whether `other` may take over when `tab` closes, without a jump to another Space.
    func canFollow(_ other: Tab, after tab: Tab) -> Bool {
        guard !tab.isPrivate else { return true }
        return isVisible(other, in: spaces.layout.home(of: tab.tabUUID) ?? spaces.layout.active.id)
    }

    /// Lets a page use the cookies of its Space, if that has its own.
    func fill(_ configuration: WKWebViewConfiguration, for tab: Tab) {
        guard !tab.isPrivate,
              let jar = spaces.layout.space(spaces.layout.home(of: tab.tabUUID))?.jar,
              #available(iOS 17.0, *)
        else { return }
        let store = WKWebsiteDataStore(forIdentifier: jar)
        // A proxy goes for every Space.
        if DefaultWKEngineConfigurationProvider.isProxyEnabled || !store.proxyConfigurations.isEmpty {
            store.proxyConfigurations = WKWebsiteDataStore.default().proxyConfigurations
        }
        configuration.websiteDataStore = store
    }

    /// A tab that was never filed counts as one of the Space in front.
    private func isVisible(_ tab: Tab, in spaceId: String) -> Bool {
        let layout = spaces.layout
        if layout.isIn(spaceId, tab.tabUUID) { return true }
        return layout.home(of: tab.tabUUID) == nil && spaceId == layout.active.id
    }
}

extension TabManager {
    /// Brings a Space to the front, with the tab that was last looked at there.
    func showSpace(_ spaceId: String, of spaces: Spaces = .shared) {
        guard spaces.layout.space(spaceId) != nil else { return }
        spaces.edit { $0.activating(spaceId) }
        let layout = spaces.layout
        let last = normalTabs.first { $0.tabUUID == layout.recent[spaceId] }
        let newestId = layout.inOrder(normalTabs.map(\.tabUUID)).first
        selectTab(last ?? normalTabs.first { $0.tabUUID == newestId } ?? addTab())
    }
}
