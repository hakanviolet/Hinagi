// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit

/// The wheel on which the colours of a Space are picked. Every colour has a handle, and the largest one leads.
final class ColorWheelView: UIView {
    static let diameter: CGFloat = 188
    private static let handle: CGFloat = 14
    /// How far from a handle a finger may be to take hold of it.
    private static let reach: CGFloat = 30
    private static let pixels = 160
    private static let picture = UIImage.of(ColorWheel.render(size: pixels), width: pixels, height: pixels)

    var onChange: (([Tint]) -> Void)?
    private var tints: [Tint] = []
    private var held = 0
    private let disc = UIImageView(image: ColorWheelView.picture)
    private let handles = (0..<ColorField.maxTints).map { Handle(radius: ColorWheelView.handle * ($0 == 0 ? 1 : 0.72)) }

    init() {
        super.init(frame: .zero)
        translatesAutoresizingMaskIntoConstraints = false
        disc.clipsToBounds = true
        disc.layer.cornerRadius = Self.diameter / 2 - Self.handle
        disc.layer.borderWidth = 1
        let inset = Self.handle
        fill(with: disc, insets: UIEdgeInsets(top: inset, left: inset, bottom: inset, right: inset))
        handles.reversed().forEach(addSubview)
        NSLayoutConstraint.activate([
            widthAnchor.constraint(equalToConstant: Self.diameter),
            heightAnchor.constraint(equalToConstant: Self.diameter),
        ])
        // This one is quicker than those that would scroll or close the card.
        let touch = UILongPressGestureRecognizer(target: self, action: #selector(touched))
        touch.minimumPressDuration = 0
        addGestureRecognizer(touch)

        isAccessibilityElement = true
        accessibilityLabel = Words.editorColors.text
        accessibilityTraits = .adjustable
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ tints: [Tint], scheme: Scheme) {
        self.tints = tints
        disc.layer.borderColor = UIColor(scheme.panelHairline).cgColor
        for (index, handle) in handles.enumerated() {
            handle.isHidden = !tints.indices.contains(index)
            guard !handle.isHidden else { continue }
            handle.center = place(of: tints[index])
            handle.show(tints[index])
        }
    }

    private var middle: CGFloat { Self.diameter / 2 }
    private var radius: CGFloat { middle - Self.handle }

    private func place(of tint: Tint) -> CGPoint {
        let place = ColorWheel.place(of: tint)
        return CGPoint(x: middle + radius * place.x, y: middle + radius * place.y)
    }

    @objc
    private func touched(_ gesture: UILongPressGestureRecognizer) {
        let finger = gesture.location(in: self)
        switch gesture.state {
        case .began:
            func distance(_ index: Int) -> CGFloat {
                let place = place(of: tints[index])
                return hypot(place.x - finger.x, place.y - finger.y)
            }
            // A touch anywhere else calls the leading colour.
            let nearest = tints.indices.min { distance($0) < distance($1) }
            held = nearest.flatMap { distance($0) < Self.reach ? $0 : nil } ?? 0
            if nearest.map({ distance($0) >= Self.reach }) ?? true { pull(to: finger) }
        case .changed: pull(to: finger)
        default: break
        }
    }

    private func pull(to finger: CGPoint) {
        let target = ColorWheel.tint(atX: (finger.x - middle) / radius, y: (finger.y - middle) / radius)
        onChange?(ColorWheel.moving(held, of: tints, to: target))
    }

    // MARK: - Without looking

    override func accessibilityIncrement() { turn(by: 15) }

    override func accessibilityDecrement() { turn(by: 345) }

    private func turn(by angle: Double) {
        let lead = tints.first ?? Tint(0, 0.8)
        let hue = (lead.hue + angle).truncatingRemainder(dividingBy: 360)
        onChange?(ColorWheel.moving(0, of: tints, to: Tint(hue, lead.vivid)))
    }
}

private final class Handle: UIView {
    private let core = UIView()

    init(radius: CGFloat) {
        super.init(frame: CGRect(x: 0, y: 0, width: radius * 2, height: radius * 2))
        isUserInteractionEnabled = false
        backgroundColor = .white
        layer.cornerRadius = radius
        layer.shadowOpacity = 0.3
        layer.shadowRadius = 2
        layer.shadowOffset = CGSize(width: 0, height: 1)
        core.frame = CGRect(x: 3, y: 3, width: radius * 2 - 6, height: radius * 2 - 6)
        core.layer.cornerRadius = radius - 3
        addSubview(core)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func show(_ tint: Tint) { core.backgroundColor = UIColor(tint.swatch.color) }
}
