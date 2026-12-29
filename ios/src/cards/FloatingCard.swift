// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit

/// A card that floats above the page. It is as high as what is in it, as far as there is room, and goes away when it is
/// pulled down.
class FloatingCard: UIViewController, UIGestureRecognizerDelegate {
    private static let maxWidth: CGFloat = 480

    /// What the card shows, from the top to the bottom.
    let content = UIStackView()
    let isDark: Bool
    private let scrim = UIControl()
    private let card = UIView()
    private let paper = UIView()
    let scroll = UIScrollView()
    private let darkness: CGFloat
    private var isOpen = false
    private var isLeaving = false
    /// The card stays out of view until everything is in it.
    var isReady = true { didSet { open() } }

    init(isDark: Bool, darkness: CGFloat) {
        self.isDark = isDark
        self.darkness = darkness
        super.init(nibName: nil, bundle: nil)
        modalPresentationStyle = .overFullScreen
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func viewDidLoad() {
        super.viewDidLoad()
        overrideUserInterfaceStyle = isDark ? .dark : .light
        scrim.backgroundColor = .black.withAlphaComponent(darkness)
        scrim.addAction(UIAction { [weak self] _ in self?.leave() }, for: .touchUpInside)
        view.fill(with: scrim)

        card.translatesAutoresizingMaskIntoConstraints = false
        card.layer.shadowOpacity = 1
        card.layer.shadowRadius = 24
        card.layer.shadowOffset = CGSize(width: 0, height: 6)
        card.accessibilityViewIsModal = true
        view.addSubview(card)
        paper.clipsToBounds = true
        paper.layer.cornerRadius = Sizes.panelCorner
        paper.layer.cornerCurve = .continuous
        card.fill(with: paper)

        content.axis = .vertical
        // The card is above whatever is at the edge of the screen, but it comes from below.
        content.insetsLayoutMarginsFromSafeArea = false
        scroll.contentInsetAdjustmentBehavior = .never
        scroll.showsVerticalScrollIndicator = false
        scroll.keyboardDismissMode = .interactive
        paper.fill(with: scroll)
        scroll.fill(with: content)

        let width = card.widthAnchor.constraint(equalTo: view.widthAnchor, constant: -2 * Sizes.gap)
        let height = scroll.frameLayoutGuide.heightAnchor.constraint(equalTo: scroll.contentLayoutGuide.heightAnchor)
        width.priority = .defaultHigh
        height.priority = .defaultHigh
        NSLayoutConstraint.activate([
            width,
            height,
            card.widthAnchor.constraint(lessThanOrEqualToConstant: Self.maxWidth),
            card.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            card.topAnchor.constraint(greaterThanOrEqualTo: view.safeAreaLayoutGuide.topAnchor, constant: 24),
            card.bottomAnchor.constraint(equalTo: view.keyboardLayoutGuide.topAnchor, constant: -Sizes.gap),
            content.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor),
        ])

        let pull = UIPanGestureRecognizer(target: self, action: #selector(pullAway))
        pull.delegate = self
        card.addGestureRecognizer(pull)
        scroll.panGestureRecognizer.require(toFail: pull)
    }

    /// The colours of the card itself.
    func wear(_ scheme: Scheme) {
        paper.backgroundColor = UIColor(scheme.panel)
        card.layer.shadowColor = UIColor(scheme.shadow).cgColor
    }

    /// Things next to each other, which can be pushed aside if there are too many.
    func strip(_ views: [UIView], spacing: CGFloat) -> UIView {
        let row = UIStackView(arrangedSubviews: views)
        row.spacing = spacing
        let strip = UIScrollView()
        strip.showsHorizontalScrollIndicator = false
        strip.contentInset = UIEdgeInsets(top: 0, left: 14, bottom: 0, right: 14)
        strip.fill(with: row)
        strip.frameLayoutGuide.heightAnchor.constraint(equalTo: strip.contentLayoutGuide.heightAnchor).isActive = true
        return strip
    }

    func padded(_ view: UIView) -> UIView {
        let box = UIView()
        box.fill(with: view, insets: UIEdgeInsets(top: 0, left: 18, bottom: 0, right: 18))
        return box
    }

    /// What happens when the card is not needed anymore.
    func leave() {
        slideOut { [weak self] in self?.dismiss(animated: false) }
    }

    // MARK: - Coming and going

    private var closed: CGAffineTransform {
        CGAffineTransform(translationX: 0, y: view.bounds.maxY - card.center.y + card.bounds.height / 2 + 24)
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        guard !isOpen else { return }
        view.layoutIfNeeded()
        card.transform = closed
        scrim.alpha = 0
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        open()
    }

    private func open() {
        guard isReady, !isOpen, viewIfLoaded?.window != nil else { return }
        isOpen = true
        view.layoutIfNeeded()
        card.transform = closed
        UIView.animate(
            withDuration: 0.42, delay: 0, usingSpringWithDamping: 0.88, initialSpringVelocity: 0,
            options: .allowUserInteraction
        ) {
            self.card.transform = .identity
            self.scrim.alpha = 1
        }
        UIAccessibility.post(notification: .screenChanged, argument: card)
    }

    /// Takes the card out of view. Later calls do nothing.
    func slideOut(then completion: @escaping () -> Void) {
        guard !isLeaving else { return }
        isLeaving = true
        view.isUserInteractionEnabled = false
        view.endEditing(true)
        UIView.animate(withDuration: 0.22, delay: 0, options: [.curveEaseIn, .beginFromCurrentState]) {
            self.card.transform = self.closed
            self.scrim.alpha = 0
        } completion: { _ in
            completion()
        }
    }

    override func accessibilityPerformEscape() -> Bool {
        leave()
        return true
    }

    @objc
    private func pullAway(_ gesture: UIPanGestureRecognizer) {
        let way = max(gesture.translation(in: view).y, 0)
        switch gesture.state {
        case .changed:
            card.transform = CGAffineTransform(translationX: 0, y: way)
            scrim.alpha = 1 - way / max(card.bounds.height, 1)
        case .ended where way > card.bounds.height / 3 || gesture.velocity(in: view).y > 700:
            leave()
        case .ended, .cancelled, .failed:
            UIView.animate(withDuration: 0.25) {
                self.card.transform = .identity
                self.scrim.alpha = 1
            }
        default: break
        }
    }

    /// As long as there is something above, the finger scrolls instead.
    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let pan = gestureRecognizer as? UIPanGestureRecognizer else { return true }
        let velocity = pan.velocity(in: view)
        return velocity.y > abs(velocity.x) && scroll.contentOffset.y <= 0
    }
}
