// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import HinagiKit
import UIKit
import WebKit
import XCTest
@testable import Client

/// Plays something in a real page.
@MainActor
final class TabMediaTests: XCTestCase {
    private var tab: Tab!
    private var media: TabMedia!
    /// Nothing plays in a page that is not on screen.
    private var window: UIWindow!

    override func setUp() async throws {
        try await super.setUp()
        let profile = makeProfile()
        DependencyHelperMock().bootstrapDependencies(injectedProfile: profile)
        let configuration = WKWebViewConfiguration()
        configuration.mediaTypesRequiringUserActionForPlayback = []
        configuration.allowsInlineMediaPlayback = true
        tab = Tab(profile: profile, windowUUID: .XCTestDefaultUUID)
        tab.createWebview(configuration: configuration)
        media = TabMedia(tab: tab) {}
        tab.addContentScriptToCustomWorld(media, name: TabMedia.name())

        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        window = scene.map { UIWindow(windowScene: $0) } ?? UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 800))
        let root = UIViewController()
        window.rootViewController = root
        window.makeKeyAndVisible()
        let page = try XCTUnwrap(tab.webView)
        page.frame = root.view.bounds
        root.view.addSubview(page)
    }

    override func tearDown() async throws {
        window.isHidden = true
        window = nil
        await tab.close()
        tab = nil
        media = nil
        try await super.tearDown()
    }

    /// A page with a tone of half a minute. `play()` plays it without making it part of the document.
    private func load() async {
        _ = await page("(window.isOld = true)")
        tab.webView?.loadHTMLString("""
        <title>Radio</title><audio id="sound"></audio><script>
        const rate = 8000, length = rate * 30, bytes = new DataView(new ArrayBuffer(44 + length));
        const text = (at, word) => [...word].forEach((letter, i) => bytes.setUint8(at + i, letter.charCodeAt()));
        text(0, "RIFF"); bytes.setUint32(4, 36 + length, true); text(8, "WAVEfmt "); bytes.setUint32(16, 16, true);
        bytes.setUint16(20, 1, true); bytes.setUint16(22, 1, true); bytes.setUint32(24, rate, true);
        bytes.setUint32(28, rate, true); bytes.setUint16(32, 1, true); bytes.setUint16(34, 8, true);
        text(36, "data"); bytes.setUint32(40, length, true);
        for (let i = 0; i < length; i++) bytes.setUint8(44 + i, 128 + 4 * Math.sin(i / 6));
        const address = URL.createObjectURL(new Blob([bytes], { type: "audio/wav" }));
        const inside = document.getElementById("sound"), outside = new Audio(address);
        inside.src = address;
        </script>
        """, baseURL: URL(string: "https://radio.example"))
        await wait("the page") { await page("!window.isOld && typeof outside === 'object' && document.readyState === 'complete'") }
    }

    private func page(_ script: String) async -> Bool {
        await withCheckedContinuation { done in
            tab.webView?.evaluateJavaScript("Boolean(\(script))", in: nil, in: .page) { result in
                done.resume(returning: (try? result.get()) as? Bool == true)
            }
        }
    }

    private func wait(_ what: String, line: UInt = #line, _ condition: () async -> Bool) async {
        for _ in 0..<100 {
            if await condition() { return }
            try? await Task.sleep(nanoseconds: 100_000_000)
        }
        let state = try? await tab.webView?.evaluateJavaScript("""
        [document.visibilityState, ...[inside, outside].map((sound) => [
            sound.paused, sound.readyState, sound.networkState, sound.duration, sound.currentTime, sound.error?.message
        ])].join("; ")
        """)
        XCTFail("""
        Waited for \(what), but there is \(String(describing: media.sound)), and in the page \(state ?? "nothing")
        """, line: line)
    }

    func testWhatPlaysCanBePausedAndStopped() async {
        await load()
        XCTAssertNil(media.sound)
        _ = await page("inside.play()")
        await wait("the sound") { media.sound?.isPlaying == true }

        media.toggle()
        await wait("the break") { media.sound?.isPlaying == false }
        media.toggle()
        await wait("the rest") { media.sound?.isPlaying == true }
        media.stop()
        await wait("the end") { media.sound == nil }
        let isPaused = await page("inside.paused")
        XCTAssertTrue(isPaused)
    }

    func testAMutedTabStaysMuted() async {
        await load()
        _ = await page("inside.play()")
        await wait("the sound") { media.sound?.isPlaying == true }

        media.toggleMute()
        await wait("silence") { media.sound?.isMuted == true }
        await wait("silence in the page") { await page("inside.muted && !inside.paused") }
        _ = await page("(inside.muted = false, true)")
        await wait("silence against the will of the page") { await page("inside.muted") }

        await load()
        _ = await page("inside.play()")
        await wait("silence on the next page") { await page("inside.muted && !inside.paused") }
        media.toggleMute()
        await wait("the sound again") { await page("!inside.muted") }
    }

    func testThePageSaysWhatPlaysAndGoesToTheNextTrack() async {
        await load()
        _ = await page("""
        (navigator.mediaSession.metadata = new MediaMetadata({ title: "Lanterns", artist: "The Night Ferry" }),
         navigator.mediaSession.setActionHandler("nexttrack", () => { window.isNext = true; }), outside.play())
        """)
        await wait("the sound") { media.sound?.isPlaying == true && media.sound?.title == "Lanterns" }
        XCTAssertEqual(media.sound?.artist, "The Night Ferry")
        XCTAssertEqual(media.sound?.hasNext, true)
        XCTAssertEqual(media.sound?.hasPrevious, false)

        media.skip(forward: true)
        await wait("the next track") { await page("window.isNext") }
    }

    func testNothingIsLeftOfThePageBefore() async {
        await load()
        _ = await page("inside.play()")
        await wait("the sound") { media.sound?.isPlaying == true }
        await load()
        await wait("silence") { media.sound == nil }
    }
}
