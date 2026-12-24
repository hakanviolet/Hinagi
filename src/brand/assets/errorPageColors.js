/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

/**
 * Puts the colors of the Space in front on an error page. They are part of its address, once for the light theme and
 * once for the dark one.
 */
{
  const address = new URLSearchParams(document.documentURI.split("?")[1]);
  const names = ["panel", "ink", "muted", "raised", "accent", "on-accent"];
  for (const time of ["day", "night"]) {
    const colors = (address.get(time) ?? "").split(".");
    names.forEach((name, index) => {
      if (/^[0-9a-f]{6}$/.test(colors[index])) {
        document.documentElement.style.setProperty(
          `--${time}-${name}`,
          `#${colors[index]}`
        );
      }
    });
  }
}
