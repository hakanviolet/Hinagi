// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import SiteImageView
import UIKit

/// One page of the sidebar: the name of a Space, what is pinned in it and its tabs. Or the private tabs.
final class SpacePage: UIView, UITableViewDelegate, UITableViewDragDelegate, UITableViewDropDelegate {
    private typealias Section = SpaceEntries.Section

    private enum Item: Hashable, Sendable {
        case name, line, newTab
        case entry(String)
    }

    private let table = UITableView(frame: .zero, style: .plain)
    private let sidebar: SidebarController
    private let isPrivate: Bool
    private var entries: SpaceEntries
    private var scheme: Scheme
    private var isShown = false

    private lazy var source = UITableViewDiffableDataSource<Section, Item>(tableView: table) { [weak self] _, _, item in
        self?.cell(for: item) ?? UITableViewCell()
    }

    init(_ entries: SpaceEntries, scheme: Scheme, isPrivate: Bool, sidebar: SidebarController) {
        self.entries = entries
        self.scheme = scheme
        self.isPrivate = isPrivate
        self.sidebar = sidebar
        super.init(frame: .zero)
        table.backgroundColor = .clear
        table.separatorStyle = .none
        table.showsVerticalScrollIndicator = false
        table.sectionHeaderTopPadding = 0
        table.contentInset.bottom = 12
        table.register(EntryCell.self, forCellReuseIdentifier: EntryCell.name)
        table.register(NameCell.self, forCellReuseIdentifier: NameCell.name)
        table.register(LineCell.self, forCellReuseIdentifier: LineCell.name)
        table.register(NewTabCell.self, forCellReuseIdentifier: NewTabCell.name)
        table.delegate = self
        if !isPrivate {
            table.dragInteractionEnabled = true
            table.dragDelegate = self
            table.dropDelegate = self
        }
        source.defaultRowAnimation = .fade
        fill(with: table)
        show(entries, scheme: scheme)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    // MARK: - Showing entries

    func show(_ entries: SpaceEntries, scheme: Scheme, animated: Bool = true) {
        let isSame = isShown && entries == self.entries && scheme == self.scheme
        guard !isSame else { return }
        self.entries = entries
        self.scheme = scheme

        var next = NSDiffableDataSourceSnapshot<Section, Item>()
        next.appendSections(Section.allCases)
        next.appendItems([.name], toSection: .name)
        next.appendItems(entries.pinned.map { .entry($0.key) }, toSection: .pinned)
        next.appendItems(isPrivate ? [.newTab] : [.line, .newTab], toSection: .middle)
        next.appendItems(entries.tabs.map { .entry($0.key) }, toSection: .tabs)
        source.apply(next, animatingDifferences: animated && isShown && window != nil)
        isShown = true

        // Rows that stay do not notice by themselves that something about them has changed.
        for path in table.indexPathsForVisibleRows ?? [] {
            if let cell = table.cellForRow(at: path), let item = source.itemIdentifier(for: path) { dress(cell, as: item) }
        }
    }

    private func entry(_ key: String) -> Entry? { (entries.pinned + entries.tabs).first { $0.key == key } }

    private func entry(at path: IndexPath) -> Entry? {
        guard case .entry(let key) = source.itemIdentifier(for: path) else { return nil }
        return entry(key)
    }

    private func cell(for item: Item) -> UITableViewCell {
        let name = switch item {
        case .name: NameCell.name
        case .line: LineCell.name
        case .newTab: NewTabCell.name
        case .entry: EntryCell.name
        }
        let cell = table.dequeueReusableCell(withIdentifier: name) ?? UITableViewCell()
        dress(cell, as: item)
        return cell
    }

    private func dress(_ cell: UITableViewCell, as item: Item) {
        switch (cell, item) {
        case (let cell as NameCell, .name):
            let menu = isPrivate ? nil : sidebar.menu(for: entries.space)
            let image = isPrivate ? .icon(StandardImageIdentifiers.Large.privateMode, size: 18) : entries.space.image(size: 15)
            cell.show(entries.space.name, image: image, menu: menu, scheme: scheme)
        case (let cell as LineCell, .line):
            let spaceId = entries.space.id
            let clear = { [sidebar] in sidebar.closeTabs(in: spaceId) }
            cell.show(onClear: entries.tabs.isEmpty ? nil : clear, scheme: scheme)
        case (let cell as NewTabCell, .newTab):
            cell.show(scheme: scheme)
        case (let cell as EntryCell, .entry(let key)):
            guard let entry = entry(key) else { return }
            cell.show(entry, scheme: scheme, sidebar: sidebar)
        default: break
        }
    }

    // MARK: - UITableViewDelegate

    func tableView(_ tableView: UITableView, heightForRowAt indexPath: IndexPath) -> CGFloat {
        switch source.itemIdentifier(for: indexPath) {
        case .name: 44
        case .line: 32
        case .newTab: Sizes.row
        case .entry, nil: Sizes.row + 2
        }
    }

    func tableView(_ tableView: UITableView, didSelectRowAt indexPath: IndexPath) {
        tableView.deselectRow(at: indexPath, animated: false)
        if let entry = entry(at: indexPath) {
            sidebar.open(entry)
        } else if source.itemIdentifier(for: indexPath) == .newTab {
            sidebar.newTab()
        }
    }

    func tableView(
        _ tableView: UITableView, contextMenuConfigurationForRowAt indexPath: IndexPath, point: CGPoint
    ) -> UIContextMenuConfiguration? {
        guard let entry = entry(at: indexPath) else { return nil }
        return UIContextMenuConfiguration(actionProvider: { [sidebar] _ in sidebar.menu(for: entry) })
    }

    // MARK: - Picking rows up

    func tableView(
        _ tableView: UITableView, itemsForBeginning session: any UIDragSession, at indexPath: IndexPath
    ) -> [UIDragItem] {
        guard let entry = entry(at: indexPath) else { return [] }
        let provider = URL(string: entry.url).map { NSItemProvider(object: $0 as NSURL) } ?? NSItemProvider()
        let item = UIDragItem(itemProvider: provider)
        item.localObject = entry
        return [item]
    }

    func tableView(
        _ tableView: UITableView, dropSessionDidUpdate session: any UIDropSession,
        withDestinationIndexPath destinationIndexPath: IndexPath?
    ) -> UITableViewDropProposal {
        guard session.localDragSession?.items.first?.localObject is Entry else {
            return UITableViewDropProposal(operation: .cancel)
        }
        return UITableViewDropProposal(operation: .move, intent: .insertAtDestinationIndexPath)
    }

    func tableView(_ tableView: UITableView, performDropWith coordinator: any UITableViewDropCoordinator) {
        guard let item = coordinator.items.first?.dragItem, let entry = item.localObject as? Entry else { return }
        let path = coordinator.destinationIndexPath ?? IndexPath(row: entries.tabs.count, section: Section.tabs.rawValue)
        guard let section = Section(rawValue: path.section) else { return }
        sidebar.drop(entry, at: entries.slot(for: entry, in: section, at: path.row))

        // By now the row is where it belongs, maybe by another name.
        let landed = (entries.pinned + entries.tabs).first {
            $0.key == entry.key || ($0.tabId != nil && $0.tabId == entry.tabId)
        }
        if let landed, let target = source.indexPath(for: .entry(landed.key)) { coordinator.drop(item, toRowAt: target) }
    }
}

// MARK: - Rows

private class SidebarCell: UITableViewCell {
    class var name: String { String(describing: self) }

    override init(style: UITableViewCell.CellStyle, reuseIdentifier: String?) {
        super.init(style: style, reuseIdentifier: reuseIdentifier)
        backgroundColor = .clear
        selectionStyle = .none
        setUp()
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func setUp() {}

    func label(_ font: UIFont) -> UILabel {
        let label = UILabel()
        label.font = font
        label.adjustsFontForContentSizeCategory = true
        return label
    }

    func row(_ views: [UIView], insets: UIEdgeInsets) -> UIStackView {
        let row = UIStackView(arrangedSubviews: views)
        row.alignment = .center
        contentView.fill(with: row, insets: insets)
        return row
    }
}

private final class NameCell: SidebarCell {
    private let symbol = UIImageView()
    private lazy var title = label(.hinagiHeading)
    private let more = IconButton(.icon(StandardImageIdentifiers.Large.ellipsis, size: 18), label: "")

    override func setUp() {
        symbol.contentMode = .center
        symbol.widthAnchor.constraint(equalToConstant: 22).isActive = true
        more.showsMenuAsPrimaryAction = true
        row([symbol, title, more], insets: UIEdgeInsets(top: 0, left: 9, bottom: 0, right: 0)).setCustomSpacing(9, after: symbol)
        title.accessibilityTraits = .header
    }

    func show(_ name: String, image: UIImage?, menu: UIMenu?, scheme: Scheme) {
        symbol.image = image
        symbol.tintColor = UIColor(scheme.ink)
        title.text = name
        title.textColor = UIColor(scheme.ink)
        more.isHidden = menu == nil
        more.menu = menu
        more.accessibilityLabel = Words.spaceMenu.text(name)
        more.wear(scheme.inkMuted)
    }
}

/// The line between what stays and what does not.
private final class LineCell: SidebarCell {
    private let line = UIView()
    private let clear = UIButton(type: .system)
    private var onClear: (() -> Void)?

    override func setUp() {
        line.heightAnchor.constraint(equalToConstant: 1).isActive = true
        clear.titleLabel?.font = .hinagiLabel
        clear.setTitle(Words.clear.text, for: .normal)
        clear.setContentHuggingPriority(.required, for: .horizontal)
        clear.setContentCompressionResistancePriority(.required, for: .horizontal)
        clear.addAction(UIAction { [weak self] _ in self?.onClear?() }, for: .touchUpInside)
        clear.heightAnchor.constraint(equalToConstant: 32).isActive = true
        row([line, clear], insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 16)).spacing = 12
    }

    func show(onClear: (() -> Void)?, scheme: Scheme) {
        self.onClear = onClear
        clear.isHidden = onClear == nil
        clear.tintColor = UIColor(scheme.inkMuted)
        line.backgroundColor = UIColor(scheme.hairline)
    }
}

private final class NewTabCell: SidebarCell {
    private let plus = UIImageView(image: .icon(StandardImageIdentifiers.Large.plus, size: 20))
    private lazy var title = label(.hinagiRow)

    override func setUp() {
        title.text = Words.newTab.text
        plus.setContentHuggingPriority(.required, for: .horizontal)
        row([plus, title], insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 10)).spacing = 10
        isAccessibilityElement = true
        accessibilityLabel = Words.newTab.text
        accessibilityTraits = .button
    }

    func show(scheme: Scheme) {
        plus.tintColor = UIColor(scheme.inkMuted)
        title.textColor = UIColor(scheme.inkMuted)
    }
}

private final class EntryCell: SidebarCell {
    private let card = UIView()
    private let icon = FaviconImageView(frame: .zero)
    private let back = IconButton(
        .icon(StandardImageIdentifiers.Large.appendUpLeft, size: 16), label: Words.pinReturn.text, size: 26
    )
    private lazy var title = label(.hinagiRow)
    private let close = IconButton(.icon(StandardImageIdentifiers.Large.cross, size: 16), label: "", size: Sizes.row)
    private var pressed = UIColor.clear
    private var resting = UIColor.clear
    private var iconUrl: String?

    override func setUp() {
        card.layer.cornerRadius = Sizes.rowCorner
        card.layer.cornerCurve = .continuous
        card.layer.shadowRadius = 2
        card.layer.shadowOffset = CGSize(width: 0, height: 1)
        contentView.fill(with: card, insets: UIEdgeInsets(top: 1, left: 0, bottom: 1, right: 0))

        icon.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            icon.widthAnchor.constraint(equalToConstant: 20),
            icon.heightAnchor.constraint(equalToConstant: 20),
        ])
        title.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        title.setContentHuggingPriority(.defaultLow, for: .horizontal)
        let row = UIStackView(arrangedSubviews: [icon, back, title, close])
        row.alignment = .center
        card.fill(with: row, insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 0))
        row.setCustomSpacing(10, after: icon)
    }

    func show(_ entry: Entry, scheme: Scheme, sidebar: SidebarController) {
        if iconUrl != entry.iconUrl {
            iconUrl = entry.iconUrl
            icon.setFavicon(FaviconImageViewModel(siteURLString: entry.iconUrl, faviconCornerRadius: 5))
        }
        icon.alpha = entry.isAsleep ? 0.55 : 1
        back.isHidden = !entry.isAway
        back.onTap = { [weak sidebar] in sidebar?.returnToPin(entry) }
        back.wear(scheme.inkMuted)
        title.text = entry.title
        title.textColor = UIColor(entry.isAsleep && !entry.isSelected ? scheme.inkMuted : scheme.ink)
        close.isHidden = entry.tabId == nil
        close.accessibilityLabel = Words.closeEntry.text(entry.title)
        close.onTap = { [weak sidebar] in sidebar?.close(entry) }
        close.wear(entry.isSelected ? scheme.inkMuted : scheme.inkFaint)

        resting = entry.isSelected ? UIColor(scheme.pebbleSelected) : entry.isBeside ? UIColor(scheme.pebble) : .clear
        pressed = entry.isSelected ? resting : UIColor(entry.isBeside ? scheme.pebblePressed : scheme.pebble)
        card.backgroundColor = resting
        card.layer.shadowColor = UIColor(scheme.shadow).cgColor
        card.layer.shadowOpacity = entry.isSelected && !scheme.isDark ? 0.5 : 0

        isAccessibilityElement = true
        accessibilityLabel = entry.title
        accessibilityTraits = entry.isSelected ? [.button, .selected] : .button
        accessibilityCustomActions = entry.tabId == nil ? [] : [
            UIAccessibilityCustomAction(name: Words.close.text) { [weak sidebar] _ in
                sidebar?.close(entry)
                return true
            },
        ]
    }

    override func setHighlighted(_ highlighted: Bool, animated: Bool) {
        super.setHighlighted(highlighted, animated: animated)
        card.backgroundColor = highlighted ? pressed : resting
    }
}
