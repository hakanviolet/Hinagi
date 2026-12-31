// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit

/// The page on screen, as far as the sidebar shows it.
struct PageState: Equatable {
    /// Its site, or all of its address if it is not the one of a site.
    let label: String
    let isSite: Bool
    let isSecure: Bool
    let canGoBack: Bool
    let canGoForward: Bool
    /// 0 to 1 while it loads, nil otherwise.
    let progress: Double?

    /// Nil if the tab shows no page.
    @MainActor
    init?(_ tab: Tab) {
        guard !tab.isFxHomeTab, let url = tab.address else { return nil }
        let view = tab.webView
        label = siteLabel(url)
        isSite = siteOf(url) != nil
        // What a page consists of is only known once it is there.
        isSecure = url.hasPrefix("https:") && (view?.hasOnlySecureContent != false || view?.isLoading == true)
        canGoBack = view?.canGoBack == true
        canGoForward = view?.canGoForward == true
        progress = view?.isLoading == true ? view?.estimatedProgress : nil
    }
}

/// The sidebar: where the tabs are, and nearly everything else. It floats above the page, or has a place next to it.
final class SidebarViewController: UIViewController, UIScrollViewDelegate, UIGestureRecognizerDelegate {
    private static let pageSpacing: CGFloat = 20

    private let sidebar: SidebarController
    private let scrim = UIControl()
    private let card = UIView()
    private let paper = UIView()
    /// Next to the page this is what lies below everything in the window.
    private let ground: Ground
    private let isDocked: Bool

    /// Whether it is on the far side of the window. The button that hides it is in the outer corner.
    private let isAtEnd = SidebarPlace.isAtEnd
    /// Whether the address, its buttons and the Essentials come after the tabs, where a thumb gets to them.
    private let isToolbarBelow = SidebarPlace.isToolbarBelow

    private let hide = IconButton(.icon(SidebarPlace.icon), label: Words.sidebarHide.text)
    private let back = IconButton(.icon(StandardImageIdentifiers.Large.chevronLeft), label: Words.back.text)
    private let forward = IconButton(.icon(StandardImageIdentifiers.Large.chevronRight), label: Words.forward.text)
    private let reload = IconButton(nil, label: "")
    private let address = AddressPill()
    private lazy var essentials = Essentials(sidebar: sidebar)
    private let pager = UIScrollView()
    private var pages: [SpacePage] = []
    private var pageIds: [String] = []
    private var privatePage: SpacePage?
    private lazy var mediaCard = MediaCard(sidebar: sidebar)
    private let undo = UIButton(type: .custom)
    private let undoNote = UILabel()
    private let undoWord = UILabel()
    private lazy var bar = SpaceBar(sidebar: sidebar)

    private var model: SidebarModel
    private var page: PageState?
    private var isDark: Bool
    private var shownIndex = -1
    private var isOpen = false
    /// Out of view, whatever the width.
    private var closed: CGAffineTransform {
        let isMirrored = view.effectiveUserInterfaceLayoutDirection == .rightToLeft
        return CGAffineTransform(translationX: isMirrored != isAtEnd ? 420 : -420, y: 0)
    }

    /// - Parameter ground: What the sidebar lies on next to the page. Without it the sidebar floats.
    init(_ model: SidebarModel, page: PageState?, isDark: Bool, sidebar: SidebarController, ground: Ground? = nil) {
        self.ground = ground ?? Ground()
        isDocked = ground != nil
        self.model = model
        self.page = page
        self.isDark = isDark
        self.sidebar = sidebar
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    // MARK: - Setting up

    override func viewDidLoad() {
        super.viewDidLoad()
        if isDocked {
            card.fill(with: paper)
            view.fill(with: card)
            setUpContent()
            show(model, page: page, isDark: isDark, canUndo: false)
        } else {
            setUpFloating()
        }
    }

    private func setUpFloating() {
        scrim.addAction(UIAction { [weak self] _ in self?.sidebar.hide() }, for: .touchDown)
        scrim.isAccessibilityElement = true
        scrim.accessibilityLabel = Words.sidebarHide.text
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
        paper.fill(with: ground)

        let safe = view.safeAreaLayoutGuide
        let width = card.widthAnchor.constraint(equalToConstant: 340)
        width.priority = .defaultHigh
        let bottom = card.bottomAnchor.constraint(equalTo: safe.bottomAnchor)
        bottom.priority = .defaultHigh
        NSLayoutConstraint.activate([
            width,
            card.widthAnchor.constraint(lessThanOrEqualTo: view.widthAnchor, constant: -52),
            isAtEnd
                ? card.trailingAnchor.constraint(equalTo: safe.trailingAnchor, constant: -Sizes.gap)
                : card.leadingAnchor.constraint(equalTo: safe.leadingAnchor, constant: Sizes.gap),
            card.topAnchor.constraint(equalTo: safe.topAnchor, constant: Sizes.gap),
            bottom,
            card.bottomAnchor.constraint(lessThanOrEqualTo: view.bottomAnchor, constant: -Sizes.gap),
        ])
        setUpContent()

        let pull = UIPanGestureRecognizer(target: self, action: #selector(pullAway))
        pull.delegate = self
        view.addGestureRecognizer(pull)
        show(model, page: page, isDark: isDark, canUndo: false)
    }

    private func setUpContent() {
        hide.onTap = { [weak sidebar] in sidebar?.putAway() }
        back.onTap = { [weak sidebar] in sidebar?.goBack() }
        forward.onTap = { [weak sidebar] in sidebar?.goForward() }
        reload.onTap = { [weak self] in self?.page?.progress == nil ? self?.sidebar.reload() : self?.sidebar.stop() }
        address.onTap = { [weak sidebar] in sidebar?.editAddress() }
        address.info.onTap = { [weak sidebar] in sidebar?.showSiteInfo() }
        address.menu.onTap = { [weak sidebar] in sidebar?.showPageMenu() }

        let others = [back, forward, reload]
        let buttons = UIStackView(arrangedSubviews: isAtEnd ? others + [UIView(), hide] : [hide, UIView()] + others)
        buttons.alignment = .center
        let controls = UIView()
        buttons.translatesAutoresizingMaskIntoConstraints = false
        controls.addSubview(buttons)
        let start = buttons.leadingAnchor.constraint(equalTo: controls.leadingAnchor)
        start.priority = .defaultHigh
        NSLayoutConstraint.activate([
            controls.heightAnchor.constraint(equalToConstant: 52),
            buttons.centerYAnchor.constraint(equalTo: controls.centerYAnchor),
            buttons.trailingAnchor.constraint(equalTo: controls.trailingAnchor),
            start,
        ])
        if isDocked, #available(iOS 26.0, *) {
            // The window has buttons of its own in this corner, unless it fills the screen.
            controls.layoutMargins = .zero
            controls.insetsLayoutMarginsFromSafeArea = false
            let free = controls.layoutGuide(for: .margins(cornerAdaptation: .horizontal))
            buttons.leadingAnchor.constraint(greaterThanOrEqualTo: free.leadingAnchor).isActive = true
        }

        pager.isPagingEnabled = true
        pager.showsHorizontalScrollIndicator = false
        pager.clipsToBounds = false
        pager.delegate = self
        pager.scrollsToTop = false
        pager.contentInsetAdjustmentBehavior = .never
        let window = UIView()
        window.clipsToBounds = true
        window.setContentHuggingPriority(.defaultLow, for: .vertical)
        window.fill(with: pager, insets: UIEdgeInsets(top: 0, left: 0, bottom: 0, right: -Self.pageSpacing))

        setUpUndo()
        mediaCard.isHidden = true
        let toolbar = [controls, address]
        let content = UIStackView(
            arrangedSubviews: isToolbarBelow
                ? [window, mediaCard, undo, essentials] + toolbar + [bar]
                : toolbar + [essentials, window, mediaCard, undo, bar]
        )
        content.axis = .vertical
        if !isToolbarBelow {
            content.setCustomSpacing(8, after: address)
            content.setCustomSpacing(8, after: essentials)
        }
        content.setCustomSpacing(4, after: window)
        content.setCustomSpacing(4, after: mediaCard)
        let top: CGFloat = isToolbarBelow ? 8 : 0
        guard isDocked else {
            return paper.fill(with: content, insets: UIEdgeInsets(top: top, left: 10, bottom: 0, right: 10))
        }
        content.translatesAutoresizingMaskIntoConstraints = false
        paper.addSubview(content)
        NSLayoutConstraint.activate([
            isToolbarBelow
                ? content.topAnchor.constraint(equalTo: view.topBelowWindowButtons, constant: top)
                : content.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor),
            content.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 10),
            content.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -10),
            content.bottomAnchor.constraint(equalTo: view.bottomAnchor, constant: -Sizes.gap),
        ])
    }

    private func setUpUndo() {
        undoNote.text = Words.closed.text
        undoNote.font = .hinagiRow
        undoWord.text = Words.undo.text
        undoWord.font = .hinagiHeading
        undoWord.setContentHuggingPriority(.required, for: .horizontal)
        let row = UIStackView(arrangedSubviews: [undoNote, undoWord])
        row.isUserInteractionEnabled = false
        undo.fill(with: row, insets: UIEdgeInsets(top: 0, left: 14, bottom: 0, right: 14))
        undo.heightAnchor.constraint(equalToConstant: Sizes.control).isActive = true
        undo.layer.cornerRadius = Sizes.controlCorner
        undo.layer.cornerCurve = .continuous
        undo.accessibilityLabel = Words.undo.text
        undo.addAction(UIAction { [weak sidebar] _ in sidebar?.undoClose() }, for: .touchUpInside)
        undo.isHidden = true
    }

    // MARK: - Showing things

    /// - Parameter note: Something to say at the bottom. It takes the place of the way back to what was closed.
    func show(_ model: SidebarModel, page: PageState?, isDark: Bool, canUndo: Bool, note: String? = nil) {
        self.model = model
        self.page = page
        self.isDark = isDark
        guard isViewLoaded else { return }

        back.isEnabled = page?.canGoBack == true
        forward.isEnabled = page?.canGoForward == true
        reload.isEnabled = page != nil
        let isLoading = page?.progress != nil
        reload.show(
            .icon(isLoading ? StandardImageIdentifiers.Large.cross : StandardImageIdentifiers.Large.arrowClockwise),
            label: (isLoading ? Words.stop : .reload).text
        )
        address.show(page)
        showPages()
        bar.show(model.spaces.map(\.space))

        mediaCard.show(model.media)
        reveal(mediaCard, model.media != nil)
        // While it goes away it keeps its words.
        if canUndo || note != nil {
            undoNote.text = note ?? Words.closed.text
            undoWord.isHidden = note != nil
            undo.isUserInteractionEnabled = note == nil
            undo.accessibilityLabel = note ?? Words.undo.text
        }
        reveal(undo, canUndo || note != nil)

        let index = model.isPrivate ? nil : model.activeIndex
        if let index, index != shownIndex, !pager.isTracking, !pager.isDecelerating {
            view.layoutIfNeeded()
            let isNear = shownIndex >= 0 && view.window != nil && pages.count > 1
            pager.setContentOffset(CGPoint(x: offset(of: index), y: 0), animated: isNear)
            shownIndex = index
            bar.reveal(index)
        } else if index == nil, shownIndex != -1 {
            shownIndex = -1
            bar.reveal(nil)
        }
        dress()
    }

    /// Makes room for something at the bottom, or closes the gap.
    private func reveal(_ part: UIView, _ isShown: Bool) {
        guard part.isHidden == isShown else { return }
        let change = { part.isHidden = !isShown; part.alpha = isShown ? 1 : 0 }
        view.window == nil ? change() : UIView.animate(withDuration: 0.2) { change(); self.paper.layoutIfNeeded() }
    }

    private func showPages() {
        if model.isPrivate {
            let scheme = SpaceTheme.hidden.scheme
            let entries = SpaceEntries(space: Space(Words.privateTabs.text, symbol: "", id: ""), tabs: model.privateTabs)
            if let privatePage {
                privatePage.show(entries, scheme: scheme)
            } else {
                let page = SpacePage(entries, scheme: scheme, isPrivate: true, sidebar: sidebar)
                pager.superview?.fill(with: page)
                privatePage = page
            }
        } else {
            privatePage?.removeFromSuperview()
            privatePage = nil
        }
        pager.isHidden = model.isPrivate
        essentials.isHidden = model.isPrivate || model.essentials.isEmpty

        let ids = model.spaces.map(\.space.id)
        if ids != pageIds {
            let old = Dictionary(uniqueKeysWithValues: zip(pageIds, pages))
            pages.forEach { $0.removeFromSuperview() }
            pages = model.spaces.map { entries in
                old[entries.space.id]
                    ?? SpacePage(entries, scheme: scheme(of: entries.space), isPrivate: false, sidebar: sidebar)
            }
            pages.forEach(pager.addSubview)
            pageIds = ids
            shownIndex = -1
            view.setNeedsLayout()
        }
        for (page, entries) in zip(pages, model.spaces) { page.show(entries, scheme: scheme(of: entries.space)) }
    }

    private func scheme(of space: Space) -> Scheme { SpaceTheme.of(space.field, isDark: isDark).scheme }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        let size = pager.bounds.size
        let content = CGSize(width: size.width * CGFloat(pages.count), height: size.height)
        guard pager.contentSize != content || pages.last?.frame.height != size.height else { return }
        pager.contentSize = content
        for (index, page) in pages.enumerated() {
            page.frame = CGRect(
                x: offset(of: index), y: 0, width: max(size.width - Self.pageSpacing, 0), height: size.height
            )
        }
        if shownIndex >= 0 { pager.contentOffset.x = offset(of: shownIndex) }
        dress()
    }

    private func offset(of index: Int) -> CGFloat { pager.bounds.width * CGFloat(index) }

    // MARK: - Colours

    /// The Space in view, with a fraction on the way to the next one.
    private var position: CGFloat {
        guard pager.bounds.width > 0, pages.count > 1 else { return 0 }
        return min(max(pager.contentOffset.x / pager.bounds.width, 0), CGFloat(pages.count - 1))
    }

    /// The colours follow the finger from one Space to the next.
    private func dress() {
        let spaces = model.spaces.map(\.space)
        if model.isPrivate {
            let theme = SpaceTheme.hidden
            ground.wear(theme.field, isDark: true)
            bar.position = nil
            dress(in: theme.scheme)
            return
        }
        let position = position
        let left = min(Int(position), spaces.count - 1)
        let right = min(left + 1, spaces.count - 1)
        ground.wear(spaces[left].field, and: spaces[right].field, share: position - CGFloat(left), isDark: isDark)
        bar.position = position
        dress(in: scheme(of: spaces[Int(position.rounded())]))
    }

    private func dress(in scheme: Scheme) {
        scrim.backgroundColor = isDark || model.isPrivate
            ? UIColor.black.withAlphaComponent(0.32)
            : UIColor(scheme.accent.with(alpha: 0.35).over(.black)).withAlphaComponent(0.32)
        card.layer.shadowColor = UIColor(scheme.shadow).cgColor
        [hide, back, forward, reload].forEach { $0.wear(scheme.ink) }
        address.wear(scheme)
        essentials.show(model.essentials, scheme: scheme)
        essentials.isHidden = model.isPrivate || model.essentials.isEmpty
        mediaCard.wear(scheme)
        undo.backgroundColor = UIColor(scheme.pebble)
        undoNote.textColor = UIColor(scheme.inkMuted)
        undoWord.textColor = UIColor(scheme.ink)
        bar.wear(scheme)
    }

    // MARK: - UIScrollViewDelegate

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        dress()
    }

    func scrollViewDidEndDecelerating(_ scrollView: UIScrollView) {
        settle()
    }

    func scrollViewDidEndDragging(_ scrollView: UIScrollView, willDecelerate decelerate: Bool) {
        if !decelerate { settle() }
    }

    /// The finger is gone and the pages have come to rest.
    private func settle() {
        let index = Int(position.rounded())
        guard !model.isPrivate, model.spaces.indices.contains(index) else { return }
        shownIndex = index
        bar.reveal(index)
        if index != model.activeIndex { sidebar.showSpace(model.spaces[index].space.id) }
    }

    // MARK: - Coming and going

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        guard !isOpen, !isDocked else { return }
        card.transform = closed
        scrim.alpha = 0
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !isOpen, !isDocked else { return }
        isOpen = true
        UIView.animate(
            withDuration: 0.42, delay: 0, usingSpringWithDamping: 0.88, initialSpringVelocity: 0,
            options: .allowUserInteraction
        ) {
            self.card.transform = .identity
            self.scrim.alpha = 1
        }
        UIAccessibility.post(notification: .screenChanged, argument: hide)
    }

    /// What cards about the page point at.
    var anchor: UIView { address }

    func slideOut(then completion: @escaping () -> Void) {
        view.isUserInteractionEnabled = false
        UIView.animate(withDuration: 0.22, delay: 0, options: [.curveEaseIn, .beginFromCurrentState]) {
            self.card.transform = self.closed
            self.scrim.alpha = 0
        } completion: { _ in
            completion()
        }
    }

    override func accessibilityPerformEscape() -> Bool {
        sidebar.hide()
        return !isDocked
    }

    /// Pulls the sidebar out of view.
    @objc
    private func pullAway(_ gesture: UIPanGestureRecognizer) {
        let sign: CGFloat = closed.tx < 0 ? 1 : -1
        let way = min(gesture.translation(in: view).x * sign, 0)
        switch gesture.state {
        case .changed:
            card.transform = CGAffineTransform(translationX: way * sign, y: 0)
            scrim.alpha = 1 + way / max(card.bounds.width, 1)
        case .ended where way < -card.bounds.width / 3 || gesture.velocity(in: view).x * sign < -500:
            sidebar.hide()
        case .ended, .cancelled, .failed:
            UIView.animate(withDuration: 0.25) {
                self.card.transform = .identity
                self.scrim.alpha = 1
            }
        default: break
        }
    }

    /// Where the Spaces are, a finger pulls from one to the next instead.
    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let pan = gestureRecognizer as? UIPanGestureRecognizer else { return true }
        let velocity = pan.velocity(in: view)
        guard abs(velocity.x) > abs(velocity.y) else { return false }
        guard !model.isPrivate, let window = pager.superview else { return true }
        return !window.bounds.contains(pan.location(in: window))
    }
}

/// The address of the page on screen. Touching it is the way to another one.
private final class AddressPill: UIControl {
    let info = IconButton(nil, label: Words.siteInfo.text)
    let menu = IconButton(.icon(StandardImageIdentifiers.Large.ellipsis, size: 20), label: Words.pageMenu.text)
    var onTap: (() -> Void)?

    private let label = UILabel()
    private let progress = UIView()
    private var page: PageState?
    private var resting = UIColor.clear
    private var pressed = UIColor.clear

    init() {
        super.init(frame: .zero)
        clipsToBounds = true
        layer.cornerRadius = Sizes.controlCorner
        layer.cornerCurve = .continuous
        label.font = .hinagiRow
        label.adjustsFontForContentSizeCategory = true
        label.textAlignment = .center
        label.translatesAutoresizingMaskIntoConstraints = false
        addSubview(label)
        addSubview(info)
        addSubview(menu)
        addSubview(progress)
        NSLayoutConstraint.activate([
            heightAnchor.constraint(equalToConstant: Sizes.control),
            info.leadingAnchor.constraint(equalTo: leadingAnchor),
            menu.trailingAnchor.constraint(equalTo: trailingAnchor),
            label.leadingAnchor.constraint(equalTo: info.trailingAnchor, constant: 4),
            label.trailingAnchor.constraint(equalTo: menu.leadingAnchor, constant: -4),
            label.centerYAnchor.constraint(equalTo: centerYAnchor),
        ])
        addAction(UIAction { [weak self] _ in self?.onTap?() }, for: .touchUpInside)
        // The buttons inside have to be found as well.
        label.isAccessibilityElement = true
        label.accessibilityTraits = .button
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override var isHighlighted: Bool {
        didSet { backgroundColor = isHighlighted ? pressed : resting }
    }

    func show(_ page: PageState?) {
        self.page = page
        label.text = page?.label ?? Words.addressHint.text
        // Of the name of a site the end is what counts.
        label.lineBreakMode = page?.isSite == true ? .byTruncatingHead : .byTruncatingTail
        info.isHidden = page == nil
        menu.isHidden = page == nil
        info.show(.shield(isSecure: page?.isSecure == true, size: 20))
        setNeedsLayout()
    }

    func wear(_ scheme: Scheme) {
        resting = UIColor(scheme.pebble)
        pressed = UIColor(scheme.pebblePressed)
        backgroundColor = isHighlighted ? pressed : resting
        label.textColor = UIColor(page == nil ? scheme.inkMuted : scheme.ink)
        progress.backgroundColor = UIColor(scheme.accent)
        [info, menu].forEach { $0.wear(scheme.ink) }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        progress.isHidden = page?.progress == nil
        progress.frame = CGRect(x: 0, y: bounds.height - 2, width: bounds.width * (page?.progress ?? 0), height: 2)
    }
}
