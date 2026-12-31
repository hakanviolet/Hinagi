// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import SiteImageView
import UIKit

/// Changes the name, the symbol, the colours, the logins and the sites of a Space. Everything takes effect at once.
final class SpaceEditor: FloatingCard, UITextFieldDelegate {
    private let spaceId: String
    private let spaces: Spaces
    private var space: Space

    private let symbol = UIImageView()
    private let name = UITextField()
    private let done = UIButton(type: .system)
    private let emoji = EmojiField()
    private let emojiTile = Tile(label: Words.editorEmoji.text)
    private let symbolTiles = Symbol.allCases.map { ($0, Tile(label: $0.rawValue.lowercased())) }
    private let swatches: [(Preset, Swatch)]
    private let wheel = ColorWheelView()
    private let add = IconButton(.icon("plusLarge"), label: Words.editorColorAdd.text)
    private let remove = IconButton(.icon("subtractLarge"), label: Words.editorColorRemove.text)
    private let shuffle = IconButton(.icon("sparkleLarge"), label: Words.editorShuffle.text)
    private let depth = UISlider()
    private let textures = Texture.allCases.map { ($0, Choice($0.name)) }
    private let strength = UISlider()
    private lazy var strengthRow = padded(strength)
    private let logins = UISwitch()
    /// The sites that always open in the Space. They are added in the menu of a tab, where the site is at hand.
    private let sites = UIStackView()
    private var siteRows: [SiteRow] = []
    private lazy var sitesSection = makeSitesSection()
    /// Text by the colour it wears.
    private var titles: [UILabel] = []
    private var notes: [UILabel] = []

    init(_ space: Space, of spaces: Spaces, isDark: Bool) {
        self.space = space
        self.spaces = spaces
        spaceId = space.id
        swatches = Preset.allCases.map { ($0, Swatch($0.field, label: $0.name, isDark: isDark)) }
        super.init(isDark: isDark, darkness: 0.1)
    }

    // MARK: - Setting up

    override func viewDidLoad() {
        super.viewDidLoad()
        content.spacing = 16
        content.isLayoutMarginsRelativeArrangement = true
        content.layoutMargins = UIEdgeInsets(top: 12, left: 0, bottom: 18, right: 0)
        content.addArrangedSubview(header())
        content.addArrangedSubview(section(.editorSymbol, [strip([emojiTile] + symbolTiles.map(\.1), spacing: 4)]))
        content.addArrangedSubview(section(.editorColors, [
            strip(swatches.map(\.1), spacing: 8), colors(), padded(slider(depth, .editorDepth)),
        ]))
        let choices = strip(textures.map(\.1), spacing: 6)
        content.addArrangedSubview(section(.editorTexture, [choices, strengthRow]))
        // Older versions know but one store for cookies.
        if #available(iOS 17.0, *) { content.addArrangedSubview(loginsRow()) }
        content.addArrangedSubview(sitesSection)

        emoji.onEmoji = { [weak self] emoji in self?.change { $0.symbol = emoji } }
        view.insertSubview(emoji, at: 0)
        emojiTile.onTap = { [weak self] in self?.emoji.becomeFirstResponder() }
        for (symbol, tile) in symbolTiles {
            tile.show(symbol.image)
            tile.onTap = { [weak self] in
                self?.view.endEditing(true)
                self?.change { $0.symbol = symbol.rawValue }
            }
        }
        for (preset, swatch) in swatches { swatch.onTap = { [weak self] in self?.dye { _ in preset.field } } }
        wheel.onChange = { [weak self] tints in self?.dye { $0.dyed(with: tints) } }
        add.onTap = { [weak self] in self?.dye { $0.withOneMore() } }
        remove.onTap = { [weak self] in self?.dye { $0.withOneLess() } }
        shuffle.onTap = { [weak self] in self?.dye { $0.shuffled() } }
        for (texture, choice) in textures {
            choice.onTap = { [weak self] in self?.dye { field in with(field) { $0.texture = texture } } }
        }
        strength.accessibilityLabel = Words.editorTextureStrength.text
        listen(to: depth) { field, value in field.depth = value }
        listen(to: strength) { field, value in field.textureStrength = value }
        logins.addAction(UIAction { [weak self] _ in
            guard let self else { return }
            let isOn = logins.isOn
            change { $0.ownLogins = isOn }
        }, for: .valueChanged)
        update()
    }

    private func header() -> UIView {
        symbol.contentMode = .center
        symbol.widthAnchor.constraint(equalToConstant: 34).isActive = true
        name.text = space.name
        name.delegate = self
        name.font = .hinagiTitle
        name.adjustsFontForContentSizeCategory = true
        name.returnKeyType = .done
        name.autocapitalizationType = .sentences
        name.accessibilityLabel = Words.editorName.text
        name.addAction(UIAction { [weak self] _ in
            guard let self else { return }
            let text = name.text ?? ""
            change { $0 = $0.named(text) }
        }, for: .editingChanged)
        done.setTitle(Words.editorDone.text, for: .normal)
        done.titleLabel?.font = .hinagiHeading
        done.setContentHuggingPriority(.required, for: .horizontal)
        done.setContentCompressionResistancePriority(.required, for: .horizontal)
        done.addAction(UIAction { [weak self] _ in self?.leave() }, for: .touchUpInside)

        let row = UIStackView(arrangedSubviews: [symbol, name, done])
        row.alignment = .center
        row.spacing = 10
        row.heightAnchor.constraint(greaterThanOrEqualToConstant: Sizes.control).isActive = true
        return padded(row)
    }

    private func colors() -> UIView {
        let buttons = UIStackView(arrangedSubviews: [add, remove, shuffle])
        buttons.axis = .vertical
        let row = UIStackView(arrangedSubviews: [wheel, buttons])
        row.alignment = .center
        row.spacing = 12
        let middle = UIView()
        row.translatesAutoresizingMaskIntoConstraints = false
        middle.addSubview(row)
        NSLayoutConstraint.activate([
            row.topAnchor.constraint(equalTo: middle.topAnchor),
            row.bottomAnchor.constraint(equalTo: middle.bottomAnchor),
            row.centerXAnchor.constraint(equalTo: middle.centerXAnchor),
        ])
        return middle
    }

    private func slider(_ slider: UISlider, _ word: Words) -> UIView {
        slider.accessibilityLabel = word.text
        let label = title(word)
        label.isAccessibilityElement = false
        label.setContentHuggingPriority(.required, for: .horizontal)
        label.setContentCompressionResistancePriority(.required, for: .horizontal)
        let row = UIStackView(arrangedSubviews: [label, slider])
        row.alignment = .center
        row.spacing = 14
        return row
    }

    private func loginsRow() -> UIView {
        logins.accessibilityLabel = Words.editorLogins.text
        logins.accessibilityHint = Words.editorLoginsNote.text
        logins.setContentHuggingPriority(.required, for: .horizontal)
        logins.setContentCompressionResistancePriority(.required, for: .horizontal)
        let text = UIStackView(arrangedSubviews: [title(.editorLogins), note(.editorLoginsNote)])
        text.axis = .vertical
        text.spacing = 2
        let row = UIStackView(arrangedSubviews: [text, logins])
        row.alignment = .center
        row.spacing = 12
        return padded(row)
    }

    private func makeSitesSection() -> UIView {
        sites.axis = .vertical
        let text = UIStackView(arrangedSubviews: [title(.editorSites), note(.editorSitesNote)])
        text.axis = .vertical
        text.spacing = 2
        let section = UIStackView(arrangedSubviews: [text, sites])
        section.axis = .vertical
        section.spacing = 4
        return padded(section)
    }

    private func section(_ word: Words, _ views: [UIView]) -> UIView {
        let section = UIStackView(arrangedSubviews: [padded(note(word))] + views)
        section.axis = .vertical
        section.spacing = 8
        return section
    }

    /// Things next to each other, which can be pushed aside if there are too many.
    private func strip(_ views: [UIView], spacing: CGFloat) -> UIView {
        let row = UIStackView(arrangedSubviews: views)
        row.spacing = spacing
        let strip = UIScrollView()
        strip.showsHorizontalScrollIndicator = false
        strip.contentInset = UIEdgeInsets(top: 0, left: 14, bottom: 0, right: 14)
        strip.fill(with: row)
        strip.frameLayoutGuide.heightAnchor.constraint(equalTo: strip.contentLayoutGuide.heightAnchor).isActive = true
        return strip
    }

    private func padded(_ view: UIView) -> UIView {
        let box = UIView()
        box.fill(with: view, insets: UIEdgeInsets(top: 0, left: 18, bottom: 0, right: 18))
        return box
    }

    private func title(_ word: Words) -> UILabel {
        let label = UILabel()
        label.text = word.text
        label.font = .hinagiRow
        titles.append(label)
        return label
    }

    private func note(_ word: Words) -> UILabel {
        let label = UILabel()
        label.text = word.text
        label.font = .hinagiLabel
        label.numberOfLines = 0
        notes.append(label)
        return label
    }

    private func listen(to slider: UISlider, _ change: @escaping (inout ColorField, Double) -> Void) {
        slider.addAction(UIAction { [weak self, weak slider] _ in
            guard let value = slider?.value else { return }
            self?.dye { field in with(field) { change(&$0, Double(value)) } }
        }, for: .valueChanged)
    }

    // MARK: - Changing things

    private func change(_ change: (inout Space) -> Void) {
        spaces.edit { $0.updatingSpace(spaceId, change) }
        update()
    }

    private func dye(_ dye: (ColorField) -> ColorField) {
        change { $0.field = dye($0.field) }
    }

    private func update() {
        space = spaces.layout.space(spaceId) ?? space
        let field = space.field
        let scheme = SpaceTheme.of(field, isDark: isDark).scheme

        symbol.image = space.image(size: 21)
        let isDrawn = Symbol(rawValue: space.symbol) != nil
        emojiTile.show(isDrawn ? UIImage(systemName: "face.smiling") : space.image(size: 21))
        emojiTile.wear(scheme, isSelected: !isDrawn)
        for (symbol, tile) in symbolTiles { tile.wear(scheme, isSelected: symbol.rawValue == space.symbol) }
        for (preset, swatch) in swatches { swatch.wear(scheme, isSelected: preset.field == field) }
        wheel.show(field.tints, scheme: scheme)
        add.isEnabled = field.tints.count < ColorField.maxTints
        remove.isEnabled = !field.tints.isEmpty
        for (texture, choice) in textures { choice.wear(scheme, isSelected: texture == field.texture) }
        // A slider that is being moved knows better.
        if !depth.isTracking { depth.value = Float(field.depth) }
        if !strength.isTracking { strength.value = Float(field.textureStrength) }
        strengthRow.isHidden = field.texture == .none
        logins.isOn = space.ownLogins
        updateSites()
        wear(scheme)
    }

    private func updateSites() {
        let hosts = spaces.layout.sites(in: spaceId)
        sitesSection.isHidden = hosts.isEmpty
        guard siteRows.map(\.host) != hosts else { return }
        siteRows.forEach { $0.removeFromSuperview() }
        siteRows = hosts.map { host in
            SiteRow(host) { [weak self] in
                self?.spaces.edit { $0.releasing(host) }
                self?.update()
            }
        }
        siteRows.forEach(sites.addArrangedSubview)
    }

    override func wear(_ scheme: Scheme) {
        super.wear(scheme)
        symbol.tintColor = UIColor(scheme.onPanel)
        name.textColor = UIColor(scheme.onPanel)
        name.tintColor = UIColor(scheme.accent)
        done.tintColor = UIColor(scheme.accent)
        titles.forEach { $0.textColor = UIColor(scheme.onPanel) }
        notes.forEach { $0.textColor = UIColor(scheme.onPanelMuted) }
        [add, remove, shuffle].forEach { $0.wear(scheme.onPanel) }
        [depth, strength].forEach {
            $0.minimumTrackTintColor = UIColor(scheme.accent)
            $0.maximumTrackTintColor = UIColor(scheme.panelHairline)
        }
        logins.onTintColor = UIColor(scheme.accent)
        siteRows.forEach { $0.wear(scheme) }
    }

    // MARK: - UITextFieldDelegate

    func textFieldShouldReturn(_ textField: UITextField) -> Bool {
        textField.resignFirstResponder()
        return true
    }

    /// The Space goes on under the last name it had if there is none now.
    func textFieldDidEndEditing(_ textField: UITextField) {
        textField.text = space.name
    }
}

private func with(_ field: ColorField, _ change: (inout ColorField) -> Void) -> ColorField {
    var field = field
    change(&field)
    return field
}

/// Something to choose from a row of others.
private class Option: UIControl {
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

    fileprivate func ground(_ scheme: Scheme, isSelected: Bool) -> UIColor {
        UIColor(isSelected ? scheme.accent.with(alpha: 0.16) : scheme.panelRaised)
    }

    fileprivate func setSize(_ size: CGFloat) {
        NSLayoutConstraint.activate([
            widthAnchor.constraint(equalToConstant: size),
            heightAnchor.constraint(equalToConstant: size),
        ])
    }
}

private final class Tile: Option {
    private let picture = UIImageView()

    override init(label: String) {
        super.init(label: label)
        setSize(Sizes.row)
        layer.cornerRadius = Sizes.rowCorner
        layer.cornerCurve = .continuous
        layer.borderWidth = 1.5
        picture.contentMode = .center
        fill(with: picture)
    }

    func show(_ image: UIImage?) { picture.image = image }

    override func wear(_ scheme: Scheme, isSelected: Bool) {
        super.wear(scheme, isSelected: isSelected)
        picture.tintColor = UIColor(scheme.onPanel)
        backgroundColor = ground(scheme, isSelected: isSelected)
        layer.borderColor = isSelected ? UIColor(scheme.accent).cgColor : UIColor.clear.cgColor
    }
}

/// A preset as a small sheet of its own paper.
private final class Swatch: Option {
    init(_ field: ColorField, label: String, isDark: Bool) {
        super.init(label: label)
        setSize(Sizes.row)
        let paper = Backdrop()
        paper.wear(field, isDark: isDark)
        paper.clipsToBounds = true
        paper.layer.cornerRadius = Sizes.row / 2
        fill(with: paper)
        layer.cornerRadius = Sizes.row / 2
    }

    override func wear(_ scheme: Scheme, isSelected: Bool) {
        super.wear(scheme, isSelected: isSelected)
        subviews.first?.layer.borderWidth = isSelected ? 2.5 : 1
        subviews.first?.layer.borderColor = UIColor(isSelected ? scheme.accent : scheme.panelHairline).cgColor
    }
}

private final class Choice: Option {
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

/// A site that always opens in the Space, and a button that ends that.
private final class SiteRow: UIStackView {
    let host: String
    private let name = UILabel()
    private let remove: IconButton

    init(_ host: String, onRemove: @escaping () -> Void) {
        self.host = host
        remove = IconButton(.icon("crossLarge"), label: Words.editorSiteRemove.text(host), onTap: onRemove)
        super.init(frame: .zero)
        alignment = .center
        spacing = 12
        let icon = FaviconImageView(frame: .zero)
        icon.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            icon.widthAnchor.constraint(equalToConstant: 20),
            icon.heightAnchor.constraint(equalToConstant: 20),
        ])
        icon.setFavicon(FaviconImageViewModel(siteURLString: "https://\(host)", faviconCornerRadius: 5))
        name.text = host
        name.font = .hinagiRow
        name.adjustsFontForContentSizeCategory = true
        // The end of a host is what tells whose it is.
        name.lineBreakMode = .byTruncatingHead
        name.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        name.setContentHuggingPriority(.defaultLow, for: .horizontal)
        [icon, name, remove].forEach(addArrangedSubview)
    }

    @available(*, unavailable)
    required init(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func wear(_ scheme: Scheme) {
        name.textColor = UIColor(scheme.onPanel)
        remove.wear(scheme.onPanelMuted)
    }
}

/// Brings up the emoji of the keyboard and hands over the one that is chosen.
private final class EmojiField: UITextField {
    var onEmoji: ((String) -> Void)?

    init() {
        super.init(frame: .zero)
        isAccessibilityElement = false
        addAction(UIAction { [weak self] _ in self?.typed() }, for: .editingChanged)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    /// Without a name of its own the field would get the keyboard that was used last.
    override var textInputContextIdentifier: String? { "hinagi.emoji" }

    override var textInputMode: UITextInputMode? {
        UITextInputMode.activeInputModes.first { $0.primaryLanguage == "emoji" } ?? super.textInputMode
    }

    private func typed() {
        guard let emoji = Space.emoji(in: text ?? "") else { return }
        text = nil
        resignFirstResponder()
        onEmoji?(emoji)
    }
}
