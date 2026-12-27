// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import WebKit
import XCTest
@testable import Client

@MainActor
final class SplitViewTests: XCTestCase {
    private let tall = CGRect(x: 0, y: 0, width: 400, height: 808)
    private let wide = CGRect(x: 0, y: 0, width: 808, height: 400)

    func testPagesAreStackedWhereThereIsMoreHeight() {
        let stacked = PaneLayout(in: tall, share: 0.25, isMirrored: false)
        XCTAssertEqual(stacked.first, CGRect(x: 0, y: 0, width: 400, height: 200))
        XCTAssertEqual(stacked.second, CGRect(x: 0, y: 208, width: 400, height: 600))
        XCTAssertEqual(PaneLayout(in: tall, share: 0.25, isMirrored: true), stacked)

        let beside = PaneLayout(in: wide, share: 0.25, isMirrored: false)
        XCTAssertEqual(beside.first, CGRect(x: 0, y: 0, width: 200, height: 400))
        XCTAssertEqual(beside.second, CGRect(x: 208, y: 0, width: 600, height: 400))
    }

    func testTheFirstPageIsOnTheRightInLanguagesThatStartThere() {
        let layout = PaneLayout(in: wide, share: 0.25, isMirrored: true)

        XCTAssertEqual(layout.first, CGRect(x: 608, y: 0, width: 200, height: 400))
        XCTAssertEqual(layout.second, CGRect(x: 0, y: 0, width: 600, height: 400))
    }

    func testTheHandleStaysBelowTheFinger() {
        for isMirrored in [false, true] {
            let share = PaneLayout.share(at: CGPoint(x: 204, y: 100), in: wide, isMirrored: isMirrored)
            let layout = PaneLayout(in: wide, share: share, isMirrored: isMirrored)

            XCTAssertEqual(min(layout.first.maxX, layout.second.maxX), 200)
        }
        XCTAssertEqual(PaneLayout.share(at: CGPoint(x: 0, y: 404), in: tall, isMirrored: false), 0.5)
    }

    func testAPageStaysWhereItIsWhenTheOtherOneIsUsed() {
        let panes = Panes()
        panes.frame = tall
        let (upper, lower) = (WKWebView(), WKWebView())
        panes.put(upper)
        panes.layoutIfNeeded()
        XCTAssertEqual(upper.frame, tall)

        panes.putAside(lower, isFrontFirst: true, share: 0.5)
        panes.layoutIfNeeded()
        let frames = [upper.frame, lower.frame]
        XCTAssertEqual(frames[1], CGRect(x: 0, y: 408, width: 400, height: 400))

        panes.put(lower)
        panes.layoutIfNeeded()
        XCTAssertTrue(panes.front === lower)
        XCTAssertTrue(panes.side === upper)
        XCTAssertEqual([upper.frame, lower.frame], frames)

        panes.putAside(nil, isFrontFirst: true, share: 0.5)
        panes.layoutIfNeeded()
        XCTAssertNil(upper.superview)
        XCTAssertEqual(lower.frame, tall)
    }

    func testTheSidebarOnlyDocksWhereThePageStaysWideEnough() {
        let content = UIViewController()
        let frame = WindowFrame(content)
        frame.view.frame = CGRect(x: 0, y: 0, width: 1000, height: 800)
        frame.dock(UIViewController(), animated: false)

        XCTAssertTrue(frame.isDocked)
        XCTAssertEqual(content.view.frame, CGRect(x: 300, y: 0, width: 692, height: 792))

        frame.dock(nil, animated: false)
        XCTAssertFalse(frame.isDocked)
        XCTAssertEqual(content.view.frame, frame.view.bounds)
        XCTAssertTrue(frame.children == [content])
    }
}
