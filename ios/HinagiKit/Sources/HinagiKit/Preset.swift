// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// Ready-made fields, named after hours and weather. The first ones are handed out to new Spaces in order.
public enum Preset: String, CaseIterable, Sendable {
    case dawn, tide, moss, wisteria, persimmon, plum, harvest, lagoon, dusk, mist, ink

    public var name: String { localized("preset.\(rawValue)") }

    public var field: ColorField {
        switch self {
        case .dawn: ColorField([Tint(52, 0.92), Tint(18, 0.7), Tint(300, 0.55)], depth: 0.72)
        case .tide: ColorField([Tint(205, 0.8), Tint(168, 0.6)], depth: 0.66)
        case .moss: ColorField([Tint(128, 0.72), Tint(95, 0.62)], depth: 0.62, texture: .washi, textureStrength: 0.5)
        case .wisteria: ColorField([Tint(296, 0.72), Tint(262, 0.72)], depth: 0.68)
        case .persimmon: ColorField([Tint(44, 1)], depth: 0.7, texture: .linen, textureStrength: 0.35)
        case .plum: ColorField([Tint(350, 0.8), Tint(318, 0.65), Tint(28, 0.6)], depth: 0.68)
        case .harvest: ColorField([Tint(86, 0.88), Tint(58, 0.75)], depth: 0.66, texture: .linen, textureStrength: 0.3)
        case .lagoon: ColorField([Tint(184, 0.85), Tint(232, 0.85), Tint(150, 0.55)], depth: 0.7)
        case .dusk: ColorField([Tint(268, 0.85), Tint(338, 0.72), Tint(54, 0.7)], depth: 0.76)
        case .mist: ColorField([Tint(236, 0.25), Tint(150, 0.18)], depth: 0.5, texture: .washi, textureStrength: 0.45)
        case .ink: ColorField([], depth: 0, texture: .washi, textureStrength: 0.55)
        }
    }
}

func localized(_ key: String) -> String {
    NSLocalizedString(key, bundle: .module, comment: "")
}
