// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import Shared
import UIKit

/// Where the sidebar is, and where its toolbar is. That is a matter of taste, or of which thumb gets there.
enum SidebarPlace {
    /// Whether it comes from the end of the window, which is the right where text runs from left to right.
    static let atEndKey = "hinagi.sidebarAtEnd"
    /// Whether the address, its buttons and the Essentials come after the tabs.
    static let toolbarBelowKey = "hinagi.toolbarBelow"

    static var isAtEnd: Bool { UserDefaults.standard.bool(forKey: atEndKey) }
    static var isToolbarBelow: Bool { UserDefaults.standard.bool(forKey: toolbarBelowKey) }

    /// The name of the icon that stands for the sidebar.
    static var icon: String { isAtEnd ? "sidebarEndLarge" : "sidebarLarge" }

    /// The buttons before and after the address below a page. The one of the sidebar is on the side that it comes from.
    static func arrange(
        _ start: [ToolbarActionConfiguration], _ end: [ToolbarActionConfiguration], isCompact: Bool
    ) -> (start: [ToolbarActionConfiguration], end: [ToolbarActionConfiguration]) {
        guard isAtEnd, var button = start.first, button.actionType == .tabs else { return (start, end) }
        button.iconName = icon
        return isCompact ? (end, [button]) : (Array(start.dropFirst()), end + [button])
    }

    @MainActor
    static func settings() -> SettingSection {
        SettingSection(title: NSAttributedString(string: Words.settingsSidebar.text), children: [
            PlaceSetting(.settingsToolbarBelow, note: .settingsToolbarBelowNote, key: toolbarBelowKey),
            PlaceSetting(.settingsAtEnd, note: .settingsAtEndNote, key: atEndKey),
        ])
    }
}

extension Notification.Name {
    /// The sidebar has to be somewhere else, or looks another way.
    static let hinagiSidebarPlace = Notification.Name("hinagi.sidebarPlace")
}

/// Kept where `SidebarPlace` looks for it, not among the settings of Firefox.
private final class PlaceSetting: BoolSetting {
    private let key: String

    init(_ title: Words, note: Words, key: String) {
        self.key = key
        super.init(
            prefs: nil,
            prefKey: key,
            defaultValue: false,
            attributedTitleText: NSAttributedString(string: title.text),
            attributedStatusText: NSAttributedString(string: note.text),
            settingDidChange: { _ in NotificationCenter.default.post(name: .hinagiSidebarPlace, object: nil) }
        )
    }

    override func displayBool(_ control: UISwitch) { control.isOn = UserDefaults.standard.bool(forKey: key) }

    override func writeBool(_ control: UISwitch) { UserDefaults.standard.set(control.isOn, forKey: key) }
}

extension UIView {
    /// The top of the safe area, or the bottom of the buttons that a window has in its corner if they are in the way.
    var topBelowWindowButtons: NSLayoutYAxisAnchor {
        if #available(iOS 26.0, *) { return layoutGuide(for: .safeArea(cornerAdaptation: .vertical)).topAnchor }
        return safeAreaLayoutGuide.topAnchor
    }
}
