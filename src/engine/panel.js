/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

"use strict";

// What an extension shows when its icon is tapped lies on a small card, and only the engine knows how high that has to
// be. This runs next to the engine's own scripts for extensions, all of which share one scope.
extensions.on("extension-browser-inserted", (_event, browser) => {
  if (browser.getAttribute("webextension-view-type") !== "popup") {
    return;
  }

  const listen = () => {
    const { messageManager } = browser;
    messageManager.addMessageListener("Hinagi:PanelHeight", ({ data }) =>
      browser.documentGlobal.WindowEventDispatcher.sendRequest("Hinagi:PanelHeight", { height: data })
    );
    messageManager.loadFrameScript("chrome://hinagi/content/panelContent.js", false);
  };

  // Extensions have a process of their own. The panel only moves there once it loads their page.
  browser.addEventListener("DidChangeBrowserRemoteness", listen);
  listen();
});
