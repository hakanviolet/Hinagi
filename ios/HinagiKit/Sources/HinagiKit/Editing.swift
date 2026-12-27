// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

// What the editor of a Space does with its colours.

extension ColorField {
    /// Less would hardly show the colours that are being chosen.
    private static let minDepth = 0.35

    /// The field with other tints, deep enough to show them.
    public func dyed(with tints: [Tint]) -> ColorField {
        var field = self
        field.tints = tints
        field.depth = max(depth, Self.minDepth)
        return field
    }

    /// Adds the colour that goes best with those already there.
    public func withOneMore() -> ColorField {
        guard tints.count < Self.maxTints else { return self }
        guard let lead = tints.first else { return dyed(with: [Tint(52, 0.85)]) }
        guard tints.count > 1 else { return dyed(with: Harmony.neighbour.tints(from: lead)) }
        return dyed(with: tints + [Tint((tints[1].hue + 200).truncatingRemainder(dividingBy: 360), lead.vivid)])
    }

    public func withOneLess() -> ColorField {
        var field = self
        field.tints = tints.dropLast()
        return field
    }

    public func shuffled() -> ColorField {
        var random = SystemRandomNumberGenerator()
        return shuffled(using: &random)
    }

    public func shuffled(using random: inout some RandomNumberGenerator) -> ColorField {
        let lead = Tint(.random(in: 0..<360, using: &random), .random(in: 0.55..<0.97, using: &random))
        var field = self
        field.tints = (Harmony.allCases.randomElement(using: &random) ?? .single).tints(from: lead)
        field.depth = .random(in: 0.58..<0.8, using: &random)
        return field
    }
}

/// The wheel that colours are picked on. The hue of a tint is its direction from the middle, its strength the distance.
///
/// Every tint has a handle. The first one leads: moving it turns the others along, which keeps their harmony.
public enum ColorWheel {
    /// Closer to the middle there would be no telling the hue.
    private static let minVivid = 0.08

    /// Where a tint is, from the middle of a wheel with a radius of 1.
    public static func place(of tint: Tint) -> (x: Double, y: Double) {
        let angle = tint.hue / 180 * .pi
        return (cos(angle) * tint.vivid, sin(angle) * tint.vivid)
    }

    public static func tint(atX x: Double, y: Double) -> Tint {
        Tint(hue(atX: x, y: y), min(max(hypot(x, y), minVivid), 1))
    }

    /// Moves one tint. The others follow the first one around the wheel.
    public static func moving(_ index: Int, of tints: [Tint], to target: Tint) -> [Tint] {
        guard tints.indices.contains(index) else { return [target] }
        let turn = target.hue - tints[index].hue
        let fade = target.vivid - tints[index].vivid
        return tints.enumerated().map { other, tint in
            if other == index { return target }
            guard index == 0 else { return tint }
            return Tint(
                (tint.hue + turn + 720).truncatingRemainder(dividingBy: 360),
                min(max(tint.vivid + fade, minVivid), 1)
            )
        }
    }

    /// The colours of the wheel, row by row. What lies outside of it has the colour of the rim.
    public static func render(size: Int) -> [Color] {
        let half = Double(size) / 2
        let rim = (0..<360).map { Tint(Double($0), 1).swatch }
        return (0..<size * size).map { index in
            let x = (Double(index % size) + 0.5) / half - 1
            let y = (Double(index / size) + 0.5) / half - 1
            let edge = rim[Int(hue(atX: x, y: y)) % 360]
            return edge.with(chroma: edge.chroma * min(hypot(x, y), 1)).color
        }
    }

    private static func hue(atX x: Double, y: Double) -> Double {
        (atan2(y, x) / .pi * 180 + 360).truncatingRemainder(dividingBy: 360)
    }
}

extension Space {
    public static let maxNameLength = 32

    /// The Space under the name that was typed. It never goes without one.
    public func named(_ text: String) -> Space {
        let name = String(text.prefix(Self.maxNameLength)).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !name.isEmpty else { return self }
        var space = self
        space.name = name
        return space
    }

    /// The symbol in what was typed last, however many characters it is made of. Nil if there is none.
    public static func emoji(in text: String) -> String? {
        text.last { character in
            guard let first = character.unicodeScalars.first else { return false }
            // Digits count as emoji as well, but only look like it with something after them.
            return first.properties.isEmojiPresentation || (first.properties.isEmoji && character.unicodeScalars.count > 1)
        }.map(String.init)
    }
}
