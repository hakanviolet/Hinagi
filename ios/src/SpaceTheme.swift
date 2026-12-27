// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

/// The colours of the Space in front, by the names that Firefox gives to colours.
struct SpaceTheme: Theme {
    let type: ThemeType
    let colors: ThemeColourPalette
    /// Firefox has two designs at the moment. This is the newer one.
    let isNova = true

    let field: ColorField
    let scheme: Scheme

    var isDark: Bool { scheme.isDark }

    init(field: ColorField, type: ThemeType) {
        self.field = field
        self.type = type
        let isDark = type != .light
        scheme = Scheme(field: field, isDark: isDark)
        colors = SpacePalette(
            base: type == .privateMode ? NovaPrivateTheme().colors : isDark ? NovaDarkTheme().colors : NovaLightTheme().colors,
            scheme: scheme,
            inverse: Scheme(field: field, isDark: !isDark)
        )
    }

    /// Private browsing looks the same everywhere: ink, with a breath of wisteria.
    @MainActor private static let hidden = SpaceTheme(
        field: ColorField([Tint(296, 0.6), Tint(268, 0.45)], depth: 0.5),
        type: .privateMode
    )
    @MainActor private static var known: [ThemeType: [ColorField: SpaceTheme]] = [:]

    /// The theme for the Space in front.
    @MainActor
    static func current(_ type: ThemeType, of spaces: Spaces = .shared) -> SpaceTheme {
        type == .privateMode ? hidden : of(spaces.layout.active.field, type: type)
    }

    @MainActor
    static func of(_ field: ColorField, isDark: Bool) -> SpaceTheme { of(field, type: isDark ? .dark : .light) }

    /// Views ask for these all the time, so each one is only made once.
    @MainActor
    private static func of(_ field: ColorField, type: ThemeType) -> SpaceTheme {
        if let theme = known[type]?[field] { return theme }
        let theme = SpaceTheme(field: field, type: type)
        // Colours that are being chosen come and go by the hundred.
        if known[type, default: [:]].count > 40 { known[type] = [:] }
        known[type, default: [:]][field] = theme
        return theme
    }
}

private struct SpacePalette: ThemeColourPalette {
    /// Signals such as warnings stay as they are.
    let base: ThemeColourPalette
    let scheme: Scheme
    /// The same Space at the other end of the day, for messages that have to stand out.
    let inverse: Scheme

    /// By day cards are lighter than what they lie on, and by night as well.
    private var ground: UIColor { UIColor(scheme.isDark ? scheme.panel : scheme.panelRaised) }
    private var card: UIColor { UIColor(scheme.isDark ? scheme.panelRaised : scheme.panel) }
    private var raised: UIColor { UIColor(scheme.onPanel.with(alpha: 0.1).over(scheme.panel)) }
    private var onPanel: UIColor { UIColor(scheme.onPanel) }
    private var accent: UIColor { UIColor(scheme.accent) }
    private var deep: HinagiKit.Color { scheme.onPanel.with(alpha: 0.14).over(scheme.accent) }

    // MARK: - From the Space

    var layer1: UIColor { ground }
    var layer2: UIColor { card }
    var layer3: UIColor { raised }
    var layer4: UIColor { raised }
    var layer5: UIColor { card }
    var layer5Hover: UIColor { UIColor(scheme.tinted) }
    var layerGradient: Gradient { Gradient(colors: [UIColor(deep), accent]) }
    var layerAccentNonOpaque: UIColor { UIColor(scheme.tinted) }
    var layerAccentPrivate: UIColor { accent }
    var layerAccentPrivateNonOpaque: UIColor { UIColor(scheme.tinted) }
    var layerInformation: UIColor { UIColor(scheme.tinted) }
    var layerSelectedText: UIColor { UIColor(scheme.accent.with(alpha: 0.28)) }
    var layerAutofillText: UIColor { UIColor(scheme.accent.with(alpha: 0.18)) }
    var layerSurfaceLow: UIColor { ground }
    var layerSurfaceMedium: UIColor { card }
    var layerSurfaceMediumAlpha: UIColor { card.withAlphaComponent(0.4) }
    var layerSurfaceMediumAlt: UIColor { card }
    /// The address bar.
    var layerSurfaceMediumAltGlass: UIColor { UIColor(scheme.pebble) }
    var layerToolbarGlass: UIColor { ground }
    var actionPrimary: UIColor { accent }
    var actionPrimaryHover: UIColor { UIColor(deep) }
    var actionPrimaryDisabled: UIColor { accent.withAlphaComponent(0.4) }
    var actionSecondary: UIColor { raised }
    var actionSecondaryDisabled: UIColor { raised.withAlphaComponent(0.5) }
    var actionSecondaryHover: UIColor { UIColor(scheme.tinted) }
    var formSurfaceOff: UIColor { raised }
    var indicatorActive: UIColor { accent }
    var indicatorInactive: UIColor { onPanel.withAlphaComponent(0.42) }
    var actionInformation: UIColor { accent }
    var actionTabActive: UIColor { card }
    var actionTabInactive: UIColor { ground }
    var actionCloseButton: UIColor { card }
    var textPrimary: UIColor { onPanel }
    var textSecondary: UIColor { UIColor(scheme.onPanelMuted) }
    var textDisabled: UIColor { onPanel.withAlphaComponent(0.42) }
    var textAccent: UIColor { accent }
    var textInverted: UIColor { UIColor(scheme.onAccent) }
    var textInvertedDisabled: UIColor { UIColor(scheme.onAccent) }
    var iconPrimary: UIColor { onPanel }
    var iconSecondary: UIColor { UIColor(scheme.onPanelMuted) }
    var iconDisabled: UIColor { onPanel.withAlphaComponent(0.42) }
    var iconAccent: UIColor { accent }
    var iconOnColor: UIColor { UIColor(scheme.onAccent) }
    var iconSpinner: UIColor { UIColor(scheme.onPanelMuted) }
    var iconAccentViolet: UIColor { accent }
    var iconAccentBlue: UIColor { accent }
    var borderPrimary: UIColor { UIColor(scheme.panelHairline) }
    var borderSecondary: UIColor { UIColor(scheme.panelHairline) }
    var borderAccent: UIColor { accent }
    var borderAccentNonOpaque: UIColor { accent.withAlphaComponent(0.4) }
    var borderAccentPrivate: UIColor { accent }
    var borderToolbarDivider: UIColor { UIColor(scheme.panelHairline) }
    var shadowSubtle: UIColor { UIColor(scheme.shadow).withAlphaComponent(0.1) }
    var shadowDefault: UIColor { UIColor(scheme.shadow).withAlphaComponent(0.14) }
    var shadowStrong: UIColor { UIColor(scheme.shadow) }
    var layerAccentSubtle: UIColor { UIColor(scheme.tinted) }
    var layerInverse: UIColor { UIColor(inverse.panel) }
    var layerGlassTintNova: UIColor { .clear }
    var layerGlassSelectedFill: UIColor { raised }
    var textToast: UIColor { UIColor(inverse.accent) }
    var iconInverted: UIColor { UIColor(scheme.onAccent) }
    var iconOnColorDisabled: UIColor { UIColor(scheme.onAccent).withAlphaComponent(0.4) }
    var iconPrivate: UIColor { accent }
    var borderStrong: UIColor { onPanel.withAlphaComponent(0.3) }
    var borderAccentToast: UIColor { UIColor(inverse.accent) }
    var borderRadioButtonDefault: UIColor { onPanel.withAlphaComponent(0.3) }
    var gradient: Gradient { Gradient(colors: [UIColor(deep), accent]) }
    var gradientAccent: Gradient { Gradient(colors: [UIColor(deep), accent]) }
    var gradientAccentSubtle: Gradient { Gradient(colors: [raised, UIColor(scheme.tinted)]) }
    var gradientTabBorderNoColor: Gradient { Gradient(colors: [UIColor(deep), accent]) }
    var gradientPrivacy: Gradient { Gradient(colors: [UIColor(deep), accent]) }
    var gradientPrivacyMask: Gradient { Gradient(colors: [card, UIColor(scheme.tinted)]) }

    // MARK: - From Firefox

    var layerScrim: UIColor { base.layerScrim }
    var layerGradientOverlay: Gradient { base.layerGradientOverlay }
    var layerSepia: UIColor { base.layerSepia }
    var layerHomepage: Gradient { base.layerHomepage }
    var layerSuccess: UIColor { base.layerSuccess }
    var layerWarning: UIColor { base.layerWarning }
    var layerCritical: UIColor { base.layerCritical }
    var layerCriticalSubdued: UIColor { base.layerCriticalSubdued }
    var layerEmphasis: UIColor { base.layerEmphasis }
    var layerGradientURL: Gradient { base.layerGradientURL }
    var layerGradientSummary: Gradient { base.layerGradientSummary }
    var formKnob: UIColor { base.formKnob }
    var actionSuccess: UIColor { base.actionSuccess }
    var actionWarning: UIColor { base.actionWarning }
    var actionCritical: UIColor { base.actionCritical }
    var textCritical: UIColor { base.textCritical }
    var textOnDark: UIColor { base.textOnDark }
    var textOnLight: UIColor { base.textOnLight }
    var iconCritical: UIColor { base.iconCritical }
    var iconAccentPink: UIColor { base.iconAccentPink }
    var iconAccentGreen: UIColor { base.iconAccentGreen }
    var iconAccentYellow: UIColor { base.iconAccentYellow }
    var iconRatingNeutral: UIColor { base.iconRatingNeutral }
    var borderInverted: UIColor { base.borderInverted }
    var shadowBorder: UIColor { base.shadowBorder }
    var gradientOnboardingStop1: UIColor { base.gradientOnboardingStop1 }
    var gradientOnboardingStop2: UIColor { base.gradientOnboardingStop2 }
    var gradientOnboardingStop3: UIColor { base.gradientOnboardingStop3 }
    var gradientOnboardingStop4: UIColor { base.gradientOnboardingStop4 }
    var gradientAIStrongStop1: UIColor { base.gradientAIStrongStop1 }
    var gradientAIStrongStop2: UIColor { base.gradientAIStrongStop2 }
    var gradientAIStrongStop3: UIColor { base.gradientAIStrongStop3 }
    var faviconLetterColorSet: FaviconLetterColorSet { base.faviconLetterColorSet }
    var layerTabGroupGlassTint: UIColor { base.layerTabGroupGlassTint }
    var gradientAIStrong: Gradient { base.gradientAIStrong }
    var gradientTabBorderYellow: Gradient { base.gradientTabBorderYellow }
    var gradientTabBorderOrange: Gradient { base.gradientTabBorderOrange }
    var gradientTabBorderRed: Gradient { base.gradientTabBorderRed }
    var gradientTabBorderPink: Gradient { base.gradientTabBorderPink }
    var gradientTabBorderPurple: Gradient { base.gradientTabBorderPurple }
    var gradientTabBorderBlue: Gradient { base.gradientTabBorderBlue }
    var gradientTabBorderCyan: Gradient { base.gradientTabBorderCyan }
    var gradientTabBorderGreen: Gradient { base.gradientTabBorderGreen }
    var gradientTabBorderGrey: Gradient { base.gradientTabBorderGrey }
    var gradientWidgetSurface: Gradient { base.gradientWidgetSurface }
    var gradientWidgetSurfaceStandard: Gradient { base.gradientWidgetSurfaceStandard }
    var gradientWidgetSurfacePrivate: Gradient { base.gradientWidgetSurfacePrivate }
    var tabGroupYellow: UIColor { base.tabGroupYellow }
    var tabGroupOrange: UIColor { base.tabGroupOrange }
    var tabGroupRed: UIColor { base.tabGroupRed }
    var tabGroupPink: UIColor { base.tabGroupPink }
    var tabGroupPurple: UIColor { base.tabGroupPurple }
    var tabGroupBlue: UIColor { base.tabGroupBlue }
    var tabGroupCyan: UIColor { base.tabGroupCyan }
    var tabGroupGreen: UIColor { base.tabGroupGreen }
    var tabGroupGrey: UIColor { base.tabGroupGrey }
    var tabGroupNoColor: UIColor { base.tabGroupNoColor }
    @available(*, deprecated)
    var gradientBorder: Gradient { Gradient(colors: [UIColor(deep), accent]) }
}

extension UIColor {
    convenience init(_ color: HinagiKit.Color) {
        self.init(red: color.red, green: color.green, blue: color.blue, alpha: color.alpha)
    }
}
