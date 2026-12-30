// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import SiteImageView
import UIKit

/// What plays in another tab, with the buttons for it. A tap goes to the tab.
final class MediaCard: UIView {
    private let sidebar: SidebarController
    private let head = UIControl()
    private let icon = FaviconImageView(frame: .zero)
    private let title = UILabel()
    private let detail = UILabel()
    private let stop = IconButton(.icon(StandardImageIdentifiers.Large.cross, size: 18), label: Words.mediaStop.text)
    private let previous = IconButton(.symbol("backward.end.fill", size: 15), label: Words.mediaPrevious.text)
    private let play = IconButton(nil, label: "")
    private let next = IconButton(.symbol("forward.end.fill", size: 15), label: Words.mediaNext.text)
    private let mute = IconButton(nil, label: "")
    private var media: Media?
    private var iconUrl: String?

    init(sidebar: SidebarController) {
        self.sidebar = sidebar
        super.init(frame: .zero)
        layer.cornerRadius = Sizes.controlCorner
        layer.cornerCurve = .continuous
        accessibilityIdentifier = "Hinagi.media"

        title.font = .hinagiHeading
        detail.font = .hinagiLabel
        [title, detail].forEach { $0.adjustsFontForContentSizeCategory = true }
        icon.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            icon.widthAnchor.constraint(equalToConstant: 20),
            icon.heightAnchor.constraint(equalToConstant: 20),
        ])
        let words = UIStackView(arrangedSubviews: [title, detail])
        words.axis = .vertical
        words.spacing = 1
        let about = UIStackView(arrangedSubviews: [icon, words])
        about.alignment = .center
        about.spacing = 10
        about.isUserInteractionEnabled = false
        head.fill(with: about, insets: UIEdgeInsets(top: 9, left: 14, bottom: 3, right: 4))
        head.addAction(UIAction { [weak self] _ in self?.act { $0.open($1) } }, for: .touchUpInside)
        head.isAccessibilityElement = true
        head.accessibilityTraits = .button
        let top = UIStackView(arrangedSubviews: [head, stop])
        top.alignment = .center

        let buttons = UIStackView(arrangedSubviews: [previous, play, next])
        let bottom = UIView()
        buttons.translatesAutoresizingMaskIntoConstraints = false
        bottom.addSubview(buttons)
        bottom.addSubview(mute)
        NSLayoutConstraint.activate([
            bottom.heightAnchor.constraint(equalToConstant: Sizes.control),
            buttons.centerXAnchor.constraint(equalTo: bottom.centerXAnchor),
            buttons.centerYAnchor.constraint(equalTo: bottom.centerYAnchor),
            mute.trailingAnchor.constraint(equalTo: bottom.trailingAnchor),
            mute.centerYAnchor.constraint(equalTo: bottom.centerYAnchor),
        ])
        let all = UIStackView(arrangedSubviews: [top, bottom])
        all.axis = .vertical
        fill(with: all, insets: UIEdgeInsets(top: 0, left: 2, bottom: 2, right: 2))

        stop.onTap = { [weak self] in self?.act { $0.stopPlaying($1) } }
        previous.onTap = { [weak self] in self?.act { $0.skip(in: $1, forward: false) } }
        play.onTap = { [weak self] in self?.act { $0.togglePlaying($1) } }
        next.onTap = { [weak self] in self?.act { $0.skip(in: $1, forward: true) } }
        mute.onTap = { [weak self] in self?.act { $0.toggleMute($1) } }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    private func act(_ action: (SidebarController, Entry) -> Void) {
        if let entry = media?.entry { action(sidebar, entry) }
    }

    /// What it shows stays until there is something else, so that it can fade away.
    func show(_ media: Media?) {
        guard let media, media != self.media else { return }
        self.media = media
        if iconUrl != media.entry.iconUrl {
            iconUrl = media.entry.iconUrl
            icon.setFavicon(FaviconImageViewModel(siteURLString: media.entry.iconUrl, faviconCornerRadius: 5))
        }
        title.text = media.title
        detail.text = media.detail
        head.accessibilityLabel = "\(media.title), \(media.detail)"
        previous.isHidden = !media.hasPrevious
        next.isHidden = !media.hasNext
        let isPlaying = media.entry.isPlaying
        play.show(
            .symbol(isPlaying ? "pause.fill" : "play.fill", size: 20), label: (isPlaying ? Words.mediaPause : .mediaPlay).text
        )
        mute.show(.speaker(of: media.entry, size: 15), label: media.entry.muteWord.text)
    }

    func wear(_ scheme: Scheme) {
        backgroundColor = UIColor(scheme.pebble)
        title.textColor = UIColor(scheme.ink)
        detail.textColor = UIColor(scheme.inkMuted)
        [previous, play, next].forEach { $0.wear(scheme.ink) }
        [stop, mute].forEach { $0.wear(scheme.inkMuted) }
    }
}

extension Entry {
    /// What a touch on its speaker does.
    var muteWord: Words { isMuted ? .unmute : .mute }
}

extension UIImage {
    static func symbol(_ name: String, size: CGFloat) -> UIImage? {
        UIImage(systemName: name, withConfiguration: UIImage.SymbolConfiguration(pointSize: size, weight: .medium))
    }

    /// Shows whether a tab can be heard.
    static func speaker(of entry: Entry, size: CGFloat) -> UIImage? {
        .symbol(entry.isMuted ? "speaker.slash" : "speaker.wave.2", size: size)
    }
}
