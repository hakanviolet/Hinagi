// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// The scripts that tell what plays in a page. WebKit itself does not say.
public enum MediaScripts {
    /// Runs in a world of its own.
    public static let watch = source("media")
    /// Runs in the world of the page, before anything of the page does.
    public static let hooks = source("media-hooks")

    private static func source(_ name: String) -> String {
        guard let url = Bundle.module.url(forResource: name, withExtension: "js") else { return "" }
        return (try? String(contentsOf: url, encoding: .utf8)) ?? ""
    }
}
