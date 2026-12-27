// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import XCTest

final class ColorsTests: XCTestCase {
    private static let fields: [(String, ColorField)] =
        Preset.allCases.map { ($0.rawValue, $0.field) }
        + [0, 0.5, 1].flatMap { depth in
            stride(from: 0.0, to: 360, by: 15).flatMap { hue in
                Harmony.allCases.map { harmony in
                    ("\(harmony) at \(hue), depth \(depth)", ColorField(harmony.tints(from: Tint(hue, 1)), depth: depth))
                }
            }
        }
        + [("no colour", ColorField())]

    private func eachLook(_ check: (String, ColorField, Scheme) -> Void) {
        for (name, field) in Self.fields {
            for isDark in [false, true] {
                check("\(name), dark \(isDark)", field, Scheme(field: field, isDark: isDark))
            }
        }
    }

    func testTextCanBeReadOnEverySpaceWhateverItsColours() {
        eachLook { name, field, scheme in
            for x in 0...4 {
                for y in 0...4 {
                    let tone: Tone = scheme.isDark ? .ink : .paper
                    let ground = field.color(x: Double(x) / 4, y: Double(y) / 4, tone: tone).color
                    let button = scheme.pebble.over(ground)
                    assertContrast("\(name): text", 7, scheme.ink, ground)
                    assertContrast("\(name): muted text", 4.5, scheme.inkMuted, ground)
                    assertContrast("\(name): faint icon", 2.9, scheme.inkFaint, ground)
                    assertContrast("\(name): muted text on a button", 4.5, scheme.inkMuted, button)
                }
            }
        }
    }

    func testTextCanBeReadOnPanelsAndButtons() {
        eachLook { name, _, scheme in
            assertContrast("\(name): panel", 7, scheme.onPanel, scheme.panel)
            assertContrast("\(name): raised panel", 7, scheme.onPanel, scheme.panelRaised)
            assertContrast("\(name): muted on panel", 4.5, scheme.onPanelMuted, scheme.panel)
            assertContrast("\(name): muted on raised panel", 4.5, scheme.onPanelMuted, scheme.panelRaised)
            assertContrast("\(name): accent on panel", 4.5, scheme.accent, scheme.panel)
            assertContrast("\(name): on accent", 4.5, scheme.onAccent, scheme.accent)
        }
    }

    func testAHarmonyIsRecognisedAgain() {
        for harmony in Harmony.allCases {
            XCTAssertEqual(Harmony.of(harmony.tints(from: Tint(350, 0.6))), harmony)
        }
        XCTAssertNil(Harmony.of([]))
        XCTAssertNil(Harmony.of([Tint(0, 0.5), Tint(77, 0.5)]))
    }

    func testHuesAreCloseAcrossTheSeamOfTheWheel() {
        XCTAssertEqual(hueDistance(350, 10), 20, accuracy: 0.01)
        XCTAssertEqual(hueDistance(0, 180), 180, accuracy: 0.01)
    }

    func testAColourTheScreenCannotShowKeepsItsLightnessAndHue() {
        let loud = Lab(lightness: 0.7, chroma: 0.4, hue: 150)
        XCTAssertEqual(loud.displayable.l, loud.l)
        XCTAssertEqual(loud.displayable.hue, loud.hue, accuracy: 0.01)
        XCTAssertLessThan(loud.displayable.chroma, loud.chroma)
    }

    func testTexturesAreTheSameEveryTimeAndStayFaint() throws {
        XCTAssertNil(Texture.none.tile(strength: 1))
        for texture in Texture.allCases where texture != .none {
            XCTAssertNil(texture.tile(strength: 0))
            let tile = try XCTUnwrap(texture.tile(strength: 1))
            XCTAssertEqual(tile.count, Texture.tileSize * Texture.tileSize)
            XCTAssertEqual(tile, texture.tile(strength: 1))
            XCTAssertLessThan(tile.map(abs).max() ?? 1, 0.25)
            XCTAssertGreaterThan(tile.max() ?? 0, 0.05)
            XCTAssertLessThan(tile.min() ?? 0, -0.05)
        }
    }

    func testEveryPresetHasAName() {
        for preset in Preset.allCases { XCTAssertFalse(preset.name.contains("preset."), preset.name) }
    }

    /// `foreground` may be translucent.
    private func assertContrast(_ what: String, _ atLeast: Double, _ foreground: Color, _ ground: Color) {
        let contrast = foreground.over(ground).contrast(with: ground)
        XCTAssertGreaterThanOrEqual(contrast, atLeast, what)
    }
}
