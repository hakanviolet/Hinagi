// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit
import WebKit

/// Where the two pages of a split are.
struct PaneLayout: Equatable {
    static let gap: CGFloat = 8

    /// Whether one page is above the other one, which is the case when there is more height than width.
    let isStacked: Bool
    let first: CGRect
    let second: CGRect

    init(in bounds: CGRect, share: CGFloat, isMirrored: Bool) {
        isStacked = bounds.height > bounds.width
        let length = max((isStacked ? bounds.height : bounds.width) - Self.gap, 0)
        // Whole points, so that text stays sharp.
        let before = (length * (isMirrored && !isStacked ? 1 - share : share)).rounded()
        let (start, end) = bounds.divided(
            atDistance: before, from: isStacked ? CGRectEdge.minYEdge : CGRectEdge.minXEdge
        )
        let rest = end.divided(atDistance: Self.gap, from: isStacked ? CGRectEdge.minYEdge : CGRectEdge.minXEdge).remainder
        (first, second) = isMirrored && !isStacked ? (rest, start) : (start, rest)
    }

    /// The share of the room that `first` gets when the space between the pages is around `point`.
    static func share(at point: CGPoint, in bounds: CGRect, isMirrored: Bool) -> CGFloat {
        let isStacked = bounds.height > bounds.width
        let length = max((isStacked ? bounds.height : bounds.width) - gap, 1)
        let share = ((isStacked ? point.y - bounds.minY : point.x - bounds.minX) - gap / 2) / length
        return isMirrored && !isStacked ? 1 - share : share
    }
}

/// Holds the page that is on screen, or two of them.
///
/// A page is never taken out only to be put back, since it would lose its keyboard and its scrolling.
final class Panes: UIView, UIGestureRecognizerDelegate {
    /// The page of the selected tab.
    private(set) var front: WKWebView?
    /// The page next to it.
    private(set) var side: WKWebView?
    /// Hears that a finger has come down on the other page.
    var onReach: (() -> Void)?

    private var isFrontFirst = true
    private var share: CGFloat = 0.5

    init() {
        super.init(frame: .zero)
        let touch = UITapGestureRecognizer()
        touch.delegate = self
        addGestureRecognizer(touch)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    private var isMirrored: Bool { effectiveUserInterfaceLayoutDirection == .rightToLeft }

    /// Shows the page of the tab that is selected now.
    func put(_ page: WKWebView?) {
        if let page, page === side {
            // The two only change their roles.
            side = front
            isFrontFirst.toggle()
        } else if page == nil {
            putAside(nil, isFrontFirst: true, share: 0.5)
        }
        front = page
        place()
    }

    /// Shows a page next to the one of the selected tab, or no other page at all.
    func putAside(_ page: WKWebView?, isFrontFirst: Bool, share: CGFloat) {
        if let side, side !== page {
            side.clipsToBounds = false
            if side !== front, side.superview === self { side.removeFromSuperview() }
        }
        side = page
        self.isFrontFirst = isFrontFirst
        self.share = share
        place()
    }

    private func place() {
        for page in [front, side].compactMap({ $0 }) {
            // What lies outside of a page would otherwise show on the other one.
            page.clipsToBounds = side != nil
            guard page.superview !== self, !Self.isFullScreen(page) else { continue }
            page.translatesAutoresizingMaskIntoConstraints = true
            addSubview(page)
        }
        setNeedsLayout()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        let layout = side.map { _ in PaneLayout(in: bounds, share: share, isMirrored: isMirrored) }
        for (page, isFirst) in [(front, isFrontFirst), (side, !isFrontFirst)] {
            guard let page, page.superview === self else { continue }
            let frame = layout.map { isFirst ? $0.first : $0.second } ?? bounds
            if page.frame != frame { page.frame = frame }
        }
    }

    /// A video that fills the screen has taken its page along, and brings it back later.
    private static func isFullScreen(_ page: WKWebView) -> Bool {
        if #available(iOS 16.0, *) { return page.fullscreenState != .notInFullscreen }
        return false
    }

    /// Sees every finger as it comes down, but takes nothing away from the page.
    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
        if let side, side.superview === self, side.frame.contains(touch.location(in: self)) {
            DispatchQueue.main.async { [weak self] in self?.onReach?() }
        }
        return false
    }
}

/// What can be seen of the pages: one or two areas with round corners.
final class PageShape: UIView {
    static let corner: CGFloat = 16

    var areas: [CGRect] = [] {
        didSet {
            guard areas != oldValue else { return }
            while subviews.count > areas.count { subviews.last?.removeFromSuperview() }
            while subviews.count < areas.count {
                let area = UIView()
                area.backgroundColor = .black
                area.layer.cornerRadius = Self.corner
                area.layer.cornerCurve = .continuous
                addSubview(area)
            }
            for (view, area) in zip(subviews, areas) { view.frame = area }
        }
    }
}
