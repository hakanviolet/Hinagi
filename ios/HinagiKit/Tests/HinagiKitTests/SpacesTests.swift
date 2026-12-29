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
                .pinning("a", url: "https://a.example", title: "A", essential: false)
                .adding(PinFolder("News", spaceId: "home", isOpen: false, id: "news"))
        }
        before.edit { $0.puttingPin($0.pins[0].id, inside: "news").updatingPin($0.pins[0].id) { $0.name = "Post" } }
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
        #expect(spaces().layout.folders.isEmpty)
        #expect(spaces().layout.archive.isEmpty)
        #expect(spaces().layout.archiveAfter == 0)

        try write(#"{"spaces":[{"name":"Home","symbol":"SUN","id":"home"}],"activeId":"home","folders":[{"name":"News","spaceId":"home","id":"news"}],"pins":[{"url":"u","title":"t","spaceId":"home","id":"p","name":"Mine","folderId":"news"}]}"#)

        #expect(spaces().layout.folders == [PinFolder("News", spaceId: "home", id: "news")])
        #expect(spaces().layout.pins(inside: PinFolder("News", spaceId: "home", id: "news")).map(\.name) == ["Mine"])
    }

    @Test func theArchiveIsTheSameInAllWindowsAndAfterARestart() throws {
        let page = ArchivedTab(url: "https://a.example", title: "A", spaceId: "home", seenAt: 1_798_530_000_000, id: "a")
        let before = spaces()
        before.window("left").edit { $0.archiving(after: 24).puttingAway([page]) }
        #expect(before.window("right").layout.archive == [page])
        before.flush()
        #expect(spaces().layout.archive == [page])
        #expect(spaces().layout.archiveAfter == 24)

        try write(#"{"spaces":[{"name":"Home","symbol":"SUN","id":"home"}],"activeId":"home","archive":[{"url":"https://a.example","title":"A","spaceId":"home","seenAt":1798530000000,"id":"a"}],"archiveAfter":168}"#)
        #expect(spaces().layout.archive == [page])
        #expect(spaces().layout.archiveAfter == 168)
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

    @Test func everyWindowHasItsOwnSpaceInFront() {
        let all = spaces()
        all.edit { $0.adding(Space("Work", symbol: "WORK", id: "work")).activating("home") }
        let (left, right) = (all.window("left"), all.window("right"))
        left.edit { $0.adopting("a", in: .space("work")).visiting("a") }
        right.edit { $0.adopting("b").visiting("b") }

        #expect(left.layout.activeId == "work")
        #expect(right.layout.activeId == "home")
        #expect(left.layout.recent == ["work": "a"])
        #expect(right.layout.recent == ["home": "b"])
        #expect(left.layout.homes == right.layout.homes)
        #expect(all.window("left") === left)

        // A new window starts where the last one was used.
        #expect(all.window("new").layout.activeId == "home")
    }

    @Test func windowsHearOfWhatConcernsThem() {
        let all = spaces()
        all.edit { $0.adding(Space("Work", symbol: "WORK", id: "work")) }
        let (left, right) = (all.window("left"), all.window("right"))
        var heard = 0
        right.observe { _, _ in heard += 1 }
        left.edit { $0.activating("home") }
        #expect(heard == 0)

        left.edit { $0.updatingSpace("work") { $0.name = "Office" } }
        #expect(heard == 1)
        #expect(right.layout.active.name == "Office")

        left.edit { $0.removingSpace("work") }
        #expect(right.layout.activeId == "home")
    }

    @Test func windowsAreThereAgainAfterARestart() {
        let before = spaces()
        before.edit { $0.adding(Space("Work", symbol: "WORK", id: "work")) }
        let (left, right) = (before.window("left"), before.window("right"))
        left.edit { $0.activating("home").adopting("a").visiting("a") }
        right.edit { $0.adopting("b").visiting("b") }
        before.flush()

        let after = spaces()
        #expect(after.window("left").layout.activeId == "home")
        #expect(after.window("right").layout.recent["work"] == "b")

        // Nobody has opened the one on the left since, and its tab is gone.
        let later = spaces()
        let open = later.window("right")
        later.prune(openTabs: ["b"])
        #expect(open.layout.homes == ["b": "work"])
        #expect(later.window("left").layout.activeId == "work")
    }
}
