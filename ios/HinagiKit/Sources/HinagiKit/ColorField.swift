// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// One colour of a Space, as picked on the colour wheel.
public struct Tint: Hashable, Codable, Sendable {
    /// Angle on the wheel in degrees.
    public var hue: Double
    /// Distance from the centre of the wheel, 0 (grey) to 1 (as colourful as Hinagi goes).
    public var vivid: Double

    public init(_ hue: Double, _ vivid: Double) {
        self.hue = hue
        self.vivid = vivid
    }

    /// The tint as it looks when it soaks into paper or ink.
    public func dye(_ tone: Tone, lift: Double = 0) -> Lab {
        Lab(lightness: tone.dyeLightness + lift, chroma: tone.dyeChroma * vivid.clamped, hue: hue)
    }

    /// The tint at full strength, for swatches and the colour wheel.
    public var swatch: Lab {
        let edge = Lab(lightness: 0.74, chroma: 0.155, hue: hue).displayable
        return edge.with(chroma: edge.chroma * vivid.clamped)
    }
}

/// How the surface of a Space feels. Every texture is computed, see `tile(strength:)`.
public enum Texture: String, Codable, CaseIterable, Sendable {
    case none = "NONE"
    case grain = "GRAIN"
    case washi = "WASHI"
    case linen = "LINEN"

    public var name: String { localized("texture.\(rawValue.lowercased())") }
}

/// Light paper or dark ink.
public enum Tone: Sendable {
    case paper
    case ink

    public var ground: Lab { self == .paper ? Lab(0.955, 0.001, 0.006) : Lab(0.205, 0.002, -0.008) }
    var dyeLightness: Double { self == .paper ? 0.83 : 0.36 }
    var dyeChroma: Double { self == .paper ? 0.115 : 0.095 }
}

/// The look of a Space: up to `maxTints` colours that melt into each other over a sheet of paper.
///
/// The same field renders as light paper or dark ink, so a Space keeps its identity when the system theme changes.
public struct ColorField: Hashable, Sendable {
    public static let maxTints = 3

    public var tints: [Tint]
    /// How strongly the tints dye the paper, 0 to 1.
    public var depth: Double
    public var texture: Texture
    /// How visible `texture` is, 0 to 1.
    public var textureStrength: Double

    public init(_ tints: [Tint] = [], depth: Double = 0.6, texture: Texture = .grain, textureStrength: Double = 0.4) {
        self.tints = tints
        self.depth = depth
        self.texture = texture
        self.textureStrength = textureStrength
    }

    /// The colour at `x`, `y`, both 0 to 1 from the top left corner.
    public func color(x: Double, y: Double, tone: Tone) -> Lab {
        guard !tints.isEmpty else { return tone.ground }
        var sum = Lab(0, 0, 0)
        var total = 0.0
        for anchor in Self.anchors[min(tints.count, Self.maxTints) - 1] {
            let dx = x - anchor.x
            let dy = y - anchor.y
            let weight = exp(-(dx * dx + dy * dy) / Self.spread)
            let color = tints[anchor.tint].dye(tone, lift: anchor.lift)
            sum = Lab(sum.l + color.l * weight, sum.a + color.a * weight, sum.b + color.b * weight)
            total += weight
        }
        let blend = Lab(sum.l / total, sum.a / total, sum.b / total)
        return tone.ground.mixed(with: blend, Self.minDye + (1 - Self.minDye) * depth.clamped)
    }

    /// Pixels of the field, row by row. A few dozen pixels per side are plenty once scaled up smoothly.
    public func render(width: Int, height: Int, tone: Tone) -> [Color] {
        (0..<width * height).map { index in
            let x = (Double(index % width) + 0.5) / Double(width)
            let y = (Double(index / width) + 0.5) / Double(height)
            return color(x: x, y: y, tone: tone).color
        }
    }

    private struct Anchor {
        let tint: Int
        let x: Double
        let y: Double
        var lift = 0.0
    }

    private static let spread = 0.42
    private static let minDye = 0.18

    /// Where each tint sits on the screen. A single tint gets a second, slightly darker anchor so that even a plain
    /// Space has some depth to it.
    private static let anchors = [
        [Anchor(tint: 0, x: 0.1, y: 0, lift: 0.02), Anchor(tint: 0, x: 0.95, y: 1, lift: -0.04)],
        [Anchor(tint: 0, x: 0.02, y: 0.05), Anchor(tint: 1, x: 0.98, y: 0.95)],
        [Anchor(tint: 0, x: 0, y: 0.02), Anchor(tint: 1, x: 1.02, y: 0.4), Anchor(tint: 2, x: 0.15, y: 1)],
    ]
}

extension ColorField: Codable {
    private enum Key: String, CodingKey {
        case tints, depth, texture, textureStrength
    }

    /// Whatever is missing takes its default, as in the file Hinagi writes on Android.
    public init(from decoder: any Decoder) throws {
        let values = try decoder.container(keyedBy: Key.self)
        let usual = ColorField()
        tints = try values.decodeIfPresent([Tint].self, forKey: .tints) ?? usual.tints
        depth = try values.decodeIfPresent(Double.self, forKey: .depth) ?? usual.depth
        texture = try values.decodeIfPresent(Texture.self, forKey: .texture) ?? usual.texture
        textureStrength = try values.decodeIfPresent(Double.self, forKey: .textureStrength) ?? usual.textureStrength
    }
}

/// Fixed relations between the colours of a field; the first tint leads and the others follow.
public enum Harmony: CaseIterable, Sendable {
    case single, neighbour, opposite, trio, split, triangle

    private var offsets: [Double] {
        switch self {
        case .single: []
        case .neighbour: [38]
        case .opposite: [180]
        case .trio: [-42, 42]
        case .split: [152, 208]
        case .triangle: [120, 240]
        }
    }

    /// The full set of tints that follow from `lead`.
    public func tints(from lead: Tint) -> [Tint] {
        [lead] + offsets.map { Tint((lead.hue + $0 + 720).truncatingRemainder(dividingBy: 360), lead.vivid) }
    }

    /// The harmony `tints` are in, or nil if they were placed by hand.
    public static func of(_ tints: [Tint]) -> Harmony? {
        guard let lead = tints.first else { return nil }
        return allCases.first { harmony in
            let expected = harmony.tints(from: lead)
            return expected.count == tints.count
                && zip(expected, tints).allSatisfy { hueDistance($0.hue, $1.hue) < 1 && abs($0.vivid - $1.vivid) < 0.01 }
        }
    }
}

public func hueDistance(_ first: Double, _ second: Double) -> Double {
    let distance = abs(first - second).truncatingRemainder(dividingBy: 360)
    return distance > 180 ? 360 - distance : distance
}

extension Double {
    /// Kept between 0 and 1.
    var clamped: Double { Swift.min(Swift.max(self, 0), 1) }
}
