// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import MenuKit
import Redux
import UIKit

/// The menu of the page: what Firefox has in its menu, laid out like the rest of Hinagi.
///
/// On top are the buttons that move through pages, then come the things that can be done with this one, the places where
/// the browser keeps things, and last the account and the settings. Banners and hints are left out.
final class PageMenu: FloatingCard, StoreSubscriber {
    typealias SubscriberStateType = MainMenuState

    private weak var coordinator: MainMenuCoordinator?
    /// The tab the menu is about.
    private weak var current: Tab?
    private let windowUUID: WindowUUID
    private let scheme: Scheme
    private var shown: [MenuSection] = []

    init(coordinator: MainMenuCoordinator, tab: Tab?, theme: ThemeType) {
        self.coordinator = coordinator
        current = tab
        windowUUID = coordinator.windowUUID
        scheme = SpaceTheme.current(theme, of: .of(windowUUID)).scheme
        super.init(isDark: scheme.isDark, darkness: 0.18)
        // What is in the menu is only known a moment after it was asked for.
        isReady = false
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        content.isLayoutMarginsRelativeArrangement = true
        content.layoutMargins = UIEdgeInsets(top: 12, left: 12, bottom: 12, right: 12)
        content.spacing = 10
        view.accessibilityIdentifier = AccessibilityIdentifiers.MainMenu.mainMenu
        wear(scheme)
        subscribeToRedux()
        store.dispatch(MainMenuAction(windowUUID: windowUUID, actionType: MainMenuActionType.viewDidLoad))
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        guard isBeingDismissed else { return }
        store.unsubscribe(self)
        store.dispatch(ComponentAction(
            windowUUID: windowUUID, actionType: ComponentActionType.removeComponent, component: .mainMenu
        ))
    }

    override func leave() {
        slideOut { [coordinator] in coordinator?.dismissMenuModal(animated: false) }
    }

    // MARK: - StoreSubscriber

    func subscribeToRedux() {
        store.dispatch(ComponentAction(
            windowUUID: windowUUID, actionType: ComponentActionType.addComponent, component: .mainMenu
        ))
        let uuid = windowUUID
        store.subscribe(self) { $0.select { MainMenuState(appState: $0, uuid: uuid) } }
    }

    func newState(state: MainMenuState) {
        if let destination = state.navigationDestination {
            return slideOut { [coordinator] in coordinator?.navigateTo(destination, animated: false) }
        }
        if state.shouldDismiss { return leave() }
        guard state.menuElements != shown else { return }
        shown = state.menuElements
        lay()
        if isReady {
            UIView.animate(withDuration: 0.25) { self.view.layoutIfNeeded() }
        } else {
            isReady = true
        }
    }

    // MARK: - Laying it out

    private func lay() {
        content.arrangedSubviews.forEach { $0.removeFromSuperview() }
        let site = shown.first { !$0.isHorizontalTabsSection && $0.options.contains(id: Ids.findInPage) }
        let places = shown.first(where: \.isHorizontalTabsSection)
        let footer = shown.last { $0.options.contains(id: Ids.settings) }

        if let site {
            content.addArrangedSubview(controls())
            let rows = UIStackView(arrangedSubviews: site.options.filter { $0.a11yId != Ids.share }.map(row))
            rows.axis = .vertical
            content.addArrangedSubview(rows)
            content.addArrangedSubview(rule())
        }
        if let places { content.addArrangedSubview(line(places.options.map(place), spacing: 4)) }
        if let footer { content.addArrangedSubview(line(footer.options.map(foot), spacing: 8)) }
    }

    private typealias Ids = AccessibilityIdentifiers.MainMenu
    private typealias Icons = StandardImageIdentifiers.Large

    private func line(_ views: [UIView], spacing: CGFloat) -> UIView {
        let line = UIStackView(arrangedSubviews: views)
        line.distribution = .fillEqually
        line.spacing = spacing
        return line
    }

    private func rule() -> UIView {
        let rule = UIView()
        rule.backgroundColor = UIColor(scheme.panelHairline)
        rule.heightAnchor.constraint(equalToConstant: 1).isActive = true
        return rule
    }

    private func controls() -> UIView {
        func button(_ word: Words, _ icon: String, isEnabled: Bool, _ act: @escaping () -> Void) -> UIView {
            let button = MenuButton(label: word.text, scheme: scheme, isRaised: true)
            button.set(.icon(icon), height: 48)
            button.isEnabled = isEnabled
            button.onTap = act
            return button
        }
        func control(_ word: Words, _ icon: String, isEnabled: Bool, _ act: @escaping (Tab) -> Void) -> UIView {
            button(word, icon, isEnabled: isEnabled && current != nil) { [weak self] in
                if let tab = self?.current { act(tab) }
                self?.leave()
            }
        }
        // Firefox only has this one among the options that are hidden at first.
        let share = button(.share, Icons.shareApple, isEnabled: true) { [weak self] in
            self?.slideOut { [weak self] in
                self?.coordinator?.navigateTo(MenuNavigationDestination(.shareSheet), animated: false)
            }
        }
        return line([
            control(.back, Icons.chevronLeft, isEnabled: current?.canGoBack == true) { $0.goBack() },
            control(.forward, Icons.chevronRight, isEnabled: current?.canGoForward == true) { $0.goForward() },
            control(.reload, Icons.arrowClockwise, isEnabled: true) { $0.reload() },
            share,
        ], spacing: 8)
    }

    private func row(_ element: MenuElement) -> UIView {
        let row = MenuButton(element, scheme: scheme)
        row.set(icon(of: element), title: element.title, height: Sizes.control)
        if [Ids.desktopSite, Ids.readerView, Ids.nightMode].contains(element.a11yId) {
            let toggle = UISwitch()
            toggle.isOn = element.isActive
            toggle.onTintColor = UIColor(scheme.accent)
            // The whole row can be touched, this only shows how things are.
            toggle.isUserInteractionEnabled = false
            row.add(toggle)
        } else if let info = element.infoTitle ?? element.description, !info.isEmpty {
            row.add(info: info)
        }
        return row
    }

    /// Firefox shows some of these without an icon.
    private func icon(of element: MenuElement) -> UIImage? {
        let configuration = UIImage.SymbolConfiguration(pointSize: 17, weight: .medium)
        func symbol(_ name: String) -> UIImage? { UIImage(systemName: name)?.applyingSymbolConfiguration(configuration) }
        return switch element.a11yId {
        case Ids.desktopSite: .icon(Icons.deviceDesktop)
        case Ids.readerView: .icon(Icons.readerView)
        case Ids.nightMode: symbol("moon")
        case Ids.zoom: symbol("plus.magnifyingglass")
        default: .icon(element.iconName)
        }
    }

    private func place(_ element: MenuElement) -> UIView {
        let place = MenuButton(element, scheme: scheme)
        place.set(.icon(element.iconName), caption: element.title)
        return place
    }

    private func foot(_ element: MenuElement) -> UIView {
        let foot = MenuButton(element, scheme: scheme, isRaised: true)
        // There is no room for more words. If the account needs attention, the colour has to do.
        foot.isWarning = element.needsReAuth == true
        let picture = element.iconImage.map { image in
            UIGraphicsImageRenderer(size: CGSize(width: 22, height: 22)).image { _ in
                let area = CGRect(x: 0, y: 0, width: 22, height: 22)
                UIBezierPath(ovalIn: area).addClip()
                image.draw(in: area)
            }.withRenderingMode(.alwaysOriginal)
        }
        foot.set(picture ?? .icon(element.iconName), title: element.title, height: Sizes.control)
        return foot
    }
}

extension [MenuElement] {
    fileprivate func contains(id: String) -> Bool { contains { $0.a11yId == id } }
}

/// Anything in the menu that can be touched.
private final class MenuButton: UIControl {
    var onTap: (() -> Void)?
    var isWarning = false
    private let scheme: Scheme
    private let isRaised: Bool
    private var isOn = false
    private let picture = UIImageView()
    private let title = UILabel()
    private let line = UIStackView()

    init(label: String, scheme: Scheme, isRaised: Bool = false) {
        self.scheme = scheme
        self.isRaised = isRaised
        super.init(frame: .zero)
        isAccessibilityElement = true
        accessibilityLabel = label
        accessibilityTraits = .button
        layer.cornerRadius = Sizes.controlCorner
        layer.cornerCurve = .continuous
        picture.contentMode = .center
        line.alignment = .center
        line.spacing = 12
        line.isUserInteractionEnabled = false
        addAction(UIAction { [weak self] _ in self?.onTap?() }, for: .touchUpInside)
        update()
    }

    convenience init(_ element: MenuElement, scheme: Scheme, isRaised: Bool = false) {
        self.init(label: element.a11yLabel ?? element.title, scheme: scheme, isRaised: isRaised)
        accessibilityIdentifier = element.a11yId
        accessibilityHint = element.a11yHint
        accessibilityValue = element.infoTitle
        isEnabled = element.isEnabled
        isOn = element.isActive
        onTap = element.action
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    /// Just an icon, in the middle.
    func set(_ image: UIImage?, height: CGFloat) {
        picture.image = image
        fill(with: picture)
        heightAnchor.constraint(equalToConstant: height).isActive = true
        update()
    }

    /// An icon with words next to it.
    func set(_ image: UIImage?, title word: String, height: CGFloat) {
        picture.image = image
        title.text = word
        title.font = .hinagiRow
        picture.widthAnchor.constraint(equalToConstant: 24).isActive = true
        title.setContentHuggingPriority(.defaultLow, for: .horizontal)
        line.addArrangedSubview(picture)
        line.addArrangedSubview(title)
        fill(with: line, insets: UIEdgeInsets(top: 0, left: 10, bottom: 0, right: 10))
        heightAnchor.constraint(greaterThanOrEqualToConstant: height).isActive = true
        update()
    }

    /// An icon with a word below it.
    func set(_ image: UIImage?, caption: String) {
        picture.image = image
        title.text = caption
        title.font = .hinagiLabel
        title.textAlignment = .center
        line.axis = .vertical
        line.alignment = .fill
        line.spacing = 5
        line.addArrangedSubview(picture)
        line.addArrangedSubview(title)
        fill(with: line, insets: UIEdgeInsets(top: 8, left: 2, bottom: 8, right: 2))
        update()
    }

    /// Something at the end of the row.
    func add(_ view: UIView) {
        view.setContentHuggingPriority(.required, for: .horizontal)
        view.setContentCompressionResistancePriority(.required, for: .horizontal)
        line.addArrangedSubview(view)
    }

    func add(info: String) {
        let label = UILabel()
        label.text = info
        label.font = .hinagiLabel
        label.textColor = UIColor(scheme.onPanelMuted)
        add(label)
    }

    override var isEnabled: Bool { didSet { update() } }
    override var isHighlighted: Bool { didSet { update() } }

    private func update() {
        alpha = isEnabled ? 1 : 0.4
        accessibilityTraits = isEnabled ? .button : [.button, .notEnabled]
        let ink = isWarning ? Scheme.danger : isOn ? scheme.accent : scheme.onPanel
        title.textColor = UIColor(ink)
        picture.tintColor = UIColor(ink)
        let resting = isRaised ? UIColor(scheme.panelRaised) : .clear
        backgroundColor = isHighlighted ? UIColor(scheme.panelHairline) : resting
    }
}
