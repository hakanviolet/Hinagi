// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

/// What the sidebar has to know about a tab.
public struct OpenTab: Hashable, Sendable {
    public let id: String
    public let title: String
    public let url: String
    /// Whether looking at it means loading the page.
    public let isAsleep: Bool

    public init(id: String, title: String, url: String, isAsleep: Bool = false) {
        self.id = id
        self.title = title
        self.url = url
        self.isAsleep = isAsleep
    }
}

/// What can be done with an entry about having two pages on screen.
public enum SplitChoice: Hashable, Sendable {
    case open
    case close
}

/// A line in the sidebar: an open tab, a pinned site, or both at once.
public struct Entry: Hashable, Sendable {
    /// The tab behind it, nil for a pinned site that is not open.
    public let tabId: String?
    public let pinId: String?
    public let title: String
    public let url: String
    /// The address whose icon it shows. A pinned site keeps its own, wherever it was navigated to.
    public let iconUrl: String
    /// Whether it shows up in every Space.
    public let isEssential: Bool
    public let isSelected: Bool
    /// Whether opening it means loading the page.
    public let isAsleep: Bool
    /// Whether a pinned site was navigated away from the address it is pinned at.
    public let isAway: Bool
    /// Nil if there is nothing to choose, as for the page that is alone on screen.
    public let split: SplitChoice?

    /// Whether it is on screen next to the selected tab.
    public var isBeside: Bool { split == .close && !isSelected }

    /// Tells entries apart, also when a pinned site is opened or closed.
    public var key: String { pinId ?? tabId ?? "" }

    fileprivate init(_ tab: OpenTab, selectedId: String?, split: SplitChoice?) {
        tabId = tab.id
        pinId = nil
        title = tab.title.isEmpty ? siteLabel(tab.url) : tab.title
        url = tab.url
        iconUrl = tab.url
        isEssential = false
        isSelected = tab.id == selectedId
        isAsleep = tab.isAsleep
        isAway = false
        self.split = split
    }

    fileprivate init(_ pin: Pin, tab: OpenTab?, selectedId: String?, split: SplitChoice?) {
        let title = tab?.title ?? pin.title
        tabId = tab?.id
        pinId = pin.id
        self.title = title.isEmpty ? siteLabel(tab?.url ?? pin.url) : title
        url = tab?.url ?? pin.url
        iconUrl = pin.url
        isEssential = pin.isEssential
        isSelected = tab != nil && tab?.id == selectedId
        isAsleep = tab?.isAsleep ?? true
        isAway = tab.map { !isSamePage($0.url, pin.url) } ?? false
        self.split = split
    }
}

/// Where an entry that was picked up can be let go.
public enum Slot: Hashable, Sendable {
    case beside(Entry, below: Bool)
    /// After the last pinned site, also when there is none yet.
    case pinned
    /// Before the first tab, also when there is none.
    case tabs
}

/// What the sidebar lists for a Space, from top to bottom.
public struct SpaceEntries: Hashable, Sendable {
    public enum Section: Int, CaseIterable, Sendable {
        /// The name of the Space.
        case name
        case pinned
        /// The line between what stays and what does not, and the button for a new tab.
        case middle
        case tabs
    }

    public let space: Space
    public let pinned: [Entry]
    public let tabs: [Entry]

    public init(space: Space, pinned: [Entry] = [], tabs: [Entry]) {
        self.space = space
        self.pinned = pinned
        self.tabs = tabs
    }

    public func count(in section: Section) -> Int {
        switch section {
        case .name: 1
        case .pinned: pinned.count
        case .middle: 2
        case .tabs: tabs.count
        }
    }

    public func entry(in section: Section, at row: Int) -> Entry? {
        let entries = section == .pinned ? pinned : section == .tabs ? tabs : []
        return entries.indices.contains(row) ? entries[row] : nil
    }

    /// The slot that `entry` lands in when it becomes the given row of a section. Rows are counted without it.
    public func slot(for entry: Entry, in section: Section, at row: Int) -> Slot {
        switch section {
        case .name: slot(for: entry, among: pinned, at: 0, otherwise: .pinned)
        case .pinned: slot(for: entry, among: pinned, at: row, otherwise: .pinned)
        // Only what is let go below the button for a new tab becomes one.
        case .middle where row < 2: slot(for: entry, among: pinned, at: pinned.count, otherwise: .pinned)
        case .middle: slot(for: entry, among: tabs, at: 0, otherwise: .tabs)
        case .tabs: slot(for: entry, among: tabs, at: row, otherwise: .tabs)
        }
    }

    private func slot(for entry: Entry, among entries: [Entry], at row: Int, otherwise empty: Slot) -> Slot {
        let others = entries.filter { $0.key != entry.key }
        if others.indices.contains(row) { return .beside(others[row], below: false) }
        return others.last.map { .beside($0, below: true) } ?? empty
    }
}

/// Everything the sidebar lists.
public struct SidebarModel: Hashable, Sendable {
    public let spaces: [SpaceEntries]
    public let activeIndex: Int
    public let essentials: [Entry]
    public let privateTabs: [Entry]
    public let isPrivate: Bool

    public var active: SpaceEntries { spaces[activeIndex] }

    /// - Parameters:
    ///   - tabs: Those that show a page, from old to new.
    ///   - selectedId: The tab on screen, or nil if there is no page on it.
    public init(layout: Layout, tabs: [OpenTab], privateTabs: [OpenTab], selectedId: String?, isPrivate: Bool) {
        let open = Dictionary(tabs.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let pinnedIds = Set(layout.pins.compactMap(\.tabId))
        let onScreen = (isPrivate ? privateTabs : tabs).map(\.id)
        let split = layout.split(of: selectedId).flatMap { split in
            onScreen.contains(split.first) && onScreen.contains(split.second) ? split : nil
        }
        func choice(_ tabId: String?) -> SplitChoice? {
            guard let selectedId else { return nil }
            if let tabId, split?.contains(tabId) == true { return .close }
            return tabId == selectedId ? nil : .open
        }
        func entry(_ tab: OpenTab) -> Entry { Entry(tab, selectedId: selectedId, split: choice(tab.id)) }
        func entry(_ pin: Pin) -> Entry {
            let tab = pin.tabId.flatMap { open[$0] }
            return Entry(pin, tab: tab, selectedId: selectedId, split: choice(tab?.id))
        }

        spaces = layout.spaces.map { space in
            SpaceEntries(
                space: space,
                pinned: layout.pins(in: space.id).map { entry($0) },
                // The tab opened last is on top, right below the button that opened it.
                tabs: tabs.reversed()
                    .filter { !pinnedIds.contains($0.id) && layout.homes[$0.id] == space.id }
                    .map { entry($0) }
            )
        }
        activeIndex = layout.activeIndex
        essentials = layout.essentials.map { entry($0) }
        self.privateTabs = privateTabs.reversed().map { entry($0) }
        self.isPrivate = isPrivate
    }
}
