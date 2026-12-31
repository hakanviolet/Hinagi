// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

// Tells the app what can be heard in this document, and does with it what the app asks for. Runs in a world of its own,
// where the page cannot reach it. media-hooks.js sends what can only be seen from the page's world.
(() => {
    "use strict";
    if (globalThis.hinagiMedia) return;

    const id = Math.random().toString(36).slice(2);
    const tracks = ["previoustrack", "nexttrack"];
    // Shorter sounds are signals, not something to listen to.
    const shortest = 3;

    /** What plays, and what is not part of the document but was asked to play. */
    const playing = new Set();
    /** What was heard last. It stays when it is paused. */
    let current = null;
    let isMuted = false;
    /** What could be heard until the tab was muted. */
    const silenced = new Set();
    /** How many changes of the volume the page should not hear of, because they are not its own. */
    const quiet = new WeakMap();
    const offered = new Set();
    let last = "";

    const post = (message) => {
        // It is not there in a page that is only looked at for a moment.
        globalThis.webkit?.messageHandlers?.HinagiMedia?.postMessage({ id, ...message });
    };

    const mute = (element, value) => {
        if (element.muted === value) return;
        quiet.set(element, (quiet.get(element) ?? 0) + 1);
        element.muted = value;
    };

    const silence = (element) => {
        if (!isMuted || element.muted) return;
        silenced.add(element);
        mute(element, true);
    };

    const hasSound = (element) =>
        element instanceof HTMLAudioElement || !element.audioTracks || element.audioTracks.length > 0
            // The tracks of a stream are not always known.
            || /\.m3u8\b/.test(element.currentSrc);

    const isHeard = (element) =>
        !element.paused && !element.ended && element.readyState >= HTMLMediaElement.HAVE_METADATA
            && (!element.muted || silenced.has(element)) && element.volume > 0
            && !(element.duration < shortest) && hasSound(element);

    const report = () => {
        for (const element of playing) if (element.paused || element.ended) forget(element);
        const heard = [...playing].filter(isHeard);
        if (heard.length && !heard.includes(current)) current = heard.at(-1);
        // The page took it away.
        if (current && current.networkState === HTMLMediaElement.NETWORK_EMPTY) current = null;

        const about = current ? navigator.mediaSession?.metadata : null;
        const message = {
            isThere: current !== null,
            isPlaying: current !== null && !current.paused && !current.ended,
            isMuted,
            title: about?.title ?? "",
            artist: about?.artist ?? "",
            hasPrevious: offered.has(tracks[0]),
            hasNext: offered.has(tracks[1]),
        };
        const text = JSON.stringify(message);
        // Nothing to tell is only worth a message after there was something.
        if (text === last || (!last && !message.isThere)) return;
        last = text;
        post(message);
    };

    const events = ["loadedmetadata", "play", "playing", "pause", "ended", "emptied", "timeupdate", "volumechange"];

    const watch = (element) => {
        silence(element);
        if (!element.paused) playing.add(element);
        // Events of the others come by the window.
        if (element.getRootNode() !== document) events.forEach((name) => element.addEventListener(name, changed));
    };

    const forget = (element) => {
        playing.delete(element);
        if (element === current || element.getRootNode() === document) return;
        events.forEach((name) => element.removeEventListener(name, changed));
    };

    function changed(event) {
        const element = event.target;
        if (!(element instanceof HTMLMediaElement)) return;
        if (event.type === "volumechange") {
            const count = quiet.get(element) ?? 0;
            if (count > 0) {
                quiet.set(element, count - 1);
                event.stopImmediatePropagation();
                return;
            }
            silence(element);
        }
        if (event.type === "play" || event.type === "playing" || event.type === "loadedmetadata") watch(element);
        report();
    }

    events.forEach((name) => window.addEventListener(name, changed, true));
    window.addEventListener("hinagi:media", (event) => {
        event.stopImmediatePropagation();
        const element = event.relatedTarget ?? event.composedPath()[0];
        if (element instanceof HTMLMediaElement) watch(element);
    }, true);
    for (const track of tracks) {
        window.addEventListener(`hinagi:offer:${track}`, () => { offered.add(track); report(); }, true);
        window.addEventListener(`hinagi:withdraw:${track}`, () => { offered.delete(track); report(); }, true);
    }
    window.addEventListener("pagehide", () => {
        if (last) post({ isGone: true });
        last = "";
    });
    window.addEventListener("pageshow", (event) => { if (event.persisted) report(); });

    globalThis.hinagiMedia = {
        toggle() {
            const heard = [...playing].filter(isHeard);
            if (heard.length) heard.forEach((element) => element.pause());
            else current?.play()?.catch(() => {});
        },
        /** Pauses everything and has nothing to go on with. */
        stop() {
            const old = current;
            [...playing].filter(isHeard).forEach((element) => element.pause());
            old?.pause();
            current = null;
            report();
            if (old) forget(old);
        },
        skip(isForward) {
            document.dispatchEvent(new Event(`hinagi:do:${tracks[isForward ? 1 : 0]}`));
        },
        mute(value) {
            isMuted = value;
            if (value) {
                document.querySelectorAll("audio, video").forEach(silence);
                playing.forEach(silence);
                if (current) silence(current);
            } else {
                silenced.forEach((element) => mute(element, false));
                silenced.clear();
            }
            report();
        },
    };

    // Whatever the page before had to play is gone, even if it had no time to say so.
    if (window === window.top) post({ isFirst: true });
})();
