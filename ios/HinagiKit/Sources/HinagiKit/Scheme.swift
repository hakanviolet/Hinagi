// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

/// Every colour the interface uses in one Space, derived from its `ColorField`.
///
/// Two surfaces exist. The *field* is the coloured backdrop that carries the sidebar and the dock; colours on it are
/// mostly translucent ink so the field shines through. *Panels* float above the page (address bar, menus, dialogs) and
/// are opaque and nearly neutral.
public struct Scheme: Hashable, Sendable {
    public let isDark: Bool
    public let ink: Color
    public let inkMuted: Color
    public let inkFaint: Color
    public let hairline: Color
    public let pebble: Color
    public let pebblePressed: Color
    public let pebbleSelected: Color
    public let accent: Color
    public let onAccent: Color
    public let page: Color
    public let panel: Color
    public let panelRaised: Color
    public let onPanel: Color
    public let onPanelMuted: Color
    public let panelHairline: Color
    public let shadow: Color

    public static let danger = Color(hex: 0xc8442f)

    /// A panel with a breath of the accent, for whatever is selected.
    public var tinted: Color { accent.with(alpha: 0.18).over(panel) }

    public init(field: ColorField, isDark: Bool) {
        let tone = isDark ? Tone.ink : .paper
        let samples = field.render(width: Self.samples, height: Self.samples, tone: tone)
        let darkInk = Lab(0.24, 0.002, -0.012).color
        let lightInk = Lab(0.965, 0.001, 0.004).color
        // The ink has to work on the least favourable spot of the field, not on its average.
        func worst(_ ink: Color) -> Double { samples.map { $0.contrast(with: ink) }.min() ?? 1 }
        let ink = worst(lightInk) > worst(darkInk) ? lightInk : darkInk

        let pebble = ink.with(alpha: isDark ? 0.1 : 0.065)
        let buttons = samples.map { pebble.over($0) }

        let lead = field.tints.first ?? Tint(60, 0)
        let panelLab = (isDark ? Self.panelDark : Self.panelLight).mixed(with: lead.dye(tone), 0.07)
        let panel = panelLab.color
        let accent = Self.accent(lead, on: panel, isDark: isDark)
        let onPanel = isDark ? lightInk : darkInk

        self.isDark = isDark
        self.ink = ink.with(alpha: 0.94)
        inkMuted = Self.legible(ink, on: buttons, from: 0.66, contrast: 4.6)
        inkFaint = Self.legible(ink, on: buttons, from: 0.4, contrast: 3)
        hairline = ink.with(alpha: 0.13)
        self.pebble = pebble
        pebblePressed = ink.with(alpha: isDark ? 0.18 : 0.13)
        pebbleSelected = isDark ? lightInk.with(alpha: 0.2) : Color.white.with(alpha: 0.82)
        self.accent = accent
        onAccent = accent.contrast(with: .white) >= accent.contrast(with: darkInk) ? .white : darkInk
        page = isDark ? Color(hex: 0x1b1b1f) : .white
        self.panel = panel
        panelRaised = panelLab.mixed(with: Lab(isDark ? 1 : 0, 0, 0), 0.05).color
        self.onPanel = onPanel
        onPanelMuted = onPanel.with(alpha: 0.64)
        panelHairline = onPanel.with(alpha: 0.12)
        shadow = Color.black.with(alpha: isDark ? 0.5 : 0.24)
    }

    /// `ink` as translucent as `from`, or as much as can be read on all of `grounds` if that is less.
    private static func legible(_ ink: Color, on grounds: [Color], from: Double, contrast: Double) -> Color {
        var color = ink.with(alpha: from)
        while color.alpha < 0.94, grounds.contains(where: { color.over($0).contrast(with: $0) < contrast }) {
            color.alpha += 0.02
        }
        return color
    }

    /// The lead tint, moved just far enough in lightness to stand out on panels.
    private static func accent(_ lead: Tint, on panel: Color, isDark: Bool) -> Color {
        var lightness = isDark ? 0.74 : 0.56
        var color: Color
        repeat {
            color = Lab(lightness: lightness, chroma: 0.14 * lead.vivid, hue: lead.hue).color
            lightness += isDark ? 0.02 : -0.02
        } while color.contrast(with: panel) < 4.55 && (0.1...0.97).contains(lightness)
        return color
    }

    private static let samples = 9
    private static let panelLight = Lab(0.985, 0.0005, 0.003)
    private static let panelDark = Lab(0.255, 0.002, -0.008)
}
