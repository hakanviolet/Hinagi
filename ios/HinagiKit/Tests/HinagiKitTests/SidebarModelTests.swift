// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

@testable import HinagiKit
import XCTest

final class SidebarModelTests: XCTestCase {
    private let home = Space("Home", symbol: "SUN", id: "home")
    private let work = Space("Work", symbol: "WORK", id: "work")

    private func tab(_ id: String, _ url: String? = nil, title: String? = nil, isAsleep: Bool = false) -> OpenTab {
        OpenTab(id: id, title: title ?? id, url: url ?? "https://\(id).example/", isAsleep: isAsleep)
    }

    private func model(
        _ layout: Layout, _ tabs: [OpenTab], privateTabs: [OpenTab] = [], selected: String? = nil
    ) -> SidebarModel {
        SidebarModel(layout: layout, tabs: tabs, privateTabs: privateTabs, selectedId: selected, isPrivate: false)
    }

    private lazy var layout = Layout(
        spaces: [home, work],
        activeId: "work",
        pins: [
            Pin(url: "https://mail.example/", title: "Mail", tabId: "mail", id: "p-mail"),
            Pin(url: "https://docs.example/", title: "Docs", spaceId: "home", id: "p-docs"),
            Pin(url: "https://news.example/", title: "", spaceId: "home", tabId: "gone", id: "p-news"),
        ],
        homes: ["a": "home", "b": "home", "c": "work"]
    )

    func testEverythingIsListedWhereItBelongs() {
        let model = model(layout, [tab("a"), tab("mail"), tab("b"), tab("c")], selected: "c")

        XCTAssertEqual(model.essentials.map(\.key), ["p-mail"])
        XCTAssertEqual(model.spaces[0].pinned.map(\.key), ["p-docs", "p-news"])
        XCTAssertEqual(model.spaces[0].tabs.map(\.key), ["b", "a"], "the newest tab comes first")
        XCTAssertEqual(model.active.tabs.map(\.key), ["c"])
        XCTAssertTrue(model.active.tabs[0].isSelected)
    }

    func testAPinnedSiteThatIsNotOpenIsAsleep() {
        let pinned = model(layout, []).spaces[0].pinned

        XCTAssertNil(pinned[1].tabId)
        XCTAssertTrue(pinned[1].isAsleep)
        XCTAssertFalse(pinned[1].isAway)
        XCTAssertFalse(pinned[1].isSelected)
        XCTAssertEqual(pinned[1].title, "news.example")
    }

    func testAPinnedSiteKnowsThatItWentAway() {
        func isAway(_ url: String) -> Bool { model(layout, [tab("mail", url)]).essentials[0].isAway }

        XCTAssertFalse(isAway("https://www.mail.example/#inbox"))
        XCTAssertFalse(isAway("http://mail.example"))
        XCTAssertTrue(isAway("https://mail.example/settings"))
        XCTAssertEqual(model(layout, [tab("mail", "https://other.example")]).essentials[0].iconUrl, "https://mail.example/")
    }

    func testPrivateTabsStayAmongThemselves() {
        let model = model(layout, [tab("a")], privateTabs: [tab("x"), tab("y")])

        XCTAssertEqual(model.privateTabs.map(\.key), ["y", "x"])
        XCTAssertEqual(model.spaces.flatMap(\.tabs).map(\.key), ["a"])
    }

    func testAnEntryLandsNextToWhateverIsThere() {
        let entries = model(layout, [tab("a"), tab("b"), tab("c")]).spaces[0]
        let (b, a, docs, news) = (entries.tabs[0], entries.tabs[1], entries.pinned[0], entries.pinned[1])

        XCTAssertEqual(entries.slot(for: b, in: .tabs, at: 1), .beside(a, below: true))
        XCTAssertEqual(entries.slot(for: a, in: .tabs, at: 0), .beside(b, below: false))
        XCTAssertEqual(entries.slot(for: a, in: .pinned, at: 1), .beside(news, below: false))
        XCTAssertEqual(entries.slot(for: a, in: .name, at: 0), .beside(docs, below: false))
        XCTAssertEqual(entries.slot(for: a, in: .middle, at: 0), .beside(news, below: true))
        XCTAssertEqual(entries.slot(for: a, in: .middle, at: 1), .beside(news, below: true))
        XCTAssertEqual(entries.slot(for: docs, in: .middle, at: 2), .beside(b, below: false))
    }

    func testAnEntryLandsInEmptySections() {
        let entries = model(layout, [tab("c")]).active
        let c = entries.tabs[0]

        XCTAssertEqual(entries.slot(for: c, in: .pinned, at: 0), .pinned)
        XCTAssertEqual(entries.slot(for: c, in: .middle, at: 0), .pinned)
        XCTAssertEqual(entries.slot(for: c, in: .tabs, at: 0), .tabs)
    }

    func testTheOtherPageOfASplitIsKnown() {
        let split = layout.joining("a", "b")
        let entries = model(split, [tab("a"), tab("b")], selected: "a").spaces[0].tabs

        XCTAssertEqual(entries.map(\.split), [.close, .close])
        XCTAssertEqual(entries.map(\.isBeside), [true, false])
        // Without its partner a page is alone.
        XCTAssertEqual(model(split, [tab("a")], selected: "a").spaces[0].tabs.map(\.split), [nil])
        XCTAssertEqual(model(layout, [tab("a"), tab("b")], selected: "a").spaces[0].tabs.map(\.split), [.open, nil])
        XCTAssertEqual(model(split, [tab("a"), tab("b")]).spaces[0].tabs.map(\.split), [nil, nil])
    }

    func testRowsAreFoundBySection() {
        let entries = model(layout, [tab("a"), tab("b")]).spaces[0]

        XCTAssertEqual(SpaceEntries.Section.allCases.map(entries.count(in:)), [1, 2, 2, 2])
        XCTAssertEqual(entries.entry(in: .tabs, at: 1)?.key, "a")
        XCTAssertNil(entries.entry(in: .tabs, at: 2))
        XCTAssertNil(entries.entry(in: .middle, at: 0))
    }

    func testOnlyTheHostNamesASite() {
        XCTAssertEqual(siteOf("https://www.example.com/path?q=1#x"), "example.com")
        XCTAssertEqual(siteOf("HTTPS://bank.example@evil.example:8080/"), "evil.example")
        XCTAssertEqual(siteOf("https://evil.example\\@bank.example"), "evil.example")
        XCTAssertEqual(siteOf("blob:https://example.com/1234"), "example.com")
        XCTAssertEqual(siteOf("http://[::1]:8080/"), "[::1]")
        XCTAssertNil(siteOf("about:blank#bank.example"))
        XCTAssertNil(siteOf("https://"))
        XCTAssertEqual(siteLabel(" about:blank "), "about:blank")
    }

    func testNothingIsLeftUnsaid() throws {
        for language in ["en", "tr"] {
            let folder = try XCTUnwrap(Bundle.module.path(forResource: language, ofType: "lproj"))
            let words = try XCTUnwrap(Bundle(path: folder))
            for word in Words.allCases {
                XCTAssertNotEqual(words.localizedString(forKey: word.rawValue, value: "?", table: nil), "?", word.rawValue)
            }
        }
        XCTAssertTrue(Words.closeEntry.text("100% wool").contains("100% wool"))
    }
}
