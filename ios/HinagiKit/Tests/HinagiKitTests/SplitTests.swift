// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import XCTest

final class SplitTests: XCTestCase {
    private let layout = Layout(spaces: [Space("Home", symbol: "SUN", id: "home")], activeId: "home")

    func testATabHasOnePartnerAtMost() {
        let result = layout.joining("a", "b").joining("c", "d").joining("b", "c")

        XCTAssertEqual(result.splits, [Split("b", "c")])
        XCTAssertEqual(result.split(of: "c")?.partner(of: "c"), "b")
        XCTAssertNil(result.split(of: "a"))
        XCTAssertNil(result.split(of: nil))
        XCTAssertEqual(layout.joining("a", "a"), layout)
    }

    func testSwappedPagesKeepTheirRoom() {
        let split = layout.joining("a", "b").resizingSplit(of: "b", to: 0.3).swappingSplit(of: "a").split(of: "a")

        XCTAssertEqual(split?.first, "b")
        XCTAssertEqual(split?.share ?? 0, 0.7, accuracy: 0.0001)
    }

    func testNoPageGetsTooSmallAndTheMiddleIsEasyToHit() {
        XCTAssertEqual(Split("a", "b", share: 0.01).share, 0.25)
        XCTAssertEqual(Split("a", "b", share: 2).share, 0.75)
        XCTAssertEqual(Split("a", "b", share: 0.52).share, 0.5)
        XCTAssertEqual(Split("a", "b", share: 0.6).share, 0.6)
    }

    func testSplitsEndAndAreForgottenWithTheirTabs() {
        let split = layout.joining("a", "b")

        XCTAssertEqual(split.endingSplit(of: "b").splits, [])
        XCTAssertEqual(split.endingSplit(of: "c"), split)
        XCTAssertEqual(split.pruned(openTabs: ["a", "b"]).splits, split.splits)
        XCTAssertEqual(split.pruned(openTabs: ["a"]).splits, [])
    }

    func testAPinnedSiteThatIsOpenedAnewLetsGoOfItsOldTab() {
        let pinned = layout.adopting("a").pinning("a", url: "https://a.example", title: "A", essential: true)
        let result = pinned.adopting("b", in: .pin(pinned.pins[0].id))

        XCTAssertEqual(result.pins[0].tabId, "b")
        XCTAssertEqual(result.home(of: "a"), "home")
    }
}
