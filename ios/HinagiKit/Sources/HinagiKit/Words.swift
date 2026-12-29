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
    case archive = "places.archive"
    case settings = "places.settings"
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
    case rename = "entry.rename"
    case duplicate = "entry.duplicate"
    case copyLink = "entry.copy"
    case share = "entry.share"
    case split = "entry.split"
    case splitEnd = "entry.split.end"
    /// Takes the title of the other tab.
    case splitWith = "entry.split.with"
    case windowMove = "entry.window.move"
    case cancel

    // Folders
    case folderNew = "folder.new"
    case folderMove = "folder.move"
    case folderLeave = "folder.leave"
    case folderRemove = "folder.remove"
    case folderOpen = "folder.open"
    case folderClosed = "folder.closed"

    // The archive
    case archiveAfter = "archive.after"
    case archiveNote = "archive.note"
    case archiveOff = "archive.off"
    case archiveEmpty = "archive.empty"
    case archiveClear = "archive.clear"
    /// Takes the title of a page.
    case archiveRemove = "archive.remove"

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

    /// The language of these words, for whatever is put together with them.
    public static var locale: Locale { Locale(identifier: Bundle.module.preferredLocalizations.first ?? "en") }

    public func text(_ name: String) -> String { String(format: text, name) }
}

func localized(_ key: String) -> String {
    NSLocalizedString(key, bundle: .module, comment: "")
}
