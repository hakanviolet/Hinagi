// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import SiteImageView
import UIKit

/// Sites that are at hand in every Space, as tiles.
final class Essentials: UIView, UIDropInteractionDelegate {
    private static let columns = 4

    private let sidebar: SidebarController
    private let rows = UIStackView()
    private var entries: [Entry]?
    private var scheme: Scheme?

    init(sidebar: SidebarController) {
        self.sidebar = sidebar
        super.init(frame: .zero)
        rows.axis = .vertical
        rows.spacing = Sizes.gap
        fill(with: rows, insets: UIEdgeInsets(top: 10, left: 0, bottom: 0, right: 0))
        addInteraction(UIDropInteraction(delegate: self))
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ entries: [Entry], scheme: Scheme) {
        guard entries != self.entries || scheme != self.scheme else { return }
        self.entries = entries
        self.scheme = scheme
        isHidden = entries.isEmpty
        rows.arrangedSubviews.forEach { $0.removeFromSuperview() }
        let columns = min(max(entries.count, 1), Self.columns)
        for start in stride(from: 0, to: entries.count, by: columns) {
            let row = UIStackView()
            row.spacing = Sizes.gap
            row.distribution = .fillEqually
            for index in start..<start + columns {
                let isTile = entries.indices.contains(index)
                row.addArrangedSubview(isTile ? Tile(entries[index], scheme: scheme, sidebar: sidebar) : UIView())
            }
            rows.addArrangedSubview(row)
        }
    }

    // MARK: - UIDropInteractionDelegate

    func dropInteraction(_ interaction: UIDropInteraction, sessionDidUpdate session: any UIDropSession) -> UIDropProposal {
        UIDropProposal(operation: session.localDragSession?.items.first?.localObject is Line ? .move : .cancel)
    }

    func dropInteraction(_ interaction: UIDropInteraction, performDrop session: any UIDropSession) {
        guard let line = session.localDragSession?.items.first?.localObject as? Line else { return }
        line.entries.forEach { sidebar.pin($0, essential: true) }
    }
}

private final class Tile: UIControl {
    private let entry: Entry
    private let resting: UIColor
    private let pressed: UIColor
    private let sidebar: SidebarController

    init(_ entry: Entry, scheme: Scheme, sidebar: SidebarController) {
        self.entry = entry
        self.sidebar = sidebar
        resting = UIColor(entry.isSelected ? scheme.pebbleSelected : scheme.pebble)
        pressed = UIColor(entry.isSelected ? scheme.pebbleSelected : scheme.pebblePressed)
        super.init(frame: .zero)
        backgroundColor = resting
        layer.cornerRadius = Sizes.controlCorner
        layer.cornerCurve = .continuous

        let icon = FaviconImageView(frame: .zero)
        icon.setFavicon(FaviconImageViewModel(siteURLString: entry.iconUrl, faviconCornerRadius: 5.5))
        icon.alpha = entry.isAsleep ? 0.55 : 1
        icon.isUserInteractionEnabled = false
        icon.translatesAutoresizingMaskIntoConstraints = false
        addSubview(icon)
        NSLayoutConstraint.activate([
            heightAnchor.constraint(equalToConstant: 48),
            icon.widthAnchor.constraint(equalToConstant: 22),
            icon.heightAnchor.constraint(equalToConstant: 22),
            icon.centerXAnchor.constraint(equalTo: centerXAnchor),
            icon.centerYAnchor.constraint(equalTo: centerYAnchor),
        ])
        let partner = PartnerSign(hasSymbol: false)
        partner.show(entry.partner, scheme: scheme)
        partner.translatesAutoresizingMaskIntoConstraints = false
        addSubview(partner)
        NSLayoutConstraint.activate([
            partner.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -5),
            partner.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -5),
        ])
        addAction(UIAction { _ in sidebar.open(entry) }, for: .touchUpInside)
        isContextMenuInteractionEnabled = true
        isAccessibilityElement = true
        accessibilityLabel = entry.title
        // The icon of the other page says this, but not to everyone.
        accessibilityValue = entry.partner.map { Words.splitWith.text($0.title) }
        accessibilityTraits = entry.isSelected ? [.button, .selected] : .button
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override var isHighlighted: Bool {
        didSet { backgroundColor = isHighlighted ? pressed : resting }
    }

    override func contextMenuInteraction(
        _ interaction: UIContextMenuInteraction, configurationForMenuAtLocation location: CGPoint
    ) -> UIContextMenuConfiguration? {
        UIContextMenuConfiguration(actionProvider: { [sidebar, entry] _ in sidebar.menu(for: entry) })
    }
}
