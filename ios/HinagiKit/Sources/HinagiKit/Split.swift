// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

/// Two tabs that are on screen together.
public struct Split: Hashable, Codable, Sendable {
    /// How little of the room a page can be given.
    public static let smallestShare = 0.25
    /// Close enough to the middle to mean it.
    private static let snap = 0.04

    /// The tab at the top, or at the start of a window that is wider than it is high.
    public let first: String
    public let second: String
    /// How much of the room goes to `first`, from 0 to 1.
    public let share: Double

    public init(_ first: String, _ second: String, share: Double = 0.5) {
        self.first = first
        self.second = second
        let share = min(max(share, Self.smallestShare), 1 - Self.smallestShare)
        self.share = abs(share - 0.5) < Self.snap ? 0.5 : share
    }

    public func contains(_ tabId: String) -> Bool { tabId == first || tabId == second }

    public func partner(of tabId: String) -> String { tabId == first ? second : first }
}

/// Which tabs belong together. A tab has one partner at most. Pairs mean nothing anymore when one of their tabs is gone.
extension Layout {
    public func split(of tabId: String?) -> Split? { tabId.flatMap { id in splits.first { $0.contains(id) } } }

    /// Shows `second` next to `first`. Both leave the partners they had.
    public func joining(_ first: String, _ second: String) -> Layout {
        guard first != second else { return self }
        return withSplits(splits.filter { !$0.contains(first) && !$0.contains(second) } + [Split(first, second)])
    }

    public func endingSplit(of tabId: String) -> Layout { withSplits(splits.filter { !$0.contains(tabId) }) }

    public func swappingSplit(of tabId: String) -> Layout {
        withSplits(splits.map { $0.contains(tabId) ? Split($0.second, $0.first, share: 1 - $0.share) : $0 })
    }

    public func resizingSplit(of tabId: String, to share: Double) -> Layout {
        withSplits(splits.map { $0.contains(tabId) ? Split($0.first, $0.second, share: share) : $0 })
    }
}
