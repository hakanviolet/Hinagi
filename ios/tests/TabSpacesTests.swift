// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import WebKit
import XCTest
@testable import Client

@MainActor
final class TabSpacesTests: TabManagerTestsBase {
    private let homeId = UUID().uuidString
    private let workId = UUID().uuidString

    nonisolated override func tearDown() async throws {
        try await super.tearDown()
        // What a test has set going may still ask for the app's services when it is over.
        await DependencyHelperMock().bootstrapDependencies(injectedProfile: MockProfile.unmanaged())
    }

    private func makeSpaces() -> Spaces {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString)/spaces.json")
        return Spaces(file: file, delay: 60, initial: {
            Layout(
                spaces: [
                    Space("Home", symbol: "SUN", field: Preset.dawn.field, id: homeId),
                    Space("Work", symbol: "WORK", field: Preset.tide.field, ownLogins: true, id: workId),
                ],
                activeId: homeId
            )
        })
    }

    private func makeManager(_ spaces: Spaces, window: UUID? = nil) -> TabManagerImplementation {
        TabManagerImplementation(
            profile: mockProfile,
            imageStore: mockDiskImageStore,
            uuid: ReservedWindowUUID(uuid: window ?? tabWindowUUID, isNew: false),
            tabDataStore: mockTabStore,
            tabSessionStore: mockSessionStore,
            themeManager: mockThemeManager,
            spaces: spaces
        )
    }

    private func open(_ manager: TabManagerImplementation, after parent: Tab? = nil, isPrivate: Bool = false) -> Tab {
        let request = URLRequest(url: URL(string: "https://example.com")!)
        let tab = manager.addTab(request, afterTab: parent, zombie: true, isPrivate: isPrivate)
        manager.selectTab(tab)
        return tab
    }

    func testTabsAreFiledInTheSpaceInFront() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        let second = open(manager)

        XCTAssertEqual(spaces.layout.home(of: first.tabUUID), homeId)
        XCTAssertEqual(spaces.layout.home(of: second.tabUUID), workId)
    }

    func testATabIsFiledWhereItsParentIs() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let parent = open(manager)
        spaces.edit { $0.activating(workId) }
        let child = manager.addTab(nil, afterTab: parent, zombie: true)

        XCTAssertEqual(spaces.layout.home(of: child.tabUUID), homeId)
        XCTAssertEqual(spaces.layout.activeId, workId)
    }

    func testPrivateTabsBelongToNoSpace() {
        let spaces = makeSpaces()
        let tab = open(makeManager(spaces), isPrivate: true)

        XCTAssertNil(spaces.layout.home(of: tab.tabUUID))
        XCTAssertTrue(spaces.layout.recent.isEmpty)
    }

    func testSelectingATabBringsItsSpaceForward() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        let second = open(manager)
        manager.selectTab(first)

        XCTAssertEqual(spaces.layout.activeId, homeId)
        XCTAssertEqual(spaces.layout.recent, [homeId: first.tabUUID, workId: second.tabUUID])
    }

    func testClosingTheTabInFrontSelectsOneFromTheSameSpace() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        _ = open(manager)
        spaces.edit { $0.activating(homeId) }
        let last = open(manager)
        manager.removeTab(last.tabUUID)

        XCTAssertEqual(manager.selectedTab, first)
        XCTAssertEqual(spaces.layout.activeId, homeId)
    }

    func testClosingTheLastTabOfASpaceDoesNotJumpToAnotherSpace() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        let second = open(manager)
        manager.removeTab(second.tabUUID)

        XCTAssertNotEqual(manager.selectedTab, first)
        XCTAssertEqual(manager.normalTabs.count, 2)
        XCTAssertEqual(spaces.layout.home(of: manager.selectedTab!.tabUUID), workId)
        XCTAssertEqual(spaces.layout.activeId, workId)
    }

    func testClosingTheLastPrivateTabReturnsToTheSpaceInFront() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        _ = open(manager)
        manager.selectTab(first)
        let hidden = open(manager, isPrivate: true)
        manager.removeTab(hidden.tabUUID)

        XCTAssertEqual(manager.selectedTab, first)
        XCTAssertEqual(spaces.layout.activeId, homeId)
    }

    func testASpaceComesForwardWithTheTabLastLookedAtThere() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        _ = open(manager)
        manager.selectTab(first)
        manager.showSpace(workId)

        XCTAssertEqual(manager.normalTabs.count, 3)
        XCTAssertEqual(spaces.layout.home(of: manager.selectedTab!.tabUUID), workId)

        manager.showSpace(homeId)

        XCTAssertEqual(manager.selectedTab, first)
        XCTAssertEqual(spaces.layout.activeId, homeId)
    }

    func testATabThatMovesToASpaceWithItsOwnLoginsIsLoadedAnewThere() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        let second = open(manager)
        let moved = manager.refile(second) { $0.movingTab(second.tabUUID, to: workId) }

        XCTAssertNotEqual(moved, second)
        XCTAssertEqual(manager.selectedTab, moved)
        XCTAssertEqual(manager.normalTabs, [first, moved])
        XCTAssertEqual(moved?.url, URL(string: "https://example.com"))
        XCTAssertEqual(spaces.layout.home(of: moved!.tabUUID), workId)
        XCTAssertEqual(spaces.layout.activeId, workId)
    }

    func testAPinnedSiteOpensInItsPlace() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.pinning(first.tabUUID, url: "https://example.com", title: "Example", essential: false) }
        manager.removeTab(first.tabUUID)
        spaces.edit { $0.activating(workId) }
        let tab = manager.wake(spaces.layout.pins[0], select: true)

        XCTAssertEqual(manager.selectedTab, tab)
        XCTAssertEqual(spaces.layout.pins.map(\.tabId), [tab?.tabUUID])
        XCTAssertEqual(spaces.layout.activeId, homeId)
    }

    func testClosingTheTabsOfASpaceLeavesPinnedOnesAndOtherSpaces() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let pinned = open(manager)
        spaces.edit { $0.pinning(pinned.tabUUID, url: "https://example.com", title: "Example", essential: false) }
        spaces.edit { $0.activating(workId) }
        let other = open(manager)
        spaces.edit { $0.activating(homeId) }
        _ = open(manager)
        _ = open(manager)
        manager.closeTabs(in: homeId)

        XCTAssertEqual(manager.normalTabs, [pinned, other, manager.selectedTab])
        XCTAssertEqual(manager.selectedTab?.isFxHomeTab, true)
        XCTAssertEqual(spaces.layout.activeId, homeId)
    }

    func testDeletingASpaceClosesItsTabs() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        _ = open(manager)
        manager.removeSpace(workId)

        XCTAssertEqual(manager.normalTabs, [first])
        XCTAssertEqual(manager.selectedTab, first)
        XCTAssertEqual(spaces.layout.spaces.map(\.id), [homeId])
    }

    func testASwipeFollowsTheSidebarAndStaysInTheSpace() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let old = open(manager)
        spaces.edit { $0.activating(workId) }
        _ = open(manager)
        spaces.edit { $0.activating(homeId) }
        let pinned = open(manager)
        spaces.edit { $0.pinning(pinned.tabUUID, url: "https://example.com", title: "Example", essential: false) }
        let new = open(manager)

        XCTAssertEqual(manager.tabsToSwipe, [pinned, new, old])
    }

    func testTheEmptyPageComesAfterTheLastTab() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        let blank = manager.addTab()
        let second = open(manager)

        XCTAssertTrue(blank.isFxHomeTab)
        XCTAssertEqual(manager.tabsToSwipe, [second, first, blank])

        manager.selectTab(blank)
        XCTAssertEqual(manager.tabsToSwipe, [second, first, blank])
    }

    func testASwipeGoesThroughPrivateTabsInTheOrderOfTheSidebar() {
        let manager = makeManager(makeSpaces())
        _ = open(manager)
        let first = open(manager, isPrivate: true)
        let second = open(manager, isPrivate: true)

        XCTAssertEqual(manager.tabsToSwipe, [second, first])
    }

    func testASwipeSkipsThePageThatIsOnScreenAlready() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        let second = open(manager)
        let third = open(manager)
        spaces.edit { $0.joining(third.tabUUID, second.tabUUID) }

        XCTAssertEqual(manager.tabsToSwipe, [third, first])
    }

    func testTabsMoveNextToEachOther() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let tabs = (0..<3).map { _ in open(manager) }

        // The sidebar lists them from the last to the first.
        manager.move(tabs[0], nextTo: tabs[2], below: false)
        XCTAssertEqual(manager.normalTabs, [tabs[1], tabs[2], tabs[0]])

        manager.move(tabs[0], nextTo: tabs[2], below: true)
        XCTAssertEqual(manager.normalTabs, [tabs[1], tabs[0], tabs[2]])
    }

    func testOnlyASpaceWithItsOwnLoginsHasItsOwnCookies() throws {
        guard #available(iOS 17.0, *) else { throw XCTSkip("Needs iOS 17") }
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        spaces.edit { $0.activating(workId) }
        let second = open(manager)

        XCTAssertNil(first.webView?.configuration.websiteDataStore.identifier)
        XCTAssertEqual(second.webView?.configuration.websiteDataStore.identifier?.uuidString, workId)
    }

    func testAPageThatIsPeekedAtIsNoTab() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let parent = open(manager)
        let peeked = manager.peekTab(from: parent, delegate: nil)

        XCTAssertNotNil(peeked.webView)
        XCTAssertEqual(manager.normalTabs, [parent])
        XCTAssertNil(spaces.layout.home(of: peeked.tabUUID))
    }

    func testAPeekedPageThatIsKeptLandsNextToItsParent() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let parent = open(manager)
        let other = open(manager)
        manager.selectTab(parent)
        let peeked = manager.peekTab(from: parent, delegate: nil)
        let page = peeked.webView
        manager.keep(peeked, nextTo: parent)

        XCTAssertEqual(manager.normalTabs, [parent, peeked, other])
        XCTAssertEqual(manager.selectedTab, peeked)
        XCTAssertTrue(peeked.webView === page)
        XCTAssertEqual(spaces.layout.home(of: peeked.tabUUID), homeId)
    }

    func testAPeekedPageHasTheCookiesOfItsParent() throws {
        guard #available(iOS 17.0, *) else { throw XCTSkip("Needs iOS 17") }
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        spaces.edit { $0.activating(workId) }
        let parent = open(manager)
        let peeked = manager.peekTab(from: parent, delegate: nil)
        let hidden = manager.peekTab(from: open(manager, isPrivate: true), delegate: nil)

        XCTAssertEqual(peeked.webView?.configuration.websiteDataStore.identifier?.uuidString, workId)
        XCTAssertEqual(hidden.webView?.configuration.websiteDataStore.isPersistent, false)
    }

    func testTheThemeFollowsTheSpace() {
        let spaces = makeSpaces()
        let home = SpaceTheme.current(.light, of: spaces)
        spaces.edit { $0.activating(workId) }
        let work = SpaceTheme.current(.light, of: spaces)

        XCTAssertEqual(home.field, Preset.dawn.field)
        XCTAssertEqual(work.field, Preset.tide.field)
        XCTAssertNotEqual(home.colors.actionPrimary, work.colors.actionPrimary)
        XCTAssertTrue(SpaceTheme.current(.dark, of: spaces).isDark)
        XCTAssertEqual(SpaceTheme.current(.privateMode, of: spaces).type, .privateMode)
    }

    // MARK: - Two pages at once and several windows

    func testOfTwoPagesTheOtherOneStays() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let first = open(manager)
        _ = open(manager)
        let last = open(manager)
        spaces.edit { $0.joining(first.tabUUID, last.tabUUID) }
        manager.removeTab(last.tabUUID)

        XCTAssertTrue(manager.selectedTab === first)
    }

    func testAPageCanBeLoadedWithoutBeingSelected() {
        let manager = makeManager(makeSpaces())
        let sleeping = manager.addTab(URLRequest(url: URL(string: "https://example.com")!), zombie: true)
        let selected = open(manager)
        XCTAssertNil(sleeping.webView)
        manager.load(sleeping)

        XCTAssertNotNil(sleeping.webView)
        XCTAssertTrue(manager.selectedTab === selected)
    }

    func testEveryWindowStaysInItsSpace() {
        let spaces = makeSpaces()
        let left = makeManager(spaces.window("left"), window: UUID())
        let right = makeManager(spaces.window("right"), window: UUID())
        _ = open(left)
        _ = open(right)
        left.showSpace(workId)

        XCTAssertEqual(left.spaces.layout.activeId, workId)
        XCTAssertEqual(right.spaces.layout.activeId, homeId)
    }

    func testADeletedSpaceIsClosedInAllWindows() {
        let spaces = makeSpaces()
        let left = makeManager(spaces.window("left"), window: UUID())
        let right = makeManager(spaces.window("right"), window: UUID())
        let kept = open(left)
        right.showSpace(workId)
        let gone = open(right)
        left.removeSpace(workId, others: [left, right])

        XCTAssertFalse(right.tabs.contains { $0 === gone })
        XCTAssertTrue(left.tabs.contains { $0 === kept })
        XCTAssertEqual(right.spaces.layout.activeId, homeId)
        XCTAssertEqual(right.selectedTab.flatMap { spaces.layout.home(of: $0.tabUUID) }, homeId)
    }

    // MARK: - Sites that always open in the same Space

    private func openLink(_ manager: TabManagerImplementation, after parent: Tab? = nil, isPrivate: Bool = false) -> Tab {
        let request = URLRequest(url: URL(string: "https://tracker.example/7")!)
        let tab = manager.addTab(request, afterTab: parent, zombie: true, isPrivate: isPrivate)
        manager.selectTab(tab)
        return tab
    }

    func testALinkOpensInTheSpaceOfItsSite() {
        let spaces = makeSpaces()
        spaces.edit { $0.openingSite(of: "https://tracker.example", in: workId) }
        let manager = makeManager(spaces)
        let other = open(manager)
        let tab = openLink(manager)

        XCTAssertEqual(spaces.layout.home(of: other.tabUUID), homeId)
        XCTAssertEqual(spaces.layout.home(of: tab.tabUUID), workId)
        XCTAssertEqual(spaces.layout.activeId, workId)
    }

    func testLinksOnAPageStayInItsSpace() {
        let spaces = makeSpaces()
        spaces.edit { $0.openingSite(of: "https://tracker.example", in: workId) }
        let manager = makeManager(spaces)
        let child = openLink(manager, after: open(manager))
        let hidden = openLink(manager, isPrivate: true)

        XCTAssertEqual(spaces.layout.home(of: child.tabUUID), homeId)
        XCTAssertNil(spaces.layout.home(of: hidden.tabUUID))
        XCTAssertEqual(spaces.layout.activeId, homeId)
    }

    func testWhatHasAPlaceGoesThere() {
        let spaces = makeSpaces()
        spaces.edit { $0.openingSite(of: "https://tracker.example", in: workId) }
        let manager = makeManager(spaces)
        let tab = spaces.opening(in: .space(homeId)) { openLink(manager) }

        XCTAssertEqual(spaces.layout.home(of: tab.tabUUID), homeId)
    }

    func testAPageThatIsOpenElsewhereDoesNotStandInForASite() {
        let spaces = makeSpaces()
        let manager = makeManager(spaces)
        let url = URL(string: "https://tracker.example/7")!
        let tab = openLink(manager)
        let hidden = openLink(manager, isPrivate: true)
        XCTAssertFalse(manager.tabSpaces.leadsAway(url, from: tab))
        spaces.edit { $0.openingSite(of: "https://tracker.example", in: workId) }

        XCTAssertTrue(manager.tabSpaces.leadsAway(url, from: tab))
        XCTAssertFalse(manager.tabSpaces.leadsAway(url, from: hidden))
        spaces.edit { $0.movingTab(tab.tabUUID, to: workId) }
        XCTAssertFalse(manager.tabSpaces.leadsAway(url, from: tab))
    }
}
