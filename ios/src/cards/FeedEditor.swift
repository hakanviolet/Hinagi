// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit

/// Asks for the address a new live folder is for.
final class FeedEditor: FloatingCard, UITextFieldDelegate {
    private let find: @MainActor (String) async -> Finding
    private let onFound: (_ url: String, FeedIssue) -> Void
    private let scheme: Scheme
    private let address = UITextField()
    private let look = UIButton(configuration: .filled())
    private let note = UILabel()
    private var search: Task<Void, Never>?

    /// - Parameters:
    ///   - find: Looks for a feed at an address.
    ///   - onFound: Called once there is one. Until then the card stays, so that a typo can be corrected.
    init(
        _ scheme: Scheme, find: @escaping @MainActor (String) async -> Finding,
        onFound: @escaping (_ url: String, FeedIssue) -> Void
    ) {
        self.scheme = scheme
        self.find = find
        self.onFound = onFound
        super.init(isDark: scheme.isDark, darkness: 0.18)
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        content.spacing = 8
        content.isLayoutMarginsRelativeArrangement = true
        content.layoutMargins = UIEdgeInsets(top: 12, left: 18, bottom: 16, right: 12)

        address.attributedPlaceholder = NSAttributedString(
            string: Words.feedAddress.text, attributes: [.foregroundColor: UIColor(scheme.onPanelMuted)]
        )
        address.delegate = self
        address.font = .hinagiTitle
        address.adjustsFontForContentSizeCategory = true
        address.adjustsFontSizeToFitWidth = true
        address.minimumFontSize = 13
        address.keyboardType = .URL
        address.textContentType = .URL
        address.autocapitalizationType = .none
        address.autocorrectionType = .no
        address.returnKeyType = .go
        address.textColor = UIColor(scheme.onPanel)
        address.tintColor = UIColor(scheme.accent)
        address.accessibilityLabel = Words.feedAddress.text
        address.addAction(UIAction { [weak self] _ in self?.changed() }, for: .editingChanged)

        look.configuration?.title = Words.feedLook.text
        look.configuration?.titleTextAttributesTransformer = UIConfigurationTextAttributesTransformer { attributes in
            var attributes = attributes
            attributes.font = UIFont.hinagiHeading
            return attributes
        }
        look.configuration?.baseBackgroundColor = UIColor(scheme.accent)
        look.configuration?.baseForegroundColor = UIColor(scheme.onAccent)
        look.configuration?.contentInsets = NSDirectionalEdgeInsets(top: 10, leading: 16, bottom: 10, trailing: 16)
        look.configuration?.background.cornerRadius = Sizes.controlCorner
        look.setContentHuggingPriority(.required, for: .horizontal)
        look.setContentCompressionResistancePriority(.required, for: .horizontal)
        look.addAction(UIAction { [weak self] _ in self?.start() }, for: .touchUpInside)

        note.font = .hinagiLabel
        note.adjustsFontForContentSizeCategory = true
        note.numberOfLines = 0
        note.textColor = UIColor(scheme.onPanelMuted)
        note.text = Words.feedAddressNote.text

        let row = UIStackView(arrangedSubviews: [address, look])
        row.alignment = .center
        row.spacing = 10
        row.heightAnchor.constraint(greaterThanOrEqualToConstant: Sizes.control).isActive = true
        content.addArrangedSubview(row)
        content.addArrangedSubview(note)
        wear(scheme)
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        address.becomeFirstResponder()
    }

    override func leave() {
        search?.cancel()
        super.leave()
    }

    // MARK: - Looking

    private func start() {
        guard let text = address.text, !text.allSatisfy(\.isWhitespace), search == nil else { return }
        say(.feedLooking)
        search = Task { [weak self, find] in
            let finding = await find(text)
            guard !Task.isCancelled, let self else { return }
            search = nil
            switch finding {
            case .found(let url, let issue):
                onFound(url, issue)
                leave()
            case .nothing: say(.feedNone)
            case .unreachable: say(.feedNoConnection)
            }
        }
    }

    /// What is being looked for is no longer what was meant.
    private func changed() {
        search?.cancel()
        search = nil
        note.text = Words.feedAddressNote.text
    }

    private func say(_ word: Words) {
        note.text = word.text
        UIAccessibility.post(notification: .announcement, argument: word.text)
    }

    // MARK: - UITextFieldDelegate

    func textFieldShouldReturn(_ textField: UITextField) -> Bool {
        start()
        return false
    }
}
