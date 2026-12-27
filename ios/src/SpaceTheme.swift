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
    @MainActor private static var last: [ThemeType: SpaceTheme] = [:]

    /// The theme for the Space in front. Views ask for it all the time, so it is only made anew when the Space changes.
    @MainActor
    static func current(_ type: ThemeType, of spaces: Spaces = .shared) -> SpaceTheme {
        if type == .privateMode { return hidden }
        let field = spaces.layout.active.field
        if let theme = last[type], theme.field == field { return theme }
        let theme = SpaceTheme(field: field, type: type)
        last[type] = theme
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
    private var ground: UIColor { ui(scheme.isDark ? scheme.panel : scheme.panelRaised) }
    private var card: UIColor { ui(scheme.isDark ? scheme.panelRaised : scheme.panel) }
    private var raised: UIColor { ui(scheme.onPanel.with(alpha: 0.1).over(scheme.panel)) }
    private var onPanel: UIColor { ui(scheme.onPanel) }
    private var accent: UIColor { ui(scheme.accent) }
    private var deep: HinagiKit.Color { scheme.onPanel.with(alpha: 0.14).over(scheme.accent) }

    // MARK: - From the Space

    var layer1: UIColor { ground }
    var layer2: UIColor { card }
    var layer3: UIColor { raised }
    var layer4: UIColor { raised }
    var layer5: UIColor { card }
    var layer5Hover: UIColor { ui(scheme.tinted) }
    var layerGradient: Gradient { Gradient(colors: [ui(deep), accent]) }
    var layerAccentNonOpaque: UIColor { ui(scheme.tinted) }
    var layerAccentPrivate: UIColor { accent }
    var layerAccentPrivateNonOpaque: UIColor { ui(scheme.tinted) }
    var layerInformation: UIColor { ui(scheme.tinted) }
    var layerSelectedText: UIColor { ui(scheme.accent.with(alpha: 0.28)) }
    var layerAutofillText: UIColor { ui(scheme.accent.with(alpha: 0.18)) }
    var layerSurfaceLow: UIColor { ground }
    var layerSurfaceMedium: UIColor { card }
    var layerSurfaceMediumAlpha: UIColor { card.withAlphaComponent(0.4) }
    var layerSurfaceMediumAlt: UIColor { card }
    var layerSurfaceMediumAltGlass: UIColor { card }
    var layerToolbarGlass: UIColor { ground }
    var actionPrimary: UIColor { accent }
    var actionPrimaryHover: UIColor { ui(deep) }
    var actionPrimaryDisabled: UIColor { accent.withAlphaComponent(0.4) }
    var actionSecondary: UIColor { raised }
    var actionSecondaryDisabled: UIColor { raised.withAlphaComponent(0.5) }
    var actionSecondaryHover: UIColor { ui(scheme.tinted) }
    var formSurfaceOff: UIColor { raised }
    var indicatorActive: UIColor { accent }
    var indicatorInactive: UIColor { onPanel.withAlphaComponent(0.42) }
    var actionInformation: UIColor { accent }
    var actionTabActive: UIColor { card }
    var actionTabInactive: UIColor { ground }
    var actionCloseButton: UIColor { card }
    var textPrimary: UIColor { onPanel }
    var textSecondary: UIColor { ui(scheme.onPanelMuted) }
    var textDisabled: UIColor { onPanel.withAlphaComponent(0.42) }
    var textAccent: UIColor { accent }
    var textInverted: UIColor { ui(scheme.onAccent) }
    var textInvertedDisabled: UIColor { ui(scheme.onAccent) }
    var iconPrimary: UIColor { onPanel }
    var iconSecondary: UIColor { ui(scheme.onPanelMuted) }
    var iconDisabled: UIColor { onPanel.withAlphaComponent(0.42) }
    var iconAccent: UIColor { accent }
    var iconOnColor: UIColor { ui(scheme.onAccent) }
    var iconSpinner: UIColor { ui(scheme.onPanelMuted) }
    var iconAccentViolet: UIColor { accent }
    var iconAccentBlue: UIColor { accent }
    var borderPrimary: UIColor { ui(scheme.panelHairline) }
    var borderSecondary: UIColor { ui(scheme.panelHairline) }
    var borderAccent: UIColor { accent }
    var borderAccentNonOpaque: UIColor { accent.withAlphaComponent(0.4) }
    var borderAccentPrivate: UIColor { accent }
    var borderToolbarDivider: UIColor { ui(scheme.panelHairline) }
    var shadowSubtle: UIColor { ui(scheme.shadow).withAlphaComponent(0.1) }
    var shadowDefault: UIColor { ui(scheme.shadow).withAlphaComponent(0.14) }
    var shadowStrong: UIColor { ui(scheme.shadow) }
    var layerAccentSubtle: UIColor { ui(scheme.tinted) }
    var layerInverse: UIColor { ui(inverse.panel) }
    var layerGlassTintNova: UIColor { .clear }
    var layerGlassSelectedFill: UIColor { raised }
    var textToast: UIColor { ui(inverse.accent) }
    var iconInverted: UIColor { ui(scheme.onAccent) }
    var iconOnColorDisabled: UIColor { ui(scheme.onAccent).withAlphaComponent(0.4) }
    var iconPrivate: UIColor { accent }
    var borderStrong: UIColor { onPanel.withAlphaComponent(0.3) }
    var borderAccentToast: UIColor { ui(inverse.accent) }
    var borderRadioButtonDefault: UIColor { onPanel.withAlphaComponent(0.3) }
    var gradient: Gradient { Gradient(colors: [ui(deep), accent]) }
    var gradientAccent: Gradient { Gradient(colors: [ui(deep), accent]) }
    var gradientAccentSubtle: Gradient { Gradient(colors: [raised, ui(scheme.tinted)]) }
    var gradientTabBorderNoColor: Gradient { Gradient(colors: [ui(deep), accent]) }
    var gradientPrivacy: Gradient { Gradient(colors: [ui(deep), accent]) }
    var gradientPrivacyMask: Gradient { Gradient(colors: [card, ui(scheme.tinted)]) }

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
    var gradientBorder: Gradient { Gradient(colors: [ui(deep), accent]) }
}

private func ui(_ color: HinagiKit.Color) -> UIColor {
    UIColor(red: color.red, green: color.green, blue: color.blue, alpha: color.alpha)
}
