// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit

/// What lies above two pages: a line around the one in use, whose page the other one is, and a handle in between.
final class SplitLayer: UIView {
    /// The finger has moved the handle, or has let it go.
    var onResize: ((_ share: CGFloat, _ isDone: Bool) -> Void)?
    var onMenu: ((_ handle: UIView) -> Void)?

    private let ring = UIView()
    private let origin = OriginPill()
    private let handle = Handle()
    private var isFrontFirst = true
    private var share: CGFloat = 0.5
    private var isMirrored: Bool { effectiveUserInterfaceLayoutDirection == .rightToLeft }

    init() {
        super.init(frame: .zero)
        ring.isUserInteractionEnabled = false
        ring.layer.borderWidth = 2
        ring.layer.cornerRadius = PageShape.corner
        ring.layer.cornerCurve = .continuous
        origin.isUserInteractionEnabled = false
        [ring, origin, handle].forEach(addSubview)
        handle.addAction(UIAction { [weak self] _ in
            if let self { onMenu?(handle) }
        }, for: .touchUpInside)
        handle.addGestureRecognizer(UIPanGestureRecognizer(target: self, action: #selector(drag)))
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ page: PageState?, isFrontFirst: Bool, share: CGFloat, scheme: Scheme) {
        self.isFrontFirst = isFrontFirst
        self.share = share
        ring.layer.borderColor = UIColor(scheme.accent).cgColor
        origin.show(page, scheme: scheme)
        handle.wear(scheme)
        setNeedsLayout()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        let layout = PaneLayout(in: bounds, share: share, isMirrored: isMirrored)
        ring.frame = isFrontFirst ? layout.first : layout.second
        let other = isFrontFirst ? layout.second : layout.first
        let size = origin.systemLayoutSizeFitting(UIView.layoutFittingCompressedSize)
        let width = min(size.width, 220, max(other.width - 24, 0))
        origin.frame = CGRect(x: other.midX - width / 2, y: other.minY + 8, width: width, height: 30)
        handle.isStacked = layout.isStacked
        handle.bounds.size = layout.isStacked ? CGSize(width: 96, height: 28) : CGSize(width: 28, height: 96)
        handle.center = layout.isStacked
            ? CGPoint(x: bounds.midX, y: (min(layout.first.maxY, layout.second.maxY) + PaneLayout.gap / 2))
            : CGPoint(x: min(layout.first.maxX, layout.second.maxX) + PaneLayout.gap / 2, y: bounds.midY)
    }

    /// Only the handle can be touched. Everything else is up to the pages.
    override func point(inside point: CGPoint, with event: UIEvent?) -> Bool { handle.frame.contains(point) }

    @objc
    private func drag(_ gesture: UIPanGestureRecognizer) {
        let share = PaneLayout.share(at: gesture.location(in: self), in: bounds, isMirrored: isMirrored)
        switch gesture.state {
        case .began, .changed:
            handle.isDragged = true
            onResize?(share, false)
        case .ended, .cancelled, .failed:
            handle.isDragged = false
            onResize?(share, true)
        default: break
        }
    }
}

/// The site of the page that is not in use, as the address bar is about the other one.
private final class OriginPill: UIView {
    private let shield = UIImageView()
    private let label = UILabel()

    init() {
        super.init(frame: .zero)
        layer.cornerRadius = 15
        layer.cornerCurve = .continuous
        layer.borderWidth = 1
        label.font = .hinagiLabel
        shield.setContentHuggingPriority(.required, for: .horizontal)
        shield.setContentCompressionResistancePriority(.required, for: .horizontal)
        let row = UIStackView(arrangedSubviews: [shield, label])
        row.spacing = 6
        row.alignment = .center
        fill(with: row, insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 12))
        isAccessibilityElement = true
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ page: PageState?, scheme: Scheme) {
        isHidden = page == nil
        guard let page else { return }
        shield.image = .shield(isSecure: page.isSecure, size: 14)
        shield.tintColor = UIColor(scheme.onPanelMuted)
        label.text = page.label
        label.lineBreakMode = page.isSite ? .byTruncatingHead : .byTruncatingTail
        label.textColor = UIColor(scheme.onPanel)
        backgroundColor = UIColor(scheme.panel.with(alpha: 0.92))
        layer.borderColor = UIColor(scheme.hairline).cgColor
        accessibilityLabel = page.label
    }
}

/// Changes how much room each page has. Touching it offers what else can be done.
private final class Handle: UIControl {
    private let grip = UIView()
    private let bar = UIView()
    private var scheme: Scheme?
    var isStacked = true { didSet { setNeedsLayout() } }
    var isDragged = false { didSet { update() } }
    override var isHighlighted: Bool { didSet { update() } }

    init() {
        super.init(frame: .zero)
        for view in [grip, bar] {
            view.isUserInteractionEnabled = false
            addSubview(view)
        }
        grip.layer.cornerRadius = 9
        grip.layer.cornerCurve = .continuous
        bar.layer.cornerRadius = 2
        isAccessibilityElement = true
        accessibilityLabel = Words.splitMenu.text
        accessibilityTraits = .button
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func wear(_ scheme: Scheme) {
        self.scheme = scheme
        update()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        func size(_ length: CGFloat, _ breadth: CGFloat) -> CGSize {
            isStacked ? CGSize(width: length, height: breadth) : CGSize(width: breadth, height: length)
        }
        for (view, size) in [(grip, size(56, 18)), (bar, size(40, 4))] {
            view.frame = CGRect(
                x: bounds.midX - size.width / 2, y: bounds.midY - size.height / 2, width: size.width, height: size.height
            )
        }
    }

    private func update() {
        guard let scheme else { return }
        let isInUse = isDragged || isHighlighted
        grip.backgroundColor = UIColor(scheme.panel.with(alpha: isInUse ? 1 : 0.92))
        bar.backgroundColor = UIColor(isInUse ? scheme.accent : scheme.onPanelMuted)
    }
}
