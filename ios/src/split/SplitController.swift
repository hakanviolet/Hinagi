// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit
import WebKit

/// Shows a second page next to the one of the selected tab, if that belongs to another tab.
@MainActor
final class SplitController {
    private weak var browser: BrowserViewController?
    private let tabManager: TabManager
    private let spaces: Spaces
    private let layer = SplitLayer()
    /// How the room is divided as long as a finger is moving the handle.
    private var dragged: Split?
    private var observations: [NSKeyValueObservation] = []
    private weak var observed: WKWebView?

    init(browser: BrowserViewController) {
        self.browser = browser
        tabManager = browser.tabManager
        spaces = browser.tabManager.spaces
        layer.onResize = { [weak self] share, isDone in self?.resize(to: share, isDone: isDone) }
        layer.onMenu = { [weak self] handle in self?.showMenu(from: handle) }
        spaces.observe { [weak self] old, new in
            if old.splits != new.splits { self?.update() }
        }
    }

    /// The selected tab, the one that is on screen with it, and how they share the room.
    private var pair: (split: Split, tab: Tab, side: Tab)? {
        guard let tab = tabManager.selectedTab, !tab.isFxHomeTab,
              let split = spaces.layout.split(of: tab.tabUUID),
              let side = tabManager.getTabForUUID(uuid: split.partner(of: tab.tabUUID)),
              side.isPrivate == tab.isPrivate, !side.isFxHomeTab
        else { return nil }
        return (dragged ?? split, tab, side)
    }

    /// Whether a tab is on screen without being the selected one.
    func isBeside(_ tab: Tab) -> Bool { pair?.side === tab }

    // MARK: - Changing it

    /// Shows a tab next to the selected one.
    func join(_ tab: Tab) {
        guard let selected = tabManager.selectedTab, !selected.isFxHomeTab, selected !== tab else { return }
        spaces.edit { $0.joining(selected.tabUUID, tab.tabUUID) }
    }

    /// Opens a link next to the page it is on.
    func open(_ url: URL, from parent: Tab) {
        join(tabManager.addTab(URLRequest(url: url), afterTab: parent, zombie: true, isPrivate: parent.isPrivate))
    }

    func end(_ tabId: String) { spaces.edit { $0.endingSplit(of: tabId) } }

    private func resize(to share: CGFloat, isDone: Bool) {
        guard let pair else { return dragged = nil }
        let split = Split(pair.split.first, pair.split.second, share: share)
        dragged = isDone ? nil : split
        guard isDone else { return update() }
        spaces.edit { $0.resizingSplit(of: split.first, to: split.share) }
        update()
    }

    private func showMenu(from handle: UIView) {
        guard let browser, browser.presentedViewController == nil, let tabId = pair?.tab.tabUUID else { return }
        let menu = UIAlertController(title: nil, message: nil, preferredStyle: .actionSheet)
        menu.addAction(UIAlertAction(title: Words.splitSwap.text, style: .default) { [weak self] _ in
            self?.spaces.edit { $0.swappingSplit(of: tabId) }
        })
        menu.addAction(UIAlertAction(title: Words.splitEnd.text, style: .default) { [weak self] _ in self?.end(tabId) })
        menu.addAction(UIAlertAction(title: Words.cancel.text, style: .cancel))
        menu.popoverPresentationController?.sourceView = handle
        menu.popoverPresentationController?.sourceRect = handle.bounds
        browser.present(menu, animated: true)
    }

    // MARK: - Showing it

    /// Brings what is on screen in line with the selected tab and its partner.
    func update() {
        guard let browser else { return }
        let panes = (browser.contentContainer.contentController as? WebviewViewController)?.panes
        panes?.onReach = { [weak self] in self?.reach() }
        defer { browser.shapePage() }
        guard let panes, let (split, tab, side) = pair, let page = tab.webView, panes.front === page else {
            panes?.putAside(nil, isFrontFirst: true, share: 0.5)
            layer.isHidden = true
            observe(nil)
            return
        }
        (tabManager as? PageTabManager)?.load(side)
        guard let sidePage = side.webView else { return }
        sidePage.accessibilityElementsHidden = false
        panes.putAside(sidePage, isFrontFirst: split.first == tab.tabUUID, share: split.share)
        if layer.superview == nil {
            layer.translatesAutoresizingMaskIntoConstraints = false
            browser.view.insertSubview(layer, aboveSubview: browser.contentContainer)
            NSLayoutConstraint.activate([
                layer.topAnchor.constraint(equalTo: browser.contentContainer.topAnchor),
                layer.leadingAnchor.constraint(equalTo: browser.contentContainer.leadingAnchor),
                layer.trailingAnchor.constraint(equalTo: browser.contentContainer.trailingAnchor),
                layer.bottomAnchor.constraint(equalTo: browser.contentContainer.bottomAnchor),
            ])
        }
        layer.isHidden = false
        observe(sidePage)
        layer.show(
            PageState(side),
            isFrontFirst: split.first == tab.tabUUID,
            share: split.share,
            scheme: SpaceTheme.current(browser.currentTheme().type, of: spaces).scheme
        )
    }

    /// Where the pages are in a view of this size, if there are two of them.
    func areas(in bounds: CGRect) -> [CGRect]? {
        guard !layer.isHidden, layer.superview != nil, let split = pair?.split else { return nil }
        let layout = PaneLayout(
            in: bounds, share: split.share, isMirrored: layer.effectiveUserInterfaceLayoutDirection == .rightToLeft
        )
        return [layout.first, layout.second]
    }

    /// The other page is used now, so its tab becomes the selected one.
    private func reach() {
        guard let side = pair?.side else { return }
        tabManager.selectTab(side)
    }

    /// Follows the other page to where it goes, and learns whether it is safe once it has loaded.
    private func observe(_ page: WKWebView?) {
        guard page !== observed else { return }
        observed = page
        guard let page else { return observations = [] }
        observations = [
            page.observe(\.url) { [weak self] _, _ in ensureMainThread { self?.update() } },
            page.observe(\.isLoading) { [weak self] _, _ in ensureMainThread { self?.update() } },
            page.observe(\.hasOnlySecureContent) { [weak self] _, _ in ensureMainThread { self?.update() } },
        ]
    }
}
