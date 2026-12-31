// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import XCTest
@testable import Client

@MainActor
final class FloatingCardTests: XCTestCase {
    nonisolated override func setUp() async throws {
        try await super.setUp()
        // The icon of the site asks for the app's services, maybe after the test is over.
        await DependencyHelperMock().bootstrapDependencies(injectedProfile: MockProfile.unmanaged())
    }

    /// Lays out the editor of a Space that has a site, and returns the card in it.
    private func card(in size: CGSize) throws -> UIView {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString)/spaces.json")
        let work = Space("Work", symbol: "WORK", field: Preset.tide.field, id: "work")
        let spaces = Spaces(file: file, delay: 60, initial: {
            Layout(spaces: [work], activeId: "work", sites: ["tracker.example": "work"])
        })
        let editor = SpaceEditor(work, of: spaces, isDark: false)
        editor.view.frame = CGRect(origin: .zero, size: size)
        editor.view.layoutIfNeeded()
        return try XCTUnwrap(editor.view.subviews.first { $0.accessibilityViewIsModal })
    }

    func testACardFitsTheScreenOfAPhone() throws {
        let card = try card(in: CGSize(width: 402, height: 874))

        XCTAssertEqual(card.frame.minX, Sizes.gap, accuracy: 0.5)
        XCTAssertEqual(card.frame.maxX, 402 - Sizes.gap, accuracy: 0.5)
    }

    func testACardIsNotAsWideAsATablet() throws {
        let card = try card(in: CGSize(width: 1032, height: 1376))

        XCTAssertEqual(card.frame.width, 480, accuracy: 0.5)
        XCTAssertEqual(card.frame.midX, 516, accuracy: 0.5)
    }
}
