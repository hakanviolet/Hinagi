// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import SiteImageView
import UIKit

enum Sizes {
    static let control: CGFloat = 44
    static let controlCorner: CGFloat = 13
    static let row: CGFloat = 42
    static let rowCorner: CGFloat = 12
    static let panelCorner: CGFloat = 22
    static let gap: CGFloat = 6
}

extension UIFont {
    /// These grow with the size of text that is set for the whole phone.
    static var hinagiTitle: UIFont { scaled(18, .semibold) }
    static var hinagiHeading: UIFont { scaled(14, .semibold) }
    static var hinagiRow: UIFont { scaled(14, .medium) }
    static var hinagiLabel: UIFont { scaled(12, .medium) }

    private static func scaled(_ size: CGFloat, _ weight: UIFont.Weight) -> UIFont {
        UIFontMetrics.default.scaledFont(for: .systemFont(ofSize: size, weight: weight), maximumPointSize: size * 1.4)
    }
}

extension Symbol {
    var image: UIImage? {
        let name = switch self {
        case .home: "house"
        case .work: "briefcase"
        case .reading: "books.vertical"
        case .ideas: "lightbulb"
        case .lab: "testtube.2"
        case .spark: "sparkles"
        case .sun: "sun.max"
        case .night: "moon"
        case .cloud: "cloud"
        case .lightning: "bolt"
        case .world: "globe"
        case .place: "mappin.and.ellipse"
        case .people: "person.2"
        case .money: "creditcard"
        case .music: "music.note"
        case .pictures: "photo"
        case .camera: "camera"
        case .news: "newspaper"
        case .sport: "sportscourt"
        case .speed: "speedometer"
        case .folder: "folder"
        case .collection: "square.stack"
        case .notes: "square.and.pencil"
        case .colors: "paintpalette"
        }
        return UIImage(systemName: name)
    }
}

extension Space {
    /// The symbol of the Space, which may be an emoji, about as large as text of `size`.
    func image(size: CGFloat) -> UIImage? {
        let configuration = UIImage.SymbolConfiguration(pointSize: size, weight: .medium)
        if let image = Symbol(rawValue: symbol)?.image { return image.applyingSymbolConfiguration(configuration) }
        let text = NSAttributedString(string: symbol, attributes: [.font: UIFont.systemFont(ofSize: size)])
        return UIGraphicsImageRenderer(size: text.size()).image { _ in text.draw(at: .zero) }
            .withRenderingMode(.alwaysOriginal)
    }
}

/// A picture that can be touched.
final class IconButton: UIButton {
    var onTap: (() -> Void)?
    private var tint = UIColor.label

    init(_ image: UIImage?, label: String, size: CGFloat = Sizes.control, onTap: (() -> Void)? = nil) {
        self.onTap = onTap
        super.init(frame: .zero)
        accessibilityLabel = label
        layer.cornerRadius = Sizes.controlCorner
        layer.cornerCurve = .continuous
        show(image)
        addAction(UIAction { [weak self] _ in self?.onTap?() }, for: .touchUpInside)
        translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            widthAnchor.constraint(equalToConstant: size),
            heightAnchor.constraint(equalToConstant: size),
        ])
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ image: UIImage?, label: String? = nil) {
        setImage(image, for: .normal)
        if let label { accessibilityLabel = label }
    }

    func wear(_ color: HinagiKit.Color) {
        tint = UIColor(color)
        update()
    }

    override var isEnabled: Bool { didSet { update() } }
    override var isHighlighted: Bool { didSet { update() } }

    private func update() {
        tintColor = isEnabled ? tint : tint.withAlphaComponent(tint.cgColor.alpha * 0.35)
        backgroundColor = isHighlighted ? tint.withAlphaComponent(0.1) : .clear
    }
}

/// Stands for the other page of a split view, where that is in another part of the sidebar.
final class PartnerSign: UIStackView {
    private let symbol = UIImageView(image: UIImage(systemName: "rectangle.split.2x1"))
    private let icon = FaviconImageView(frame: .zero)
    private var iconUrl: String?

    init(hasSymbol: Bool) {
        super.init(frame: .zero)
        spacing = 4
        alignment = .center
        isUserInteractionEnabled = false
        symbol.preferredSymbolConfiguration = UIImage.SymbolConfiguration(pointSize: 12, weight: .medium)
        symbol.setContentHuggingPriority(.required, for: .horizontal)
        icon.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            icon.widthAnchor.constraint(equalToConstant: 14),
            icon.heightAnchor.constraint(equalToConstant: 14),
        ])
        if hasSymbol { addArrangedSubview(symbol) }
        addArrangedSubview(icon)
    }

    @available(*, unavailable)
    required init(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ partner: Partner?, scheme: Scheme) {
        isHidden = partner == nil
        symbol.tintColor = UIColor(scheme.inkMuted)
        guard let partner, partner.iconUrl != iconUrl else { return }
        iconUrl = partner.iconUrl
        icon.setFavicon(FaviconImageViewModel(siteURLString: partner.iconUrl, faviconCornerRadius: 3.5))
    }
}

extension UIImage {
    /// The icon of Firefox by this name, as large as asked for.
    static func icon(_ name: String, size: CGFloat = 22) -> UIImage? {
        guard let image = UIImage(named: name) else { return nil }
        let area = CGSize(width: size, height: size)
        return UIGraphicsImageRenderer(size: area).image { _ in image.draw(in: CGRect(origin: .zero, size: area)) }
            .withRenderingMode(.alwaysTemplate)
    }
}

extension UIImage {
    /// Tells whether what comes from a site can be read by others on its way.
    static func shield(isSecure: Bool, size: CGFloat) -> UIImage? {
        let name = isSecure ? StandardImageIdentifiers.Large.shieldCheckmark : StandardImageIdentifiers.Large.shieldSlash
        return .icon(name, size: size)
    }
}

extension UIView {
    /// Fills this view with another one.
    func fill(with view: UIView, insets: UIEdgeInsets = .zero) {
        view.translatesAutoresizingMaskIntoConstraints = false
        addSubview(view)
        NSLayoutConstraint.activate([
            view.topAnchor.constraint(equalTo: topAnchor, constant: insets.top),
            view.leadingAnchor.constraint(equalTo: leadingAnchor, constant: insets.left),
            view.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -insets.right),
            view.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -insets.bottom),
        ])
    }
}
