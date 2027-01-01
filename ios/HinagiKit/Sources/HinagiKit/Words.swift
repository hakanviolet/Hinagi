// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// What Hinagi says in places that Firefox does not have.
public enum Words: String, CaseIterable, Sendable {
    // The sidebar
    case sidebarShow = "sidebar.show"
    case sidebarHide = "sidebar.hide"
    case addressHint = "address.hint"
    case siteInfo = "site.info"
    case pageMenu = "page.menu"
    case newTab = "tab.new"
    case clear = "tabs.clear"
    case privateTabs = "tabs.private"
    case places
    case bookmarks = "places.bookmarks"
    case history = "places.history"
    case downloads = "places.downloads"
    case passwords = "places.passwords"
    case syncedTabs = "places.synced"
    case settings = "places.settings"
    case newTabReopen = "tab.new.reopen"
    case newTabPrivate = "tab.new.private"
    case newTabCopied = "tab.new.copied"
    case closed = "tab.closed"
    case undo = "tab.undo"
    case back = "page.back"
    case forward = "page.forward"
    case reload = "page.reload"
    case stop = "page.stop"

    // A tab or a pinned site
    case close = "entry.close"
    /// Takes the title of a tab.
    case closeEntry = "entry.close.named"
    case pin = "entry.pin"
    case unpin = "entry.unpin"
    case pinReturn = "entry.pin.return"
    case pinHere = "entry.pin.here"
    case essentialAdd = "entry.essential.add"
    case essentialRemove = "entry.essential.remove"
    case moveToSpace = "entry.move"
    case siteKeep = "entry.site.keep"
    case siteRelease = "entry.site.release"
    case rename = "entry.rename"
    case duplicate = "entry.duplicate"
    case copyLink = "entry.copy"
    case share = "entry.share"
    case mute = "entry.mute"
    case unmute = "entry.unmute"
    case split = "entry.split"
    case splitEnd = "entry.split.end"
    /// Takes the title of the other tab.
    case splitWith = "entry.split.with"
    case windowMove = "entry.window.move"
    case cancel

    // What plays in another tab
    case mediaPlay = "media.play"
    case mediaPause = "media.pause"
    case mediaPrevious = "media.previous"
    case mediaNext = "media.next"
    case mediaStop = "media.stop"

    // The settings
    case settingsSidebar = "settings.sidebar"
    case settingsToolbarBelow = "settings.toolbar.below"
    case settingsToolbarBelowNote = "settings.toolbar.below.note"
    case settingsAtEnd = "settings.end"
    case settingsAtEndNote = "settings.end.note"

    // Folders
    case folderNew = "folder.new"
    case folderMove = "folder.move"
    case folderLeave = "folder.leave"
    case folderRemove = "folder.remove"
    case folderOpen = "folder.open"
    case folderClosed = "folder.closed"

    // Live folders, which are filled by the feed (RSS or Atom) of a site
    case feedAdd = "feed.add"
    /// Asks what a new live folder is for.
    case feedAddress = "feed.address"
    case feedAddressNote = "feed.address.note"
    case feedLook = "feed.look"
    case feedLooking = "feed.looking"
    case feedNone = "feed.none"
    case feedNoConnection = "feed.no.connection"
    case feedRefresh = "feed.refresh"
    /// Takes one of 3, 5, 10 and 20.
    case feedCount = "feed.count"
    /// What was opened from a live folder disappears from it, unless it is to be kept.
    case feedKeepOpened = "feed.keep.opened"
    case feedRemove = "feed.remove"
    case feedEmpty = "feed.empty"
    case feedRefreshed = "feed.refreshed"
    case feedUnreachable = "feed.unreachable"
    // Read out: how many stories in a live folder, and whether this one, was opened.
    /// Takes a number.
    case feedUnopened = "feed.unopened"
    case feedNew = "feed.new"
    case feedOpened = "feed.opened"

    // Spaces
    case spaceAdd = "space.add"
    /// Takes the name of a Space.
    case spaceMenu = "space.menu"
    case spaceMoveBack = "space.move.back"
    case spaceMoveOn = "space.move.on"
    case spaceRemove = "space.remove"
    /// Takes the name of a Space.
    case spaceRemoveWarning = "space.remove.warning"
    /// Takes the name of a Space.
    case spaceRemoveWarningLogins = "space.remove.warning.logins"
    case spaceEdit = "space.edit"

    // The editor of a Space
    case editorName = "editor.name"
    case editorSymbol = "editor.symbol"
    case editorEmoji = "editor.emoji"
    case editorColors = "editor.colors"
    case editorColorAdd = "editor.color.add"
    case editorColorRemove = "editor.color.remove"
    case editorShuffle = "editor.shuffle"
    case editorDepth = "editor.depth"
    case editorTexture = "editor.texture"
    case editorTextureStrength = "editor.texture.strength"
    case editorLogins = "editor.logins"
    case editorLoginsNote = "editor.logins.note"
    case editorSites = "editor.sites"
    case editorSitesNote = "editor.sites.note"
    /// Takes the name of a site.
    case editorSiteRemove = "editor.site.remove"
    case editorDone = "editor.done"

    // Peek
    case peek
    case peekOpen = "peek.open"
    case peekClose = "peek.close"

    // Two pages at once
    case splitMenu = "split.menu"
    case splitSwap = "split.swap"

    // Windows
    case windowNew = "window.new"
    case windowOpen = "window.open"

    public var text: String { localized(rawValue) }

    public func text(_ name: String) -> String { String(format: text, name) }
}

func localized(_ key: String) -> String {
    NSLocalizedString(key, bundle: .module, comment: "")
}
