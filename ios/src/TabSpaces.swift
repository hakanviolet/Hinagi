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

    /// Files a tab where it was meant to go, next to its parent, where the site of `url` always opens, or else in the
    /// Space in front. Tabs that have a place keep it.
    func adopt(_ tab: Tab, parent: Tab? = nil, for url: URL? = nil) {
        guard !tab.isPrivate else { return }
        // Links on a page stay in its Space, or a login that leads through other sites would get lost.
        let site = parent == nil ? url.flatMap { spaces.layout.space(for: $0.absoluteString) } : nil
        let destination = spaces.destination ?? site.map { .space($0.id) }
        spaces.edit { $0.adopting(tab.tabUUID, parentId: parent?.tabUUID, in: destination) }
    }

    /// Whether `url` must not be shown in a tab, because its site always opens in another Space.
    func leadsAway(_ url: URL, from tab: Tab) -> Bool {
        !tab.isPrivate && spaces.layout.leadsAway(url.absoluteString, from: tab.tabUUID)
    }

    /// Brings the Space of a tab that is on screen now to the front.
    func visit(_ tab: Tab) {
        guard !tab.isPrivate else { return }
        spaces.edit { $0.visiting(tab.tabUUID) }
    }

    /// Forgets where tabs were that are gone for good.
    func prune(openTabs: Set<String>) {
        spaces.prune(openTabs: openTabs)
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

    /// The tab that is on screen together with `tab`. When one of them closes the other one stays.
    func partner(of tab: Tab, among tabs: [Tab]) -> Tab? {
        guard let id = spaces.layout.split(of: tab.tabUUID)?.partner(of: tab.tabUUID) else { return nil }
        return tabs.first { $0.tabUUID == id && $0.isPrivate == tab.isPrivate }
    }

    /// Lets a page use the cookies of its Space, if that has its own.
    func fill(_ configuration: WKWebViewConfiguration, for tab: Tab) {
        fill(configuration, for: tab, in: spaces.layout)
    }

    /// The same for a page that is not a tab yet, but would become one next to `parent`.
    func fill(_ configuration: WKWebViewConfiguration, for page: Tab, nextTo parent: Tab) {
        let layout = spaces.layout.adopting(page.tabUUID, parentId: parent.tabUUID, in: nil)
        fill(configuration, for: page, in: layout)
    }

    private func fill(_ configuration: WKWebViewConfiguration, for tab: Tab, in layout: Layout) {
        guard !tab.isPrivate,
              let jar = layout.space(layout.home(of: tab.tabUUID))?.jar,
              #available(iOS 17.0, *)
        else { return }
        let store = WKWebsiteDataStore(forIdentifier: jar)
        // A proxy goes for every Space.
        if DefaultWKEngineConfigurationProvider.isProxyEnabled || !store.proxyConfigurations.isEmpty {
            store.proxyConfigurations = WKWebsiteDataStore.default().proxyConfigurations
        }
        configuration.websiteDataStore = store
    }

    /// Throws away the cookies and the data of all sites in a jar that nobody uses anymore.
    static func empty(_ jar: UUID) {
        guard #available(iOS 17.0, *) else { return }
        Task {
            // The pages are closed in a moment, and until then they could still fill it.
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            await WKWebsiteDataStore(forIdentifier: jar)
                .removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince: .distantPast)
        }
    }

    /// A tab that was never filed counts as one of the Space in front.
    private func isVisible(_ tab: Tab, in spaceId: String) -> Bool {
        let layout = spaces.layout
        if layout.isIn(spaceId, tab.tabUUID) { return true }
        return layout.home(of: tab.tabUUID) == nil && spaceId == layout.active.id
    }
}
