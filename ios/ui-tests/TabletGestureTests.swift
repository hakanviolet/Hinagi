// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import XCTest

/// Uses Hinagi on an iPad the way a hand would. Every step of note leaves a picture.
@available(iOS 16.4, *)
@MainActor
final class TabletGestureTests: XCTestCase {
    private let app = XCUIApplication()
    private var handle: XCUIElement { app.buttons["Split view options"] }

    func testTwoPagesShareTheScreen() throws {
        try start()
        openLink("Open in split view")
        XCTAssertTrue(handle.waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons["example.com"].exists)
        XCTAssertGreaterThan(handle.frame.width, handle.frame.height)

        let before = handle.frame.midY
        let middle = handle.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        middle.press(forDuration: 0.2, thenDragTo: middle.withOffset(CGVector(dx: 0, dy: 200)))
        picture("split-resized")
        XCTAssertEqual(handle.frame.midY, before + 200, accuracy: 30)

        // The address is the one of the page that was touched last.
        handle.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
            .withOffset(CGVector(dx: 250, dy: 150)).tap()
        XCTAssertTrue(app.buttons["iana.org"].waitForExistence(timeout: 10))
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
        XCTAssertTrue(app.buttons["example.com"].waitForExistence(timeout: 10))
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
        // The home page lists visited sites by name too, so this goes by what only a tab has. Until the page is there its
        // tab goes by the address.
        let hasLink = NSPredicate(format: "label == 'Close Example Domains' OR label BEGINSWITH 'Close https://iana.org'")
        let new = app.windows.containing(hasLink).firstMatch
        XCTAssertTrue(new.waitForExistence(timeout: 60))
        _ = new.links["Domains"].waitForExistence(timeout: 60)
        picture("new-window")
        XCTAssertTrue(new.buttons["iana.org"].exists)
        // The old window is still there, behind this one.
        XCTAssertFalse(new.buttons["Close Example Domain"].exists)
    }

    // MARK: - Steps

    private func start() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "This is about the iPad")
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
        app.launchArguments = [
            "FIREFOX_TEST", "FIREFOX_CLEAR_PROFILE", "FIREFOX_SKIP_INTRO", "FIREFOX_SKIP_WHATS_NEW",
            "SKIP_DEFAULT_BROWSER_ONBOARDING", "FIREFOX_SKIP_TERMS_OF_USE",
        ]
        app.launch()
        XCTAssertTrue(app.descendants(matching: .any)["New tab"].firstMatch.waitForExistence(timeout: 60))
        app.open(URL(string: "hinagi-debug://open-url?url=https%3A%2F%2Fexample.com")!)
        XCTAssertTrue(app.links["Learn more"].waitForExistence(timeout: 60))
    }

    private func openLink(_ choice: String) {
        app.links["Learn more"].press(forDuration: 1.5)
        XCTAssertTrue(app.buttons[choice].waitForExistence(timeout: 10))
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
        let end = Date(timeIntervalSinceNow: seconds)
        while !condition(), Date() < end { RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.2)) }
        XCTAssertTrue(condition(), line: line)
    }

    private func picture(_ name: String) {
        let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }
}
