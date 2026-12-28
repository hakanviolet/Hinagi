// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// The `Layout` as one window shows it. The Spaces and what is in them are the same in all windows, but every window has
/// its own Space in front.
@MainActor
public final class Spaces {
    /// Where the tab that is being opened belongs, if anybody said so.
    public private(set) var destination: Destination?
    public private(set) var layout: Layout

    private let shelf: Shelf
    /// Nil for whatever window was used last.
    private let window: String?
    private var observers: [(_ old: Layout, _ new: Layout) -> Void] = []

    /// - Parameters:
    ///   - delay: How long after a change it is written to `file`.
    ///   - initial: What a fresh install starts with.
    ///   - report: Hears about files that cannot be read or written.
    public init(
        file: URL,
        delay: TimeInterval = 0.4,
        initial: () -> Layout = Layout.first,
        report: @escaping @Sendable (String) -> Void = { _ in }
    ) {
        shelf = Shelf(file: file, delay: delay, initial: initial, report: report)
        window = nil
        layout = shelf.saved.layout
        shelf.views.append(Shelf.View(spaces: self))
    }

    private init(_ shelf: Shelf, window: String) {
        self.shelf = shelf
        self.window = window
        layout = shelf.saved.layout(in: window)
        shelf.views.append(Shelf.View(spaces: self))
        // From here on it does not matter to this window what the others do.
        shelf.change { saved in
            if saved.windows[window] == nil { saved.windows[window] = saved.layout.front }
        }
    }

    /// The same Spaces for another window. One that is not known yet starts where the window used last is.
    public func window(_ id: String) -> Spaces {
        shelf.views.lazy.compactMap(\.spaces).first { $0.window == id } ?? Spaces(shelf, window: id)
    }

    public func edit(_ change: (Layout) -> Layout) {
        let old = layout
        let new = change(old)
        guard new != old else { return }
        shelf.change { saved in
            saved.layout = new
            if let window { saved.windows[window] = new.front }
        }
    }

    /// Forgets what was known about tabs that are gone for good, and about windows without any others.
    public func prune(openTabs: Set<String>) {
        let inUse = Set(shelf.views.compactMap(\.spaces?.window))
        shelf.change { saved in
            saved.layout = saved.layout.pruned(openTabs: openTabs)
            saved.windows = saved.windows
                .mapValues { Front(activeId: $0.activeId, recent: $0.recent.filter { openTabs.contains($0.value) }) }
                .filter { inUse.contains($0.key) || !$0.value.recent.isEmpty }
        }
    }

    /// Makes sure that the tab opened by `open` lands where it should. Its cookies depend on that, so it has to be known
    /// before the tab is there.
    public func opening<Tab>(in destination: Destination, _ open: () -> Tab) -> Tab {
        let outer = self.destination
        self.destination = destination
        defer { self.destination = outer }
        return open()
    }

    /// Calls `onChange` right after every change that this window shows.
    public func observe(_ onChange: @escaping (_ old: Layout, _ new: Layout) -> Void) {
        observers.append(onChange)
    }

    /// Writes right away, for when the app may be about to go.
    public func flush() { shelf.flush() }

    /// Takes on what has changed.
    ///
    /// - Returns: What to call when all windows have done so.
    fileprivate func refresh() -> (() -> Void)? {
        let old = layout
        layout = shelf.saved.layout(in: window)
        guard old != layout else { return nil }
        return { [self] in observers.forEach { $0(old, layout) } }
    }
}

/// Keeps what all windows have in common, and writes it to a file shortly after every change.
@MainActor
private final class Shelf {
    struct View {
        weak var spaces: Spaces?
    }

    struct Saved: Hashable, Codable, Sendable {
        var layout: Layout
        var windows: [String: Front] = [:]

        func layout(in window: String?) -> Layout {
            window.flatMap { windows[$0] }.map(layout.showing) ?? layout
        }

        private enum Key: String, CodingKey { case windows }

        init(_ layout: Layout) { self.layout = layout }

        init(from decoder: any Decoder) throws {
            layout = try Layout(from: decoder)
            windows = try decoder.container(keyedBy: Key.self).decodeIfPresent([String: Front].self, forKey: .windows) ?? [:]
        }

        func encode(to encoder: any Encoder) throws {
            try layout.encode(to: encoder)
            var values = encoder.container(keyedBy: Key.self)
            try values.encode(windows, forKey: .windows)
        }
    }

    private(set) var saved: Saved
    var views: [View] = []

    private let file: URL
    private let delay: TimeInterval
    private let writer = DispatchQueue(label: "app.hinagi.spaces", qos: .utility)
    private var pending: DispatchWorkItem?
    private let report: @Sendable (String) -> Void

    init(file: URL, delay: TimeInterval, initial: () -> Layout, report: @escaping @Sendable (String) -> Void) {
        self.file = file
        self.delay = delay
        self.report = report
        saved = Self.read(file, report) ?? Saved(initial())
    }

    func change(_ change: (inout Saved) -> Void) {
        views.removeAll { $0.spaces == nil }
        let old = saved
        change(&saved)
        guard saved != old else { return }
        pending?.cancel()
        let write = DispatchWorkItem(block: writing(saved))
        pending = write
        writer.asyncAfter(deadline: .now() + delay, execute: write)
        views.compactMap { $0.spaces?.refresh() }.forEach { $0() }
    }

    func flush() {
        guard let pending, !pending.isCancelled else { return }
        pending.cancel()
        self.pending = nil
        writer.sync(execute: writing(saved))
    }

    private func writing(_ saved: Saved) -> @Sendable () -> Void {
        { [file, report] in
            do {
                let folder = file.deletingLastPathComponent()
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try JSONEncoder().encode(saved).write(to: file, options: .atomic)
            } catch {
                report("Could not save the Spaces: \(error)")
            }
        }
    }

    private static func read(_ file: URL, _ report: (String) -> Void) -> Saved? {
        guard FileManager.default.fileExists(atPath: file.path) else { return nil }
        do {
            return try JSONDecoder().decode(Saved.self, from: Data(contentsOf: file))
        } catch {
            report("Could not read the Spaces: \(error)")
            return nil
        }
    }
}
