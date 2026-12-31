// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

extension Spaces {
    /// The Spaces of the app, as the window used last shows them.
    static let shared: Spaces = {
        let folder = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return Spaces(file: folder.appendingPathComponent("hinagi/spaces.json"), report: { message in
            DefaultLogger.shared.log(message, level: .warning, category: .storage)
        })
    }()

    /// The Spaces as they are shown in a window.
    static func of(_ window: WindowUUID) -> Spaces { shared.window(window.uuidString) }

    /// Whether the app is about to take on colours that have just changed.
    private static var isRepainting = false

    /// Lets the app take on the colours of the Space in front.
    func paint(with themeManager: ThemeManager) {
        observe { old, new in
            guard old.active.field != new.active.field, !Self.isRepainting else { return }
            guard old.active.id == new.active.id else { return themeManager.applyThemeUpdatesToWindows() }
            // While colours are being picked they change all the time, which is too often for the whole app.
            Self.isRepainting = true
            Task {
                try? await Task.sleep(nanoseconds: 100_000_000)
                Self.isRepainting = false
                themeManager.applyThemeUpdatesToWindows()
            }
        }
    }

    /// Saves everything before the app may go away.
    func saveInTime() {
        NotificationCenter.default.addObserver(
            forName: UIApplication.willResignActiveNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            MainActor.assumeIsolated {
                self?.flush()
                Feeds.shared.flush()
            }
        }
    }
}
