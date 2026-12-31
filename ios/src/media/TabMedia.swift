// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation
import HinagiKit
import Shared
import WebKit

/// Knows what plays in a tab, in any frame of its page, and is the way to pause or mute it.
@MainActor
final class TabMedia: TabContentScript {
    /// What a document has said last.
    private struct Report {
        let frame: WKFrameInfo
        let sound: Sound
    }

    private weak var tab: Tab?
    private let onChange: @MainActor () -> Void
    private var reports: [String: Report] = [:]
    /// Lasts from one page to the next.
    private var isMuted = false

    init(tab: Tab, onChange: @escaping @MainActor () -> Void) {
        self.tab = tab
        self.onChange = onChange
    }

    static func name() -> String { "HinagiMedia" }

    private static let world = WKContentWorld.world(name: name())

    /// These go into every page.
    static let scripts = [
        WKUserScript(source: MediaScripts.hooks, injectionTime: .atDocumentStart, forMainFrameOnly: false, in: .page),
        WKUserScript(source: MediaScripts.watch, injectionTime: .atDocumentStart, forMainFrameOnly: false, in: world),
    ]

    /// What there is to hear. Of several frames the one that plays counts, or the one that was heard last.
    var sound: Sound? { front?.sound }

    private var front: Report? {
        reports.values.max { first, second in
            let (first, second) = (first.sound, second.sound)
            return first.isPlaying == second.isPlaying ? first.lastPlayed < second.lastPlayed : second.isPlaying
        }
    }

    // MARK: - What the sidebar asks for

    func toggle() { run("toggle()", in: front) }

    func skip(forward: Bool) { run("skip(\(forward))", in: front) }

    func stop() { reports.values.forEach { run("stop()", in: $0) } }

    func toggleMute() {
        isMuted.toggle()
        reports.values.forEach { run("mute(\(isMuted))", in: $0) }
    }

    private func run(_ order: String, in report: Report?) {
        guard let report, let page = tab?.webView else { return }
        page.evaluateJavaScript("hinagiMedia.\(order); null", in: report.frame, in: Self.world) { [weak self] result in
            // The frame is gone, and with it what it had to play.
            guard case .failure = result, let self else { return }
            reports = reports.filter { $0.value.frame !== report.frame }
            onChange()
        }
    }

    // MARK: - TabContentScript

    func scriptMessageHandlerNames() -> [String]? { [Self.name()] }

    func userContentController(
        _ userContentController: WKUserContentController, didReceiveScriptMessage message: WKScriptMessage
    ) {
        guard let body = message.body as? [String: Any], let id = body["id"] as? String else { return }
        receive(body, from: id, in: message.frameInfo)
    }

    private func receive(_ body: [String: Any], from id: String, in frame: WKFrameInfo) {
        func flag(_ name: String) -> Bool { body[name] as? Bool == true }
        let before = sound
        defer { if sound != before { onChange() } }
        if flag("isFirst") { return reports = [:] }
        guard flag("isThere") else {
            reports[id] = nil
            return
        }
        let isPlaying = flag("isPlaying")
        reports[id] = Report(frame: frame, sound: Sound(
            isPlaying: isPlaying,
            isMuted: isMuted,
            title: body["title"] as? String ?? "",
            artist: body["artist"] as? String ?? "",
            hasPrevious: flag("hasPrevious"),
            hasNext: flag("hasNext"),
            lastPlayed: isPlaying ? Date() : reports[id]?.sound.lastPlayed ?? Date()
        ))
        // A page that has just begun to play does not know yet.
        if flag("isMuted") != isMuted { run("mute(\(isMuted))", in: reports[id]) }
    }

    func prepareForDeinit() { reports = [:] }
}

extension Tab {
    var media: TabMedia? { getContentScript(name: TabMedia.name()) as? TabMedia }
}
