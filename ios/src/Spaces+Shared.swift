// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

extension Spaces {
    /// The Spaces of the app, in all of its windows.
    static let shared: Spaces = {
        let folder = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return Spaces(file: folder.appendingPathComponent("hinagi/spaces.json"), report: { message in
            DefaultLogger.shared.log(message, level: .warning, category: .storage)
        })
    }()

    /// Lets the app take on the colours of the Space in front, and saves everything before the app may go away.
    func accompany(_ themeManager: ThemeManager) {
        observe { old, new in
            if old.active.field != new.active.field { themeManager.applyThemeUpdatesToWindows() }
        }
        NotificationCenter.default.addObserver(
            forName: UIApplication.willResignActiveNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            MainActor.assumeIsolated { self?.flush() }
        }
    }
}
