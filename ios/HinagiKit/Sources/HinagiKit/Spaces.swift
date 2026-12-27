// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Foundation

/// Keeps the `Layout` and writes it to a file shortly after every change.
@MainActor
public final class Spaces {
    public private(set) var layout: Layout
    /// Where the tab that is being opened belongs, if anybody said so.
    public private(set) var destination: Destination?

    private let file: URL
    private let delay: TimeInterval
    private let writer = DispatchQueue(label: "app.hinagi.spaces", qos: .utility)
    private var pending: DispatchWorkItem?
    private var observers: [(_ old: Layout, _ new: Layout) -> Void] = []
    private let report: @Sendable (String) -> Void

    /// - Parameters:
    ///   - initial: What a fresh install starts with.
    ///   - report: Hears about files that cannot be read or written.
    public init(
        file: URL,
        delay: TimeInterval = 0.4,
        initial: () -> Layout = Layout.first,
        report: @escaping @Sendable (String) -> Void = { _ in }
    ) {
        self.file = file
        self.delay = delay
        self.report = report
        layout = Self.read(file, report) ?? initial()
    }

    public func edit(_ change: (Layout) -> Layout) {
        let old = layout
        layout = change(old)
        guard layout != old else { return }
        observers.forEach { $0(old, layout) }
        pending?.cancel()
        let write = DispatchWorkItem(block: writing(layout))
        pending = write
        writer.asyncAfter(deadline: .now() + delay, execute: write)
    }

    /// Makes sure that the tab opened by `open` lands where it should. Its cookies depend on that, so it has to be known
    /// before the tab is there.
    public func opening<Tab>(in destination: Destination, _ open: () -> Tab) -> Tab {
        let outer = self.destination
        self.destination = destination
        defer { self.destination = outer }
        return open()
    }

    /// Calls `onChange` right after every change.
    public func observe(_ onChange: @escaping (_ old: Layout, _ new: Layout) -> Void) {
        observers.append(onChange)
    }

    /// Writes right away, for when the app may be about to go.
    public func flush() {
        guard let pending, !pending.isCancelled else { return }
        pending.cancel()
        self.pending = nil
        writer.sync(execute: writing(layout))
    }

    private func writing(_ layout: Layout) -> @Sendable () -> Void {
        { [file, report] in
            do {
                let folder = file.deletingLastPathComponent()
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try JSONEncoder().encode(layout).write(to: file, options: .atomic)
            } catch {
                report("Could not save the Spaces: \(error)")
            }
        }
    }

    private static func read(_ file: URL, _ report: (String) -> Void) -> Layout? {
        guard FileManager.default.fileExists(atPath: file.path) else { return nil }
        do {
            return try JSONDecoder().decode(Layout.self, from: Data(contentsOf: file))
        } catch {
            report("Could not read the Spaces: \(error)")
            return nil
        }
    }
}
