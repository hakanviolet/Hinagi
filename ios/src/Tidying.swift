// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import Shared
import UIKit
import WebKit

/// Puts tabs into the archive that nobody has looked at for as long as was asked for.
@MainActor
enum Tidying {
    private static let pause: TimeInterval = 60 * 60

    /// Looks for such tabs whenever the app comes back, and every now and then as long as it is open.
    static func begin() {
        NotificationCenter.default.addObserver(
            forName: UIApplication.willEnterForegroundNotification,
            object: nil,
            queue: .main
        ) { _ in
            MainActor.assumeIsolated { tidySoon() }
        }
        Timer.scheduledTimer(withTimeInterval: pause, repeats: true) { _ in
            MainActor.assumeIsolated { tidySoon() }
        }
    }

    private static func tidySoon() { Task { await tidy() } }

    /// Goes through the tabs of all windows.
    static func tidy() async {
        let windows: WindowManager = AppContainer.shared.resolve()
        for tabs in windows.allWindowTabManagers() { await tabs.tidy() }
    }
}

extension TabManager {
    /// The selected tab, and the one that shares the screen with it.
    private var tabsOnScreen: [Tab] {
        guard let selectedTab else { return [] }
        let partner = spaces.layout.split(of: selectedTab.tabUUID)?.partner(of: selectedTab.tabUUID)
        return [selectedTab] + tabs.filter { $0.tabUUID == partner }
    }

    /// Puts the tabs of this window into the archive that nobody has looked at for too long, except for private ones.
    func tidy(now: Date = Date()) async {
        guard !isRestoringTabs else { return }
        let moment = now.toTimestamp()
        // What is on screen all day was not only seen when it was selected.
        tabsOnScreen.forEach { $0.lastExecutedTime = max($0.lastExecutedTime, moment) }
        guard spaces.layout.archiveAfter > 0 else { return }

        var needed: Set<String> = []
        for tab in normalTabs where tab.webView != nil {
            if await tab.isPlaying { needed.insert(tab.tabUUID) }
        }
        // Another tab may have been selected in the meantime.
        needed.formUnion(tabsOnScreen.map(\.tabUUID))
        let tabs = normalTabs
        let forgotten = spaces.layout.forgotten(tabs.map { tab in
            IdleTab(
                tab.tabUUID,
                seenAt: Int64(clamping: max(tab.lastExecutedTime, tab.firstCreatedTime)),
                // Only the address of a site leads back to the page.
                isNeeded: needed.contains(tab.tabUUID) || tab.address.flatMap(siteOf) == nil
            )
        }, now: Int64(clamping: moment))
        guard !forgotten.isEmpty else { return }

        let old = tabs.filter { forgotten.contains($0.tabUUID) }
        spaces.edit { layout in
            layout.puttingAway(old.compactMap { tab in
                tab.address.map { address in
                    ArchivedTab(
                        url: address,
                        title: tab.displayTitle,
                        spaceId: layout.home(of: tab.tabUUID) ?? layout.active.id,
                        seenAt: Int64(clamping: max(tab.lastExecutedTime, tab.firstCreatedTime))
                    )
                }
            })
        }
        old.forEach { removeTab($0.tabUUID) }
    }

    /// Opens a page from the archive again, in the Space it was in.
    func reopen(_ archived: ArchivedTab) {
        guard let url = URL(string: archived.url) else { return }
        spaces.edit { $0.takingOut(archived.id) }
        let tab = spaces.opening(in: .space(archived.spaceId)) { addTab(URLRequest(url: url)) }
        tab.lastTitle = archived.title
        selectTab(tab)
    }
}

extension Tab {
    /// Whether the page plays something, or listens or watches as in a call.
    fileprivate var isPlaying: Bool {
        get async {
            guard let webView else { return false }
            if webView.cameraCaptureState != .none || webView.microphoneCaptureState != .none { return true }
            return await withCheckedContinuation { answer in
                webView.requestMediaPlaybackState { answer.resume(returning: $0 == .playing) }
            }
        }
    }
}
