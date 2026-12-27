// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// A colour in OKLab, where equal steps look like equal steps.
///
/// Everything Hinagi paints is mixed in this space so that two hues blend without the grey band sRGB produces.
public struct Lab: Hashable, Sendable {
    public var l: Double
    public var a: Double
    public var b: Double

    public init(_ l: Double, _ a: Double, _ b: Double) {
        self.l = l
        self.a = a
        self.b = b
    }

    /// - Parameter hue: In degrees.
    public init(lightness: Double, chroma: Double, hue: Double) {
        let angle = hue * .pi / 180
        self.init(lightness, chroma * cos(angle), chroma * sin(angle))
    }

    public var chroma: Double { hypot(a, b) }

    /// Hue in degrees, 0 until 360.
    public var hue: Double { (atan2(b, a) * 180 / .pi + 360).truncatingRemainder(dividingBy: 360) }

    public func with(chroma value: Double) -> Lab {
        let current = chroma
        return current < 1e-5 ? self : scaled(value / current)
    }

    public func mixed(with other: Lab, _ amount: Double) -> Lab {
        Lab(l + (other.l - l) * amount, a + (other.a - a) * amount, b + (other.b - b) * amount)
    }

    /// Colours sRGB cannot show lose chroma, never lightness or hue.
    public var color: Color {
        let rgb = displayable.linearRGB
        return Color(red: encode(rgb.red), green: encode(rgb.green), blue: encode(rgb.blue))
    }

    /// This colour, or the most colourful one of the same lightness and hue that sRGB can show.
    public var displayable: Lab {
        if isDisplayable { return self }
        var low = 0.0
        var high = 1.0
        for _ in 0..<14 {
            let middle = (low + high) / 2
            if scaled(middle).isDisplayable { low = middle } else { high = middle }
        }
        return scaled(low)
    }

    private func scaled(_ factor: Double) -> Lab { Lab(l, a * factor, b * factor) }

    private var isDisplayable: Bool {
        let rgb = linearRGB
        return [rgb.red, rgb.green, rgb.blue].allSatisfy { $0 > -0.0005 && $0 < 1.0005 }
    }

    private var linearRGB: (red: Double, green: Double, blue: Double) {
        let x = pow(l + 0.3963377774 * a + 0.2158037573 * b, 3)
        let y = pow(l - 0.1055613458 * a - 0.0638541728 * b, 3)
        let z = pow(l - 0.0894841775 * a - 1.2914855480 * b, 3)
        return (
            4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z,
            -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z,
            -0.0041960863 * x - 0.7034186147 * y + 1.7076147010 * z
        )
    }
}

/// A colour as the screen shows it, with sRGB channels from 0 to 1.
public struct Color: Hashable, Sendable {
    public var red: Double
    public var green: Double
    public var blue: Double
    public var alpha: Double

    public init(red: Double, green: Double, blue: Double, alpha: Double = 1) {
        self.red = red
        self.green = green
        self.blue = blue
        self.alpha = alpha
    }

    /// - Parameter hex: Such as `0xc8442f`.
    public init(hex: UInt32) {
        self.init(
            red: Double(hex >> 16 & 0xff) / 255,
            green: Double(hex >> 8 & 0xff) / 255,
            blue: Double(hex & 0xff) / 255
        )
    }

    public static let white = Color(hex: 0xffffff)
    public static let black = Color(hex: 0x000000)

    public func with(alpha: Double) -> Color {
        Color(red: red, green: green, blue: blue, alpha: alpha)
    }

    /// What this colour looks like on top of an opaque `ground`.
    public func over(_ ground: Color) -> Color {
        func channel(_ path: KeyPath<Color, Double>) -> Double {
            ground[keyPath: path] + (self[keyPath: path] - ground[keyPath: path]) * alpha
        }
        return Color(red: channel(\.red), green: channel(\.green), blue: channel(\.blue))
    }

    public var luminance: Double {
        0.2126 * decode(red) + 0.7152 * decode(green) + 0.0722 * decode(blue)
    }

    /// WCAG contrast ratio of two opaque colours, 1 to 21.
    public func contrast(with other: Color) -> Double {
        let first = luminance + 0.05
        let second = other.luminance + 0.05
        return max(first, second) / min(first, second)
    }
}

private func encode(_ value: Double) -> Double {
    let linear = min(max(value, 0), 1)
    return linear <= 0.0031308 ? 12.92 * linear : 1.055 * pow(linear, 1 / 2.4) - 0.055
}

private func decode(_ value: Double) -> Double {
    value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
}
