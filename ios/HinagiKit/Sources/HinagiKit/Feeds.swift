// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// What a live folder got from its feed.
public struct FeedShelf: Hashable, Codable, Sendable {
    /// From new to old, more than the folder shows.
    public internal(set) var stories: [Story]
    /// Ids of those that were opened.
    public internal(set) var opened: Set<String>
    /// When it is time to ask again.
    var nextLook: Date

    init(stories: [Story] = [], opened: Set<String> = [], nextLook: Date = .distantPast) {
        self.stories = stories
        self.opened = opened
        self.nextLook = nextLook
    }

    /// What a folder shows of it.
    public func visible(for feed: Feed) -> [Story] {
        // What was opened makes no room for older ones. A folder is empty once everything new was read.
        stories.prefix(feed.count).filter { feed.keepsOpened || !opened.contains($0.id) }
    }
}

/// What came of looking for a feed.
public enum Finding: Hashable, Sendable {
    case found(url: String, FeedIssue)
    /// There is a page, but it has no feed.
    case nothing
    case unreachable
}

/// Fetches what is in live folders and remembers it, together with what was opened.
///
/// Nobody is told who is asking: requests go out without cookies, and only when there is a sidebar to look at.
@MainActor
public final class Feeds {
    /// What is at an address.
    public struct Page: Sendable {
        /// Where it was in the end.
        public let url: String
        public let content: Data

        public init(url: String, content: Data) {
            self.url = url
            self.content = content
        }
    }

    /// Gets what is at an address, or nil if the site says no. Throws if there is no answer.
    public typealias Fetch = @Sendable (URL) async throws -> Page?

    private static let kept = 20
    private static let interval: TimeInterval = 30 * 60
    private static let retry: TimeInterval = 2 * 60

    /// Folder id to what is in it.
    public private(set) var shelves: [String: FeedShelf]

    private let file: URL
    private let fetch: Fetch
    private let now: () -> Date
    private let report: @Sendable (String) -> Void
    private let writer = DispatchQueue(label: "app.hinagi.feeds", qos: .utility)
    private var observers: [() -> Void] = []
    /// Folders that somebody is asking for already, such as another window.
    private var asking: Set<String> = []

    /// - Parameter report: Hears about files that cannot be read or written.
    public init(
        file: URL,
        fetch: @escaping Fetch,
        now: @escaping () -> Date = { Date() },
        report: @escaping @Sendable (String) -> Void = { _ in }
    ) {
        self.file = file
        self.fetch = fetch
        self.now = now
        self.report = report
        shelves = Self.read(file, report)
    }

    /// Calls `onChange` right after every change.
    public func observe(_ onChange: @escaping () -> Void) { observers.append(onChange) }

    // MARK: - Looking for a feed

    /// Finds the feed of a site, of a repository on GitHub, or the one `address` leads to by itself.
    public nonisolated func find(_ address: String) async -> Finding {
        guard let url = toWebAddress(address) else { return .nothing }
        do {
            for feed in feedsOnGitHub(url) {
                if let found = try await read(feed), !found.issue.stories.isEmpty { return .found(url: feed, found.issue) }
            }
            return try await search(url)
        } catch {
            report("Could not look for a feed: \(error)")
            return .unreachable
        }
    }

    private nonisolated func search(_ url: String) async throws -> Finding {
        guard let page = try await get(url) else { return .nothing }
        if let issue = readFeed(page.content, from: page.url) { return .found(url: url, issue) }
        if let named = findFeed(in: String(decoding: page.content, as: UTF8.self), at: page.url),
           let found = try await read(named) {
            return .found(url: named, found.issue)
        }
        // Many sites have a feed and do not say so. It tends to be in one of a few places.
        guard let site = webURL(page.url), let start = webURL("/", on: site)?.absoluteString else { return .nothing }
        for place in ["feed", "rss.xml", "feed.xml", "atom.xml", "index.xml"] {
            try Task.checkCancellation()
            if let found = try? await read(start + place) { return .found(url: start + place, found.issue) }
        }
        return .nothing
    }

    private nonisolated func get(_ url: String) async throws -> Page? {
        guard let url = webURL(url) else { return nil }
        return try await fetch(url)
    }

    private nonisolated func read(_ url: String) async throws -> (url: String, issue: FeedIssue)? {
        guard let page = try await get(url), let issue = readFeed(page.content, from: page.url) else { return nil }
        return (url, issue)
    }

    // MARK: - Asking for news

    /// Fills a new folder with what was found for it.
    public func fill(_ folderId: String, with issue: FeedIssue) {
        change { $0[folderId] = filled($0[folderId], with: issue) }
    }

    /// Asks for news of those `folders` that were not looked at for a while.
    public func look(at folders: [PinFolder]) async {
        let due = folders.filter(isDue)
        // Before anything else gets a turn, as another window may be about to do the same.
        asking.formUnion(due.map(\.id))
        await withTaskGroup(of: Void.self) { group in
            for folder in due {
                group.addTask { await self.refresh(folder) }
            }
        }
    }

    /// Asks for news of a folder now.
    ///
    /// - Returns: Whether there was an answer.
    @discardableResult
    public func refresh(_ folder: PinFolder) async -> Bool {
        guard let feed = folder.feed else { return false }
        asking.insert(folder.id)
        defer { asking.remove(folder.id) }
        var pause = Self.interval
        var issue: FeedIssue?
        do {
            issue = try await read(feed.url)?.issue
        } catch {
            // Nobody is waiting for it anymore. That says nothing about the feed.
            if Task.isCancelled { return false }
            report("Could not get a feed: \(error)")
            // The connection may be back in a moment.
            pause = Self.retry
        }
        change { shelves in
            if let issue {
                shelves[folder.id] = filled(shelves[folder.id], with: issue)
            } else {
                shelves[folder.id, default: FeedShelf()].nextLook = now().addingTimeInterval(pause)
            }
        }
        return issue != nil
    }

    private func isDue(_ folder: PinFolder) -> Bool {
        guard folder.feed != nil, !asking.contains(folder.id) else { return false }
        let wait = (shelves[folder.id]?.nextLook ?? .distantPast).timeIntervalSince(now())
        // A clock that was set back must not put this off for longer.
        return wait <= 0 || wait > Self.interval
    }

    private func filled(_ shelf: FeedShelf?, with issue: FeedIssue) -> FeedShelf {
        FeedShelf(
            stories: Array(issue.stories.prefix(Self.kept)),
            opened: (shelf?.opened ?? []).intersection(issue.stories.map(\.id)),
            nextLook: now().addingTimeInterval(Self.interval)
        )
    }

    // MARK: - Remembering

    /// Remembers that a story was opened.
    public func open(_ storyId: String, in folderId: String) { change { $0[folderId]?.opened.insert(storyId) } }

    /// Forgets about folders that are gone.
    public func keepOnly(_ folders: [PinFolder]) {
        let ids = Set(folders.map(\.id))
        change { shelves in shelves = shelves.filter { ids.contains($0.key) } }
    }

    /// Waits until everything is written.
    public func flush() { writer.sync {} }

    private func change(_ change: (inout [String: FeedShelf]) -> Void) {
        let old = shelves
        change(&shelves)
        guard shelves != old else { return }
        writer.async { [file, report, shelves] in
            do {
                let folder = file.deletingLastPathComponent()
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try JSONEncoder().encode(shelves).write(to: file, options: .atomic)
            } catch {
                report("Could not save what is in live folders: \(error)")
            }
        }
        observers.forEach { $0() }
    }

    private static func read(_ file: URL, _ report: (String) -> Void) -> [String: FeedShelf] {
        guard FileManager.default.fileExists(atPath: file.path) else { return [:] }
        do {
            return try JSONDecoder().decode([String: FeedShelf].self, from: Data(contentsOf: file))
        } catch {
            report("Could not read what is in live folders: \(error)")
            return [:]
        }
    }
}

extension Story {
    /// Where to go for it.
    public var address: URL? { webURL(url) }
}

/// The address someone typed, or nil if it cannot be one.
func toWebAddress(_ typed: String) -> String? {
    let text = typed.trimmingCharacters(in: .whitespacesAndNewlines)
    let url = text.contains("://") ? text : "https://" + text
    guard isWebAddress(url), !url.contains(where: \.isWhitespace), let host = siteOf(url) else { return nil }
    return host.contains(".") || host.contains(":") || url.dropFirst(8).contains(":") ? url : nil
}

/// Where a repository on GitHub tells about itself: its versions or, if it has none, its changes.
func feedsOnGitHub(_ url: String) -> [String] {
    guard siteOf(url)?.lowercased() == "github.com", let address = webURL(url) else { return [] }
    let parts = address.path.split(separator: "/")
    guard parts.count == 2 else { return [] }
    let name = parts[1].hasSuffix(".git") ? parts[1].dropLast(4) : parts[1]
    return ["releases", "commits"].map { "https://github.com/\(parts[0])/\(name)/\($0).atom" }
}
