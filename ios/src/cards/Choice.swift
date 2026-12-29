// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit

/// Something to choose from a row of others.
class Option: UIControl {
    var onTap: (() -> Void)?

    init(label: String) {
        super.init(frame: .zero)
        isAccessibilityElement = true
        accessibilityLabel = label
        accessibilityTraits = .button
        addAction(UIAction { [weak self] _ in self?.onTap?() }, for: .touchUpInside)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func wear(_ scheme: Scheme, isSelected: Bool) {
        accessibilityTraits = isSelected ? [.button, .selected] : .button
    }

    func ground(_ scheme: Scheme, isSelected: Bool) -> UIColor {
        UIColor(isSelected ? scheme.accent.with(alpha: 0.16) : scheme.panelRaised)
    }

    func setSize(_ size: CGFloat) {
        NSLayoutConstraint.activate([
            widthAnchor.constraint(equalToConstant: size),
            heightAnchor.constraint(equalToConstant: size),
        ])
    }
}

/// A word to choose from a row of others.
final class Choice: Option {
    private let text = UILabel()

    init(_ word: String) {
        super.init(label: word)
        text.text = word
        text.font = .hinagiRow
        fill(with: text, insets: UIEdgeInsets(top: 10, left: 14, bottom: 10, right: 14))
        layer.cornerRadius = 11
        layer.cornerCurve = .continuous
    }

    override func wear(_ scheme: Scheme, isSelected: Bool) {
        super.wear(scheme, isSelected: isSelected)
        text.textColor = UIColor(isSelected ? scheme.accent : scheme.onPanel)
        backgroundColor = ground(scheme, isSelected: isSelected)
    }
}
