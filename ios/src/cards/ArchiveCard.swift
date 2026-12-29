// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import SiteImageView
import UIKit

/// The pages that were put away, and after how long that happens.
final class ArchiveCard: FloatingCard, UIScrollViewDelegate {
    /// How many pages are added at a time while the finger goes down the list.
    private static let batch = 30

    private let tabManager: TabManager
    private let spaces: Spaces
    private let titleLabel = UILabel()
    private let clear = UIButton(type: .system)
    private let done = UIButton(type: .system)
    private let question = UILabel()
    private let note = UILabel()
    private let choices: [(hours: Int, choice: Choice)]
    private let border = UIView()
    private let empty = UILabel()
    private let list = UIStackView()
    private var rows: [String: ArchiveRow] = [:]
    private var room = ArchiveCard.batch

    init(_ tabManager: TabManager, isDark: Bool) {
        self.tabManager = tabManager
        spaces = tabManager.spaces
        choices = Layout.archiveChoices.map { ($0, Choice(Self.name(of: $0))) }
        super.init(isDark: isDark, darkness: 0.1)
    }

    /// How long that is, in words.
    private static func name(of hours: Int) -> String {
        guard hours > 0 else { return Words.archiveOff.text }
        var calendar = Calendar.current
        calendar.locale = Words.locale
        let formatter = DateComponentsFormatter()
        formatter.calendar = calendar
        formatter.unitsStyle = .full
        formatter.allowedUnits = hours < 24 ? .hour : .day
        return formatter.string(from: TimeInterval(hours * 60 * 60)) ?? "\(hours)"
    }

    // MARK: - Setting up

    override func viewDidLoad() {
        super.viewDidLoad()
        scroll.delegate = self
        content.spacing = 10
        content.isLayoutMarginsRelativeArrangement = true
        content.layoutMargins = UIEdgeInsets(top: 12, left: 0, bottom: 14, right: 0)

        question.text = Words.archiveAfter.text
        note.text = Words.archiveNote.text
        empty.text = Words.archiveEmpty.text
        empty.textAlignment = .center
        for label in [question, note, empty] {
            label.font = .hinagiLabel
            label.numberOfLines = 0
        }
        empty.font = .hinagiRow
        for (hours, choice) in choices { choice.onTap = { [weak self] in self?.archive(after: hours) } }
        border.heightAnchor.constraint(equalToConstant: 1).isActive = true
        empty.heightAnchor.constraint(greaterThanOrEqualToConstant: 72).isActive = true
        list.axis = .vertical

        let views: [UIView] = [
            header(), padded(question), strip(choices.map(\.choice), spacing: 6), padded(note),
            padded(border), empty, list,
        ]
        views.forEach(content.addArrangedSubview)
        update()
    }

    private func header() -> UIView {
        titleLabel.text = Words.archive.text
        titleLabel.font = .hinagiTitle
        titleLabel.accessibilityTraits = .header
        titleLabel.setContentHuggingPriority(.defaultLow, for: .horizontal)
        titleLabel.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        clear.setTitle(Words.clear.text, for: .normal)
        // The menu asks whether that is meant.
        clear.showsMenuAsPrimaryAction = true
        clear.menu = UIMenu(children: [
            UIAction(
                title: Words.archiveClear.text,
                image: UIImage(named: StandardImageIdentifiers.Large.delete)?.withRenderingMode(.alwaysTemplate),
                attributes: .destructive
            ) { [weak self] _ in
                self?.spaces.edit { $0.emptyingArchive() }
                self?.update()
            },
        ])
        done.setTitle(Words.editorDone.text, for: .normal)
        done.addAction(UIAction { [weak self] _ in self?.leave() }, for: .touchUpInside)
        for button in [clear, done] {
            button.titleLabel?.font = .hinagiHeading
            button.setContentHuggingPriority(.required, for: .horizontal)
            button.setContentCompressionResistancePriority(.required, for: .horizontal)
        }
        let row = UIStackView(arrangedSubviews: [titleLabel, clear, done])
        row.alignment = .center
        row.spacing = 18
        row.heightAnchor.constraint(greaterThanOrEqualToConstant: Sizes.control).isActive = true
        return padded(row)
    }

    // MARK: - Changing things

    private func archive(after hours: Int) {
        spaces.edit { $0.archiving(after: hours) }
        update()
        Task { [weak self] in
            await Tidying.tidy()
            self?.update()
        }
    }

    private func reopen(_ page: ArchivedTab) {
        leave()
        tabManager.reopen(page)
    }

    private func remove(_ page: ArchivedTab) {
        spaces.edit { $0.takingOut(page.id) }
        update()
    }

    private func update() {
        let layout = spaces.layout
        let scheme = SpaceTheme.of(layout.active.field, isDark: isDark).scheme
        for (hours, choice) in choices { choice.wear(scheme, isSelected: hours == layout.archiveAfter) }
        clear.isHidden = layout.archive.isEmpty
        empty.isHidden = !layout.archive.isEmpty
        list.isHidden = layout.archive.isEmpty

        let pages = layout.archive.prefix(room)
        let ids = Set(pages.map(\.id))
        for (id, row) in rows where !ids.contains(id) {
            row.removeFromSuperview()
            rows[id] = nil
        }
        for (index, page) in pages.enumerated() {
            let row = rows[page.id] ?? ArchiveRow(page)
            if rows[page.id] == nil {
                rows[page.id] = row
                row.onOpen = { [weak self] in self?.reopen(page) }
                row.onRemove = { [weak self] in self?.remove(page) }
                list.insertArrangedSubview(row, at: index)
            }
            row.wear(scheme, space: layout.spaces.count > 1 ? layout.space(page.spaceId) : nil)
        }
        wear(scheme)
    }

    override func wear(_ scheme: Scheme) {
        super.wear(scheme)
        titleLabel.textColor = UIColor(scheme.onPanel)
        [clear, done].forEach { $0.tintColor = UIColor(scheme.accent) }
        [question, note, empty].forEach { $0.textColor = UIColor(scheme.onPanelMuted) }
        border.backgroundColor = UIColor(scheme.panelHairline)
    }

    // MARK: - UIScrollViewDelegate

    /// There may be hundreds of pages, most of which nobody will scroll to.
    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        let rest = scrollView.contentSize.height - scrollView.bounds.maxY
        guard rest < scrollView.bounds.height, room < spaces.layout.archive.count else { return }
        room += Self.batch
        update()
    }
}

/// A page in the archive: where it leads, when it was last looked at and which Space it goes back to.
private final class ArchiveRow: UIView {
    var onOpen: (() -> Void)?
    var onRemove: (() -> Void)?

    private let icon = FaviconImageView(frame: .zero)
    private let title = UILabel()
    private let detail = UILabel()
    private let symbol = UIImageView()
    private let remove = IconButton(.icon(StandardImageIdentifiers.Large.cross, size: 16), label: "", size: Sizes.row)
    private var pressed = UIColor.clear

    init(_ page: ArchivedTab) {
        super.init(frame: .zero)
        let name = page.title.isEmpty ? siteLabel(page.url) : page.title
        let formatter = RelativeDateTimeFormatter()
        formatter.locale = Words.locale
        let seenAt = Date(timeIntervalSince1970: TimeInterval(page.seenAt) / 1000)
        title.text = name
        title.font = .hinagiRow
        detail.text = "\(siteLabel(page.url)) · \(formatter.localizedString(for: seenAt, relativeTo: Date()))"
        detail.font = .hinagiLabel
        icon.setFavicon(FaviconImageViewModel(siteURLString: page.url, faviconCornerRadius: 5))
        symbol.contentMode = .center
        symbol.setContentHuggingPriority(.required, for: .horizontal)
        symbol.setContentCompressionResistancePriority(.required, for: .horizontal)
        remove.accessibilityLabel = Words.archiveRemove.text(name)
        remove.onTap = { [weak self] in self?.onRemove?() }

        let text = UIStackView(arrangedSubviews: [title, detail])
        text.axis = .vertical
        text.spacing = 1
        let row = UIStackView(arrangedSubviews: [icon, text, symbol, remove])
        row.alignment = .center
        row.setCustomSpacing(12, after: icon)
        row.setCustomSpacing(8, after: text)
        fill(with: row, insets: UIEdgeInsets(top: 0, left: 18, bottom: 0, right: 8))
        icon.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            icon.widthAnchor.constraint(equalToConstant: 20),
            icon.heightAnchor.constraint(equalToConstant: 20),
            heightAnchor.constraint(greaterThanOrEqualToConstant: 52),
        ])
        addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(open)))

        isAccessibilityElement = true
        accessibilityIdentifier = "Hinagi.archived"
        accessibilityLabel = name
        accessibilityValue = detail.text
        accessibilityTraits = .button
        accessibilityCustomActions = [
            UIAccessibilityCustomAction(name: Words.archiveRemove.text(name)) { [weak self] _ in
                self?.onRemove?()
                return true
            },
        ]
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    /// - Parameter space: The Space the page goes back to, if there is more than one.
    func wear(_ scheme: Scheme, space: Space?) {
        title.textColor = UIColor(scheme.onPanel)
        detail.textColor = UIColor(scheme.onPanelMuted)
        symbol.image = space?.image(size: 14)
        symbol.tintColor = UIColor(scheme.onPanelMuted)
        symbol.isHidden = space == nil
        remove.wear(scheme.onPanelMuted)
        pressed = UIColor(scheme.panelRaised)
    }

    @objc
    private func open() { onOpen?() }

    override func accessibilityActivate() -> Bool {
        onOpen?()
        return onOpen != nil
    }

    // Unlike a control, a view lets the list scroll when the finger moves on.
    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        super.touchesBegan(touches, with: event)
        backgroundColor = pressed
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        super.touchesEnded(touches, with: event)
        backgroundColor = .clear
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
        super.touchesCancelled(touches, with: event)
        backgroundColor = .clear
    }
}
