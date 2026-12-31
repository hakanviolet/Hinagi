// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// A set of tabs with a look of its own.
public struct Space: Hashable, Identifiable, Sendable {
    public fileprivate(set) var id: String
    public var name: String
    /// Either the raw value of a `Symbol` or a single emoji.
    public var symbol: String
    public var field: ColorField
    /// Whether sites opened here get their own cookies, separate from every other Space.
    public var ownLogins: Bool

    public init(
        _ name: String,
        symbol: String,
        field: ColorField = ColorField(),
        ownLogins: Bool = false,
        id: String = UUID().uuidString
    ) {
        self.id = id
        self.name = name
        self.symbol = symbol
        self.field = field
        self.ownLogins = ownLogins
    }

    /// The name of the store for cookies and site data, nil for the shared one.
    public var jar: UUID? { ownLogins ? UUID(uuidString: id) : nil }
}

/// Holds some of the sites that are pinned in a Space. Folders stand above the sites that are in none.
public struct PinFolder: Hashable, Identifiable, Sendable {
    public fileprivate(set) var id: String
    public var name: String
    public fileprivate(set) var spaceId: String
    public var isOpen: Bool
    /// What fills the folder by itself. No site can be put into such a live folder.
    public var feed: Feed?

    public init(
        _ name: String, spaceId: String, isOpen: Bool = true, feed: Feed? = nil, id: String = UUID().uuidString
    ) {
        self.id = id
        self.name = name
        self.spaceId = spaceId
        self.isOpen = isOpen
        self.feed = feed
    }
}

/// Where a live folder gets what is in it.
public struct Feed: Hashable, Sendable {
    /// An RSS or Atom feed.
    public var url: String
    /// How many of the newest stories the folder is for.
    public var count: Int
    /// Whether a story stays in the folder once it was opened.
    public var keepsOpened: Bool

    public init(_ url: String, count: Int = 5, keepsOpened: Bool = false) {
        self.url = url
        self.count = count
        self.keepsOpened = keepsOpened
    }
}

/// A site that keeps its place in the sidebar whether it is open or not.
public struct Pin: Hashable, Identifiable, Codable, Sendable {
    public private(set) var id: String
    public var url: String
    public var title: String
    /// The Space it is pinned in, or nil for an Essential, which shows up in all of them.
    public var spaceId: String?
    /// The tab it was last opened in. That tab may be long gone.
    public var tabId: String?
    /// What it was called by hand. Without that it goes by the title of its page.
    public var name: String?
    /// The folder it is in, if any.
    public fileprivate(set) var folderId: String?

    public init(
        url: String,
        title: String,
        spaceId: String? = nil,
        tabId: String? = nil,
        name: String? = nil,
        folderId: String? = nil,
        id: String = UUID().uuidString
    ) {
        self.id = id
        self.url = url
        self.title = title
        self.spaceId = spaceId
        self.tabId = tabId
        self.name = name
        self.folderId = folderId
    }

    public var isEssential: Bool { spaceId == nil }

    fileprivate func isInside(_ folder: PinFolder) -> Bool { folderId == folder.id && spaceId == folder.spaceId }
}

/// Where a tab that is about to be opened belongs.
public enum Destination: Hashable, Sendable {
    case space(String)
    /// Behind a pinned site that is not open.
    case pin(String)
}

/// Which tab belongs where. Holds ids only; the tabs themselves live in the tab manager.
public struct Layout: Hashable, Sendable {
    public private(set) var spaces: [Space]
    public private(set) var activeId: String
    public private(set) var pins: [Pin]
    /// Tab id to Space id.
    public private(set) var homes: [String: String]
    /// Space id to the tab last looked at there.
    public private(set) var recent: [String: String]
    public private(set) var splits: [Split]
    public private(set) var folders: [PinFolder]
    /// Host to the id of the Space it always opens in. A host stands for everything below it as well.
    public private(set) var sites: [String: String]

    public init(
        spaces: [Space],
        activeId: String,
        pins: [Pin] = [],
        homes: [String: String] = [:],
        recent: [String: String] = [:],
        splits: [Split] = [],
        folders: [PinFolder] = [],
        sites: [String: String] = [:]
    ) {
        precondition(!spaces.isEmpty, "There is always a Space")
        self.spaces = spaces
        self.activeId = activeId
        self.pins = pins
        self.homes = homes
        self.recent = recent
        self.splits = splits
        self.folders = folders
        self.sites = sites
    }

    /// What a new installation starts with. Two Spaces, because with only one there is nothing to discover.
    public static func first() -> Layout {
        let personal = Space(localized("space.personal"), symbol: Symbol.sun.rawValue, field: Preset.dawn.field)
        let work = Space(localized("space.work"), symbol: Symbol.work.rawValue, field: Preset.tide.field)
        return Layout(spaces: [personal, work], activeId: personal.id)
    }

    // MARK: - Looking things up

    public var active: Space { space(activeId) ?? spaces[0] }

    public var activeIndex: Int { spaces.firstIndex { $0.id == activeId } ?? 0 }

    public var essentials: [Pin] { pins.filter(\.isEssential) }

    public func space(_ id: String?) -> Space? { spaces.first { $0.id == id } }

    public func folder(_ id: String?) -> PinFolder? { folders.first { $0.id == id } }

    public func folders(in spaceId: String) -> [PinFolder] { folders.filter { $0.spaceId == spaceId } }

    public func pins(inside folder: PinFolder) -> [Pin] { pins.filter { $0.isInside(folder) } }

    /// What is pinned in a Space and in no folder.
    public func loosePins(in spaceId: String) -> [Pin] {
        let folders = folders(in: spaceId)
        return pins.filter { pin in pin.spaceId == spaceId && !folders.contains(where: pin.isInside) }
    }

    /// Everything that is pinned in a Space, from the top of the sidebar to the bottom.
    public func pins(in spaceId: String) -> [Pin] {
        folders(in: spaceId).flatMap(pins(inside:)) + loosePins(in: spaceId)
    }

    public func pin(of tabId: String) -> Pin? { pins.first { $0.tabId == tabId } }

    /// The Space `tabId` belongs to, or nil if it is an Essential or unknown.
    public func home(of tabId: String) -> String? {
        if let pin = pin(of: tabId) { return pin.spaceId }
        return homes[tabId]
    }

    /// Those of `openTabs` that the active Space shows, from the top of the sidebar to the bottom.
    public func inOrder(_ openTabs: [String]) -> [String] {
        let pinned = (essentials + pins(in: active.id)).compactMap(\.tabId).filter(openTabs.contains)
        return pinned + openTabs.filter { homes[$0] == active.id && pin(of: $0) == nil }.reversed()
    }

    /// Whether `tabId` is visible while `spaceId` is active.
    public func isIn(_ spaceId: String, _ tabId: String) -> Bool {
        if let pin = pin(of: tabId) { return pin.isEssential || pin.spaceId == spaceId }
        return homes[tabId] == spaceId
    }

    // MARK: - Sites

    /// The Space that the site of `url` always opens in, if one was chosen.
    public func space(for url: String) -> Space? { rule(for: url).flatMap { space(sites[$0]) } }

    public func sites(in spaceId: String) -> [String] { sites.filter { $0.value == spaceId }.keys.sorted() }

    /// Lets the site of `url` always open in a Space, or wherever it is opened if that is nil.
    public func openingSite(of url: String, in spaceId: String?) -> Layout {
        guard let spaceId else { return changed { $0.sites = $0.sites.filter { $0.key != rule(for: url) } } }
        guard let host = host(of: url), space(spaceId) != nil else { return self }
        return changed { $0.sites[host] = spaceId }
    }

    /// Lets a site from `sites` open wherever it is opened.
    public func releasing(_ host: String) -> Layout { changed { $0.sites[host] = nil } }

    /// Whether `url` must not be shown in a tab, because its site opens in another Space.
    public func leadsAway(_ url: String, from tabId: String) -> Bool {
        space(for: url).map { $0.id != home(of: tabId) } ?? false
    }

    /// The host in `sites` that speaks for `url`. The closest one counts, so "mail.a.example" goes before "a.example".
    private func rule(for url: String) -> String? {
        var host = host(of: url)?[...]
        while let candidate = host {
            if sites[String(candidate)] != nil { return String(candidate) }
            host = candidate.firstIndex(of: ".").map { candidate[$0...].dropFirst() }
        }
        return nil
    }

    private func host(of url: String) -> String? {
        siteOf(url.lowercased()).map { $0.hasSuffix(".") ? String($0.dropLast()) : $0 }.flatMap { $0.isEmpty ? nil : $0 }
    }

    // MARK: - Tabs

    /// Files a newly opened tab where it was meant to go, next to its parent, or else in the active Space.
    public func adopting(_ tabId: String, parentId: String? = nil, in destination: Destination? = nil) -> Layout {
        guard homes[tabId] == nil, pin(of: tabId) == nil else { return self }
        switch destination {
        case .pin(let pinId) where pins.contains { $0.id == pinId }:
            return changed {
                for index in $0.pins.indices where $0.pins[index].id == pinId {
                    // Another window may still have the tab it was open in. That becomes an ordinary one.
                    if let old = $0.pins[index].tabId { $0.homes[old] = $0.pins[index].spaceId ?? active.id }
                    $0.pins[index].tabId = tabId
                }
            }
        case .space(let spaceId) where space(spaceId) != nil:
            return changed { $0.homes[tabId] = spaceId }
        default: break
        }
        let home = space(parentId.flatMap(home(of:))) ?? active
        return changed { $0.homes[tabId] = home.id }
    }

    /// Records that `tabId` is on screen and brings its Space forward.
    public func visiting(_ tabId: String) -> Layout {
        guard let home = pin(of: tabId)?.isEssential == true ? active.id : home(of: tabId) else { return self }
        return changed {
            $0.activeId = home
            $0.recent[home] = tabId
        }
    }

    public func activating(_ spaceId: String) -> Layout {
        space(spaceId) == nil ? self : changed { $0.activeId = spaceId }
    }

    public func movingTab(_ tabId: String, to spaceId: String) -> Layout {
        guard space(spaceId) != nil else { return self }
        return changed {
            for index in $0.pins.indices where $0.pins[index].tabId == tabId && !$0.pins[index].isEssential {
                if $0.pins[index].spaceId != spaceId { $0.pins[index].folderId = nil }
                $0.pins[index].spaceId = spaceId
            }
            $0.homes[tabId] = spaceId
            $0.recent = $0.recent.filter { $0.value != tabId }
        }
    }

    /// Drops ids of tabs that no longer exist. Only safe once the previous session is restored, and pointless more often
    /// than that: ids of closed tabs are kept while the app runs so that "undo" puts a tab back where it was.
    public func pruned(openTabs: Set<String>) -> Layout {
        changed {
            $0.homes = $0.homes.filter { openTabs.contains($0.key) }
            $0.recent = $0.recent.filter { openTabs.contains($0.value) }
            $0.splits = $0.splits.filter { openTabs.contains($0.first) && openTabs.contains($0.second) }
        }
    }

    func withSplits(_ splits: [Split]) -> Layout { changed { $0.splits = splits } }

    // MARK: - Windows

    /// What each window has for itself.
    var front: Front { Front(activeId: activeId, recent: recent) }

    /// The same layout as another window shows it. If its Space is gone it shows the one that is active here.
    func showing(_ front: Front) -> Layout {
        changed {
            if space(front.activeId) != nil { $0.activeId = front.activeId }
            $0.recent = front.recent.filter { space($0.key) != nil }
        }
    }

    // MARK: - Pins

    /// Pins an open tab to the active Space, or to all of them if `essential`.
    public func pinning(_ tabId: String, url: String, title: String, essential: Bool) -> Layout {
        let spaceId = essential ? nil : home(of: tabId) ?? active.id
        let existing = pin(of: tabId)
        var pin = existing ?? Pin(url: url, title: title, tabId: tabId)
        pin.spaceId = spaceId
        pin.folderId = nil
        return changed {
            $0.pins.removeAll { $0.id == existing?.id }
            $0.pins.append(pin)
        }
    }

    /// Forgets a pin. If its tab is open it stays, as an ordinary tab.
    public func unpinning(_ pinId: String) -> Layout {
        guard let pin = pins.first(where: { $0.id == pinId }) else { return self }
        let home = pin.spaceId ?? active.id
        return changed {
            $0.pins.removeAll { $0.id == pinId }
            if let tabId = pin.tabId { $0.homes[tabId] = home }
        }
    }

    public func updatingPin(_ pinId: String, _ change: (inout Pin) -> Void) -> Layout {
        guard let index = pins.firstIndex(where: { $0.id == pinId }) else { return self }
        return changed { change(&$0.pins[index]) }
    }

    /// Files a pin under another Space, or under none to make it an Essential. It goes to the end there.
    public func filingPin(_ pinId: String, in spaceId: String?) -> Layout {
        guard var pin = pins.first(where: { $0.id == pinId }), pin.spaceId != spaceId else { return self }
        pin.spaceId = spaceId
        pin.folderId = nil
        return changed {
            $0.pins.removeAll { $0.id == pinId }
            $0.pins.append(pin)
        }
    }

    /// Puts a pin into a folder, as the last one there or as the first. Without a folder it leaves the one it is in.
    public func puttingPin(_ pinId: String, inside folderId: String?, first: Bool = false) -> Layout {
        guard var pin = pins.first(where: { $0.id == pinId }) else { return self }
        let folder = folder(folderId)
        if folder == nil, folderId != nil { return self }
        if folder?.feed != nil { return self }
        pin.spaceId = folder?.spaceId ?? pin.spaceId
        pin.folderId = folderId
        return changed {
            $0.pins.removeAll { $0.id == pinId }
            $0.pins.insert(pin, at: first ? 0 : $0.pins.count)
        }
    }

    /// Puts a pin right above or below another one, wherever that is.
    public func placingPin(_ pinId: String, at targetId: String, below: Bool) -> Layout {
        guard pinId != targetId,
              var pin = pins.first(where: { $0.id == pinId }),
              let target = pins.first(where: { $0.id == targetId })
        else { return self }
        pin.spaceId = target.spaceId
        pin.folderId = target.folderId
        return changed {
            $0.pins.removeAll { $0.id == pinId }
            let index = $0.pins.firstIndex { $0.id == targetId } ?? 0
            $0.pins.insert(pin, at: below ? index + 1 : index)
        }
    }

    // MARK: - Folders

    public func adding(_ folder: PinFolder) -> Layout {
        space(folder.spaceId) == nil ? self : changed { $0.folders.append(folder) }
    }

    public func updatingFolder(_ folderId: String, _ change: (inout PinFolder) -> Void) -> Layout {
        guard let index = folders.firstIndex(where: { $0.id == folderId }) else { return self }
        return changed { change(&$0.folders[index]) }
    }

    /// Puts a folder right above or below another one of its Space.
    public func placingFolder(_ folderId: String, at targetId: String, below: Bool) -> Layout {
        guard folderId != targetId, let folder = folder(folderId), folder.spaceId == self.folder(targetId)?.spaceId else {
            return self
        }
        return changed {
            $0.folders.removeAll { $0.id == folderId }
            let index = $0.folders.firstIndex { $0.id == targetId } ?? 0
            $0.folders.insert(folder, at: below ? index + 1 : index)
        }
    }

    /// Takes a folder away. What was in it stays pinned, above everything that was in no folder.
    public func removingFolder(_ folderId: String) -> Layout {
        guard let folder = folder(folderId) else { return self }
        let inside = pins(inside: folder)
        return changed {
            $0.folders.removeAll { $0.id == folderId }
            $0.pins.removeAll { $0.isInside(folder) }
            $0.pins.insert(contentsOf: inside, at: 0)
            for index in inside.indices { $0.pins[index].folderId = nil }
        }
    }

    // MARK: - Spaces

    /// A Space that looks different from those there are.
    public func nextSpace() -> Space {
        let preset = Preset.allCases.first { preset in !spaces.contains { $0.field == preset.field } }
            ?? Preset.allCases[spaces.count % Preset.allCases.count]
        let symbol = Symbol.allCases.first { symbol in !spaces.contains { $0.symbol == symbol.rawValue } } ?? .spark
        return Space(preset.name, symbol: symbol.rawValue, field: preset.field)
    }

    public func adding(_ space: Space) -> Layout {
        changed {
            $0.spaces.append(space)
            $0.activeId = space.id
        }
    }

    public func updatingSpace(_ spaceId: String, _ change: (inout Space) -> Void) -> Layout {
        guard let index = spaces.firstIndex(where: { $0.id == spaceId }) else { return self }
        return changed {
            change(&$0.spaces[index])
            $0.spaces[index].id = spaceId
        }
    }

    public func movingSpace(_ spaceId: String, by offset: Int) -> Layout {
        guard let from = spaces.firstIndex(where: { $0.id == spaceId }), spaces.indices.contains(from + offset) else {
            return self
        }
        return changed { $0.spaces.insert($0.spaces.remove(at: from), at: from + offset) }
    }

    /// Removes a Space and everything filed under it. The last one always stays.
    public func removingSpace(_ spaceId: String) -> Layout {
        guard let index = spaces.firstIndex(where: { $0.id == spaceId }), spaces.count > 1 else { return self }
        return changed {
            $0.spaces.remove(at: index)
            if $0.activeId == spaceId { $0.activeId = $0.spaces[min(index, $0.spaces.count - 1)].id }
            $0.pins.removeAll { $0.spaceId == spaceId }
            $0.folders.removeAll { $0.spaceId == spaceId }
            $0.homes = $0.homes.filter { $0.value != spaceId }
            $0.recent[spaceId] = nil
            $0.sites = $0.sites.filter { $0.value != spaceId }
        }
    }

    private func changed(_ change: (inout Layout) -> Void) -> Layout {
        var copy = self
        change(&copy)
        return copy
    }
}

/// The Space that a window shows, and which tab it had on screen last in every Space.
struct Front: Hashable, Codable, Sendable {
    var activeId: String
    var recent: [String: String]
}

// The file looks the same as on Android. Whatever is missing takes its default.

extension Space: Codable {
    private enum Key: String, CodingKey {
        case name, symbol, field, ownLogins, id
    }

    public init(from decoder: any Decoder) throws {
        let values = try decoder.container(keyedBy: Key.self)
        self.init(
            try values.decode(String.self, forKey: .name),
            symbol: try values.decode(String.self, forKey: .symbol),
            field: try values.decodeIfPresent(ColorField.self, forKey: .field) ?? ColorField(),
            ownLogins: try values.decodeIfPresent(Bool.self, forKey: .ownLogins) ?? false,
            id: try values.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        )
    }
}

extension PinFolder: Codable {
    private enum Key: String, CodingKey {
        case name, spaceId, isOpen, feed, id
    }

    public init(from decoder: any Decoder) throws {
        let values = try decoder.container(keyedBy: Key.self)
        self.init(
            try values.decode(String.self, forKey: .name),
            spaceId: try values.decode(String.self, forKey: .spaceId),
            isOpen: try values.decodeIfPresent(Bool.self, forKey: .isOpen) ?? true,
            feed: try values.decodeIfPresent(Feed.self, forKey: .feed),
            id: try values.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        )
    }
}

extension Feed: Codable {
    private enum Key: String, CodingKey {
        case url, count, keepsOpened
    }

    public init(from decoder: any Decoder) throws {
        let values = try decoder.container(keyedBy: Key.self)
        self.init(
            try values.decode(String.self, forKey: .url),
            count: max(try values.decodeIfPresent(Int.self, forKey: .count) ?? 5, 0),
            keepsOpened: try values.decodeIfPresent(Bool.self, forKey: .keepsOpened) ?? false
        )
    }
}

extension Layout: Codable {
    private enum Key: String, CodingKey {
        case spaces, activeId, pins, homes, recent, splits, folders, sites
    }

    public init(from decoder: any Decoder) throws {
        let values = try decoder.container(keyedBy: Key.self)
        let spaces = try values.decode([Space].self, forKey: .spaces)
        guard !spaces.isEmpty else {
            throw DecodingError.dataCorruptedError(forKey: .spaces, in: values, debugDescription: "No Spaces")
        }
        self.init(
            spaces: spaces,
            activeId: try values.decode(String.self, forKey: .activeId),
            pins: try values.decodeIfPresent([Pin].self, forKey: .pins) ?? [],
            homes: try values.decodeIfPresent([String: String].self, forKey: .homes) ?? [:],
            recent: try values.decodeIfPresent([String: String].self, forKey: .recent) ?? [:],
            splits: try values.decodeIfPresent([Split].self, forKey: .splits) ?? [],
            folders: try values.decodeIfPresent([PinFolder].self, forKey: .folders) ?? [],
            sites: try values.decodeIfPresent([String: String].self, forKey: .sites) ?? [:]
        )
    }
}
