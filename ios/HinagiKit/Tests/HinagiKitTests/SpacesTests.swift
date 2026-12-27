// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation
import HinagiKit
import Testing

@MainActor
final class SpacesTests {
    private let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    private var file: URL { folder.appendingPathComponent("hinagi/spaces.json") }
    private let first = Layout(spaces: [Space("Home", symbol: "SUN", id: "home")], activeId: "home")

    deinit {
        try? FileManager.default.removeItem(at: folder)
    }

    private func spaces(delay: TimeInterval = 60) -> Spaces {
        Spaces(file: file, delay: delay, initial: { first })
    }

    private func write(_ text: String) throws {
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data(text.utf8).write(to: file)
    }

    @Test func aFreshInstallStartsWithTheFirstLayout() {
        let spaces = spaces()
        spaces.flush()

        #expect(spaces.layout == first)
        #expect(!FileManager.default.fileExists(atPath: file.path))
    }

    @Test func everythingIsThereAgainAfterARestart() {
        let field = ColorField([Tint(20, 0.5), Tint(200, 0.3)], depth: 0.7, texture: .washi)
        let before = spaces()
        before.edit {
            $0.updatingSpace("home") { $0 = Space("Gezi", symbol: "🧳", field: field, ownLogins: true) }
                .adopting("a")
                .visiting("a")
                .pinning("a", url: "https://a.example", title: "A", essential: true)
        }
        before.flush()

        #expect(before.layout != first)
        #expect(spaces().layout == before.layout)
    }

    @Test func aChangeIsWrittenAMomentLater() async throws {
        let before = spaces(delay: 0.01)
        before.edit { $0.adopting("a") }
        for _ in 0..<100 where !FileManager.default.fileExists(atPath: file.path) {
            try await Task.sleep(nanoseconds: 20_000_000)
        }

        #expect(spaces().layout == before.layout)
    }

    @Test func aBrokenFileDoesNotKeepTheBrowserFromStarting() throws {
        for broken in ["", "{", "[]", #"{"spaces":[],"activeId":""}"#, #"{"spaces":[{"name":1}]}"#] {
            try write(broken)

            #expect(spaces().layout == first, "\(broken)")
        }
    }

    @Test func aFileFromAndroidOrANewerVersionCanBeRead() throws {
        try write(#"{"spaces":[{"name":"Home","symbol":"SUN","id":"home","scent":"cedar","field":{"tints":[{"hue":52.0,"vivid":0.92}]}}],"activeId":"home"}"#)

        #expect(spaces().layout.active.name == "Home")
        #expect(spaces().layout.active.field == ColorField([Tint(52, 0.92)]))
    }

    @Test func observersHearOfChangesOnly() {
        let spaces = spaces()
        var heard = 0
        spaces.observe { old, new in
            #expect(old != new)
            heard += 1
        }
        spaces.edit { $0.activating("gone") }
        spaces.edit { $0.adopting("a") }

        #expect(heard == 1)
    }
}
