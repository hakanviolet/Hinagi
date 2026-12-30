// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import Shared
import UIKit
import WebKit

/// Knows about pages that are not the one of the selected tab.
@MainActor
protocol PageTabManager: TabManager {
    /// Makes a tab that is on no list. It shares its cookies with the tabs next to which it would land.
    func peekTab(from parent: Tab, delegate: LegacyTabDelegate?) -> Tab

    /// Puts such a tab on the list right after `parent` and selects it. Its page is not loaded anew.
    func keep(_ peeked: Tab, nextTo parent: Tab)

    /// Loads the page of a tab without selecting it, in case it is asleep.
    func load(_ tab: Tab)
}

extension BrowserViewController {
    /// Whether a page can be looked at without going there.
    static func canPeek(at url: URL) -> Bool { ["http", "https"].contains(url.scheme?.lowercased()) }

    /// Shows the page behind a link above the one that is on screen.
    func peek(at url: URL, from parent: Tab) {
        guard Self.canPeek(at: url),
              presentedViewController == nil,
              let tabs = tabManager as? PageTabManager
        else { return }
        view.endEditing(true)
        let tab = tabs.peekTab(from: parent, delegate: self)
        let peek = PeekViewController(url, tab: tab, parent: parent, tabs: tabs, browser: self)
        present(peek, animated: false)
    }

    /// Shows what there is to find about words on a page above that page. If they are on a page that is peeked at
    /// already, the results take its place.
    func peekAtSearch(for text: String, from tab: Tab) {
        guard let url = searchEnginesManager.defaultEngine?.searchURLForQuery(text, accessPoint: .context) else { return }
        switch presentedViewController {
        case nil: peek(at: url, from: tab)
        case let peek as PeekViewController: peek.load(url)
        default: openSearchNewTab(isPrivate: tab.isPrivate, text, accessPoint: .context)
        }
    }
}

/// A page above the one that has the link to it, to have a look without leaving that one. It can be thrown away or kept
/// as a tab, and either way everything that was done on it stays done.
final class PeekViewController: UIViewController, UIGestureRecognizerDelegate {
    private static let maxWidth: CGFloat = 760
    /// How far the row at the bottom has to be pulled to close or to keep the page.
    private static let pull: CGFloat = 72

    private let url: URL
    /// Not `tab`, which means something else to a view controller.
    private let peeked: Tab
    private weak var parentTab: Tab?
    private let tabs: any PageTabManager
    private weak var browser: BrowserViewController?
    private let scheme: Scheme

    private let scrim = UIControl()
    private let card = UIView()
    private let paper = UIView()
    private let row = UIView()
    private let name = UILabel()
    private let site = UILabel()
    private let progress = UIView()
    private let close = IconButton(.icon(StandardImageIdentifiers.Large.cross), label: Words.peekClose.text)
    private let open = IconButton(UIImage(systemName: "arrow.up.left.and.arrow.down.right"), label: Words.peekOpen.text)
    private var observations: [NSKeyValueObservation] = []
    private var isOpen = false
    private var isLeaving = false
    private var isKept = false

    init(_ url: URL, tab: Tab, parent: Tab, tabs: any PageTabManager, browser: BrowserViewController) {
        self.url = url
        peeked = tab
        self.tabs = tabs
        self.browser = browser
        parentTab = parent
        scheme = SpaceTheme.current(browser.currentTheme().type, of: tabs.spaces).scheme
        super.init(nibName: nil, bundle: nil)
        modalPresentationStyle = .overFullScreen
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    // MARK: - Setting up

    override func viewDidLoad() {
        super.viewDidLoad()
        overrideUserInterfaceStyle = scheme.isDark ? .dark : .light
        scrim.backgroundColor = .black.withAlphaComponent(0.42)
        scrim.addAction(UIAction { [weak self] _ in self?.leave() }, for: .touchUpInside)
        view.fill(with: scrim)

        card.translatesAutoresizingMaskIntoConstraints = false
        card.layer.shadowOpacity = 1
        card.layer.shadowRadius = 24
        card.layer.shadowOffset = CGSize(width: 0, height: 6)
        card.layer.shadowColor = UIColor(scheme.shadow).cgColor
        card.accessibilityViewIsModal = true
        view.addSubview(card)
        paper.clipsToBounds = true
        paper.layer.cornerRadius = Sizes.panelCorner
        paper.layer.cornerCurve = .continuous
        paper.backgroundColor = UIColor(scheme.page)
        card.fill(with: paper)
        setUpRow()

        let width = card.widthAnchor.constraint(equalTo: view.widthAnchor, constant: -24)
        width.priority = .defaultHigh
        let top = card.topAnchor.constraint(equalTo: view.topAnchor, constant: view.bounds.height * 0.07)
        top.priority = .defaultHigh
        NSLayoutConstraint.activate([
            width,
            top,
            card.widthAnchor.constraint(lessThanOrEqualToConstant: Self.maxWidth),
            card.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            card.topAnchor.constraint(greaterThanOrEqualTo: view.safeAreaLayoutGuide.topAnchor, constant: 10),
            card.bottomAnchor.constraint(equalTo: view.keyboardLayoutGuide.topAnchor, constant: -Sizes.gap),
        ])
        setUpPage()
    }

    private func setUpRow() {
        row.backgroundColor = UIColor(scheme.panel)
        row.translatesAutoresizingMaskIntoConstraints = false
        paper.addSubview(row)
        name.font = .hinagiHeading
        name.textColor = UIColor(scheme.onPanel)
        site.font = .hinagiLabel
        site.textColor = UIColor(scheme.onPanelMuted)
        let words = UIStackView(arrangedSubviews: [name, site])
        words.axis = .vertical
        let line = UIStackView(arrangedSubviews: [close, words, open])
        line.alignment = .center
        line.spacing = 6
        row.fill(with: line, insets: UIEdgeInsets(top: 6, left: 8, bottom: 6, right: 8))
        close.wear(scheme.onPanel)
        close.onTap = { [weak self] in self?.leave() }
        open.wear(scheme.accent)
        open.onTap = { [weak self] in self?.keep() }

        progress.backgroundColor = UIColor(scheme.accent)
        row.addSubview(progress)
        NSLayoutConstraint.activate([
            row.leadingAnchor.constraint(equalTo: paper.leadingAnchor),
            row.trailingAnchor.constraint(equalTo: paper.trailingAnchor),
            row.bottomAnchor.constraint(equalTo: paper.bottomAnchor),
        ])
        let drag = UIPanGestureRecognizer(target: self, action: #selector(dragged))
        drag.delegate = self
        row.addGestureRecognizer(drag)
    }

    private func setUpPage() {
        guard let page = peeked.webView else { return }
        peeked.navigationDelegate = self
        page.uiDelegate = self
        // There is no peek inside of a peek.
        page.allowsLinkPreview = false
        page.translatesAutoresizingMaskIntoConstraints = false
        paper.insertSubview(page, belowSubview: row)
        NSLayoutConstraint.activate([
            page.topAnchor.constraint(equalTo: paper.topAnchor),
            page.leadingAnchor.constraint(equalTo: paper.leadingAnchor),
            page.trailingAnchor.constraint(equalTo: paper.trailingAnchor),
            page.bottomAnchor.constraint(equalTo: row.topAnchor),
        ])
        let refresh: @Sendable () -> Void = { [weak self] in ensureMainThread { self?.showState() } }
        observations = [
            page.observe(\.title) { _, _ in refresh() },
            page.observe(\.url) { _, _ in refresh() },
            page.observe(\.isLoading) { _, _ in refresh() },
            page.observe(\.estimatedProgress) { _, _ in refresh() },
        ]
        showState()
        load(url)
    }

    func load(_ url: URL) {
        peeked.url = url
        peeked.loadRequest(URLRequest(url: url))
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        showState()
    }

    private func showState() {
        guard let page = peeked.webView, !isKept else { return }
        // The address of an error is the one that could not be reached.
        let address = page.url.flatMap { $0.displayURL } ?? url
        let host = siteLabel(address.absoluteString)
        let title = page.title ?? ""
        name.text = title.isEmpty ? host : title
        site.text = title.isEmpty ? nil : host
        site.isHidden = title.isEmpty
        progress.isHidden = !page.isLoading
        let width = row.bounds.width * page.estimatedProgress
        let isMirrored = view.effectiveUserInterfaceLayoutDirection == .rightToLeft
        progress.frame = CGRect(x: isMirrored ? row.bounds.width - width : 0, y: 0, width: width, height: 2)
    }

    // MARK: - Coming and going

    private var closed: CGAffineTransform { CGAffineTransform(translationX: 0, y: view.bounds.height) }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        guard !isOpen else { return }
        card.transform = closed
        scrim.alpha = 0
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !isOpen else { return }
        isOpen = true
        settle()
        UIAccessibility.post(notification: .screenChanged, argument: name)
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        guard isBeingDismissed, !isKept else { return }
        observations = []
        Task { [peeked] in await peeked.close() }
    }

    private func settle() {
        UIView.animate(
            withDuration: 0.42, delay: 0, usingSpringWithDamping: 0.88, initialSpringVelocity: 0,
            options: [.allowUserInteraction, .beginFromCurrentState]
        ) {
            self.card.transform = .identity
            self.scrim.alpha = 1
        }
    }

    /// Throws the page away.
    func leave(then completion: @escaping () -> Void = {}) {
        guard !isLeaving else { return }
        isLeaving = true
        view.isUserInteractionEnabled = false
        view.endEditing(true)
        UIView.animate(withDuration: 0.22, delay: 0, options: [.curveEaseIn, .beginFromCurrentState]) {
            self.card.transform = self.closed
            self.scrim.alpha = 0
        } completion: { _ in
            self.dismiss(animated: false, completion: completion)
        }
    }

    /// Turns the page into a tab.
    func keep() {
        guard !isLeaving, let page = peeked.webView, let browser else { return }
        isLeaving = true
        isKept = true
        observations = []
        view.isUserInteractionEnabled = false
        view.endEditing(true)
        // A picture takes the place of the page while the card fades away.
        if let picture = page.snapshotView(afterScreenUpdates: false) {
            picture.frame = page.frame
            paper.insertSubview(picture, belowSubview: row)
        }
        page.removeFromSuperview()
        page.uiDelegate = browser
        page.allowsLinkPreview = true
        peeked.lastTitle = page.title
        tabs.keep(peeked, nextTo: parentTab ?? peeked)
        // The browser hears of pages that are yet to come, but not of the one that is there.
        if !page.isLoading { browser.navigateInTab(tab: peeked, webViewStatus: .finishedNavigation) }
        UIView.animate(withDuration: 0.25) {
            self.card.transform = CGAffineTransform(scaleX: 1.06, y: 1.06)
            self.card.alpha = 0
            self.scrim.alpha = 0
        } completion: { _ in
            self.dismiss(animated: false)
        }
    }

    override func accessibilityPerformEscape() -> Bool {
        leave()
        return true
    }

    /// Down closes the page, up keeps it.
    @objc
    private func dragged(_ gesture: UIPanGestureRecognizer) {
        let way = gesture.translation(in: view).y
        switch gesture.state {
        case .changed:
            // Upwards it only gives way a little.
            card.transform = CGAffineTransform(translationX: 0, y: way > 0 ? way : way / 4)
            scrim.alpha = 1 - max(way, 0) / max(card.bounds.height, 1)
        case .ended where way > Self.pull: leave()
        case .ended where way < -Self.pull: keep()
        case .ended, .cancelled, .failed: settle()
        default: break
        }
    }

    func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard let pan = gestureRecognizer as? UIPanGestureRecognizer else { return true }
        let velocity = pan.velocity(in: view)
        return abs(velocity.y) > abs(velocity.x)
    }
}

// MARK: - The page

extension PeekViewController: WKNavigationDelegate {
    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationAction: WKNavigationAction,
        decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void
    ) {
        guard let url = navigationAction.request.url, let scheme = url.scheme?.lowercased() else {
            return decisionHandler(.cancel)
        }
        switch scheme {
        case "http", "https":
            if navigationAction.targetFrame?.isMainFrame == true {
                webView.customUserAgent = UserAgent.getUserAgent(domain: url.baseDomain ?? "")
            }
            // This is "allow" as well, but a page that is only looked at does not get to open other apps.
            decisionHandler(WKNavigationActionPolicy(rawValue: WKNavigationActionPolicy.allow.rawValue + 2) ?? .allow)
        case "about": decisionHandler(.allow)
        case InternalURL.scheme: decisionHandler(navigationAction.isInternalUnprivileged ? .cancel : .allow)
        case "blob", "data": decisionHandler(navigationAction.targetFrame?.isMainFrame == false ? .allow : .cancel)
        default: decisionHandler(.cancel)
        }
    }

    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationResponse: WKNavigationResponse,
        decisionHandler: @escaping @MainActor (WKNavigationResponsePolicy) -> Void
    ) {
        let response = navigationResponse.response
        let disposition = (response as? HTTPURLResponse)?.value(forHTTPHeaderField: "Content-Disposition") ?? ""
        let isFile = !navigationResponse.canShowMIMEType || disposition.lowercased().hasPrefix("attachment")
        guard isFile, navigationResponse.isForMainFrame, let file = response.url else {
            tabMimeType(response, isForMainFrame: navigationResponse.isForMainFrame)
            return decisionHandler(isFile ? .cancel : .allow)
        }
        // Files are none of its business, the browser knows what to do with them.
        decisionHandler(.cancel)
        let request = URLRequest(url: file)
        if webView.backForwardList.currentItem == nil {
            leave { [weak parentTab] in parentTab?.loadRequest(request) }
        } else {
            keep()
            peeked.loadRequest(request)
        }
    }

    private func tabMimeType(_ response: URLResponse, isForMainFrame: Bool) {
        if isForMainFrame { peeked.mimeType = response.mimeType }
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation?) {
        peeked.url = webView.url
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation?, withError error: Error) {
        let error = error as NSError
        // Cancelled, by somebody or by a decision above.
        guard error.code != NSURLErrorCancelled, error.domain != "WebKitErrorDomain" || error.code != 102 else { return }
        guard let failed = error.userInfo[NSURLErrorFailingURLErrorKey] as? URL, let browser else { return }
        ErrorPageHelper(certStore: browser.profile.certStore).loadPage(error, forUrl: failed, inWebView: webView)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        leave()
    }
}

extension PeekViewController: WKUIDelegate {
    /// Links that ask for a tab of their own are followed right here. Anything else that opens a window needs a browser.
    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        if navigationAction.navigationType == .linkActivated {
            webView.load(navigationAction.request)
            return nil
        }
        guard let browser else { return nil }
        keep()
        return browser.webView(
            webView, createWebViewWith: configuration, for: navigationAction, windowFeatures: windowFeatures
        )
    }

    func webViewDidClose(_ webView: WKWebView) {
        leave()
    }

    /// Who wants to be seen and heard has to become a tab first.
    func webView(
        _ webView: WKWebView,
        requestMediaCapturePermissionFor origin: WKSecurityOrigin,
        initiatedByFrame frame: WKFrameInfo,
        type: WKMediaCaptureType,
        decisionHandler: @escaping @MainActor (WKPermissionDecision) -> Void
    ) {
        decisionHandler(.deny)
    }
}
