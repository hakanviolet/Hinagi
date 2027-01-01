// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

/// Opens windows, where there can be more than one.
@MainActor
enum Windows {
    /// What a new window starts with.
    struct Start {
        /// The Space in front.
        var spaceId: String?
        /// The page to open, if any.
        var url: URL?
        var isPrivate = false
        /// The tab that moves there. It is closed where it was.
        var tabId: String?

        fileprivate init?(_ activity: NSUserActivity) {
            guard activity.activityType == Windows.activity, let info = activity.userInfo else { return nil }
            spaceId = info["space"] as? String
            url = (info["url"] as? String).flatMap(URL.init(string:))
            isPrivate = info["private"] as? Bool ?? false
            tabId = info["tab"] as? String
        }

        init(spaceId: String?, url: URL? = nil, isPrivate: Bool = false, tabId: String? = nil) {
            (self.spaceId, self.url, self.isPrivate, self.tabId) = (spaceId, url, isPrivate, tabId)
        }

        fileprivate var activity: NSUserActivity {
            let activity = NSUserActivity(activityType: Windows.activity)
            var info: [String: Any] = ["private": isPrivate]
            info["space"] = spaceId
            info["url"] = url?.absoluteString
            info["tab"] = tabId
            activity.userInfo = info
            return activity
        }
    }

    private nonisolated static let activity = "app.hinagi.window"

    static var areSupported: Bool { UIApplication.shared.supportsMultipleScenes }

    static func open(_ start: Start) {
        UIApplication.shared.requestSceneSessionActivation(nil, userActivity: start.activity, options: nil)
    }

    /// Does in a new window what it was opened for, as soon as its tabs are there.
    static func begin(_ activities: Set<NSUserActivity>, in window: WindowUUID) {
        guard let start = activities.lazy.compactMap(Start.init).first else { return }
        AppEventQueue.wait(for: .tabRestoration(window)) {
            // Without tabs to bring back that is the case before the window is known to the others.
            DispatchQueue.main.async { begin(start, in: window) }
        }
    }

    private static func begin(_ start: Start, in window: WindowUUID) {
        let windows: WindowManager = AppContainer.shared.resolve()
        guard let tabs = windows.windows[window]?.tabManager else { return }
        if let spaceId = start.spaceId, !start.isPrivate { tabs.showSpace(spaceId) }
        guard let url = start.url else { return }
        let origin = start.tabId.flatMap { windows.windowUUID(forTab: $0) }.flatMap { windows.windows[$0]?.tabManager }
        let open = { tabs.addTab(URLRequest(url: url), isPrivate: start.isPrivate) }
        let layout = tabs.spaces.layout
        // Wherever its site belongs, the page stays in the Space it is in.
        let destination = start.tabId.flatMap(layout.pin(of:)).map { .pin($0.id) } ?? Destination.space(layout.activeId)
        tabs.selectTab(tabs.spaces.opening(in: destination, open))
        if let tabId = start.tabId, origin !== tabs { origin?.removeTab(tabId) }
    }

    /// Brings the window to the front that has a tab, if that is another one than `window`.
    static func reveal(_ tabId: String, from window: WindowUUID) -> Bool {
        let windows: WindowManager = AppContainer.shared.resolve()
        guard areSupported,
              let owner = windows.windowUUID(forTab: tabId), owner != window,
              let info = windows.windows[owner],
              let tabs = info.tabManager, let tab = tabs.getTabForUUID(uuid: tabId),
              let session = info.sceneCoordinator?.window?.windowScene?.session
        else { return false }
        tabs.selectTab(tab)
        UIApplication.shared.requestSceneSessionActivation(session, userActivity: nil, options: nil)
        return true
    }
}
