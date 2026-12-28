// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// The part of an address people know a site by, or all of it if there is no such part.
public func siteLabel(_ url: String) -> String {
    siteOf(url) ?? url.trimmingCharacters(in: .whitespacesAndNewlines)
}

/// The host an address leads to, or nil if it is not the address of a site.
///
/// Only this part of an address is out of a page's hands. Whatever comes after it, and all of an address like
/// "about:blank#bank.example", can name any other site.
public func siteOf(_ url: String) -> String? {
    var rest = url.trimmingCharacters(in: .whitespacesAndNewlines)[...]
    // A page made by a script has the address of the site it came from after "blob:".
    rest = rest.dropping("blob:") ?? rest
    guard let address = rest.dropping("https://") ?? rest.dropping("http://") else { return nil }
    // A backslash counts as a slash.
    let authority = address.prefix { !"/\\?#".contains($0) }
    let place = authority.split(separator: "@", omittingEmptySubsequences: false).last ?? ""
    let host = place.hasPrefix("[") ? place.prefix { $0 != "]" } + "]" : place.prefix { $0 != ":" }
    let site = host.hasPrefix("www.") ? host.dropFirst(4) : host
    return site.isEmpty ? nil : String(site)
}

/// Whether two addresses lead to the same page, give or take a trailing slash and the place on it.
func isSamePage(_ first: String, _ second: String) -> Bool {
    func normalized(_ url: String) -> Substring {
        var url = url.prefix { $0 != "#" }
        if url.hasSuffix("/") { url = url.dropLast() }
        if let scheme = url.range(of: "://") { url = url[scheme.upperBound...] }
        return url.hasPrefix("www.") ? url.dropFirst(4) : url
    }
    return normalized(first) == normalized(second)
}

extension Substring {
    /// The rest after `start`, which may be written in capitals, or nil if it starts with something else.
    fileprivate func dropping(_ start: String) -> Substring? {
        prefix(start.count).lowercased() == start ? dropFirst(start.count) : nil
    }
}
