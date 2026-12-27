// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import XCTest

final class EditingTests: XCTestCase {
    func testColoursAreAddedUpToThree() {
        var field = ColorField([], depth: 0)
        for count in [1, 2, 3, 3] {
            field = field.withOneMore()
            XCTAssertEqual(field.tints.count, count)
        }
        XCTAssertEqual(Set(field.tints.map(\.hue)).count, 3)
        XCTAssertGreaterThan(field.depth, 0.3)
        XCTAssertEqual(field.withOneLess().tints, Array(field.tints.prefix(2)))
        XCTAssertEqual(ColorField().withOneLess().tints, [])
    }

    func testASurpriseIsAlwaysInHarmonyAndKeepsTheTexture() {
        let field = ColorField([], texture: .washi, textureStrength: 0.7)
        for _ in 0..<50 {
            let surprise = field.shuffled()
            XCTAssertNotNil(Harmony.of(surprise.tints))
            XCTAssertTrue((0.58...0.8).contains(surprise.depth))
            XCTAssertEqual(surprise.texture, .washi)
            XCTAssertEqual(surprise.textureStrength, 0.7)
        }
    }

    func testATintIsFoundWhereItIsOnTheWheel() {
        for hue in stride(from: 0.0, to: 360, by: 30) {
            let place = ColorWheel.place(of: Tint(hue, 0.6))
            let tint = ColorWheel.tint(atX: place.x, y: place.y)
            XCTAssertLessThan(hueDistance(tint.hue, hue), 0.001)
            XCTAssertEqual(tint.vivid, 0.6, accuracy: 0.001)
        }
        XCTAssertEqual(ColorWheel.tint(atX: 3, y: 0).vivid, 1)
        XCTAssertGreaterThan(ColorWheel.tint(atX: 0, y: 0).vivid, 0)
    }

    func testTheOthersFollowTheFirstTint() {
        let tints = Harmony.trio.tints(from: Tint(10, 0.5))
        let moved = ColorWheel.moving(0, of: tints, to: Tint(350, 0.8))
        XCTAssertEqual(Harmony.of(moved), .trio)
        XCTAssertEqual(moved[1].vivid, 0.8, accuracy: 0.001)

        let alone = ColorWheel.moving(1, of: tints, to: Tint(200, 1))
        XCTAssertEqual(alone, [tints[0], Tint(200, 1), tints[2]])
        XCTAssertEqual(ColorWheel.moving(0, of: [], to: Tint(5, 1)), [Tint(5, 1)])
    }

    func testTheWheelIsGreyInTheMiddleAndColourfulAtTheRim() {
        let size = 41
        let wheel = ColorWheel.render(size: size)
        func spread(_ color: Color) -> Double {
            max(color.red, color.green, color.blue) - min(color.red, color.green, color.blue)
        }
        XCTAssertEqual(wheel.count, size * size)
        XCTAssertLessThan(spread(wheel[size * size / 2]), 0.05)
        XCTAssertGreaterThan(spread(wheel[size * (size / 2)]), 0.2)
    }

    func testASpaceNeverGoesWithoutAName() {
        let space = Space("Work", symbol: "WORK")
        XCTAssertEqual(space.named("  Studio ").name, "Studio")
        XCTAssertEqual(space.named("   ").name, "Work")
        XCTAssertEqual(space.named(String(repeating: "a", count: 90)).name.count, Space.maxNameLength)
    }

    func testTheLastEmojiThatWasTypedCounts() {
        XCTAssertEqual(Space.emoji(in: "🌿👩‍🚀"), "👩‍🚀")
        XCTAssertEqual(Space.emoji(in: "🇹🇷"), "🇹🇷")
        XCTAssertEqual(Space.emoji(in: "❤️ a"), "❤️")
        XCTAssertNil(Space.emoji(in: "a1"))
        XCTAssertNil(Space.emoji(in: ""))
    }
}
