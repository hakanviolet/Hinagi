// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/

import Foundation
import Network

/// The two pages the tests look at. The first one has a link to the other, which is on another site. They come from
/// this machine, so that no test has to wait for a site that is slow today.
final class PageServer: Sendable {
    /// How the sidebar names the sites of the two pages.
    static let site = "localhost"
    static let otherSite = "127.0.0.1"

    private static let queue = DispatchQueue(label: "app.hinagi.tests.pages")

    let port: UInt16
    private let listener: NWListener

    init() throws {
        let parameters = NWParameters.tcp
        parameters.requiredLocalEndpoint = .hostPort(host: .ipv4(.loopback), port: .any)
        listener = try NWListener(using: parameters)
        let isReady = DispatchSemaphore(value: 0)
        listener.stateUpdateHandler = { if case .ready = $0 { isReady.signal() } }
        listener.newConnectionHandler = { Self.answer($0) }
        listener.start(queue: Self.queue)
        guard isReady.wait(timeout: .now() + 10) == .success, let port = listener.port?.rawValue else {
            throw URLError(.cannotConnectToHost)
        }
        self.port = port
    }

    func stop() {
        listener.cancel()
    }

    private static func answer(_ connection: NWConnection) {
        connection.start(queue: queue)
        connection.receive(minimumIncompleteLength: 1, maximumLength: 8192) { data, _, _, _ in
            // Hinagi tries https first, which starts with this byte. It takes http as soon as it is turned away.
            guard let data, let first = data.first, first != 0x16 else {
                connection.cancel()
                return
            }
            let lines = String(bytes: data, encoding: .utf8)?.split(separator: "\r\n") ?? []
            let host = lines.first { $0.lowercased().hasPrefix("host:") }?.dropFirst(5) ?? ""
            let page = Self.page(at: host.trimmingCharacters(in: .whitespaces))
            let head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n"
                + "Content-Length: \(page.utf8.count)\r\nConnection: close\r\n\r\n"
            connection.send(content: Data((head + page).utf8), completion: .contentProcessed { _ in
                connection.cancel()
            })
        }
    }

    private static func page(at host: String) -> String {
        let isOther = host.hasPrefix(otherSite)
        let title = isOther ? "Example Domains" : "Example Domain"
        let link = isOther
            ? "<a href=\"#\">Domains</a>"
            : "<a href=\"http://\(host.replacingOccurrences(of: site, with: otherSite))/\">Learn more</a>"
        return """
        <!doctype html><html lang="en"><head><title>\(title)</title><link rel="icon" href="data:,">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>body { font: 18px/1.6 system-ui; max-width: 30em; margin: 5em auto; padding: 0 1em }</style></head>
        <body><h1>\(title)</h1><p>This page is only here for tests.</p><p>\(link)</p></body></html>
        """
    }
}
