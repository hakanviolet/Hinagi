// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Network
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
        // The home page lists visited sites by name too, so this only looks at the sidebar. Until the page is there its
        // tab goes by the address.
        let hasLink = "identifier == 'Hinagi.entry' AND (label == 'Example Domains' OR label BEGINSWITH 'https://iana.org')"
        let hasOther = "identifier == 'Hinagi.entry' AND label == 'Example Domain'"
        let new = app.windows.containing(NSPredicate(format: hasLink)).firstMatch
        XCTAssertTrue(new.waitForExistence(timeout: 60))
        _ = new.links["Domains"].waitForExistence(timeout: 60)
        picture("new-window")
        XCTAssertTrue(new.buttons["iana.org"].exists)
        // The old window is still there, behind this one.
        XCTAssertFalse(new.buttons.matching(NSPredicate(format: hasOther)).firstMatch.exists)
    }

    func testSitesGoIntoFoldersAndPairsStayTogether() throws {
        // Nothing goes on for a minute whenever a menu is open, and this opens many.
        executionTimeAllowance = 25 * 60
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
        let isOther = NSPredicate(format: "label == 'Example Domains' OR label BEGINSWITH 'https://iana.org'")
        let other = app.buttons.matching(isOther).firstMatch
        XCTAssertTrue(other.waitForExistence(timeout: 20))
        wait { other.value as? String == "In split view with Mine" }
        picture("pair-apart")

        carry(other, to: mine, dy: 0.9) { abs(other.frame.midY - mine.frame.midY - mine.frame.height) < 3 }
        picture("pair-in-folder")

        // Whichever of them is picked up, both of them leave.
        let newTab = app.descendants(matching: .any)["New tab"].firstMatch
        // Downwards the finger has to be on its way before the menu opens there, or it picks something from that. When
        // that is depends on how busy the machine is.
        for delay in [0.5, 0.6, 0.7] where mine.exists {
            carry(other, to: newTab, dy: 1.6, after: delay)
            _ = mine.waitForNonExistence(timeout: 3)
        }
        wait { mine.exists == false && example.exists && example.frame.minY > newTab.frame.midY }
        wait { abs(other.frame.midY - example.frame.midY - example.frame.height) < 3 }
        picture("pair-of-tabs")
        example.tap()
        XCTAssertTrue(app.buttons["example.com"].waitForExistence(timeout: 5))
        other.tap()
        XCTAssertTrue(app.buttons["iana.org"].waitForExistence(timeout: 5))
    }

    func testALiveFolderFillsItselfAndEmptiesWhenItIsRead() throws {
        // Menus take their time here as well.
        executionTimeAllowance = 20 * 60
        let harbour = try Harbour()
        defer { harbour.close() }
        try start()
        app.buttons["Options for Personal"].firstMatch.tap()
        app.buttons["New live folder"].tap()
        let address = app.textFields["Site, feed or GitHub repository"]
        XCTAssertTrue(address.waitForExistence(timeout: 10))
        wait { self.app.keyboards.firstMatch.exists || address.isHittable }
        picture("feed-address")
        address.typeText("harbour\n")
        XCTAssertTrue(app.staticTexts["There is no feed at this address."].waitForExistence(timeout: 10))
        picture("feed-none")

        // The card is still there, so this can be put right. The page only says where its feed is.
        address.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 7) + harbour.address + "\n")
        func thing(_ name: String) -> XCUIElement { app.descendants(matching: .any)[name].firstMatch }
        let folder = thing("Harbour News")
        XCTAssertTrue(folder.waitForExistence(timeout: 20))
        XCTAssertTrue(address.waitForNonExistence(timeout: 5))
        let stories = app.descendants(matching: .any).matching(identifier: "Hinagi.story")
        wait { stories.count == 2 }
        picture("feed-folder")

        thing("The new pier is open").tap()
        wait(for: 20) { stories.count == 1 }
        XCTAssertTrue(app.buttons["Pier"].waitForExistence(timeout: 20))
        picture("feed-story")

        thing("The lighthouse gets a new lamp after a hundred years, and everybody is invited").press(forDuration: 1)
        XCTAssertTrue(app.buttons["Open as a tab"].waitForExistence(timeout: 20))
        picture("feed-peek")
        app.buttons["Close"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Nothing new"].waitForExistence(timeout: 10))

        folder.press(forDuration: 1)
        XCTAssertTrue(app.buttons["Newest 5"].waitForExistence(timeout: 5))
        picture("feed-menu")
        app.buttons["Keep what I opened"].tap()
        wait { stories.count == 2 }
        picture("feed-kept")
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

    /// Carries a row upwards until it has arrived. The finger rests until the menu is open. If it sets off while that still
    /// opens, the row only comes off the table when the finger is already there, and stays behind. That is also why the
    /// finger takes a few seconds: at the usual speed it arrives in less than half a second.
    private func carry(_ row: XCUIElement, to target: XCUIElement, dy: CGFloat, until hasArrived: () -> Bool) {
        for delay in [1.5, 2.5, 0.8] {
            carry(row, to: target, dy: dy, after: delay, velocity: XCUIGestureVelocity(rawValue: 40))
            for _ in 0..<10 {
                if hasArrived() { return }
                Thread.sleep(forTimeInterval: 0.5)
            }
            picture("left-behind")
            // The menu may still be open. There is nothing in this place but the sidebar.
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.12, dy: 0.8)).tap()
        }
        XCTFail("It could not be carried there")
    }

    /// Picks up a row and lets it go at another one, `dy` of its height below its top.
    private func carry(
        _ row: XCUIElement, to target: XCUIElement, dy: CGFloat, after delay: TimeInterval,
        velocity: XCUIGestureVelocity = .slow
    ) {
        row.coordinate(withNormalizedOffset: CGVector(dx: 0.4, dy: 0.5)).press(
            forDuration: delay,
            thenDragTo: target.coordinate(withNormalizedOffset: CGVector(dx: 0.4, dy: dy)),
            withVelocity: velocity,
            thenHoldForDuration: 1.2
        )
    }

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
        let link = app.links["Learn more"]
        // On a busy machine the page may answer too late, and WebKit selects the text of the link instead of opening its
        // menu. A tap below the link takes the selection away.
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
        let end = Date(timeIntervalSinceNow: seconds)
        while !condition(), Date() < end { RunLoop.current.run(until: Date(timeIntervalSinceNow: 0.2)) }
        let isMet = condition()
        if !isMet { picture("line-\(line)") }
        XCTAssertTrue(isMet, line: line)
    }

    private func picture(_ name: String) {
        let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }
}

/// A small site with a feed, on this machine.
private final class Harbour {
    let address = "http://localhost:8643/"
    private let listener: NWListener

    init() throws {
        listener = try NWListener(using: .tcp, on: 8643)
        listener.newConnectionHandler = { connection in
            connection.start(queue: .global())
            connection.receive(minimumIncompleteLength: 1, maximumLength: 1 << 16) { request, _, _, _ in
                let path = String(decoding: request ?? Data(), as: UTF8.self).split(separator: " ").dropFirst().first
                let answer = Data(Harbour.answer(to: path.map(String.init) ?? "/").utf8)
                connection.send(content: answer, completion: .contentProcessed { _ in connection.cancel() })
            }
        }
        listener.start(queue: .global())
    }

    func close() { listener.cancel() }

    private static func answer(to path: String) -> String {
        let (type, content) = switch path {
        case "/news": ("application/rss+xml", """
            <rss version="2.0"><channel><title>Harbour News</title>
            <item><title>The new pier is open</title><link>/pier</link></item>
            <item><title>The lighthouse gets a new lamp after a hundred years, and everybody is invited</title>
            <link>/lamp</link></item></channel></rss>
            """)
        case "/": ("text/html", """
            <title>Harbour</title><link rel="alternate" type="application/rss+xml" href="/news">
            """)
        default: ("text/html", """
            <meta name="viewport" content="width=device-width"><title>\(path.dropFirst().capitalized)</title><h1>Harbour</h1>
            """)
        }
        return "HTTP/1.1 200 OK\r\nContent-Type: \(type)\r\nContent-Length: \(content.utf8.count)\r\n"
            + "Connection: close\r\n\r\n\(content)"
    }
}
