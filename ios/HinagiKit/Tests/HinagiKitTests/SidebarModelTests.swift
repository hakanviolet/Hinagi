// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation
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
        XCTAssertTrue(model.active.tabs[0].anchor.isSelected)
    }

    func testAPinnedSiteThatIsNotOpenIsAsleep() {
        let pinned = model(layout, []).spaces[0].pinned.map(\.anchor)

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

        XCTAssertEqual(entries.slot(for: b, in: .tabs, at: 1), .beside(a.anchor, below: true))
        XCTAssertEqual(entries.slot(for: a, in: .tabs, at: 0), .beside(b.anchor, below: false))
        XCTAssertEqual(entries.slot(for: a, in: .pinned, at: 1), .beside(news.anchor, below: false))
        XCTAssertEqual(entries.slot(for: a, in: .pinned, at: 2), .beside(news.anchor, below: true))
        XCTAssertEqual(entries.slot(for: a, in: .name, at: 0), .beside(docs.anchor, below: false))
        XCTAssertEqual(entries.slot(for: a, in: .middle, at: 0), .beside(news.anchor, below: true))
        XCTAssertEqual(entries.slot(for: a, in: .middle, at: 1), .beside(news.anchor, below: true))
        XCTAssertEqual(entries.slot(for: docs, in: .middle, at: 2), .beside(b.anchor, below: false))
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
        func tabs(_ layout: Layout, _ tabs: [OpenTab], selected: String? = nil) -> [Entry] {
            model(layout, tabs, selected: selected).spaces[0].tabs.flatMap(\.entries)
        }
        let entries = tabs(split, [tab("a"), tab("b")], selected: "a")

        XCTAssertEqual(entries.map(\.key), ["a", "b"])
        XCTAssertEqual(entries.map(\.split), [.close, .close])
        XCTAssertEqual(entries.map(\.isBeside), [false, true])
        // Without its partner a page is alone.
        XCTAssertEqual(tabs(split, [tab("a")], selected: "a").map(\.split), [nil])
        XCTAssertEqual(tabs(layout, [tab("a"), tab("b")], selected: "a").map(\.split), [.open, nil])
        // A pair stays one while something else is on screen.
        let away = tabs(split, [tab("a"), tab("b"), tab("c")], selected: "c")
        XCTAssertEqual(away.map(\.split), [.close, .close])
        XCTAssertEqual(away.map(\.isBeside), [false, false])
    }

    func testTwoTabsThatShareTheScreenStandTogether() {
        let layout = Layout(spaces: [home], activeId: "home", homes: ["a": "home", "b": "home", "c": "home", "d": "home"])
        func lines(_ layout: Layout) -> [[String]] {
            model(layout, ["a", "b", "c", "d"].map { tab($0) }).spaces[0].tabs.map { $0.entries.map(\.key) }
        }

        XCTAssertEqual(lines(layout), [["d"], ["c"], ["b"], ["a"]])
        XCTAssertEqual(lines(layout.joining("a", "c")), [["d"], ["a", "c"], ["b"]])
        XCTAssertEqual(lines(layout.joining("c", "a").joining("d", "b")), [["d", "b"], ["c", "a"]])
        XCTAssertEqual(model(layout.joining("a", "c"), [tab("a"), tab("c")]).spaces[0].tabs[0].key, "c")
    }

    func testTabsInDifferentPlacesKnowEachOther() {
        let model = model(layout.joining("mail", "a"), [tab("mail"), tab("a")])
        let a = model.spaces[0].tabs[0]

        XCTAssertFalse(a.isPair)
        XCTAssertEqual(a.anchor.partner?.key, "p-mail")
        XCTAssertEqual(a.anchor.partner?.iconUrl, "https://mail.example/")
        XCTAssertEqual(model.essentials[0].partner?.key, "a")
    }

    // MARK: - Folders

    private lazy var filed = Layout(
        spaces: [home],
        activeId: "home",
        pins: [
            Pin(url: "https://loose.example/", title: "", spaceId: "home", id: "loose"),
            Pin(url: "https://paper.example/", title: "", spaceId: "home", tabId: "a", folderId: "news", id: "paper"),
            Pin(url: "https://radio.example/", title: "", spaceId: "home", tabId: "b", folderId: "news", id: "radio"),
            Pin(url: "https://soup.example/", title: "", spaceId: "home", folderId: "food", id: "soup"),
        ],
        homes: ["c": "home"],
        folders: [PinFolder("News", spaceId: "home", id: "news"), PinFolder("Food", spaceId: "home", isOpen: false, id: "food")]
    )

    func testAFolderShowsItsSitesAndClosedOnlyThoseOnScreen() {
        func rows(_ layout: Layout) -> [String] {
            model(layout, [tab("a"), tab("b")], selected: "a").spaces[0].rows.map(\.key)
        }
        let closed = filed.updatingFolder("news") { $0.isOpen = false }

        XCTAssertEqual(rows(filed), ["news", "paper", "radio", "food", "loose"])
        XCTAssertEqual(rows(closed), ["news", "paper", "food", "loose"])
        let pair = model(closed.joining("b", "a"), [tab("a"), tab("b")], selected: "a").spaces[0].folders[0]
        XCTAssertEqual(pair.lines.map { $0.entries.map(\.key) }, [["radio", "paper"]])
        XCTAssertEqual(pair.count, 2)
        XCTAssertEqual(pair.lines[0].anchor.folderId, "news")
    }

    func testALineLandsInsideAndOutsideOfFolders() {
        let entries = model(filed, [tab("a"), tab("b"), tab("c")]).spaces[0]
        let c = entries.tabs[0]
        let (paper, radio, loose) = (entries.folders[0].lines[0], entries.folders[0].lines[1], entries.pinned[0])

        XCTAssertEqual((0...5).map { entries.slot(for: c, in: .pinned, at: $0) }, [
            .beside(loose.anchor, below: false),
            .inside(folderId: "news", first: true),
            .beside(paper.anchor, below: true),
            .beside(radio.anchor, below: true),
            .beside(loose.anchor, below: false),
            .beside(loose.anchor, below: true),
        ])
        XCTAssertEqual(entries.slot(for: loose, in: .pinned, at: 4), .pinned)
        XCTAssertEqual(entries.slot(for: loose, in: .middle, at: 0), .pinned)
        XCTAssertEqual(entries.slot(for: paper, in: .pinned, at: 2), .beside(radio.anchor, below: true))
        XCTAssertEqual(entries.slot(for: paper, in: .middle, at: 0), .beside(loose.anchor, below: true))
    }

    func testAFolderLandsNextToAnotherOne() {
        let entries = model(filed, []).spaces[0]
        func place(_ id: String, _ section: SpaceEntries.Section, _ row: Int) -> String? {
            entries.place(forFolder: id, in: section, at: row).map { "\($0.below ? "below" : "above") \($0.targetId)" }
        }

        XCTAssertEqual(place("food", .name, 0), "above news")
        XCTAssertEqual(place("food", .pinned, 0), "above news")
        XCTAssertEqual(place("food", .pinned, 2), "below news")
        XCTAssertEqual(place("news", .pinned, 1), "above food")
        XCTAssertEqual(place("news", .pinned, 3), "below food")
        XCTAssertEqual(place("news", .tabs, 0), "below food")
        XCTAssertNil(model(filed.removingFolder("food"), []).spaces[0].place(forFolder: "news", in: .tabs, at: 0))
    }

    func testAPinnedSiteGoesByTheNameItWasGiven() {
        let named = layout.updatingPin("p-mail") { $0.name = "Post" }

        XCTAssertEqual(model(named, []).essentials[0].title, "Post")
        XCTAssertEqual(model(named, [tab("mail", title: "Inbox")]).essentials[0].title, "Post")
        XCTAssertEqual(model(named.joining("a", "mail"), [tab("mail"), tab("a")]).spaces[0].tabs[0].anchor.partner?.title, "Post")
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

    // MARK: - Live folders

    private let stories = ["a", "b", "c"].map { Story(id: $0, url: "https://news.example/\($0)", title: $0) }

    private func live(_ feed: Feed, isOpen: Bool = true, opened: Set<String> = ["a"]) -> SpaceEntries {
        let folders = [
            PinFolder("Plain", spaceId: "home", id: "plain"),
            PinFolder("News", spaceId: "home", isOpen: isOpen, feed: feed, id: "news"),
            PinFolder("Last", spaceId: "home", isOpen: false, id: "last"),
        ]
        return SidebarModel(
            layout: folders.reduce(layout) { $0.adding($1) }, tabs: [tab("a"), tab("b")], privateTabs: [],
            selectedId: nil, isPrivate: false, shelves: ["news": FeedShelf(stories: stories, opened: opened)]
        ).spaces[0]
    }

    func testALiveFolderShowsWhatIsNewAndWhatWasOpenedOnlyIfAskedTo() {
        var feed = Feed("https://news.example/feed", count: 2)
        XCTAssertEqual(live(feed).folders[1].stories.map(\.story.id), ["b"])
        XCTAssertEqual(live(feed).folders[1].count, 1)
        feed.keepsOpened = true
        XCTAssertEqual(live(feed).folders[1].stories.map(\.isOpened), [true, false])
        XCTAssertEqual(live(feed).folders[1].count, 1)
        XCTAssertTrue(live(feed).folders[0].stories.isEmpty)
    }

    func testAClosedLiveFolderOnlySaysHowMuchIsNewAndAnEmptyOneThatNothingIs() {
        let feed = Feed("https://news.example/feed")
        let closed = live(feed, isOpen: false)
        XCTAssertEqual(closed.folders[1].count, 2)
        XCTAssertEqual(closed.rows.prefix(3).map(\.key), ["plain", "news", "last"])
        let empty = live(feed, opened: ["a", "b", "c"])
        XCTAssertEqual(empty.rows[2], .nothingNew(folderId: "news"))
        XCTAssertEqual(empty.folders[1].count, 0)
        XCTAssertEqual(Set(live(feed).rows.map(\.key)).count, live(feed).rows.count)
    }

    func testNothingLandsInALiveFolder() {
        let entries = live(Feed("https://news.example/feed"))
        XCTAssertEqual(entries.rows.map(\.key), ["plain", "news", "news:b", "news:c", "last", "p-docs", "p-news"])
        let line = entries.tabs[0]
        XCTAssertEqual(entries.slot(for: line, in: .pinned, at: 1), .inside(folderId: "plain", first: true))
        for row in 2...5 {
            XCTAssertEqual(
                entries.slot(for: line, in: .pinned, at: row), .beside(entries.pinned[0].anchor, below: false), "\(row)"
            )
        }
        let place = entries.place(forFolder: "plain", in: .pinned, at: 2)
        XCTAssertEqual(place?.targetId, "last", "below the stories, not among them")
        XCTAssertEqual(place?.below, false)
    }

    // MARK: - What plays

    private func tab(_ id: String, playing: Bool, at time: TimeInterval = 0, sound: (String, String) = ("", "")) -> OpenTab {
        OpenTab(id: id, title: id, url: "https://\(id).example/", sound: Sound(
            isPlaying: playing, title: sound.0, artist: sound.1, lastPlayed: Date(timeIntervalSince1970: time)
        ))
    }

    func testWhatPlaysInAnotherTabIsShown() {
        let media = model(layout, [tab("a", playing: true), tab("c")], selected: "c").media

        XCTAssertEqual(media?.entry.tabId, "a")
        XCTAssertEqual(media?.title, "a")
        XCTAssertEqual(media?.detail, "a.example")
        XCTAssertNil(model(layout, [tab("c", playing: true)], selected: "c").media, "it is on screen")
    }

    func testThePageSaysWhatPlays() {
        let media = model(layout, [tab("mail", playing: false, sound: ("Lanterns", "The Night Ferry"))]).media

        XCTAssertEqual(media?.title, "Lanterns")
        XCTAssertEqual(media?.detail, "The Night Ferry")
        XCTAssertEqual(media?.entry.pinId, "p-mail")
    }

    func testPausingTheTabHeardLastDoesNotBringUpAnother() {
        func shown(_ tabs: OpenTab...) -> String? { model(layout, tabs).media?.entry.tabId }

        XCTAssertEqual(shown(tab("a", playing: false, at: 2), tab("b", playing: false, at: 1)), "a")
        XCTAssertEqual(shown(tab("a", playing: false, at: 2), tab("b", playing: true, at: 1)), "b")
    }

    func testBothPagesOfASplitViewAreOnScreen() {
        let split = layout.joining("a", "c")
        XCTAssertNil(model(split, [tab("a", playing: true), tab("c")], selected: "c").media)
    }

    func testPrivateTabsKeepWhatTheyPlayToThemselves() {
        func media(isPrivate: Bool) -> Media? {
            SidebarModel(
                layout: layout, tabs: [tab("a", playing: true)], privateTabs: [tab("x", playing: true)],
                selectedId: nil, isPrivate: isPrivate
            ).media
        }
        XCTAssertEqual(media(isPrivate: false)?.entry.tabId, "a")
        XCTAssertEqual(media(isPrivate: true)?.entry.tabId, "x")
    }

    func testTheScriptsAreThere() {
        XCTAssertFalse(MediaScripts.watch.isEmpty)
        XCTAssertFalse(MediaScripts.hooks.isEmpty)
    }

    func testAnEntryKnowsWhetherItsSiteIsAtHome() {
        let tied = layout.openingSite(of: "https://docs.example", in: "home").openingSite(of: "https://b.example", in: "work")
        let tabs = [tab("a"), tab("b"), tab("c"), tab("mail")]
        let result = model(tied, tabs, privateTabs: [tab("x")])

        XCTAssertEqual(result.spaces[0].pinned.map(\.anchor.isSiteAtHome), [true, false])
        XCTAssertEqual(result.spaces[0].tabs.map(\.anchor.isSiteAtHome), [false, false])
        // These are in no Space, or in all of them.
        XCTAssertNil(result.essentials[0].isSiteAtHome)
        XCTAssertNil(result.privateTabs[0].isSiteAtHome)
        XCTAssertNil(model(tied.removingSpace("work"), tabs).spaces[0].tabs[0].anchor.isSiteAtHome)
    }
}
