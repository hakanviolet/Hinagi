// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import UIKit

/// Everything in a window: the browser, and the sidebar next to it as long as it has a place of its own there.
final class WindowFrame: UIViewController {
    private static let sidebarWidth: CGFloat = 300

    private let content: UIViewController
    /// The colours that the sidebar and the space around the page have in common.
    let ground = Ground()
    private var sidebar: UIViewController?
    private var isOpen = false
    /// Whether the sidebar is on the far side of the page. It leaves on the side where it came in.
    private var isAtEnd = false
    private var hadRoom: Bool?

    /// Hears when there is room for the sidebar next to the page, and when there is not anymore.
    var onRoomChange: (() -> Void)?

    init(_ content: UIViewController) {
        self.content = content
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func viewDidLoad() {
        super.viewDidLoad()
        ground.isHidden = true
        view.addSubview(ground)
        addChild(content)
        content.view.translatesAutoresizingMaskIntoConstraints = true
        content.view.frame = view.bounds
        content.view.backgroundColor = .clear
        view.addSubview(content.view)
        content.didMove(toParent: self)
    }

    /// Whether the page is still wide enough when the sidebar is next to it.
    var hasRoom: Bool {
        traitCollection.horizontalSizeClass == .regular && traitCollection.verticalSizeClass == .regular
            && view.bounds.width >= 700
    }

    /// Whether the sidebar is next to the page.
    var isDocked: Bool { sidebar != nil }

    /// Puts a sidebar next to the page, or takes it away.
    func dock(_ next: UIViewController?, animated: Bool) {
        guard next !== sidebar else { return }
        let old = sidebar
        if let next {
            isAtEnd = SidebarPlace.isAtEnd
            addChild(next)
            next.view.translatesAutoresizingMaskIntoConstraints = true
            next.view.frame = sidebarFrame(isOpen: false)
            view.addSubview(next.view)
            next.didMove(toParent: self)
            next.view.layoutIfNeeded()
            ground.isHidden = false
        } else {
            old?.willMove(toParent: nil)
        }
        sidebar = next
        isOpen = next != nil
        let change = {
            old?.view.frame = self.sidebarFrame(isOpen: false)
            self.place()
            self.view.layoutIfNeeded()
        }
        let settle = {
            old?.view.removeFromSuperview()
            old?.removeFromParent()
            self.ground.isHidden = !self.isDocked
        }
        guard animated, view.window != nil else {
            change()
            return settle()
        }
        UIView.animate(withDuration: 0.3, delay: 0, options: .curveEaseInOut, animations: change) { _ in settle() }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        place()
        let hasRoom = hasRoom
        guard hasRoom != hadRoom else { return }
        hadRoom = hasRoom
        // Not while everything is being laid out.
        DispatchQueue.main.async { [weak self] in self?.onRoomChange?() }
    }

    private var isOnTheRight: Bool { (view.effectiveUserInterfaceLayoutDirection == .rightToLeft) != isAtEnd }

    private func sidebarFrame(isOpen: Bool) -> CGRect {
        let (width, bounds) = (Self.sidebarWidth, view.bounds)
        let start = isOnTheRight ? bounds.width - width : 0
        let hidden = isOnTheRight ? bounds.width : -width
        return CGRect(x: isOpen ? start : hidden, y: 0, width: width, height: bounds.height)
    }

    private func place() {
        ground.frame = view.bounds
        guard let sidebar else { return content.view.frame = view.bounds }
        sidebar.view.frame = sidebarFrame(isOpen: isOpen)
        let size = CGSize(
            width: view.bounds.width - Self.sidebarWidth - PaneLayout.gap,
            height: view.bounds.height - PaneLayout.gap
        )
        content.view.frame = CGRect(origin: CGPoint(x: isOnTheRight ? PaneLayout.gap : Self.sidebarWidth, y: 0), size: size)
    }

    // MARK: - What the browser decides

    override var childForStatusBarStyle: UIViewController? { content }
    override var childForStatusBarHidden: UIViewController? { content }
    override var childForHomeIndicatorAutoHidden: UIViewController? { content }
    override var childForScreenEdgesDeferringSystemGestures: UIViewController? { content }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { content.supportedInterfaceOrientations }
}
