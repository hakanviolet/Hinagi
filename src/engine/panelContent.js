/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

"use strict";

const { setTimeout } = ChromeUtils.importESModule("resource://gre/modules/Timer.sys.mjs");

// Shorter than anyone would notice, and long enough for a page that never stops moving.
const PAUSE = 100;

let told = 0;
let isPausing = false;

/**
 * How far down the page reaches in its window. If that is not enough for all of it, more than the window has.
 *
 * @returns {number} 0 as long as there is nothing to see.
 */
function measure() {
  const { document, innerHeight, innerWidth, scrollMaxY, windowUtils } = content;
  const { body, documentElement: root } = document;
  // Some pages are transparent until they are complete.
  if (document.readyState === "loading" || !(body ?? root).checkVisibility({ opacityProperty: true })) {
    return 0;
  }
  if (scrollMaxY > 0) {
    return innerHeight + 1;
  }

  const bottom = element => element.getBoundingClientRect().bottom;
  const elements = [
    ...windowUtils.nodesFromRect(0, 0, 0, innerWidth, innerHeight, 0, true, true, false),
  ].filter(node => node.getBoundingClientRect && node !== root && node !== body);
  if (!elements.length) {
    return 0;
  }

  const end = Math.max(...elements.map(bottom));
  if (bottom(root) < innerHeight) {
    return Math.max(end, bottom(root));
  }
  // Many pages stretch over all of their window, whatever there is on them.
  const { marginBottom, paddingBottom } = content.getComputedStyle(body ?? root);
  return end + parseFloat(marginBottom) + parseFloat(paddingBottom);
}

function tell() {
  // The page may be gone by now.
  if (!content) {
    return;
  }
  // A page that was not made for phones is shown smaller than it is.
  const scale = content.devicePixelRatio * Math.min(1, content.windowUtils.getResolution());
  const height = Math.ceil(measure() * scale);
  if (height && height !== told) {
    told = height;
    sendAsyncMessage("Hinagi:PanelHeight", height);
  }
}

function onChange() {
  if (isPausing) {
    return;
  }
  isPausing = true;
  tell();
  setTimeout(() => {
    isPausing = false;
    tell();
  }, PAUSE);
}

/** Panels from the desktop get a window that fits around them. As a page they would be laid out for a whole screen. */
function onLoaded({ target }) {
  if (target !== content.document || target.querySelector("meta[name=viewport i]")) {
    return;
  }
  const meta = target.createElement("meta");
  meta.name = "viewport";
  meta.content = "width=device-width";
  target.head?.append(meta);
}

addEventListener("DOMContentLoaded", onLoaded);
// Whatever changes the height of a page has to be drawn as well.
addEventListener("MozAfterPaint", onChange);
// A page one goes back to keeps this script, but by now the panel fits around another page.
addEventListener("pageshow", () => {
  told = 0;
  tell();
});
