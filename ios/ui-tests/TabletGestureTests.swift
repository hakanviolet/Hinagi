// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import XCTest

/// Uses Hinagi on an iPad the way a hand would. Every step of note leaves a picture.
@available(iOS 16.4, *)
@MainActor
final class TabletGestureTests: XCTestCase {
    private let app = XCUIApplication()
    private var pages: PageServer?
    private var handle: XCUIElement { app.buttons["Split view options"] }
    /// Finds the tab of the page behind the link. Until the page is there its tab goes by the address.
    private var isOther: NSPredicate {
        NSPredicate(
            format: "identifier == 'Hinagi.entry' AND (label == 'Example Domains' OR label CONTAINS %@)",
            PageServer.otherSite
        )
    }

    override func tearDown() async throws {
        pages?.stop()
        try await super.tearDown()
    }

    func testTwoPagesShareTheScreen() throws {
        try start()
        openLink("Open in split view")
        XCTAssertTrue(handle.waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons[PageServer.site].exists)
        XCTAssertGreaterThan(handle.frame.width, handle.frame.height)

        let before = handle.frame.midY
        let middle = handle.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        middle.press(forDuration: 0.2, thenDragTo: middle.withOffset(CGVector(dx: 0, dy: 200)))
        picture("split-resized")
        XCTAssertEqual(handle.frame.midY, before + 200, accuracy: 30)

        // The address is the one of the page that was touched last.
        handle.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
            .withOffset(CGVector(dx: 250, dy: 150)).tap()
        XCTAssertTrue(app.buttons[PageServer.otherSite].waitForExistence(timeout: 10))
        picture("split-other-page")

        XCUIDevice.shared.orientation = .landscapeLeft
        wait { self.handle.frame.height > self.handle.frame.width }
        picture("split-landscape")

        // The larger page was at the start, and takes its size along.
        let old = handle.frame.midX
        handle.tap()
        app.buttons["Swap pages"].tap()
        wait { self.handle.frame.midX < old - 100 }
        picture("split-swapped")

        handle.tap()
        app.buttons["Close split view"].tap()
        XCTAssertTrue(handle.waitForNonExistence(timeout: 5))
        picture("split-closed")
    }

    func testTheSidebarCanBePutAway() throws {
        try start()
        XCTAssertTrue(app.buttons[PageServer.site].waitForExistence(timeout: 10))
        app.buttons["Hide the sidebar"].tap()
        XCTAssertTrue(app.buttons["Options for Personal"].waitForNonExistence(timeout: 5))
        picture("compact")

        app.buttons["Show the sidebar"].tap()
        XCTAssertTrue(app.buttons["Options for Personal"].waitForExistence(timeout: 5))
        picture("docked-again")
    }

    func testTheSidebarIsPulledToTheNextSpace() throws {
        try start()
        wait { self.isInFront("Options for Personal") }
        pullSidebar(from: 260, to: 30)
        wait { self.isInFront("Options for Work") }
        picture("next-space")

        pullSidebar(from: 40, to: 270)
        wait { self.isInFront("Options for Personal") }
    }

    func testWindowsHaveTheirOwnTabs() throws {
        try start()
        openLink("Open in new window")
        // The home page lists visited sites by name too, so this only looks at the sidebar.
        let hasOther = "identifier == 'Hinagi.entry' AND label == 'Example Domain'"
        let new = app.windows.containing(isOther).firstMatch
        XCTAssertTrue(new.waitForExistence(timeout: 60))
        _ = new.links["Domains"].waitForExistence(timeout: 60)
        picture("new-window")
        XCTAssertTrue(new.buttons[PageServer.otherSite].exists)
        // The old window is still there, behind this one.
        XCTAssertFalse(new.buttons.matching(NSPredicate(format: hasOther)).firstMatch.exists)
    }

    func testSitesGoIntoFoldersAndPairsStayTogether() throws {
        try start()
        let example = app.buttons["Example Domain"]
        XCTAssertTrue(example.waitForExistence(timeout: 20))
        app.buttons["Options for Personal"].firstMatch.tap()
        app.buttons["New folder"].tap()
        name("News")
        let folder = app.descendants(matching: .any)["News"].firstMatch
        XCTAssertTrue(folder.waitForExistence(timeout: 5))
        picture("folder-new")

        // On the folder itself, a tab goes into it.
        carry(example, to: folder, dy: 0.5) {
            example.frame.minX > folder.frame.minX + 10 && abs(example.frame.midY - folder.frame.midY) < 60
        }
        picture("folder-filled")
        folder.tap()
        wait { folder.value as? String == "Closed" }
        XCTAssertTrue(example.exists, "The page on screen stays in view")
        folder.tap()
        wait { folder.value as? String == "Open" }

        example.press(forDuration: 1)
        XCTAssertTrue(app.buttons["Rename"].waitForExistence(timeout: 5))
        picture("entry-menu")
        app.buttons["Rename"].tap()
        name("Mine")
        let mine = app.buttons["Mine"]
        XCTAssertTrue(mine.waitForExistence(timeout: 5))

        // The other page is in another part of the sidebar at first.
        openLink("Open in split view")
        XCTAssertTrue(handle.waitForExistence(timeout: 20))
        let other = app.buttons.matching(isOther).firstMatch
        XCTAssertTrue(other.waitForExistence(timeout: 20))
        wait { other.value as? String == "In split view with Mine" }
        picture("pair-apart")

        // The sidebar has to notice what the page is called, although it is not the selected one.
        XCTAssertTrue(app.buttons["Example Domains"].waitForExistence(timeout: 30))
        carry(other, to: mine, dy: 0.9) { abs(other.frame.midY - mine.frame.midY - mine.frame.height) < 3 }
        picture("pair-in-folder")

        // Whichever of them is picked up, both of them leave.
        let newTab = app.descendants(matching: .any)["New tab"].firstMatch
        // Downwards the finger has to be on its way before the menu opens there. When that is depends on how busy the
        // machine is. It stops next to where the menu would be, so that it never picks something from that.
        // That is at the edge of the page too, which must not turn to the next Space.
        for delay in [0.6, 0.7, 0.8] where mine.exists {
            carry(other, to: newTab, dx: 0.97, dy: 1.6, after: delay, speed: 500)
            if !mine.waitForNonExistence(timeout: 5) { closeMenu() }
        }
        wait { mine.exists == false && example.exists && example.frame.minY > newTab.frame.midY }
        wait { abs(other.frame.midY - example.frame.midY - example.frame.height) < 3 }
        picture("pair-of-tabs")
        example.tap()
        XCTAssertTrue(app.buttons[PageServer.site].waitForExistence(timeout: 5))
        other.tap()
        XCTAssertTrue(app.buttons[PageServer.otherSite].waitForExistence(timeout: 5))
    }

    func testTheArchiveIsInTheMenu() throws {
        try start()
        app.buttons["Bookmarks, history and more"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Archived tabs"].waitForExistence(timeout: 5))
        picture("places")
        app.buttons["Archived tabs"].tap()
        XCTAssertTrue(app.staticTexts["Nothing in the archive"].waitForExistence(timeout: 5))
        app.buttons["7 days"].tap()
        wait { self.app.buttons["7 days"].isSelected && !self.app.buttons["Off"].isSelected }
        picture("archive-empty")
        app.buttons["Off"].tap()
        wait { self.app.buttons["Off"].isSelected }
        app.buttons["Done"].tap()
        XCTAssertTrue(app.staticTexts["Nothing in the archive"].waitForNonExistence(timeout: 5))
    }

    // MARK: - Steps

    /// Answers the question for a name. The old one is selected, so typing replaces it.
    private func name(_ name: String) {
        XCTAssertTrue(app.alerts.textFields.firstMatch.waitForExistence(timeout: 5))
        wait { self.app.keyboards.firstMatch.exists || self.app.alerts.textFields.firstMatch.isHittable }
        picture("name-\(name)")
        app.alerts.textFields.firstMatch.typeText(name)
        app.alerts.buttons["Done"].tap()
        XCTAssertTrue(app.alerts.firstMatch.waitForNonExistence(timeout: 5))
    }

    /// Picks up a row and lets it go at another one, `dy` of its height below its top. A busy machine needs a moment
    /// until the row has caught up with the finger.
    private func carry(
        _ row: XCUIElement, to target: XCUIElement, dx: CGFloat = 0.4, dy: CGFloat,
        after delay: TimeInterval = 0.8, speed: CGFloat = 100
    ) {
        row.coordinate(withNormalizedOffset: CGVector(dx: 0.4, dy: 0.5)).press(
            forDuration: delay,
            thenDragTo: target.coordinate(withNormalizedOffset: CGVector(dx: dx, dy: dy)),
            withVelocity: XCUIGestureVelocity(rawValue: speed),
            thenHoldForDuration: 3
        )
    }

    /// The same until it has worked. If the machine notices too late that the finger moves, the menu of the row opens.
    private func carry(
        _ row: XCUIElement, to target: XCUIElement, dy: CGFloat, line: UInt = #line, until hasWorked: () -> Bool
    ) {
        for _ in 1...2 {
            carry(row, to: target, dy: dy)
            if becomes(for: 5, hasWorked) { return }
            closeMenu()
        }
        carry(row, to: target, dy: dy)
        wait(line: line, hasWorked)
    }

    /// Closes the menu of a row if it is open.
    private func closeMenu() {
        guard app.buttons["Duplicate"].exists else { return }
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.3)).tap()
        _ = app.buttons["Duplicate"].waitForNonExistence(timeout: 5)
    }

    private func start() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "This is about the iPad")
        continueAfterFailure = false
        // As long as a menu is open, every step waits a minute for the app to come to rest.
        executionTimeAllowance = 20 * 60
        let pages = try PageServer()
        self.pages = pages
        XCUIDevice.shared.orientation = .portrait
        app.launchArguments = [
            "FIREFOX_TEST", "FIREFOX_CLEAR_PROFILE", "FIREFOX_SKIP_INTRO", "FIREFOX_SKIP_WHATS_NEW",
            "SKIP_DEFAULT_BROWSER_ONBOARDING", "FIREFOX_SKIP_TERMS_OF_USE",
        ]
        app.launch()
        XCTAssertTrue(app.descendants(matching: .any)["New tab"].firstMatch.waitForExistence(timeout: 60))
        app.open(URL(string: "hinagi-debug://open-url?url=http%3A%2F%2F\(PageServer.site)%3A\(pages.port)")!)
        XCTAssertTrue(app.links["Learn more"].waitForExistence(timeout: 60))
    }

    private func openLink(_ choice: String) {
        let link = app.links["Learn more"]
        // On a busy machine the page may answer too late, and WebKit selects the text of the link instead of opening
        // its menu. A tap below the link takes the selection away.
        for _ in 1...3 {
            link.press(forDuration: 1.5)
            if app.buttons[choice].waitForExistence(timeout: 10) { break }
            link.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
                .withOffset(CGVector(dx: 0, dy: 200)).tap()
        }
        XCTAssertTrue(app.buttons[choice].exists)
        picture("link-menu")
        app.buttons[choice].tap()
    }

    private func pullSidebar(from start: CGFloat, to end: CGFloat) {
        let corner = app.coordinate(withNormalizedOffset: .zero)
        corner.withOffset(CGVector(dx: start, dy: 700))
            .press(forDuration: 0.05, thenDragTo: corner.withOffset(CGVector(dx: end, dy: 700)))
    }

    /// Whether a button can be seen. Unlike `isHittable` this may be asked while things move.
    private func isInFront(_ button: String) -> Bool {
        let window = app.windows.firstMatch.frame
        return app.buttons.matching(identifier: button).allElementsBoundByIndex.contains {
            $0.exists && !$0.frame.isEmpty && window.contains(CGPoint(x: $0.frame.midX, y: $0.frame.midY))
        }
    }

    private func wait(for seconds: TimeInterval = 10, line: UInt = #line, _ condition: () -> Bool) {
        let isMet = becomes(for: seconds, condition)
        if !isMet { picture("line-\(line)") }
        XCTAssertTrue(isMet, line: line)
    }

    private func becomes(for seconds: TimeInterval, _ condition: () -> Bool) -> Bool {
        let end = Date(timeIntervalSinceNow: seconds)
        while !condition(), Date() < end { RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.2)) }
        return condition()
    }

    private func picture(_ name: String) {
        let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }
}
