// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation
@testable import HinagiKit
import Testing

struct FeedReaderTests {
    private func read(_ xml: String, from url: String = "https://harbour.example/feed") -> FeedIssue? {
        readFeed(Data(xml.utf8), from: url)
    }

    private func rss(_ items: String...) -> String {
        """
        <?xml version="1.0"?>
        <rss version="2.0" xmlns:atom="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/">
        <channel><title>Harbour News</title><link>https://harbour.example/</link>
        <image><title>Logo</title><link>https://harbour.example/logo</link></image>
        \(items.map { "<item>\($0)</item>" }.joined())</channel></rss>
        """
    }

    private func titles(_ xml: String) -> [String]? { read(xml)?.stories.map(\.title) }

    @Test func readsRSS() {
        let issue = read(rss(
            """
            <title>New pier opens</title><link>https://harbour.example/pier</link><guid isPermaLink="false">7</guid>
            <media:content><media:title>A photo</media:title></media:content><media:title>Photo</media:title>
            <atom:link href="https://harbour.example/other"/><pubDate>Thu, 31 Dec 2026 08:00:00 GMT</pubDate>
            """,
            "<title><![CDATA[Fish &amp; <b>chips</b> &#8211; again]]></title><guid>https://harbour.example/fish</guid>"
        ))
        #expect(issue == FeedIssue(title: "Harbour News", stories: [
            Story(id: "7", url: "https://harbour.example/pier", title: "New pier opens"),
            Story(id: "https://harbour.example/fish", url: "https://harbour.example/fish", title: "Fish & chips – again"),
        ]))
    }

    @Test func readsAtomSuchAsTheVersionsOfARepository() {
        let issue = read(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom"><id>tag:x</id><title>Release notes from boat</title>
            <link type="text/html" rel="alternate" href="https://github.com/someone/boat/releases"/>
            <entry><id>v2</id><updated>2026-12-30T10:00:00Z</updated><title>List&lt;Boat&gt; is faster</title>
            <link rel="replies" href="/comments"/><link rel="alternate" type="text/html" href="/someone/boat/v2"/>
            <content type="html">&lt;p&gt;Text&lt;/p&gt;</content><author><name>someone</name></author></entry>
            <entry><id>v1</id><title type="html">Tom &amp;amp; Ada</title><link href="https://github.com/v1"/>
            <updated>2026-12-01T10:00:00+03:00</updated></entry></feed>
            """,
            from: "https://github.com/someone/boat/releases.atom"
        )
        #expect(issue == FeedIssue(title: "Release notes from boat", stories: [
            Story(id: "v2", url: "https://github.com/someone/boat/v2", title: "List<Boat> is faster"),
            Story(id: "v1", url: "https://github.com/v1", title: "Tom & Ada"),
        ]))
    }

    @Test func readsTheOldestKindOfRSSWhereStoriesAreNextToTheChannel() {
        let rdf = """
            <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/"
            xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><title>Old</title></channel>
            <item><title>First</title><link>https://old.example/1</link><dc:date>2026-01-01T00:00:00Z</dc:date></item>
            <item><title>Second</title><link>https://old.example/2</link><dc:date>2026-02-01T00:00:00Z</dc:date></item>
            </rdf:RDF>
            """
        #expect(read(rdf)?.title == "Old")
        #expect(titles(rdf) == ["Second", "First"])
    }

    @Test func putsTheNewestFirstOnlyIfEverythingHasADate() {
        func item(_ title: String, _ day: Int?) -> String {
            let date = day.map { "<pubDate>\($0) Dec 2026 08:00 +0300</pubDate>" } ?? ""
            return "<title>\(title)</title><link>https://a.example/\(title)</link>\(date)"
        }
        #expect(titles(rss(item("a", 1), item("c", 3), item("b", 2))) == ["c", "b", "a"])
        #expect(titles(rss(item("a", 1), item("c", nil), item("b", 2))) == ["a", "c", "b"])
    }

    @Test func leavesOutWhatLeadsNowhereOrSomewhereOddAndWhatIsThereTwice() {
        let feed = rss(
            "<title>No link</title>",
            "<title>Script</title><link>javascript:alert(1)</link>",
            "<title>File</title><link>file:///private/secret</link>",
            "<title>Good</title><link>/good</link>",
            "<title>Good again</title><link>/good</link>"
        )
        #expect(read(feed)?.stories.map(\.url) == ["https://harbour.example/good"])
        #expect(titles(feed) == ["Good"])
    }

    @Test func aStoryWithoutATitleGoesByItsTextOrItsAddress() {
        let feed = rss(
            "<description>&lt;p&gt;Just a   note&lt;/p&gt;</description><link>https://a.example/1</link>",
            "<link>https://a.example/2</link>"
        )
        #expect(titles(feed) == ["Just a note", "https://a.example/2"])
    }

    @Test func keepsWhatCameBeforeAMistake() {
        let whole = "<title>Whole</title><link>https://a.example/1</link>"
        let feed = rss(whole, "<title>Half")
        let cut = feed.range(of: "Half").map { String(feed[..<$0.upperBound]) } ?? ""
        #expect(titles(cut) == ["Whole"])
        #expect(read(cut)?.title == "Harbour News")
        #expect(titles(rss(whole, "<title>Wrong</b></title>")) == ["Whole"])
    }

    @Test func entitiesThatAFeedBringsAlongDoNotGrow() {
        let lol = (1...9).map { "<!ENTITY l\($0) \"\(String(repeating: "&l\($0 - 1);", count: 10))\">" }.joined()
        let feed = rss("<title>Fine &l9;</title><link>https://a.example/1</link>")
        let bomb = feed.replacingOccurrences(of: "<rss ", with: "<!DOCTYPE rss [<!ENTITY l0 \"]>lol\">\(lol)]><rss ")
        #expect(titles(bomb) == ["Fine &l9;"])
    }

    @Test func forgivesWhatManyFeedsGetWrong() {
        let link = "<link>https://a.example/?a=1&b=2</link>"
        #expect(read(rss(link))?.stories.first?.url == "https://a.example/?a=1&b=2")
        #expect(titles(rss("<title>Fish & chips&nbsp;to go &uuml;ber</title>\(link)")) == ["Fish & chips to go über"])
        #expect(titles(rss("<title><![CDATA[Fish & chips&nbsp;to go]]></title>\(link)")) == ["Fish & chips to go"])
        #expect(titles(rss("<title>Bell\u{7}&#7;</title>\(link)"))?.first?.hasPrefix("Bell") == true)
        #expect(titles("\u{FEFF}\n" + rss("<title>Late</title>\(link)")) == ["Late"])
        #expect(titles(rss("<title>3 < 4</title>\(link)")) != nil)
        #expect(titles(rss("<title>Un</title><odd:title>known</odd:title>\(link)")) == ["Un"])
    }

    @Test func readsLettersTheWayTheyWereWritten() throws {
        let feed = rss("<title>Şişli’de ığdır</title><link>https://a.example/1</link>")
        for (name, encoding) in [("ISO-8859-9", String.Encoding.windowsCP1254), ("windows-1254", .windowsCP1254)] {
            let text = feed.replacingOccurrences(of: "version=\"1.0\"?", with: "version=\"1.0\" encoding=\"\(name)\"?")
            let content = try #require(text.data(using: encoding))
            #expect(readFeed(content, from: "https://a.example")?.stories.map(\.title) == ["Şişli’de ığdır"], "\(name)")
        }
        let wide = try #require(feed.data(using: .utf16))
        #expect(readFeed(wide, from: "https://a.example")?.stories.map(\.title) == ["Şişli’de ığdır"])
    }

    @Test func stopsWhereAFeedGoesOnAndOn() {
        let items = (1...500).map { "<item><title>\($0)</title><link>https://a.example/\($0)</link></item>" }.joined()
        #expect(read("<rss><channel><title>Long</title>\(items)</channel></rss>")?.stories.count == 100)
    }

    @Test func aPageIsNotAFeed() {
        #expect(read("<!DOCTYPE html><html><head><title>Hello</title></head><body><br></body></html>") == nil)
        #expect(read("Not found") == nil)
        #expect(read("") == nil)
        #expect(read("<![CDATA[") == nil)
        #expect(read("<!DOCTYPE rss [") == nil)
    }

    @Test func leavesOnlyTheTextOfAHeadline() {
        #expect(plain("a < b &amp;&amp; c > d") == "a < b && c > d")
        #expect(plain("<p>One</p><p>two<br/>three</p>") == "One two three")
        #expect(plain("&#x15e;i&#351;li &ccedil;ay &yuml; &unknown; &#xD800; &") == "Şişli çay ÿ &unknown; &#xD800; &")
        #expect(plain("&copy;&nbsp;2026 &hellip;") == "© 2026 …")
    }

    @Test func understandsTheDatesThatAreOutThere() {
        let noon = Date(timeIntervalSince1970: 1_798_718_400)
        for text in [
            "2026-12-31T12:00:00Z", "2026-12-31T15:00:00.000+03:00", "2026-12-31T12:00Z", "Thu, 31 Dec 2026 12:00:00 GMT",
            "Mon, 31 Dec 2026 15:00:00 +0300", "31 Dec 2026 07:00 EST",
        ] {
            #expect(parseTime(text) == noon, "\(text)")
        }
        for text in ["yesterday", "", "31 Foo 2026 12:00:00 GMT", "31 Dec 2026 12:00:00 XYZ"] {
            #expect(parseTime(text) == nil, "\(text)")
        }
    }

    @Test func findsTheFeedAPageNames() {
        let page = """
            <html><head><link rel="stylesheet" href="/style.css">
            <LINK title='News' href='/feed?a=1&amp;b=2' type="application/rss+xml" rel=alternate />
            <link rel="alternate" type="application/atom+xml" href="/comments"></head>
            """
        #expect(findFeed(in: page, at: "https://harbour.example/news/") == "https://harbour.example/feed?a=1&b=2")
        #expect(findFeed(in: #"<link rel="alternate" hreflang="tr" href="/tr">"#, at: "https://harbour.example/") == nil)
        let odd = #"<link rel="alternate" type="application/rss+xml" href="feed:x">"#
        #expect(findFeed(in: odd, at: "https://harbour.example/") == nil)
    }

    @Test func aStoryCanBeOpenedWhateverIsInItsAddress() {
        func address(_ url: String) -> String? { Story(id: "", url: url, title: "").address?.absoluteString }

        #expect(address("https://a.example/a%20b?q=1&r=2#top") == "https://a.example/a%20b?q=1&r=2#top")
        #expect(address("https://a.example/çay saati") == "https://a.example/%C3%A7ay%20saati")
    }
}
