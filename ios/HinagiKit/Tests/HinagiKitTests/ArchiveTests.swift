// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Testing
@testable import HinagiKit

struct ArchiveTests {
    private let hour: Int64 = 3_600_000
    private let now: Int64 = 1_000 * 3_600_000
    private let layout = Layout(
        spaces: [Space("Home", symbol: "SUN", id: "home"), Space("Work", symbol: "WORK", id: "work")],
        activeId: "home",
        archiveAfter: 12
    )

    private func tab(_ id: String, hoursAgo: Int64, isNeeded: Bool = false) -> IdleTab {
        IdleTab(id, seenAt: now - hoursAgo * hour, isNeeded: isNeeded)
    }

    private func page(_ name: String, _ seenAt: Int64, in spaceId: String = "home") -> ArchivedTab {
        ArchivedTab(url: "https://\(name).example", title: name, spaceId: spaceId, seenAt: seenAt, id: "\(name)-\(seenAt)")
    }

    @Test func onlyWhatNobodyHasLookedAtIsForgotten() {
        let tabs = [tab("old", hoursAgo: 13), tab("new", hoursAgo: 12), tab("playing", hoursAgo: 99, isNeeded: true)]

        #expect(layout.forgotten(tabs, now: now) == ["old"])
        #expect(layout.archiving(after: 24).forgotten(tabs, now: now) == [])
        #expect(layout.archiving(after: 0).forgotten(tabs, now: now) == [])
    }

    @Test func pinnedSitesStay() {
        let pinned = layout
            .adopting("site").pinning("site", url: "https://a.example", title: "A", essential: false)
            .adopting("essential").pinning("essential", url: "https://b.example", title: "B", essential: true)

        #expect(pinned.forgotten(["site", "essential", "tab"].map { tab($0, hoursAgo: 99) }, now: now) == ["tab"])
    }

    @Test func aPairStaysOrGoesTogether() {
        let pair = layout.joining("a", "b")

        #expect(pair.forgotten([tab("a", hoursAgo: 99), tab("b", hoursAgo: 1)], now: now) == [])
        #expect(pair.forgotten([tab("a", hoursAgo: 99), tab("b", hoursAgo: 99, isNeeded: true)], now: now) == [])
        #expect(pair.forgotten([tab("a", hoursAgo: 99), tab("b", hoursAgo: 13)], now: now) == ["a", "b"])
        // The other one was closed long ago.
        #expect(pair.forgotten([tab("a", hoursAgo: 99)], now: now) == ["a"])
    }

    @Test func whatWasSeenLastComesFirst() {
        let archive = layout.puttingAway([page("a", 1), page("b", 3)]).puttingAway([page("c", 2)]).archive

        #expect(archive.map(\.title) == ["b", "c", "a"])
    }

    @Test func aPageIsThereOnceForEverySpace() {
        let archive = layout.puttingAway([page("a", 1), page("a", 2, in: "work")]).puttingAway([page("a", 3)]).archive

        #expect(archive.map(\.seenAt) == [3, 2])
        #expect(archive.map(\.spaceId) == ["home", "work"])
    }

    @Test func theOldestPagesMakeRoom() {
        let archive = layout.puttingAway((1...310).map { page("p\($0)", Int64($0)) }).archive

        #expect(archive.count == Layout.maxArchived)
        #expect(archive.first?.seenAt == 310)
        #expect(archive.last?.seenAt == 11)
    }

    @Test func pagesLeaveTheArchive() {
        let full = layout.puttingAway([page("a", 1), page("b", 2, in: "work"), page("c", 3)])

        #expect(full.takingOut("a-1").archive.map(\.title) == ["c", "b"])
        #expect(full.takingOut("gone") == full)
        #expect(full.removingSpace("work").archive.map(\.title) == ["c", "a"])
        #expect(full.emptyingArchive(since: 2).archive.map(\.title) == ["a"])
        #expect(full.emptyingArchive().archive.isEmpty)
        #expect(full.emptyingArchive().archiveAfter == 12)
    }
}
