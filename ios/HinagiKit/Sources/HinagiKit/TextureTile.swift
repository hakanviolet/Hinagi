// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

extension Texture {
    public static let tileSize = 192

    /// The pixels of a seamless square tile, `tileSize` wide, to lay over a `ColorField`. Each says how much white (above
    /// 0) or black (below 0) to put there, as an alpha from -1 to 1.
    ///
    /// The random seed is fixed: the paper looks the same every time the browser starts.
    public func tile(strength: Double) -> [Double]? {
        let reach = Self.maxAlpha * strength.clamped
        guard reach > 0 else { return nil }
        let relief: [Double]
        switch self {
        case .none: return nil
        case .grain: relief = Self.grain()
        case .washi: relief = Self.washi()
        case .linen: relief = Self.linen()
        }
        return relief.map { min(max($0, -1), 1) * reach }
    }

    private static let maxAlpha = 58.0 / 255
    private static let pixels = tileSize * tileSize

    /// Fine film grain: independent, normally distributed specks.
    private static func grain() -> [Double] {
        var random = Randomness()
        return (0..<pixels).map { _ in random.normal() * 0.42 }
    }

    /// Handmade paper: long, faintly curved fibres pressed into a soft pulp.
    private static func washi() -> [Double] {
        var random = Randomness()
        var tile = (0..<pixels).map { _ in random.normal() * 0.14 }
        for _ in 0..<130 {
            var x = random.unit() * Double(tileSize)
            var y = random.unit() * Double(tileSize)
            var heading = random.unit() * 2 * .pi
            let bend = random.normal() * 0.022
            let length = Int.random(in: 24..<96, using: &random)
            let height = Int.random(in: 0..<3, using: &random) == 0 ? -0.4 : 0.55
            for step in 0..<length {
                // Fibres thin out towards both ends.
                let body = sin(.pi * Double(step) / Double(length))
                stamp(&tile, x, y, height * body)
                x += cos(heading)
                y += sin(heading)
                heading += bend
            }
        }
        return tile
    }

    /// Woven cloth: warp over weft, each thread slightly uneven.
    private static func linen() -> [Double] {
        var random = Randomness()
        let thread = 4
        let warp = (0..<tileSize / thread).map { _ in 0.75 + random.unit() * 0.5 }
        let weft = (0..<tileSize / thread).map { _ in 0.75 + random.unit() * 0.5 }
        return (0..<pixels).map { index in
            let (y, x) = index.quotientAndRemainder(dividingBy: tileSize)
            let (column, row) = (x / thread, y / thread)
            let across = sin(.pi * (Double(x % thread) + 0.5) / Double(thread))
            let along = sin(.pi * (Double(y % thread) + 0.5) / Double(thread))
            let crossing = (column + row) % 2 == 0 ? across * warp[column] : along * weft[row]
            return crossing * 0.9 - 0.55 + random.normal() * 0.08
        }
    }

    /// Adds `height` around a point between pixels, wrapping around the edges so the tile stays seamless.
    private static func stamp(_ tile: inout [Double], _ x: Double, _ y: Double, _ height: Double) {
        let (left, top) = (Int(x.rounded(.down)), Int(y.rounded(.down)))
        let (fx, fy) = (x - Double(left), y - Double(top))
        func add(_ column: Int, _ row: Int, _ share: Double) {
            func wrapped(_ value: Int) -> Int { (value % tileSize + tileSize) % tileSize }
            tile[wrapped(row) * tileSize + wrapped(column)] += height * share
        }
        add(left, top, (1 - fx) * (1 - fy))
        add(left + 1, top, fx * (1 - fy))
        add(left, top + 1, (1 - fx) * fy)
        add(left + 1, top + 1, fx * fy)
    }
}

/// The same sequence every time (SplitMix64).
private struct Randomness: RandomNumberGenerator {
    private var state: UInt64 = 26

    mutating func next() -> UInt64 {
        state &+= 0x9e3779b97f4a7c15
        var value = state
        value = (value ^ (value >> 30)) &* 0xbf58476d1ce4e5b9
        value = (value ^ (value >> 27)) &* 0x94d049bb133111eb
        return value ^ (value >> 31)
    }

    /// 0 until 1.
    mutating func unit() -> Double { Double.random(in: 0..<1, using: &self) }

    mutating func normal() -> Double {
        sqrt(-2 * log(1 - unit())) * cos(2 * .pi * unit())
    }
}
