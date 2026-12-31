// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// What there is to hear in a tab, now or once it is not paused anymore.
public struct Sound: Hashable, Sendable {
    public let isPlaying: Bool
    /// Whether it was muted from the sidebar.
    public let isMuted: Bool
    /// As the page calls it. Empty if it does not say.
    public let title: String
    public let artist: String
    public let hasPrevious: Bool
    public let hasNext: Bool
    /// When it was heard last.
    public let lastPlayed: Date

    public init(
        isPlaying: Bool, isMuted: Bool = false, title: String = "", artist: String = "",
        hasPrevious: Bool = false, hasNext: Bool = false, lastPlayed: Date = .distantPast
    ) {
        self.isPlaying = isPlaying
        self.isMuted = isMuted
        self.title = title
        self.artist = artist
        self.hasPrevious = hasPrevious
        self.hasNext = hasNext
        self.lastPlayed = lastPlayed
    }
}

/// What the sidebar has to know about a tab.
public struct OpenTab: Hashable, Sendable {
    public let id: String
    public let title: String
    public let url: String
    /// Whether looking at it means loading the page.
    public let isAsleep: Bool
    public let sound: Sound?

    public init(id: String, title: String, url: String, isAsleep: Bool = false, sound: Sound? = nil) {
        self.id = id
        self.title = title
        self.url = url
        self.isAsleep = isAsleep
        self.sound = sound
    }

    fileprivate var label: String { title.isEmpty ? siteLabel(url) : title }
}

/// What can be done with an entry about having two pages on screen.
public enum SplitChoice: Hashable, Sendable {
    case open
    case close
}

/// What an entry has to know about the other page of a split view.
public struct Partner: Hashable, Sendable {
    /// The key of its entry, wherever that is.
    public let key: String
    public let title: String
    public let iconUrl: String
    /// Whether it is the page at the top, or at the start of a window that is wider than it is high.
    public let isFirst: Bool
    public let isSelected: Bool
}

/// An open tab, a pinned site, or both at once.
public struct Entry: Hashable, Sendable {
    /// The tab behind it, nil for a pinned site that is not open.
    public private(set) var tabId: String?
    public private(set) var pinId: String?
    public let title: String
    public let url: String
    /// The address whose icon it shows. A pinned site keeps its own, wherever it was navigated to.
    public let iconUrl: String
    /// Whether it shows up in every Space.
    public let isEssential: Bool
    public let isSelected: Bool
    /// Whether opening it means loading the page.
    public let isAsleep: Bool
    public let isPlaying: Bool
    public let isMuted: Bool
    /// Whether a pinned site was navigated away from the address it is pinned at.
    public let isAway: Bool
    /// Nil if there is nothing to choose, as for the page that is alone on screen.
    public let split: SplitChoice?
    /// The folder a pinned site is in, if any.
    public let folderId: String?
    /// The page it shares the screen with whenever one of them is opened.
    public let partner: Partner?
    /// Whether its site always opens in the Space it is in. Nil where that is no choice.
    public let isSiteAtHome: Bool?

    /// Whether there is something to mute, or to hear again.
    public var hasSound: Bool { isPlaying || isMuted }

    /// Whether it is on screen next to the selected tab.
    public var isBeside: Bool { partner?.isSelected == true }

    public var isOnScreen: Bool { isSelected || isBeside }

    /// Tells entries apart, also when a pinned site is opened or closed.
    public var key: String { pinId ?? tabId ?? "" }

    /// The same entry once it has become a pinned site or an ordinary tab.
    public func moved(tabId: String?, pinId: String?) -> Entry {
        var copy = self
        (copy.tabId, copy.pinId) = (tabId, pinId)
        return copy
    }

    fileprivate init(
        _ tab: OpenTab, selectedId: String?, split: SplitChoice?, partner: Partner?, isSiteAtHome: Bool?
    ) {
        tabId = tab.id
        pinId = nil
        title = tab.label
        url = tab.url
        iconUrl = tab.url
        isEssential = false
        isSelected = tab.id == selectedId
        isAsleep = tab.isAsleep
        isPlaying = tab.sound?.isPlaying == true
        isMuted = tab.sound?.isMuted == true
        isAway = false
        self.split = split
        folderId = nil
        self.partner = partner
        self.isSiteAtHome = isSiteAtHome
    }

    fileprivate init(
        _ pin: Pin, tab: OpenTab?, selectedId: String?, split: SplitChoice?, partner: Partner?, isSiteAtHome: Bool?
    ) {
        tabId = tab?.id
        pinId = pin.id
        title = pin.name ?? tab?.label ?? (pin.title.isEmpty ? siteLabel(pin.url) : pin.title)
        url = tab?.url ?? pin.url
        iconUrl = pin.url
        isEssential = pin.isEssential
        isSelected = tab != nil && tab?.id == selectedId
        isAsleep = tab?.isAsleep ?? true
        isPlaying = tab?.sound?.isPlaying == true
        isMuted = tab?.sound?.isMuted == true
        isAway = tab.map { !isSamePage($0.url, pin.url) } ?? false
        self.split = split
        folderId = pin.folderId
        self.partner = partner
        self.isSiteAtHome = isSiteAtHome
    }
}

/// What stands together in a list: one entry, or two that share the screen.
public struct Line: Hashable, Sendable {
    /// From top to bottom, the way the pages are.
    public let entries: [Entry]
    /// The one of them that comes first in the list. It decides where both of them are.
    public let anchor: Entry

    public var isPair: Bool { entries.count > 1 }

    public var key: String { anchor.key }

    public init(_ entry: Entry) {
        entries = [entry]
        anchor = entry
    }

    private init(_ entry: Entry, with partner: Entry, isFirst: Bool) {
        entries = isFirst ? [entry, partner] : [partner, entry]
        anchor = entry
    }

    /// Brings those together that share the screen, as far as both are in this list.
    static func of(_ entries: [Entry]) -> [Line] {
        let byKey = Dictionary(entries.map { ($0.key, $0) }, uniquingKeysWith: { first, _ in first })
        var done: Set<String> = []
        return entries.compactMap { entry in
            if done.contains(entry.key) { return nil }
            guard let partner = entry.partner, let other = byKey[partner.key] else { return Line(entry) }
            done.insert(partner.key)
            return Line(entry, with: other, isFirst: !partner.isFirst)
        }
    }
}

/// A story in a live folder.
public struct StoryEntry: Hashable, Sendable {
    public let story: Story
    public let isOpened: Bool
    public let folderId: String

    /// Tells it apart from everything else in the sidebar.
    public var key: String { "\(folderId):\(story.id)" }
}

/// A folder and the sites in it.
public struct FolderEntries: Hashable, Sendable {
    public let folder: PinFolder
    /// How many sites are in it, whether they show or not. In a live folder, how many stories were not opened yet.
    public let count: Int
    /// What it shows. A closed folder only keeps the pages on screen in view.
    public let lines: [Line]
    /// What a live folder shows instead.
    public let stories: [StoryEntry]

    public var isLive: Bool { folder.feed != nil }

    init(_ folder: PinFolder, _ entries: [Entry]) {
        self.folder = folder
        count = entries.count
        lines = Line.of(folder.isOpen ? entries : entries.filter(\.isOnScreen))
        stories = []
    }

    init(_ folder: PinFolder, _ feed: Feed, on shelf: FeedShelf?) {
        self.folder = folder
        let all = (shelf?.visible(for: feed) ?? []).map { story in
            StoryEntry(story: story, isOpened: shelf?.opened.contains(story.id) == true, folderId: folder.id)
        }
        count = all.filter { !$0.isOpened }.count
        lines = []
        stories = folder.isOpen ? all : []
    }
}

/// Where a line that was picked up can be let go.
public enum Slot: Hashable, Sendable {
    case beside(Entry, below: Bool)
    /// In a folder, as the first site there or as the last.
    case inside(folderId: String, first: Bool)
    /// After the last pinned site that is in no folder, also when there is none yet.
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

    /// A row of the pinned section.
    public enum Row: Hashable, Sendable {
        case folder(FolderEntries)
        /// A line in the folder above it, or in none.
        case line(Line, folderId: String?)
        case story(StoryEntry)
        /// Stands in an open live folder that has nothing to show.
        case nothingNew(folderId: String)

        /// Tells rows apart, also those of a Space and its folders.
        public var key: String {
            switch self {
            case .folder(let entries): entries.folder.id
            case .line(let line, _): line.key
            case .story(let entry): entry.key
            case .nothingNew(let folderId): "\(folderId):"
            }
        }

        fileprivate var line: Line? {
            if case .line(let line, _) = self { line } else { nil }
        }
    }

    public let space: Space
    public let folders: [FolderEntries]
    /// What is pinned and in no folder.
    public let pinned: [Line]
    public let tabs: [Line]
    /// The folders with what they show, and then everything else that is pinned.
    public let rows: [Row]

    public init(space: Space, folders: [FolderEntries] = [], pinned: [Entry] = [], tabs: [Entry]) {
        self.space = space
        self.folders = folders
        self.pinned = Line.of(pinned)
        self.tabs = Line.of(tabs)
        rows = folders.flatMap { entries -> [Row] in
            let isEmpty = entries.isLive && entries.folder.isOpen && entries.stories.isEmpty
            return [.folder(entries)]
                + entries.lines.map { .line($0, folderId: entries.folder.id) }
                + entries.stories.map { .story($0) }
                + (isEmpty ? [.nothingNew(folderId: entries.folder.id)] : [])
        } + self.pinned.map { .line($0, folderId: nil) }
    }

    /// Everything that can be picked up, apart from folders.
    public var lines: [Line] { rows.compactMap(\.line) + tabs }

    /// The slot that `line` lands in when it becomes the given row of a section. Rows are counted without it.
    public func slot(for line: Line, in section: Section, at row: Int) -> Slot {
        switch section {
        case .name: slot(for: line, amongRowsAt: 0)
        case .pinned: slot(for: line, amongRowsAt: row)
        // Only what is let go below the button for a new tab becomes one.
        case .middle where row < 2: slot(for: line, among: pinned, at: pinned.count, otherwise: .pinned)
        case .middle: slot(for: line, among: tabs, at: 0, otherwise: .tabs)
        case .tabs: slot(for: line, among: tabs, at: row, otherwise: .tabs)
        }
    }

    private func slot(for line: Line, among lines: [Line], at row: Int, otherwise empty: Slot) -> Slot {
        let others = lines.filter { $0.key != line.key }
        if others.indices.contains(row) { return .beside(others[row].anchor, below: false) }
        return others.last.map { .beside($0.anchor, below: true) } ?? empty
    }

    private func slot(for line: Line, amongRowsAt row: Int) -> Slot {
        let others = rows.filter { $0.key != line.key }
        let row = min(max(row, 0), others.count)
        switch row > 0 ? others[row - 1] : nil {
        case .folder(let entries) where entries.folder.isOpen && !entries.isLive:
            return .inside(folderId: entries.folder.id, first: true)
        // Below the last site of a folder is still inside of it.
        case .line(let above, _?):
            return .beside(above.anchor, below: true)
        case .line(let above, nil) where row == others.count:
            return .beside(above.anchor, below: true)
        case .line, .folder, .story, .nothingNew, nil:
            // No site can be between folders or in a live one, so it goes to the first place below all of them.
            let below = others[row...].lazy.compactMap { row in
                if case .line(let line, nil) = row { line } else { nil }
            }.first
            return below.map { .beside($0.anchor, below: false) } ?? .pinned
        }
    }

    /// The folder that a folder lands next to when it becomes the given row of a section. Rows are counted without it.
    /// Nil if it is the only one.
    public func place(forFolder folderId: String, in section: Section, at row: Int) -> (targetId: String, below: Bool)? {
        let others = rows.filter { $0.key != folderId }
        let row = switch section {
        case .name: 0
        case .pinned: min(max(row, 0), others.count)
        case .middle, .tabs: others.count
        }
        func folder(_ row: Row) -> String? {
            if case .folder(let entries) = row { entries.folder.id } else { nil }
        }
        if let next = others[row...].lazy.compactMap(folder).first { return (next, false) }
        return others.compactMap(folder).last.map { ($0, true) }
    }
}

/// What plays in a tab that is not on screen, or was playing there until it was paused.
public struct Media: Hashable, Sendable {
    public let entry: Entry
    public let title: String
    /// Who made it, or else the site it is on.
    public let detail: String
    public let hasPrevious: Bool
    public let hasNext: Bool

    fileprivate init?(_ entry: Entry, in tab: OpenTab) {
        guard let sound = tab.sound else { return nil }
        self.entry = entry
        title = sound.title.isEmpty ? tab.label : sound.title
        detail = sound.artist.isEmpty ? siteLabel(tab.url) : sound.artist
        hasPrevious = sound.hasPrevious
        hasNext = sound.hasNext
    }
}

/// Everything the sidebar lists.
public struct SidebarModel: Hashable, Sendable {
    public let spaces: [SpaceEntries]
    public let activeIndex: Int
    public let essentials: [Entry]
    public let privateTabs: [Entry]
    public let isPrivate: Bool
    public let media: Media?

    public var active: SpaceEntries { spaces[activeIndex] }

    /// - Parameters:
    ///   - tabs: Those that show a page, from old to new.
    ///   - selectedId: The tab on screen, or nil if there is no page on it.
    ///   - shelves: What live folders got from their feeds, by the id of the folder.
    public init(
        layout: Layout, tabs: [OpenTab], privateTabs: [OpenTab], selectedId: String?, isPrivate: Bool,
        shelves: [String: FeedShelf] = [:]
    ) {
        let open = Dictionary(tabs.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let hidden = Dictionary(privateTabs.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        let pinnedIds = Set(layout.pins.compactMap(\.tabId))
        func partner(of tabId: String?) -> Partner? {
            guard let tabId, let split = layout.split(of: tabId),
                  let tab = (hidden[tabId] == nil ? open : hidden)[split.partner(of: tabId)]
            else { return nil }
            let pin = layout.pin(of: tab.id)
            return Partner(
                key: pin?.id ?? tab.id,
                title: pin?.name ?? tab.label,
                iconUrl: pin?.url ?? tab.url,
                isFirst: tab.id == split.first,
                isSelected: tab.id == selectedId
            )
        }
        func choice(_ tabId: String?, _ partner: Partner?) -> SplitChoice? {
            if partner != nil { return .close }
            return selectedId == nil || tabId == selectedId ? nil : .open
        }
        // With a single Space there is nothing to choose from.
        func isSiteAtHome(_ url: String, _ spaceId: String?) -> Bool? {
            guard let spaceId, layout.spaces.count > 1, siteOf(url) != nil else { return nil }
            return layout.space(for: url)?.id == spaceId
        }
        func entry(_ tab: OpenTab) -> Entry {
            let partner = partner(of: tab.id)
            return Entry(
                tab, selectedId: selectedId, split: choice(tab.id, partner), partner: partner,
                isSiteAtHome: isSiteAtHome(tab.url, layout.homes[tab.id])
            )
        }
        func entry(_ pin: Pin) -> Entry {
            let tab = pin.tabId.flatMap { open[$0] }
            let partner = partner(of: tab?.id)
            return Entry(
                pin, tab: tab, selectedId: selectedId, split: choice(tab?.id, partner), partner: partner,
                isSiteAtHome: isSiteAtHome(tab?.url ?? pin.url, pin.spaceId)
            )
        }

        spaces = layout.spaces.map { space in
            SpaceEntries(
                space: space,
                folders: layout.folders(in: space.id).map { folder in
                    if let feed = folder.feed { return FolderEntries(folder, feed, on: shelves[folder.id]) }
                    return FolderEntries(folder, layout.pins(inside: folder).map { entry($0) })
                },
                pinned: layout.loosePins(in: space.id).map { entry($0) },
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

        // Tabs of the other kind of browsing stay out of this one.
        let audible = (isPrivate ? privateTabs : tabs).filter { tab in
            tab.sound != nil && !tab.isAsleep && tab.id != selectedId && partner(of: tab.id)?.isSelected != true
        }
        // Pausing the one shown must not bring up another.
        let last = audible.max { first, second in
            guard let first = first.sound, let second = second.sound else { return false }
            return first.isPlaying == second.isPlaying ? first.lastPlayed < second.lastPlayed : second.isPlaying
        }
        media = last.flatMap { tab in
            let pin = isPrivate ? nil : layout.pins.first { $0.tabId == tab.id }
            return Media(pin.map { entry($0) } ?? entry(tab), in: tab)
        }
    }
}
