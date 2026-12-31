// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import XCTest

final class LayoutTests: XCTestCase {
    private let home = Space("Home", symbol: "SUN", id: "home")
    private let work = Space("Work", symbol: "WORK", id: "work")
    private let trip = Space("Trip", symbol: "🧳", id: "trip")
    private lazy var layout = Layout(spaces: [home, work, trip], activeId: "home")

    func testANewTabGoesToTheActiveSpace() {
        XCTAssertEqual(layout.activating("work").adopting("a").home(of: "a"), "work")
    }

    func testANewTabGoesWhereItsParentIsEvenIfThatIsNotTheActiveSpace() {
        let result = layout.adopting("parent").activating("work").adopting("child", parentId: "parent")

        XCTAssertEqual(result.home(of: "child"), "home")
    }

    func testAPageOpenedFromAnEssentialGoesToTheActiveSpace() {
        let result = layout.adopting("mail")
            .pinning("mail", url: "https://mail.example", title: "Mail", essential: true)
            .activating("work")
            .adopting("a", parentId: "mail")

        XCTAssertEqual(result.home(of: "a"), "work")
    }

    func testATabGoesWhereItWasMeantToGo() {
        let pinned = layout.adopting("old").pinning("old", url: "https://mail.example", title: "Mail", essential: false)
        let pinId = pinned.pins[0].id

        XCTAssertEqual(pinned.adopting("a", in: .space("trip")).home(of: "a"), "trip")
        XCTAssertEqual(pinned.adopting("a", in: .pin(pinId)).pin(of: "a")?.id, pinId)
        XCTAssertNil(pinned.adopting("a", in: .pin(pinId)).homes["a"])
        XCTAssertEqual(pinned.adopting("a", in: .space("gone")).home(of: "a"), "home")
        XCTAssertEqual(pinned.adopting("a", in: .pin("gone")).home(of: "a"), "home")
    }

    func testANewSpaceLooksLikeNoOther() {
        var layout = Layout.first()
        for _ in 0..<4 { layout = layout.adding(layout.nextSpace()) }

        XCTAssertEqual(Set(layout.spaces.map(\.field)).count, 6)
        XCTAssertEqual(Set(layout.spaces.map(\.symbol)).count, 6)
        for _ in 0..<30 { layout = layout.adding(layout.nextSpace()) }
        XCTAssertEqual(layout.spaces.count, 36)
    }

    func testAdoptingTwiceChangesNothing() {
        let once = layout.adopting("a")

        XCTAssertEqual(once.adopting("a"), once)
        XCTAssertEqual(once.activating("work").adopting("a").home(of: "a"), "home")
    }

    func testVisitingATabBringsItsSpaceForwardAndRemembersTheTabThere() {
        let result = layout.adopting("a").activating("work").visiting("a")

        XCTAssertEqual(result.activeId, "home")
        XCTAssertEqual(result.recent["home"], "a")
    }

    func testVisitingAnEssentialStaysInTheActiveSpace() {
        let result = layout.adopting("mail")
            .pinning("mail", url: "u", title: "Mail", essential: true)
            .activating("work")
            .visiting("mail")

        XCTAssertEqual(result.activeId, "work")
        XCTAssertEqual(result.recent["work"], "mail")
    }

    func testVisitingATabNobodyKnowsChangesNothing() {
        XCTAssertEqual(layout.visiting("stranger"), layout)
    }

    func testAnEssentialShowsInEverySpaceAndAPinnedTabOnlyInItsOwn() {
        let result = layout.adopting("mail").adopting("wiki")
            .pinning("mail", url: "u", title: "Mail", essential: true)
            .pinning("wiki", url: "u", title: "Wiki", essential: false)

        XCTAssertTrue(result.isIn("home", "mail") && result.isIn("work", "mail"))
        XCTAssertTrue(result.isIn("home", "wiki"))
        XCTAssertFalse(result.isIn("work", "wiki"))
    }

    func testPinningATabAgainMovesThePinInsteadOfAddingOne() {
        let pinned = layout.adopting("a").pinning("a", url: "u", title: "A", essential: false)
        let result = pinned.pinning("a", url: "u", title: "A", essential: true)

        XCTAssertEqual(result.pins.map(\.id), pinned.pins.map(\.id))
        XCTAssertTrue(result.pins[0].isEssential)
    }

    func testAnUnpinnedSiteThatIsOpenStaysAsATabInTheSpaceWhereItWas() {
        let pinned = layout.adopting("a").pinning("a", url: "u", title: "A", essential: false).activating("work")
        let result = pinned.unpinning(pinned.pins[0].id)

        XCTAssertTrue(result.pins.isEmpty)
        XCTAssertEqual(result.home(of: "a"), "home")
    }

    func testAnEssentialThatIsNoLongerOneStaysInTheSpaceInFront() {
        let pinned = layout.adopting("a").pinning("a", url: "u", title: "A", essential: true).activating("trip")

        XCTAssertEqual(pinned.unpinning(pinned.pins[0].id).home(of: "a"), "trip")
    }

    func testTheOrderRunsFromEssentialsOverPinnedSitesToTabsNewestFirst() {
        let result = layout.adopting("old").adopting("new").adopting("wiki").adopting("mail")
            .pinning("wiki", url: "u", title: "Wiki", essential: false)
            .pinning("mail", url: "u", title: "Mail", essential: true)
            .activating("work")
            .adopting("elsewhere")
            .activating("home")

        XCTAssertEqual(result.inOrder(["old", "new", "wiki", "mail", "elsewhere"]), ["mail", "wiki", "new", "old"])
        XCTAssertEqual(result.activating("work").inOrder(["old", "mail", "elsewhere"]), ["mail", "elsewhere"])
    }

    func testAPinCanBePlacedAboveOrBelowAnotherOneAndJoinsItThere() {
        let pins = [("1", "home"), ("2", "home"), ("3", "work")].map { Pin(url: $0.0, title: $0.0, spaceId: $0.1, id: $0.0) }
        let pinned = Layout(spaces: [home, work, trip], activeId: "home", pins: pins)

        XCTAssertEqual(pinned.placingPin("1", at: "2", below: true).pins.map(\.id), ["2", "1", "3"])
        XCTAssertEqual(pinned.placingPin("3", at: "1", below: false).pins.map(\.id), ["3", "1", "2"])
        XCTAssertEqual(pinned.placingPin("3", at: "1", below: false).pins[0].spaceId, "home")
        XCTAssertEqual(pinned.placingPin("1", at: "1", below: true), pinned)
        XCTAssertEqual(pinned.placingPin("1", at: "gone", below: true), pinned)
    }

    func testAPinCanBeFiledInAnotherSpace() {
        let pins = ["1", "2"].map { Pin(url: $0, title: $0, spaceId: "home", id: $0) }
        let pinned = Layout(spaces: [home, work], activeId: "home", pins: pins)
        let result = pinned.filingPin("1", in: "work")

        XCTAssertEqual(result.pins.map(\.id), ["2", "1"])
        XCTAssertEqual(result.pins(in: "work").map(\.id), ["1"])
        XCTAssertEqual(pinned.filingPin("1", in: nil).essentials.map(\.id), ["1"])
        XCTAssertEqual(pinned.filingPin("1", in: "home"), pinned)
        XCTAssertEqual(pinned.updatingPin("1") { $0.title = "One" }.pins[0].title, "One")
    }

    func testMovingATabTakesItsPinAlongAndForgetsThatItWasLookedAt() {
        let result = layout.adopting("a")
            .pinning("a", url: "u", title: "A", essential: false)
            .visiting("a")
            .movingTab("a", to: "work")

        XCTAssertEqual(result.home(of: "a"), "work")
        XCTAssertNil(result.recent["home"])
        XCTAssertEqual(layout.movingTab("a", to: "gone"), layout)
    }

    func testSpacesTradePlacesButNeverLeaveTheRow() {
        XCTAssertEqual(layout.movingSpace("home", by: 1).spaces.map(\.id), ["work", "home", "trip"])
        XCTAssertEqual(layout.movingSpace("trip", by: -2).spaces.map(\.id), ["trip", "home", "work"])
        XCTAssertEqual(layout.movingSpace("home", by: -1), layout)
        XCTAssertEqual(layout.movingSpace("trip", by: 1), layout)
        XCTAssertEqual(layout.movingSpace("gone", by: 1), layout)
    }

    func testRemovingASpaceTakesEverythingInItAndBringsANeighbourForward() {
        let full = layout.adopting("a").visiting("a")
            .pinning("a", url: "u", title: "A", essential: false)
            .activating("trip")
            .adopting("b")
            .visiting("b")
        let result = full.removingSpace("trip")

        XCTAssertEqual(result.activeId, "work")
        XCTAssertNil(result.home(of: "b"))
        XCTAssertEqual(Array(result.recent.keys), ["home"])
        XCTAssertEqual(result.pins.count, 1)
        XCTAssertTrue(full.removingSpace("home").pins.isEmpty)
        XCTAssertEqual(full.removingSpace("home").activeId, "trip")
    }

    func testTheLastSpaceStays() {
        let one = Layout(spaces: [home], activeId: "home")

        XCTAssertEqual(one.removingSpace("home"), one)
    }

    func testEditingASpaceCannotChangeItsId() {
        let result = layout.updatingSpace("work") { $0 = Space("Büro", symbol: "WORK", id: "other") }

        XCTAssertEqual(result.space("work")?.name, "Büro")
        XCTAssertNil(result.space("other"))
    }

    func testIdsOfClosedTabsGoAndPinsStay() {
        let result = layout.adopting("a").adopting("b").visiting("a")
            .pinning("b", url: "u", title: "B", essential: false)
            .pruned(openTabs: ["b"])

        XCTAssertNil(result.homes["a"])
        XCTAssertTrue(result.recent.isEmpty)
        XCTAssertEqual(result.pruned(openTabs: []).pins.count, 1)
    }

    func testAnActiveSpaceThatDoesNotExistFallsBackToTheFirstOne() {
        let broken = Layout(spaces: [home, work], activeId: "gone")

        XCTAssertEqual(broken.active.id, "home")
        XCTAssertEqual(broken.activeIndex, 0)
    }

    func testOnlySpacesWithTheirOwnLoginsHaveACookieJar() {
        let id = UUID()
        XCTAssertNil(Space("Home", symbol: "SUN", id: id.uuidString).jar)
        XCTAssertEqual(Space("Home", symbol: "SUN", ownLogins: true, id: id.uuidString).jar, id)
    }

    // MARK: - Folders

    private func pin(_ id: String, _ spaceId: String?, _ folderId: String? = nil, tabId: String? = nil) -> Pin {
        Pin(url: id, title: id, spaceId: spaceId, tabId: tabId, folderId: folderId, id: id)
    }

    private lazy var filed = Layout(
        spaces: [home, work, trip],
        activeId: "home",
        pins: [
            pin("loose", "home"), pin("soup", "home", "food"), pin("paper", "home", "news", tabId: "tab"), pin("mail", nil),
            pin("radio", "home", "news"), pin("lost", "home", "gone"),
        ],
        folders: [
            PinFolder("News", spaceId: "home", id: "news"), PinFolder("Food", spaceId: "home", id: "food"),
            PinFolder("Job", spaceId: "work", id: "job"),
        ]
    )

    func testWhatIsInFoldersComesBeforeWhatIsInNone() {
        XCTAssertEqual(filed.pins(in: "home").map(\.id), ["paper", "radio", "soup", "loose", "lost"])
        XCTAssertEqual(filed.loosePins(in: "home").map(\.id), ["loose", "lost"])
        XCTAssertEqual(filed.inOrder(["tab"]), ["tab"])
    }

    func testASiteGoesIntoAFolderAndOutAgain() {
        func pinned(_ layout: Layout) -> [String] { layout.pins(in: "home").map(\.id) }

        XCTAssertEqual(pinned(filed.puttingPin("loose", inside: "news")), ["paper", "radio", "loose", "soup", "lost"])
        XCTAssertEqual(
            pinned(filed.puttingPin("loose", inside: "news", first: true)), ["loose", "paper", "radio", "soup", "lost"]
        )
        XCTAssertEqual(pinned(filed.puttingPin("paper", inside: nil)), ["radio", "soup", "loose", "lost", "paper"])
        XCTAssertEqual(filed.puttingPin("loose", inside: "gone"), filed)
        let live = filed.updatingFolder("news") { $0.feed = Feed("https://news.example/feed") }
        XCTAssertEqual(live.puttingPin("loose", inside: "news"), live)
        XCTAssertEqual(pinned(filed.placingPin("loose", at: "paper", below: true)), ["paper", "loose", "radio", "soup", "lost"])
        XCTAssertEqual(pinned(filed.placingPin("paper", at: "loose", below: true)), ["radio", "soup", "loose", "paper", "lost"])
    }

    func testASiteLeavesItsFolderWhenItLeavesTheSpace() {
        func folder(_ layout: Layout) -> String? { layout.pins.first { $0.id == "paper" }?.folderId }

        XCTAssertNil(folder(filed.filingPin("paper", in: "work")))
        XCTAssertNil(folder(filed.filingPin("paper", in: nil)))
        XCTAssertNil(folder(filed.movingTab("tab", to: "work")))
        XCTAssertEqual(folder(filed.movingTab("tab", to: "home")), "news")
    }

    func testWithoutItsFolderASiteStaysPinned() {
        let result = filed.removingFolder("news")

        XCTAssertEqual(result.folders.map(\.id), ["food", "job"])
        XCTAssertEqual(result.pins(in: "home").map(\.id), ["soup", "paper", "radio", "loose", "lost"])
        XCTAssertEqual(result.removingFolder("news"), result)
    }

    func testFoldersTradePlacesWithinTheirSpace() {
        XCTAssertEqual(filed.placingFolder("news", at: "food", below: true).folders.map(\.id), ["food", "news", "job"])
        XCTAssertEqual(filed.placingFolder("food", at: "news", below: false).folders.map(\.id), ["food", "news", "job"])
        XCTAssertEqual(filed.placingFolder("news", at: "job", below: true), filed)
        XCTAssertEqual(filed.placingFolder("news", at: "news", below: true), filed)
    }

    func testFoldersGoWithTheirSpace() {
        XCTAssertEqual(filed.removingSpace("work").folders.map(\.id), ["news", "food"])
        XCTAssertEqual(filed.adding(PinFolder("Lost", spaceId: "gone")), filed)
    }

    // MARK: - Sites

    private var tied: Layout {
        layout.openingSite(of: "https://www.Tracker.example:8080/7", in: "work")
            .openingSite(of: "http://sea.example", in: "trip")
    }

    func testASiteIsTiedToASpaceWithEverythingBelowIt() {
        func space(_ url: String) -> String? { tied.space(for: url)?.id }

        XCTAssertEqual(tied.sites, ["tracker.example": "work", "sea.example": "trip"])
        XCTAssertEqual(space("https://tracker.example/8"), "work")
        XCTAssertEqual(space("HTTPS://Docs.Tracker.example./"), "work")
        XCTAssertNil(space("https://nottracker.example"))
        XCTAssertNil(space("https://example"))
        XCTAssertNil(space("about:blank#https://tracker.example"))
        XCTAssertNil(space("https://tracker.example@other.example"))
        XCTAssertEqual(tied.openingSite(of: "about:blank", in: "work"), tied)
        XCTAssertEqual(tied.openingSite(of: "https://a.example", in: "gone"), tied)
    }

    func testTheClosestHostCounts() {
        let result = tied.openingSite(of: "https://wiki.tracker.example", in: "home")

        XCTAssertEqual(result.space(for: "https://wiki.tracker.example")?.id, "home")
        XCTAssertEqual(result.space(for: "https://tracker.example")?.id, "work")
        XCTAssertEqual(result.openingSite(of: "https://wiki.tracker.example", in: nil), tied)
    }

    func testASiteIsLetGoFromAnyPageOfIt() {
        XCTAssertEqual(tied.openingSite(of: "https://docs.tracker.example/a", in: nil).sites, ["sea.example": "trip"])
        XCTAssertEqual(tied.openingSite(of: "https://other.example", in: nil), tied)
        XCTAssertEqual(tied.releasing("tracker.example").sites, ["sea.example": "trip"])
    }

    func testSitesGoWithTheirSpace() {
        XCTAssertEqual(tied.sites(in: "work"), ["tracker.example"])
        XCTAssertEqual(tied.removingSpace("work").sites, ["sea.example": "trip"])
    }

    func testOnlyATabInItsSpaceMayShowASite() {
        let layout = tied.activating("home").adopting("a").adopting("b", in: .space("work")).adopting("mail")
            .pinning("mail", url: "https://mail.example", title: "Mail", essential: true)

        XCTAssertTrue(layout.leadsAway("https://tracker.example", from: "a"))
        XCTAssertTrue(layout.leadsAway("https://tracker.example", from: "mail"))
        XCTAssertFalse(layout.leadsAway("https://tracker.example", from: "b"))
        XCTAssertFalse(layout.leadsAway("https://other.example", from: "a"))
    }

    func testSitesAreInTheFileAndMayBeMissingThere() throws {
        let data = try JSONEncoder().encode(tied)
        XCTAssertEqual(try JSONDecoder().decode(Layout.self, from: data), tied)

        var values = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(values["sites"] as? [String: String], tied.sites)
        values["sites"] = nil
        let older = try JSONDecoder().decode(Layout.self, from: JSONSerialization.data(withJSONObject: values))
        XCTAssertEqual(older, layout)
    }
}
