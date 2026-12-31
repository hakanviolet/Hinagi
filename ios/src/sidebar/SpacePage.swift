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
        case name, border, newTab
        case folder(String)
        /// Whether it is a pair decides how high it is, so a line that becomes one counts as another.
        case line(String, isPair: Bool)
        /// The title decides how high it is.
        case story(String, title: String)
        case nothingNew(String)

        init(_ line: Line) { self = .line(line.key, isPair: line.isPair) }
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
        table.register(EntriesCell.self, forCellReuseIdentifier: EntriesCell.name)
        table.register(NameCell.self, forCellReuseIdentifier: NameCell.name)
        table.register(BorderCell.self, forCellReuseIdentifier: BorderCell.name)
        table.register(FolderCell.self, forCellReuseIdentifier: FolderCell.name)
        table.register(StoryCell.self, forCellReuseIdentifier: StoryCell.name)
        table.register(NothingNewCell.self, forCellReuseIdentifier: NothingNewCell.name)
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
        next.appendItems(entries.rows.map { row -> Item in
            switch row {
            case .folder(let folder): .folder(folder.folder.id)
            case .line(let line, _): Item(line)
            case .story(let entry): .story(entry.key, title: entry.story.title)
            case .nothingNew: .nothingNew(row.key)
            }
        }, toSection: .pinned)
        next.appendItems(isPrivate ? [.newTab] : [.border, .newTab], toSection: .middle)
        next.appendItems(entries.tabs.map { Item($0) }, toSection: .tabs)
        source.apply(next, animatingDifferences: animated && isShown && window != nil)
        isShown = true

        // Rows that stay do not notice by themselves that something about them has changed.
        for path in table.indexPathsForVisibleRows ?? [] {
            if let cell = table.cellForRow(at: path), let item = source.itemIdentifier(for: path) { dress(cell, as: item) }
        }
    }

    private func line(at path: IndexPath) -> Line? {
        guard case .line(let key, _) = source.itemIdentifier(for: path) else { return nil }
        return entries.lines.first { $0.key == key }
    }

    private func folder(at path: IndexPath) -> FolderEntries? {
        guard case .folder(let id) = source.itemIdentifier(for: path) else { return nil }
        return entries.folders.first { $0.folder.id == id }
    }

    private func story(_ item: Item?) -> StoryEntry? {
        guard case .story(let key, _) = item else { return nil }
        return entries.folders.lazy.flatMap(\.stories).first { $0.key == key }
    }

    private func cell(for item: Item) -> UITableViewCell {
        let name = switch item {
        case .name: NameCell.name
        case .border: BorderCell.name
        case .newTab: NewTabCell.name
        case .folder: FolderCell.name
        case .line: EntriesCell.name
        case .story: StoryCell.name
        case .nothingNew: NothingNewCell.name
        }
        let cell = table.dequeueReusableCell(withIdentifier: name) ?? UITableViewCell()
        dress(cell, as: item)
        return cell
    }

    private func dress(_ cell: UITableViewCell, as item: Item) {
        switch (cell, item) {
        case (let cell as NameCell, .name):
            let menu = isPrivate ? nil : sidebar.menu(for: entries.space, isInFront: true)
            let image = isPrivate ? .icon(StandardImageIdentifiers.Large.privateMode, size: 18) : entries.space.image(size: 15)
            cell.show(entries.space.name, image: image, menu: menu, scheme: scheme)
        case (let cell as BorderCell, .border):
            let spaceId = entries.space.id
            let clear = { [sidebar] in sidebar.closeTabs(in: spaceId) }
            cell.show(onClear: entries.tabs.isEmpty ? nil : clear, scheme: scheme)
        case (let cell as NewTabCell, .newTab):
            cell.show(scheme: scheme)
        case (let cell as FolderCell, .folder(let id)):
            guard let folder = entries.folders.first(where: { $0.folder.id == id }) else { return }
            cell.show(folder, scheme: scheme)
        case (let cell as EntriesCell, .line(let key, _)):
            guard let line = entries.lines.first(where: { $0.key == key }) else { return }
            cell.show(line, scheme: scheme, sidebar: sidebar)
        case (let cell as StoryCell, .story):
            guard let entry = story(item) else { return }
            cell.show(entry, scheme: scheme, sidebar: sidebar)
        case (let cell as NothingNewCell, .nothingNew):
            cell.show(scheme: scheme)
        default: break
        }
    }

    // MARK: - UITableViewDelegate

    func tableView(_ tableView: UITableView, heightForRowAt indexPath: IndexPath) -> CGFloat {
        switch source.itemIdentifier(for: indexPath) {
        case .name: 44
        case .border: 32
        case .newTab: Sizes.row
        case .line(_, isPair: true): EntriesCell.pairHeight
        case .story: UITableView.automaticDimension
        case .folder, .line, .nothingNew, nil: Sizes.row + 2
        }
    }

    func tableView(_ tableView: UITableView, didSelectRowAt indexPath: IndexPath) {
        tableView.deselectRow(at: indexPath, animated: false)
        if let entry = (tableView.cellForRow(at: indexPath) as? EntriesCell)?.touched {
            sidebar.open(entry)
        } else if let folder = folder(at: indexPath) {
            sidebar.toggle(folder.folder)
        } else if let entry = story(source.itemIdentifier(for: indexPath)) {
            sidebar.open(entry)
        } else if source.itemIdentifier(for: indexPath) == .newTab {
            sidebar.newTab()
        }
    }

    func tableView(
        _ tableView: UITableView, contextMenuConfigurationForRowAt indexPath: IndexPath, point: CGPoint
    ) -> UIContextMenuConfiguration? {
        // A long press on a story shows that instead.
        if let folder = folder(at: indexPath)?.folder {
            return UIContextMenuConfiguration(actionProvider: { [sidebar] _ in sidebar.menu(for: folder) })
        }
        if source.itemIdentifier(for: indexPath) == .newTab {
            let menu = sidebar.newTabMenu()
            return menu.children.isEmpty ? nil : UIContextMenuConfiguration(actionProvider: { _ in menu })
        }
        guard let line = line(at: indexPath), let cell = tableView.cellForRow(at: indexPath) as? EntriesCell,
              let entry = cell.entry(at: tableView.convert(point, to: cell))
        else { return nil }
        // Both of a pair are lifted, as both can be carried away, so the menu says which one it is about. A preview of
        // that one alone kept the row from being carried away.
        return UIContextMenuConfiguration(actionProvider: { [sidebar] _ in
            UIMenu(title: line.isPair ? entry.title : "", children: sidebar.menu(for: entry).children)
        })
    }

    // MARK: - Picking rows up

    func tableView(
        _ tableView: UITableView, itemsForBeginning session: any UIDragSession, at indexPath: IndexPath
    ) -> [UIDragItem] {
        if let folder = folder(at: indexPath)?.folder {
            let item = UIDragItem(itemProvider: NSItemProvider())
            item.localObject = folder
            return [item]
        }
        guard let line = line(at: indexPath) else { return [] }
        let provider = URL(string: line.anchor.url).map { NSItemProvider(object: $0 as NSURL) } ?? NSItemProvider()
        let item = UIDragItem(itemProvider: provider)
        item.localObject = line
        return [item]
    }

    func tableView(
        _ tableView: UITableView, dropSessionDidUpdate session: any UIDropSession,
        withDestinationIndexPath destinationIndexPath: IndexPath?
    ) -> UITableViewDropProposal {
        let lifted = session.localDragSession?.items.first?.localObject
        guard lifted is Line || lifted is PinFolder else { return UITableViewDropProposal(operation: .cancel) }
        let isInside = lifted is Line && destinationIndexPath.flatMap { folder(at: $0, below: session) } != nil
        return UITableViewDropProposal(
            operation: .move, intent: isInside ? .insertIntoDestinationIndexPath : .insertAtDestinationIndexPath
        )
    }

    func tableView(_ tableView: UITableView, dragPreviewParametersForRowAt indexPath: IndexPath) -> UIDragPreviewParameters? {
        previewParameters(at: indexPath)
    }

    func tableView(_ tableView: UITableView, dropPreviewParametersForRowAt indexPath: IndexPath) -> UIDragPreviewParameters? {
        previewParameters(at: indexPath)
    }

    private func previewParameters(at path: IndexPath) -> UIDragPreviewParameters? {
        guard let cell = table.cellForRow(at: path) else { return nil }
        let parameters = UIDragPreviewParameters()
        parameters.backgroundColor = UIColor(scheme.panel)
        parameters.visiblePath = (cell as? EntriesCell)?.outline
            ?? UIBezierPath(roundedRect: cell.bounds.insetBy(dx: 0, dy: 1), cornerRadius: Sizes.rowCorner)
        return parameters
    }

    /// The folder in a row, if the finger is on it and not between that row and the next. Live folders take nothing.
    private func folder(at path: IndexPath, below session: any UIDropSession) -> FolderEntries? {
        guard let folder = folder(at: path), !folder.isLive else { return nil }
        let row = table.rectForRow(at: path)
        return row.insetBy(dx: 0, dy: row.height / 5).contains(session.location(in: table)) ? folder : nil
    }

    func tableView(_ tableView: UITableView, performDropWith coordinator: any UITableViewDropCoordinator) {
        guard let item = coordinator.items.first?.dragItem else { return }
        let end = IndexPath(row: entries.tabs.count, section: Section.tabs.rawValue)
        // A section without rows may not be named as the destination, so the finger has to tell.
        let newTab = source.indexPath(for: .newTab).flatMap(tableView.cellForRow(at:))
        let isBelow = newTab.map { coordinator.session.location(in: tableView).y > $0.frame.maxY } ?? false
        let path = entries.tabs.isEmpty && isBelow ? end : coordinator.destinationIndexPath ?? end
        guard let section = Section(rawValue: path.section) else { return }

        if let folder = item.localObject as? PinFolder {
            guard let place = entries.place(forFolder: folder.id, in: section, at: path.row) else { return }
            sidebar.place(folder, at: place.targetId, below: place.below)
            if let target = source.indexPath(for: .folder(folder.id)) { coordinator.drop(item, toRowAt: target) }
            return
        }
        guard let line = item.localObject as? Line else { return }
        if coordinator.proposal.intent == .insertIntoDestinationIndexPath, let folder = folder(at: path) {
            sidebar.drop(line, at: .inside(folderId: folder.folder.id, first: false))
        } else {
            sidebar.drop(line, at: entries.slot(for: line, in: section, at: path.row))
        }

        // By now the row is where it belongs, maybe by another name. In a closed folder it is out of sight.
        let landed = entries.lines.first {
            $0.key == line.key || ($0.anchor.tabId != nil && line.entries.map(\.tabId).contains($0.anchor.tabId))
        }
        if let landed, let target = source.indexPath(for: Item(landed)) { coordinator.drop(item, toRowAt: target) }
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
private final class BorderCell: SidebarCell {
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

/// A folder. A tap opens and closes it.
private final class FolderCell: SidebarCell {
    private let icon = UIImageView()
    private var iconName = ""
    private lazy var title = label(.hinagiRow)
    private lazy var count = label(.hinagiLabel)
    private let arrow = UIImageView(image: .icon(StandardImageIdentifiers.Large.chevronDown, size: 18))
    private let card = UIView()
    private var pressed = UIColor.clear

    override func setUp() {
        card.layer.cornerRadius = Sizes.rowCorner
        card.layer.cornerCurve = .continuous
        contentView.fill(with: card, insets: UIEdgeInsets(top: 1, left: 0, bottom: 1, right: 0))
        [icon, count, arrow].forEach { $0.setContentHuggingPriority(.required, for: .horizontal) }
        title.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        let row = row([icon, title, count, arrow], insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 12))
        row.spacing = 6
        row.setCustomSpacing(10, after: icon)
        isAccessibilityElement = true
        accessibilityTraits = .button
    }

    func show(_ entries: FolderEntries, scheme: Scheme) {
        let isOpen = entries.folder.isOpen
        let name = entries.isLive ? StandardImageIdentifiers.Large.newsfeed : StandardImageIdentifiers.Large.folder
        if name != iconName {
            iconName = name
            icon.image = .icon(name, size: 20)
        }
        icon.tintColor = UIColor(scheme.ink)
        title.text = entries.folder.name
        title.textColor = UIColor(scheme.ink)
        count.text = String(entries.count)
        count.textColor = UIColor(scheme.inkMuted)
        // An open folder shows what it has, but in a live one some of that may have been opened.
        count.isHidden = entries.count == 0 || (isOpen && !entries.isLive)
        arrow.tintColor = UIColor(scheme.inkMuted)
        pressed = UIColor(scheme.pebble)
        // Closed, it points to where the text goes.
        let turn: CGFloat = effectiveUserInterfaceLayoutDirection == .rightToLeft ? .pi / 2 : -.pi / 2
        let change = { self.arrow.transform = isOpen ? .identity : CGAffineTransform(rotationAngle: turn) }
        window == nil ? change() : UIView.animate(withDuration: 0.2, animations: change)
        accessibilityLabel = entries.folder.name
        let news = entries.isLive && entries.count > 0 ? [Words.feedUnopened.text(String(entries.count))] : []
        accessibilityValue = ([(isOpen ? Words.folderOpen : .folderClosed).text] + news).joined(separator: ", ")
    }

    override func setHighlighted(_ highlighted: Bool, animated: Bool) {
        super.setHighlighted(highlighted, animated: animated)
        card.backgroundColor = highlighted ? pressed : .clear
    }
}

/// Something new in a live folder. A tap opens it, a long press shows it above the page.
private final class StoryCell: SidebarCell {
    private static let dotSize: CGFloat = 6

    private let card = UIView()
    private let dot = UIView()
    private lazy var title = label(.hinagiRow)
    private var pressed = UIColor.clear
    private var onPeek: (() -> Void)?

    override func setUp() {
        card.layer.cornerRadius = Sizes.rowCorner
        card.layer.cornerCurve = .continuous
        contentView.fill(with: card, insets: UIEdgeInsets(top: 1, left: EntriesCell.indent, bottom: 1, right: 0))
        dot.layer.cornerRadius = Self.dotSize / 2
        title.numberOfLines = 2
        // The dot is as wide as the icon of a site, so that all titles start at the same place.
        let sign = UIView()
        dot.translatesAutoresizingMaskIntoConstraints = false
        sign.addSubview(dot)
        let height = contentView.heightAnchor.constraint(greaterThanOrEqualToConstant: Sizes.row + 2)
        // The table is a fraction of a point off at times.
        height.priority = UILayoutPriority(999)
        NSLayoutConstraint.activate([
            sign.widthAnchor.constraint(equalToConstant: 20),
            sign.heightAnchor.constraint(equalToConstant: 20),
            dot.widthAnchor.constraint(equalToConstant: Self.dotSize),
            dot.heightAnchor.constraint(equalToConstant: Self.dotSize),
            dot.centerXAnchor.constraint(equalTo: sign.centerXAnchor),
            dot.centerYAnchor.constraint(equalTo: sign.centerYAnchor),
            height,
        ])
        row([sign, title], insets: UIEdgeInsets(top: 6, left: EntriesCell.indent + 10, bottom: 6, right: 10)).spacing = 10

        let press = UILongPressGestureRecognizer(target: self, action: #selector(peek))
        addGestureRecognizer(press)
        isAccessibilityElement = true
        accessibilityTraits = .button
        accessibilityIdentifier = "Hinagi.story"
    }

    func show(_ entry: StoryEntry, scheme: Scheme, sidebar: SidebarController) {
        title.text = entry.story.title
        title.textColor = UIColor(entry.isOpened ? scheme.inkMuted : scheme.ink)
        dot.backgroundColor = UIColor(scheme.accent)
        dot.isHidden = entry.isOpened
        pressed = UIColor(scheme.pebble)
        onPeek = { [weak sidebar] in sidebar?.peek(at: entry) }
        accessibilityLabel = entry.story.title
        accessibilityValue = (entry.isOpened ? Words.feedOpened : .feedNew).text
        accessibilityCustomActions = [UIAccessibilityCustomAction(name: Words.peek.text) { [weak self] _ in
            self?.onPeek?()
            return self?.onPeek != nil
        }]
    }

    @objc
    private func peek(_ gesture: UILongPressGestureRecognizer) {
        guard gesture.state == .began else { return }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        onPeek?()
    }

    override func setHighlighted(_ highlighted: Bool, animated: Bool) {
        super.setHighlighted(highlighted, animated: animated)
        card.backgroundColor = highlighted ? pressed : .clear
    }
}

private final class NothingNewCell: SidebarCell {
    private lazy var title = label(.hinagiRow)

    override func setUp() {
        title.text = Words.feedEmpty.text
        // Where the titles of stories start.
        _ = row([title], insets: UIEdgeInsets(top: 0, left: EntriesCell.indent + 40, bottom: 0, right: 10))
    }

    func show(scheme: Scheme) {
        title.textColor = UIColor(scheme.inkMuted)
    }
}

/// One entry, or two that share the screen. Those lie in one frame.
private final class EntriesCell: SidebarCell {
    private static let space: CGFloat = 3
    private static let inset: CGFloat = 3
    static let pairHeight = 2 * (Sizes.row + space + inset)
    /// How far what is in a folder is from the edge.
    static let indent: CGFloat = 16

    private let frameView = UIView()
    private let halves = [EntryView(), EntryView()]
    private lazy var stack = UIStackView(arrangedSubviews: halves)
    private var start: NSLayoutConstraint?
    private var outside: [NSLayoutConstraint] = []
    private var inside: [NSLayoutConstraint] = []
    private var line: Line?
    private var touch = CGPoint.zero

    /// The entry that the finger was on last.
    var touched: Entry? { entry(at: touch) }

    override func setUp() {
        frameView.layer.cornerRadius = Sizes.rowCorner + Self.inset
        frameView.layer.cornerCurve = .continuous
        frameView.translatesAutoresizingMaskIntoConstraints = false
        contentView.addSubview(frameView)
        stack.axis = .vertical
        stack.distribution = .fillEqually
        stack.translatesAutoresizingMaskIntoConstraints = false
        frameView.addSubview(stack)
        let start = frameView.leadingAnchor.constraint(equalTo: contentView.leadingAnchor)
        self.start = start
        outside = [
            frameView.topAnchor.constraint(equalTo: contentView.topAnchor),
            contentView.bottomAnchor.constraint(equalTo: frameView.bottomAnchor),
        ]
        inside = [
            stack.topAnchor.constraint(equalTo: frameView.topAnchor),
            stack.leadingAnchor.constraint(equalTo: frameView.leadingAnchor),
            frameView.trailingAnchor.constraint(equalTo: stack.trailingAnchor),
            frameView.bottomAnchor.constraint(equalTo: stack.bottomAnchor),
        ]
        NSLayoutConstraint.activate(
            [start, frameView.trailingAnchor.constraint(equalTo: contentView.trailingAnchor)] + outside + inside
        )
    }

    func show(_ line: Line, scheme: Scheme, sidebar: SidebarController) {
        self.line = line
        start?.constant = line.anchor.folderId == nil ? 0 : Self.indent
        outside.forEach { $0.constant = line.isPair ? Self.space : 1 }
        inside.forEach { $0.constant = line.isPair ? Self.inset : 0 }
        // The pair on screen stands out a little more.
        let border = line.anchor.isOnScreen ? scheme.inkFaint : scheme.hairline
        frameView.layer.borderColor = UIColor(border).cgColor
        frameView.layer.borderWidth = line.isPair ? 1 : 0
        frameView.backgroundColor = line.isPair ? UIColor(scheme.pebble) : .clear
        for (index, half) in halves.enumerated() {
            half.isHidden = !line.entries.indices.contains(index)
            if !half.isHidden { half.show(line.entries[index], isPaired: line.isPair, scheme: scheme, sidebar: sidebar) }
        }
        accessibilityElements = halves.filter { !$0.isHidden }
    }

    /// The outline of all there is to pick up.
    var outline: UIBezierPath {
        let corner = Sizes.rowCorner + (line?.isPair == true ? Self.inset : 0)
        return UIBezierPath(roundedRect: convert(frameView.bounds, from: frameView), cornerRadius: corner)
    }

    func entry(at point: CGPoint) -> Entry? {
        guard let line else { return nil }
        return line.isPair && point.y > bounds.midY ? line.entries[1] : line.entries[0]
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        if let point = touches.first?.location(in: self) { touch = point }
        super.touchesBegan(touches, with: event)
    }

    override func setHighlighted(_ highlighted: Bool, animated: Bool) {
        super.setHighlighted(highlighted, animated: animated)
        let pressed = line?.entries.firstIndex { $0.key == touched?.key }
        for (index, half) in halves.enumerated() { half.isPressed = highlighted && index == pressed }
    }
}

private final class EntryView: UIView {
    private let icon = FaviconImageView(frame: .zero)
    private let back = IconButton(
        .icon(StandardImageIdentifiers.Large.appendUpLeft, size: 16), label: Words.pinReturn.text, size: 26
    )
    private let title = UILabel()
    private let partner = PartnerSign(hasSymbol: true)
    private let mute = IconButton(nil, label: "", size: 34)
    private let close = IconButton(.icon(StandardImageIdentifiers.Large.cross, size: 16), label: "", size: Sizes.row)
    private var pressed = UIColor.clear
    private var resting = UIColor.clear
    private var iconUrl: String?
    private var onOpen: (() -> Void)?

    var isPressed = false { didSet { backgroundColor = isPressed ? pressed : resting } }

    init() {
        super.init(frame: .zero)
        layer.cornerRadius = Sizes.rowCorner
        layer.cornerCurve = .continuous
        layer.shadowRadius = 2
        layer.shadowOffset = CGSize(width: 0, height: 1)

        icon.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            icon.widthAnchor.constraint(equalToConstant: 20),
            icon.heightAnchor.constraint(equalToConstant: 20),
        ])
        title.font = .hinagiRow
        title.adjustsFontForContentSizeCategory = true
        title.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        title.setContentHuggingPriority(.defaultLow, for: .horizontal)
        let row = UIStackView(arrangedSubviews: [icon, back, title, partner, mute, close])
        row.alignment = .center
        fill(with: row, insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 0))
        row.setCustomSpacing(10, after: icon)
        row.setCustomSpacing(6, after: title)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    /// - Parameter isPaired: Whether the page it shares the screen with is right above or below.
    func show(_ entry: Entry, isPaired: Bool, scheme: Scheme, sidebar: SidebarController) {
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
        partner.show(isPaired ? nil : entry.partner, scheme: scheme)
        mute.isHidden = !entry.hasSound
        mute.show(.speaker(of: entry, size: 13), label: entry.muteWord.text)
        mute.onTap = { [weak sidebar] in sidebar?.toggleMute(entry) }
        mute.wear(scheme.inkMuted)
        close.isHidden = entry.tabId == nil
        close.accessibilityLabel = Words.closeEntry.text(entry.title)
        close.onTap = { [weak sidebar] in sidebar?.close(entry) }
        close.wear(entry.isSelected ? scheme.inkMuted : scheme.inkFaint)

        // The frame of a pair already says that the other page is on screen.
        let isBeside = entry.isBeside && !isPaired
        resting = entry.isSelected ? UIColor(scheme.pebbleSelected) : isBeside ? UIColor(scheme.pebble) : .clear
        pressed = entry.isSelected ? resting : UIColor(isBeside ? scheme.pebblePressed : scheme.pebble)
        backgroundColor = isPressed ? pressed : resting
        layer.shadowColor = UIColor(scheme.shadow).cgColor
        layer.shadowOpacity = entry.isSelected && !scheme.isDark ? 0.5 : 0

        onOpen = { [weak sidebar] in sidebar?.open(entry) }
        isAccessibilityElement = true
        accessibilityIdentifier = "Hinagi.entry"
        accessibilityLabel = entry.title
        accessibilityValue = entry.partner.map { Words.splitWith.text($0.title) }
        accessibilityTraits = entry.isSelected ? [.button, .selected] : .button
        func action(_ word: Words, _ act: @escaping (SidebarController) -> Void) -> UIAccessibilityCustomAction {
            UIAccessibilityCustomAction(name: word.text) { [weak sidebar] _ in
                sidebar.map(act)
                return true
            }
        }
        accessibilityCustomActions = (entry.tabId == nil ? [] : [action(.close) { $0.close(entry) }])
            + (entry.hasSound ? [action(entry.muteWord) { $0.toggleMute(entry) }] : [])
    }

    override func accessibilityActivate() -> Bool {
        onOpen?()
        return onOpen != nil
    }
}
