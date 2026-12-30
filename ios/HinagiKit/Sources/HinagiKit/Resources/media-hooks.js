// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

// Runs in the world of the page and passes on to media.js what cannot be seen from there: what plays without being part
// of the document, and whether the page can go to another track. Events reach every world, objects do not.
(() => {
    "use strict";
    const tell = (target, event) => EventTarget.prototype.dispatchEvent.call(target, event);
    const { Event, MouseEvent } = window;

    const { play } = HTMLMediaElement.prototype;
    HTMLMediaElement.prototype.play = {
        play() {
            try {
                if (!this.isConnected) tell(document, new MouseEvent("hinagi:media", { relatedTarget: this }));
                else if (this.getRootNode() !== document) tell(this, new Event("hinagi:media", { composed: true }));
            } catch { /* Not ours to complain about. */ }
            return Reflect.apply(play, this, arguments);
        },
    }.play;

    if (!window.MediaSession) return;
    const handlers = {};
    const { setActionHandler } = MediaSession.prototype;
    MediaSession.prototype.setActionHandler = {
        setActionHandler(action, handler) {
            Reflect.apply(setActionHandler, this, arguments);
            if (action !== "previoustrack" && action !== "nexttrack") return;
            handlers[action] = handler;
            tell(document, new Event(`hinagi:${handler ? "offer" : "withdraw"}:${action}`));
        },
    }.setActionHandler;
    for (const action of ["previoustrack", "nexttrack"]) {
        document.addEventListener(`hinagi:do:${action}`, () => handlers[action]?.({ action }));
    }
})();
