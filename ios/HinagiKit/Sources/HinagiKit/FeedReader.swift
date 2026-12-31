// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation
#if canImport(FoundationXML)
import FoundationXML
#endif

/// Something a site has published.
public struct Story: Hashable, Codable, Sendable {
    /// What the feed knows it by. It stays the same when the title changes.
    public let id: String
    public let url: String
    public let title: String

    public init(id: String, url: String, title: String) {
        self.id = id
        self.url = url
        self.title = title
    }
}

/// What a feed says about itself, and its stories from new to old.
public struct FeedIssue: Hashable, Sendable {
    public let title: String
    public let stories: [Story]

    public init(title: String, stories: [Story]) {
        self.title = title
        self.stories = stories
    }
}

/// Reads RSS and Atom.
///
/// - Parameter url: Where the feed is. Addresses in it may be relative to that.
/// - Returns: Nil if this is not a feed.
func readFeed(_ content: Data, from url: String) -> FeedIssue? {
    let parser = XMLParser(data: Data(tidied(decoded(content)).utf8))
    parser.shouldProcessNamespaces = true
    parser.shouldResolveExternalEntities = false
    let reader = FeedReader()
    parser.delegate = reader
    // It stops at the first mistake. What came before that still counts.
    _ = parser.parse()
    return reader.root.flatMap { issue(in: $0, from: url) }
}

// MARK: - What the parser finds

private final class Element {
    let name: String
    let namespace: String
    let attributes: [String: String]
    var children: [Element] = []
    /// Everything written in it, also further inside. Parts that hold whole stories do not keep any.
    var text = ""

    init(_ name: String, namespace: String, attributes: [String: String]) {
        self.name = name
        self.namespace = namespace
        self.attributes = attributes
    }

    var isStory: Bool { name == "item" || name == "entry" }
    var isFrame: Bool { isStory || ["rss", "feed", "RDF", "channel"].contains(name) }
    var trimmed: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
}

private final class FeedReader: NSObject, XMLParserDelegate {
    /// Old feeds go on and on. The first ones are the newest.
    private static let most = 100

    private(set) var root: Element?
    private var open: [Element] = []
    private var stories = 0

    func parser(
        _ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName: String?,
        attributes: [String: String]
    ) {
        // A feed may use a prefix that it never explains. That belongs to others, whoever they are.
        let isStrange = namespaceURI ?? "" == "" && (qualifiedName ?? elementName).contains(":")
        let element = Element(elementName, namespace: isStrange ? "?" : namespaceURI ?? "", attributes: attributes)
        if open.isEmpty {
            guard ["rss", "feed", "RDF"].contains(elementName) else { return parser.abortParsing() }
            root = element
        } else if element.name == "channel", open.count == 1 {
            // Known from the start, as the end of it may be missing.
            open[0].children.append(element)
        }
        open.append(element)
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName: String?) {
        guard let element = open.popLast(), let parent = open.last else { return }
        if !(element.name == "channel" && open.count == 1) { parent.children.append(element) }
        guard element.isStory else { return }
        stories += 1
        if stories >= Self.most { parser.abortParsing() }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        for element in open.reversed() {
            if element.isFrame { return }
            element.text += string
        }
    }

    func parser(_ parser: XMLParser, foundCDATA CDATABlock: Data) {
        self.parser(parser, foundCharacters: String(decoding: CDATABlock, as: UTF8.self))
    }
}

// MARK: - What that means

private let atom = "http://www.w3.org/2005/Atom"
private let dublinCore = "http://purl.org/dc/elements/1.1/"

private func issue(in root: Element, from url: String) -> FeedIssue {
    let parts = root.children.flatMap { $0.name == "channel" ? $0.children : [$0] }
    let title = parts.lazy.filter { $0.name == "title" }.map(title(of:)).first { !$0.isEmpty } ?? ""
    let found = parts.filter(\.isStory).compactMap { story(in: $0, from: url) }
    // Most feeds are in order already. Without a date for everything there is nothing better to go by.
    let times = found.compactMap(\.time)
    let order = found.indices.sorted { first, second in
        guard times.count == found.count, times[first] != times[second] else { return first < second }
        return times[first] > times[second]
    }
    var known: Set<String> = []
    return FeedIssue(title: title, stories: order.map { found[$0].story }.filter { known.insert($0.id).inserted })
}

private func story(in element: Element, from url: String) -> (story: Story, time: Date?)? {
    var (id, link, title, text) = ("", "", "", "")
    var (published, updated): (Date?, Date?)
    for part in element.children {
        if part.namespace == dublinCore {
            if part.name == "date" { published = published ?? parseTime(part.trimmed) }
            continue
        }
        // Others describe pictures, sounds and so on, and call that "title" and "link" as well.
        guard part.namespace == element.namespace else { continue }
        switch part.name {
        case "title": title = HinagiKit.title(of: part)
        case "link": if link.isEmpty { link = address(in: part) ?? "" }
        case "id": id = part.trimmed
        case "guid":
            id = part.trimmed
            if part.attributes["isPermaLink"] != "false", link.isEmpty, isWebAddress(id) { link = id }
        case "description", "summary", "content": if text.isEmpty { text = part.trimmed }
        case "pubDate", "published": published = parseTime(part.trimmed)
        case "updated": updated = parseTime(part.trimmed)
        default: break
        }
    }
    guard let address = resolve(link, on: url), isWebAddress(address) else { return nil }
    let name = [title, String(plain(text).prefix(120)), address].first { !$0.isEmpty } ?? address
    return (Story(id: id.isEmpty ? address : id, url: address, title: name), published ?? updated)
}

/// In RSS the address is the text, in Atom an attribute, and there may be others for comments and the like.
private func address(in link: Element) -> String? {
    guard let address = link.attributes["href"] else { return link.trimmed }
    return link.attributes["rel"] ?? "alternate" == "alternate" ? address : nil
}

private func title(of element: Element) -> String {
    // Only Atom says whether there is markup in it. In RSS there often is.
    let isPlain = element.namespace == atom && element.attributes["type"] != "html"
    return isPlain ? collapsed(element.trimmed) : plain(element.trimmed)
}

/// RSS writes "Thu, 31 Dec 2026 08:00:00 GMT", Atom "2026-12-31T08:00:00Z".
func parseTime(_ text: String) -> Date? {
    let isoTime = #"^(\d{4})-(\d\d)-(\d\d)[Tt](\d\d):(\d\d)(?::(\d\d)(?:\.\d+)?)?([Zz]|[+-]\d\d:?\d\d)$"#
    // The day of the week adds nothing, and is wrong now and then.
    let mailTime = #"^(?:[^,]*,)?\s*(\d{1,2})\s+([A-Za-z]{3})[a-z]*\s+(\d{4})\s+(\d{1,2}):(\d\d)(?::(\d\d))?\s*([+-]\d\d:?\d\d|[A-Za-z]+)$"#
    var parts = DateComponents()
    let rest: [String]
    if let match = matches(of: isoTime, in: text).first {
        (parts.year, parts.month, parts.day) = (Int(match[1]), Int(match[2]), Int(match[3]))
        rest = Array(match[4...])
    } else if let match = matches(of: mailTime, in: text).first {
        let months = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"]
        guard let month = months.firstIndex(of: match[2].lowercased()) else { return nil }
        (parts.year, parts.month, parts.day) = (Int(match[3]), month + 1, Int(match[1]))
        rest = Array(match[4...])
    } else {
        return nil
    }
    guard let offset = secondsFromGMT(rest[3]) else { return nil }
    (parts.hour, parts.minute, parts.second) = (Int(rest[0]), Int(rest[1]), Int(rest[2]) ?? 0)
    var calendar = Calendar(identifier: .gregorian)
    calendar.timeZone = TimeZone(secondsFromGMT: 0) ?? calendar.timeZone
    return calendar.date(from: parts)?.addingTimeInterval(-offset)
}

private func secondsFromGMT(_ zone: String) -> TimeInterval? {
    let zones: [String: TimeInterval] = [
        "Z": 0, "GMT": 0, "UT": 0, "UTC": 0, "EST": -5, "EDT": -4, "CST": -6, "CDT": -5, "MST": -7, "MDT": -6,
        "PST": -8, "PDT": -7, "CET": 1, "CEST": 2,
    ]
    if let hours = zones[zone.uppercased()] { return hours * 3600 }
    let digits = zone.filter(\.isNumber)
    guard digits.count == 4, let hours = TimeInterval(digits.prefix(2)), let minutes = TimeInterval(digits.suffix(2)) else {
        return nil
    }
    return (zone.hasPrefix("-") ? -1 : 1) * (hours * 3600 + minutes * 60)
}

// MARK: - Pages

/// Where a page says that its feed is, if it has one.
func findFeed(in page: String, at url: String) -> String? {
    let attribute = #"([a-zA-Z-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))"#
    for link in matches(of: #"<link\s[^>]*>"#, in: page) {
        var values: [String: String] = [:]
        for match in matches(of: attribute, in: link[0]) {
            let value = match[2...].first { !$0.isEmpty } ?? ""
            values[match[1].lowercased()] = value.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        let isAlternate = values["rel"]?.lowercased().split(separator: " ").contains("alternate") == true
        let isFeed = ["application/rss+xml", "application/atom+xml"].contains(values["type"]?.lowercased())
        guard isAlternate, isFeed, let href = values["href"]?.replacingOccurrences(of: "&amp;", with: "&"),
              let address = resolve(href, on: url), isWebAddress(address)
        else { continue }
        return address
    }
    return nil
}

func isWebAddress(_ url: String) -> Bool {
    let start = url.prefix(8).lowercased()
    return start.hasPrefix("https://") || start.hasPrefix("http://")
}

/// The address `link` stands for on `base`, or nil if it is none.
private func resolve(_ link: String, on base: String) -> String? {
    guard !link.isEmpty else { return nil }
    // Whole addresses are taken as they are. They may have letters in them that are not expected there.
    if isWebAddress(link) { return link }
    return webURL(link, on: webURL(base))?.absoluteString
}

/// The address someone wrote, with whatever should not be in one put another way.
func webURL(_ text: String, on base: URL? = nil) -> URL? {
    // Left alone, a "%" is not written as another one.
    var fine = CharacterSet.urlFragmentAllowed
    fine.insert(charactersIn: "#%[]")
    return text.addingPercentEncoding(withAllowedCharacters: fine).flatMap { URL(string: $0, relativeTo: base) }?.absoluteURL
}

// MARK: - Text

/// The groups of every match, from the start of the text to its end. A group that is not there is empty.
private func matches(of pattern: String, in text: String) -> [[String]] {
    guard let expression = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive) else { return [] }
    let all = text as NSString
    return expression.matches(in: text, range: NSRange(location: 0, length: all.length)).map { match in
        (0..<match.numberOfRanges).map { index in
            let range = match.range(at: index)
            return range.location == NSNotFound ? "" : all.substring(with: range)
        }
    }
}

private func collapsed(_ text: String) -> String {
    text.split(whereSeparator: \.isWhitespace).joined(separator: " ")
}

/// What is left of `html` without its markup.
func plain(_ html: String) -> String {
    // Some elements stand on lines of their own, others are in the middle of a word.
    let spaced = html.replacingOccurrences(
        of: #"</?(?:p|br|div|li|ul|ol|h[1-6]|tr|td|blockquote)\b[^>]*>"#, with: " ", options: [.regularExpression, .caseInsensitive]
    )
    let bare = spaced.replacingOccurrences(of: #"<!--.*?-->|</?[a-zA-Z][^>]*>"#, with: "", options: .regularExpression)
    return collapsed(unescaped(bare))
}

/// Puts letters in the place of "&amp;", "&#8211;" and the like.
private func unescaped(_ text: String) -> String {
    var result = ""
    var rest = text[...]
    while let start = rest.firstIndex(of: "&") {
        result += rest[..<start]
        rest = rest[start...]
        let name = rest.dropFirst().prefix(10).prefix { $0 != ";" }
        if name.endIndex < rest.endIndex, rest[name.endIndex] == ";", let letter = letter(String(name)) {
            result.append(letter)
            rest = rest[rest.index(after: name.endIndex)...]
        } else {
            result.append("&")
            rest = rest.dropFirst()
        }
    }
    return result + rest
}

private func letter(_ name: String) -> Character? {
    if name.hasPrefix("#") {
        let number = name.dropFirst()
        let isHex = number.first == "x" || number.first == "X"
        let code = isHex ? UInt32(number.dropFirst(), radix: 16) : UInt32(number)
        return code.flatMap(Unicode.Scalar.init).map(Character.init)
    }
    return letters[name]
}

/// The letters that have a name in HTML, as far as headlines have a use for them.
private let letters: [String: Character] = {
    var letters: [String: Character] = [
        "amp": "&", "lt": "<", "gt": ">", "quot": "\"", "apos": "'", "ndash": "–", "mdash": "—", "lsquo": "‘", "rsquo": "’",
        "sbquo": "‚", "ldquo": "“", "rdquo": "”", "bdquo": "„", "hellip": "…", "bull": "•", "euro": "€", "trade": "™",
        "lsaquo": "‹", "rsaquo": "›", "prime": "′", "Prime": "″", "minus": "−", "ensp": " ", "emsp": " ", "thinsp": " ",
        "OElig": "Œ", "oelig": "œ", "Scaron": "Š", "scaron": "š", "Yuml": "Ÿ",
    ]
    // These come one after the other, starting at 160.
    let latin = """
        nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn sup2 sup3 acute micro para \
        middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave \
        Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc \
        Uuml Yacute THORN szlig agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc \
        iuml eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml
        """
    for (code, name) in zip(UInt32(160)..., latin.split(separator: " ")) {
        letters[String(name)] = Unicode.Scalar(code).map(Character.init)
    }
    return letters
}()

/// The text of a feed, which says at its start how it is written.
private func decoded(_ content: Data) -> String {
    if content.starts(with: [0xFE, 0xFF]) || content.starts(with: [0xFF, 0xFE]) {
        return String(data: content, encoding: .utf16) ?? ""
    }
    let encodings: [String: String.Encoding] = [
        // The web takes each of the first ones for the second.
        "iso-8859-1": .windowsCP1252, "windows-1252": .windowsCP1252, "iso-8859-9": .windowsCP1254,
        "windows-1254": .windowsCP1254, "iso-8859-2": .isoLatin2, "windows-1250": .windowsCP1250,
        "windows-1251": .windowsCP1251, "windows-1253": .windowsCP1253, "shift_jis": .shiftJIS, "euc-jp": .japaneseEUC,
    ]
    let start = String(decoding: content.prefix(200), as: UTF8.self)
    let name = matches(of: #"^\s*<\?xml[^>]*encoding\s*=\s*["']([^"']+)"#, in: start).first?[1].lowercased()
    let text = name.flatMap { encodings[$0] }.flatMap { String(data: content, encoding: $0) }
    return text ?? String(decoding: content, as: UTF8.self)
}

/// Many feeds are not quite right, and the parser gives up at once. This helps where it is known what was meant.
///
/// It also leaves out what a feed defines for itself. That could be made to grow forever.
private func tidied(_ text: String) -> String {
    var source = Array(text.utf8)[...]
    func starts(with word: String) -> Bool { source.starts(with: word.utf8) }
    /// Takes away everything up to the end of `word`.
    func skip(past word: String) -> ArraySlice<UInt8> {
        let (rest, end) = (source, Array(word.utf8))
        while !source.isEmpty, !source.starts(with: end) { source.removeFirst() }
        source = source.dropFirst(end.count)
        return rest[rest.startIndex..<source.startIndex]
    }
    // A byte order mark, and the line that says how the text was written before.
    if starts(with: "\u{FEFF}") { source = source.dropFirst(3) }
    source = source.drop { $0 <= 0x20 }
    if starts(with: "<?xml ") { _ = skip(past: "?>") }

    var result: [UInt8] = []
    result.reserveCapacity(source.count)
    while let byte = source.first {
        switch byte {
        case UInt8(ascii: "<") where starts(with: "<![CDATA["): result += skip(past: "]]>").filter(isAllowed)
        case UInt8(ascii: "<") where starts(with: "<!--"): _ = skip(past: "-->")
        case UInt8(ascii: "<") where starts(with: "<!DOCTYPE"): skipDefinitions(&source)
        case UInt8(ascii: "&") where !isEntity(source):
            result += "&amp;".utf8
            source = source.dropFirst()
        default:
            if isAllowed(byte) { result.append(byte) }
            source = source.dropFirst()
        }
    }
    return String(decoding: result, as: UTF8.self)
}

/// XML has no place for most control characters.
private func isAllowed(_ byte: UInt8) -> Bool { byte >= 0x20 || byte == 0x09 || byte == 0x0A || byte == 0x0D }

/// Whether an "&" is the start of something that every parser knows.
private func isEntity(_ source: ArraySlice<UInt8>) -> Bool {
    let name = String(decoding: source.dropFirst().prefix(9).prefix { $0 != UInt8(ascii: ";") }, as: UTF8.self)
    guard source.dropFirst(name.utf8.count + 1).first == UInt8(ascii: ";") else { return false }
    if ["amp", "lt", "gt", "quot", "apos"].contains(name) { return true }
    guard name.hasPrefix("#"), let letter = letter(name)?.unicodeScalars.first?.value else { return false }
    return letter > 0xFF || isAllowed(UInt8(letter))
}

/// Skips "<!DOCTYPE …>" with everything in brackets and quotes.
private func skipDefinitions(_ source: inout ArraySlice<UInt8>) {
    var quote: UInt8?
    var isInBrackets = false
    while let byte = source.popFirst() {
        switch byte {
        case quote: quote = nil
        case _ where quote != nil: break
        case UInt8(ascii: "\""), UInt8(ascii: "'"): quote = byte
        case UInt8(ascii: "["): isInBrackets = true
        case UInt8(ascii: "]"): isInBrackets = false
        case UInt8(ascii: ">") where !isInBrackets: return
        default: break
        }
    }
}
