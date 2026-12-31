// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import Foundation
import HinagiKit
import Shared

extension Feeds {
    /// What is in the live folders of all windows.
    static let shared: Feeds = {
        let folder = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return Feeds(file: folder.appendingPathComponent("hinagi/feeds.json"), fetch: get, report: { message in
            DefaultLogger.shared.log(message, level: .warning, category: .storage)
        })
    }()

    /// No feed worth reading is larger, and it all has to be kept in memory.
    private nonisolated static let most = 4 << 20

    /// Gets a page without telling the site who asks for it.
    @Sendable
    private nonisolated static func get(_ url: URL) async throws -> Page? {
        let configuration = URLSessionConfiguration.ephemeral.withVPNProxy()
        configuration.httpShouldSetCookies = false
        configuration.httpCookieAcceptPolicy = .never
        configuration.urlCache = nil
        configuration.timeoutIntervalForRequest = 20
        configuration.timeoutIntervalForResource = 20
        let session = URLSession(configuration: configuration)
        defer { session.invalidateAndCancel() }

        var request = URLRequest(url: url)
        // Some sites have nothing for those who do not look like a browser.
        request.setValue(UserAgent.getUserAgent(), forHTTPHeaderField: "User-Agent")
        let (bytes, response) = try await session.bytes(for: request)
        guard let response = response as? HTTPURLResponse, (200..<300).contains(response.statusCode) else { return nil }
        var content = Data()
        for try await byte in bytes {
            content.append(byte)
            if content.count == most { break }
        }
        return Page(url: (response.url ?? url).absoluteString, content: content)
    }
}
