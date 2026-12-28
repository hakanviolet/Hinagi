#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Print what the app or an extension may do, the way it goes into its signature: entitlements.py BUNDLE TEAM"""

import json
import plistlib
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = ROOT / "engine/firefox-ios"
FORK = json.loads((ROOT / "fork.json").read_text())

# By the end of the bundle's identifier. The other extensions share one file. ActionExtension only hands an address to the
# app, so it gets to see nothing of what the app keeps.
FILES = {
    "": "Client/Entitlements/FirefoxApplication.entitlements",
    ".CredentialProvider": "CredentialProvider/CredentialProviderFirefox.entitlements",
}
SHARED = "Extensions/Entitlements/Firefox.entitlements"


def filled(value, team):
    if isinstance(value, list):
        return [filled(item, team) for item in value]
    return value.replace("$(AppIdentifierPrefix)", f"{team}.") if isinstance(value, str) else value


def main():
    bundle, team = sys.argv[1:]
    identifier = plistlib.loads((Path(bundle) / "Info.plist").read_bytes())["CFBundleIdentifier"]
    if not (identifier + ".").startswith(FORK["bundleId"] + "."):
        sys.exit(f"entitlements.py: {identifier} is not a part of {FORK['bundleId']}")
    part = identifier.removeprefix(FORK["bundleId"])
    file = APP / FILES.get(part, SHARED)
    allowed = {} if part == ".ActionExtension" else plistlib.loads(file.read_bytes())
    wanted = {key: filled(value, team) for key, value in allowed.items()}
    # Apple has to agree to this one first, and without its consent the app could not be signed at all.
    if not FORK["mayBeDefaultBrowser"]:
        wanted.pop("com.apple.developer.web-browser", None)

    sys.stdout.write(plistlib.dumps(wanted).decode())


if __name__ == "__main__":
    main()
