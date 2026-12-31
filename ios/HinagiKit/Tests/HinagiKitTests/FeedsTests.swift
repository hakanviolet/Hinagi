// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation
@testable import HinagiKit
import Testing

/// Answers for the sites of the tests.
private actor Web {
    private(set) var requests: [String] = []
    private var pages: [String: String] = [:]
    private var isOnline = true

    func fetch(_ url: URL) async throws -> Feeds.Page? {
        requests.append(url.absoluteString)
        await Task.yield()
        guard isOnline else { throw URLError(.notConnectedToInternet) }
        return pages[url.absoluteString].map { Feeds.Page(url: url.absoluteString, content: Data($0.utf8)) }
    }

    func put(_ page: String?, at url: String) { pages[url] = page }

    func publish(_ names: String..., at url: String = FeedsTests.feed) {
        let items = names.map { "<item><title>\($0)</title><link>https://news.example/\($0)</link></item>" }.joined()
        pages[url] = "<rss><channel><title>News</title>\(items)</channel></rss>"
    }

    func connect(_ isOnline: Bool) { self.isOnline = isOnline }

    func forget() { requests = [] }
}

@MainActor
final class FeedsTests {
    fileprivate nonisolated static let feed = "https://news.example/feed.xml"
    private static let minute: TimeInterval = 60

    private let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    private var file: URL { folder.appendingPathComponent("hinagi/feeds.json") }
    private let web = Web()
    private var time = Date(timeIntervalSince1970: 1_800_000_000)
    private lazy var feeds = makeFeeds()
    private let news = PinFolder("News", spaceId: "home", feed: Feed(FeedsTests.feed, count: 3), id: "news")

    deinit {
        try? FileManager.default.removeItem(at: folder)
    }

    private func makeFeeds() -> Feeds {
        Feeds(file: file, fetch: { [web] in try await web.fetch($0) }, now: { [unowned self] in time })
    }

    private func restart() {
        feeds.flush()
        feeds = makeFeeds()
    }

    private func shown(_ change: (inout Feed) -> Void = { _ in }) -> [String]? {
        guard var feed = news.feed else { return nil }
        change(&feed)
        return feeds.shelves["news"]?.visible(for: feed).map(\.title)
    }

    private func open(_ name: String) { feeds.open("https://news.example/\(name)", in: "news") }

    private func found(_ address: String) async -> String? {
        if case .found(let url, _) = await feeds.find(address) { url } else { nil }
    }

    @Test func asksEveryHalfHourAtMostAlsoAfterARestart() async {
        await web.publish("a")
        await feeds.look(at: [news])
        time += 30 * Self.minute - 1
        await feeds.look(at: [news])
        restart()
        await feeds.look(at: [news])
        #expect(await web.requests == [Self.feed])
        #expect(shown() == ["a"])

        time += 1
        await web.publish("b", "a")
        await feeds.look(at: [news])
        #expect(shown() == ["b", "a"])
    }

    @Test func severalWindowsAskOnlyOnce() async {
        await web.publish("a")
        async let first: Void = feeds.look(at: [news])
        async let second: Void = feeds.look(at: [news])
        _ = await (first, second)
        #expect(await web.requests.count == 1)
    }

    @Test func leavesOtherFoldersAlone() async {
        await feeds.look(at: [PinFolder("Plain", spaceId: "home")])
        #expect(await web.requests.isEmpty)
        #expect(feeds.shelves.isEmpty)
    }

    @Test func aClockThatWasSetBackDoesNotMatter() async {
        await web.publish("a")
        await feeds.look(at: [news])
        time -= 300 * Self.minute
        await feeds.look(at: [news])
        #expect(await web.requests.count == 2)
    }

    @Test func withoutAConnectionEverythingStaysAndItAsksAgainSoon() async {
        await web.publish("a")
        await feeds.look(at: [news])
        time += 30 * Self.minute
        await web.connect(false)
        await feeds.look(at: [news])
        await feeds.look(at: [news])
        #expect(await web.requests.count == 2)
        #expect(shown() == ["a"])

        await web.connect(true)
        time += 2 * Self.minute
        await feeds.look(at: [news])
        #expect(await web.requests.count == 3)
    }

    @Test func canBeAskedToLookNow() async {
        await web.publish("a")
        await feeds.look(at: [news])
        await web.publish("b", "a")
        #expect(await feeds.refresh(news))
        #expect(shown() == ["b", "a"])

        await web.put(nil, at: Self.feed)
        #expect(await feeds.refresh(news) == false)
        #expect(shown() == ["b", "a"])
    }

    @Test func whatWasOpenedGoesAndNothingOlderTakesItsPlace() async {
        await web.publish("a", "b", "c", "d")
        await feeds.look(at: [news])
        #expect(shown() == ["a", "b", "c"])
        open("b")
        #expect(shown() == ["a", "c"])
        #expect(shown { $0.keepsOpened = true } == ["a", "b", "c"])
        #expect(shown { $0.count = 5 } == ["a", "c", "d"])
    }

    @Test func remembersWhatWasOpenedForAsLongAsTheFeedHasIt() async {
        await web.publish("a", "b")
        await feeds.look(at: [news])
        open("a")
        open("b")
        restart()
        time += 30 * Self.minute
        await web.publish("c", "a")
        await feeds.look(at: [news])
        #expect(shown() == ["c"])
        #expect(feeds.shelves["news"]?.opened == ["https://news.example/a"])
    }

    @Test func forgetsAboutFoldersThatAreGone() async {
        await web.publish("a")
        await feeds.look(at: [news])
        feeds.keepOnly([news])
        #expect(shown() == ["a"])
        feeds.keepOnly([])
        #expect(feeds.shelves.isEmpty)
        restart()
        #expect(feeds.shelves.isEmpty)
    }

    @Test func observersHearOfChangesOnly() async {
        var heard = 0
        feeds.observe { heard += 1 }
        await web.publish("a")
        await feeds.look(at: [news])
        #expect(heard == 1)
        feeds.keepOnly([news])
        open("a")
        open("a")
        #expect(heard == 2)
    }

    @Test func startsOverWithAFileThatMakesNoSense() throws {
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data("[".utf8).write(to: file)
        #expect(feeds.shelves.isEmpty)
    }

    @Test func findsTheFeedOfASite() async throws {
        await web.publish("a")
        let page = #"<html><head><link rel="alternate" type="application/rss+xml" href="\#(Self.feed)"></head>"#
        await web.put(page, at: "https://news.example")
        let finding = await feeds.find(" news.example ")
        let found: FeedIssue? = if case .found(Self.feed, let issue) = finding { issue } else { nil }
        let issue = try #require(found)
        #expect(issue.title == "News")

        feeds.fill("news", with: issue)
        #expect(shown() == ["a"])
        // It is fresh already.
        await web.forget()
        await feeds.look(at: [news])
        #expect(await web.requests.isEmpty)
    }

    @Test func findsAFeedInOneOfTheUsualPlacesWhenThePageDoesNotNameIt() async {
        await web.put("<html><head></head></html>", at: "https://news.example/today/weather?a=1")
        await web.publish("a", at: "https://news.example/rss.xml")
        #expect(await found("news.example/today/weather?a=1") == "https://news.example/rss.xml")
    }

    @Test func takesTheAddressOfAFeedAsItIs() async {
        await web.publish("a")
        #expect(await found(Self.feed) == Self.feed)
        #expect(await web.requests.count == 1)
    }

    @Test func findsTheVersionsOfARepositoryOrItsChangesIfItHasNone() async {
        let releases = "https://github.com/someone/boat/releases.atom"
        let commits = "https://github.com/someone/boat/commits.atom"
        await web.publish(at: releases)
        await web.publish("fix", at: commits)
        #expect(await found("github.com/someone/boat") == commits)
        await web.publish("v1", at: releases)
        #expect(await found("https://github.com/someone/boat.git") == releases)
    }

    @Test func otherPagesOnGitHubArePagesLikeAnyOther() {
        #expect(feedsOnGitHub("https://github.com/someone").isEmpty)
        #expect(feedsOnGitHub("https://github.com/someone/boat/issues").isEmpty)
        #expect(feedsOnGitHub("https://github.com.evil.example/someone/boat").isEmpty)
        #expect(feedsOnGitHub("https://www.github.com/someone/boat/?tab=readme#top").count == 2)
    }

    @Test func saysWhyThereIsNoFeed() async {
        await web.put("<html><head></head></html>", at: "https://quiet.example")
        #expect(await feeds.find("quiet.example") == .nothing)
        #expect(await feeds.find("gone.example") == .nothing)
        await web.connect(false)
        #expect(await feeds.find("quiet.example") == .unreachable)
    }

    @Test func doesNotAskForWhatIsNoAddress() async {
        for text in ["", "news", "two words.example", "file:///private/a.xml", "javascript://a.example"] {
            #expect(await feeds.find(text) == .nothing, "\(text)")
        }
        #expect(await web.requests.isEmpty)
        #expect(toWebAddress("http://192.168.1.2:80/feed") == "http://192.168.1.2:80/feed")
        #expect(toWebAddress("localhost:8080/feed") == "https://localhost:8080/feed")
    }
}
