// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// A page whose tab was put away because nobody had looked at it for a while.
public struct ArchivedTab: Hashable, Identifiable, Codable, Sendable {
    public private(set) var id: String
    public let url: String
    public let title: String
    /// The Space it opens in again.
    public let spaceId: String
    /// When it was last looked at, in milliseconds since 1970.
    public let seenAt: Int64

    public init(url: String, title: String, spaceId: String, seenAt: Int64, id: String = UUID().uuidString) {
        self.id = id
        self.url = url
        self.title = title
        self.spaceId = spaceId
        self.seenAt = seenAt
    }

    fileprivate func isSamePage(as other: ArchivedTab) -> Bool { url == other.url && spaceId == other.spaceId }
}

/// An open tab, with what decides whether it is put away.
public struct IdleTab: Hashable, Sendable {
    public let id: String
    /// When it was last looked at, in milliseconds since 1970.
    public let seenAt: Int64
    /// Whether it has to stay no matter how long ago that was.
    public let isNeeded: Bool

    public init(_ id: String, seenAt: Int64, isNeeded: Bool = false) {
        self.id = id
        self.seenAt = seenAt
        self.isNeeded = isNeeded
    }
}

extension Layout {
    /// How many pages the archive keeps. The ones seen longest ago make room.
    public static let maxArchived = 300
    /// After how many hours tabs can be put away. With 0 they never are.
    public static let archiveChoices = [0, 12, 24, 7 * 24, 30 * 24]

    /// Those of the open `tabs` that nobody has looked at for too long. Pinned sites stay, and so does a tab as long as
    /// the one it shares the screen with is not forgotten as well.
    public func forgotten(_ tabs: [IdleTab], now: Int64) -> Set<String> {
        guard archiveAfter > 0 else { return [] }
        let limit = now - Int64(archiveAfter) * 3_600_000
        let forgotten = Set(tabs.filter { !$0.isNeeded && $0.seenAt < limit }.map(\.id))
        let open = Set(tabs.map(\.id))
        return forgotten.filter { id in
            guard pin(of: id) == nil else { return false }
            guard let partner = split(of: id)?.partner(of: id), open.contains(partner) else { return true }
            return forgotten.contains(partner)
        }
    }

    /// Adds pages to the archive. One that is there already moves up.
    public func puttingAway(_ tabs: [ArchivedTab]) -> Layout {
        var kept: [ArchivedTab] = []
        let all = (tabs + archive).enumerated().sorted { first, second in
            (second.element.seenAt, first.offset) < (first.element.seenAt, second.offset)
        }
        for (_, tab) in all where !kept.contains(where: tab.isSamePage) {
            kept.append(tab)
            if kept.count == Self.maxArchived { break }
        }
        return withArchive(kept)
    }

    public func takingOut(_ archivedId: String) -> Layout { withArchive(archive.filter { $0.id != archivedId }) }

    /// Forgets the pages looked at since a moment, in milliseconds since 1970, or all of them.
    public func emptyingArchive(since moment: Int64 = .min) -> Layout {
        withArchive(archive.filter { $0.seenAt < moment })
    }
}
