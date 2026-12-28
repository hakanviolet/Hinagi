// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

/// The bottom of the sidebar: every Space at a glance.
final class SpaceBar: UIView {
    private static let distant = 0.38

    private let sidebar: SidebarController
    private let places = IconButton(.icon(StandardImageIdentifiers.Large.bookmarkTray), label: Words.places.text)
    private let add = IconButton(.icon(StandardImageIdentifiers.Large.plus), label: Words.spaceAdd.text)
    private let privateTabs = IconButton(
        .icon(StandardImageIdentifiers.Large.privateMode, size: 21), label: Words.privateTabs.text, size: 38
    )
    private let scroll = UIScrollView()
    private let row = UIStackView()
    private var symbols: [IconButton] = []
    private var spaces: [Space] = []

    /// Which Space is in view, with a fraction while in between two, or nil if none is.
    var position: CGFloat? { didSet { lightUp() } }

    init(sidebar: SidebarController) {
        self.sidebar = sidebar
        super.init(frame: .zero)
        places.menu = sidebar.placesMenu()
        places.showsMenuAsPrimaryAction = true
        add.onTap = { [weak sidebar] in sidebar?.addSpace() }
        privateTabs.onTap = { [weak sidebar] in sidebar?.showPrivateTabs() }

        row.spacing = 2
        row.alignment = .center
        row.translatesAutoresizingMaskIntoConstraints = false
        scroll.showsHorizontalScrollIndicator = false
        scroll.addSubview(row)
        let all = UIStackView(arrangedSubviews: [places, scroll, add])
        all.alignment = .center
        fill(with: all)
        // The symbols are in the middle as long as there is room for all of them.
        let middle = row.centerXAnchor.constraint(equalTo: scroll.contentLayoutGuide.centerXAnchor)
        NSLayoutConstraint.activate([
            heightAnchor.constraint(equalToConstant: 56),
            scroll.heightAnchor.constraint(equalToConstant: Sizes.control),
            row.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor),
            row.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor),
            row.heightAnchor.constraint(equalTo: scroll.frameLayoutGuide.heightAnchor),
            row.leadingAnchor.constraint(greaterThanOrEqualTo: scroll.contentLayoutGuide.leadingAnchor, constant: 4),
            row.trailingAnchor.constraint(lessThanOrEqualTo: scroll.contentLayoutGuide.trailingAnchor, constant: -4),
            scroll.contentLayoutGuide.widthAnchor.constraint(greaterThanOrEqualTo: scroll.frameLayoutGuide.widthAnchor),
            middle,
        ])
        let narrow = scroll.contentLayoutGuide.widthAnchor.constraint(equalTo: row.widthAnchor, constant: 8)
        narrow.priority = .defaultLow
        narrow.isActive = true
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ spaces: [Space]) {
        guard spaces != self.spaces || symbols.isEmpty else { return }
        self.spaces = spaces
        row.arrangedSubviews.forEach { $0.removeFromSuperview() }
        symbols = spaces.map { space in
            let button = IconButton(space.image(size: 17), label: space.name, size: 38)
            button.onTap = { [weak sidebar] in sidebar?.showSpace(space.id) }
            button.menu = sidebar.menu(for: space)
            return button
        }
        (symbols + [privateTabs]).forEach(row.addArrangedSubview)
        lightUp()
    }

    func wear(_ scheme: Scheme) {
        ([places, add, privateTabs] + symbols).forEach { $0.wear(scheme.ink) }
    }

    func reveal(_ index: Int?) {
        let button = index.flatMap { symbols.indices.contains($0) ? symbols[$0] : nil } ?? privateTabs
        layoutIfNeeded()
        scroll.scrollRectToVisible(button.convert(button.bounds, to: scroll).insetBy(dx: -30, dy: 0), animated: window != nil)
    }

    /// A symbol gets brighter as its Space comes closer.
    private func lightUp() {
        for (index, symbol) in symbols.enumerated() {
            let distance = position.map { min(abs($0 - CGFloat(index)), 1) } ?? 1
            symbol.alpha = 1 - (1 - Self.distant) * distance
        }
        privateTabs.alpha = position == nil ? 1 : Self.distant
    }
}
