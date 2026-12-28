#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""update-firefox.py [version]    writes another version of Firefox for iOS to fork.json, the current one unless told
                               otherwise. Its source ends up in downloads/, where bootstrap.sh finds it
update-firefox.py --current    only prints the version that is in the App Store

To move to a new version by hand, run this and do not commit fork.json yet: the patches are for the version in the last
commit. Then move engine/ away and run bootstrap.sh. It merges the patches with Mozilla's changes and names those that do
not fit. Fix these files in engine/, where <<<<<<< marks what both have changed, and run export-patches.sh.

Hinagi's own version stays as it is. TestFlight tells builds apart by their number.
"""

import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
# Mozilla's lists of versions leave out iOS, and a tag is there some days before the App Store has the app.
CURRENT = "https://itunes.apple.com/lookup?id=989804926&country=us"
SOURCE = "https://codeload.github.com/mozilla-mobile/firefox-ios/tar.gz/refs/tags/firefox-v{}"
SERVICES = "https://github.com/mozilla/application-services"
NIMBUS = "https://raw.githubusercontent.com/mozilla/application-services/{}/components/nimbus/ios/scripts/nimbus-fml.sh"


def read(url):
    """GitHub is too busy now and then, so this tries for about a minute."""
    command = ["curl", "--fail", "--location", "--silent", "--show-error", "--retry", "6", "--connect-timeout", "20", url]
    result = subprocess.run(command, stdout=subprocess.PIPE)
    return result.stdout if result.returncode == 0 else sys.exit(f"error: cannot download {url}")


def checked(version):
    return version if re.fullmatch(r"\d+(\.\d+)+", version) else sys.exit(f"Not a version of Firefox: {version}")


def current():
    apps = json.loads(read(CURRENT))["results"]
    return checked(apps[0]["version"]) if apps else sys.exit("Firefox is not in the App Store")


def keep(content, name):
    """Puts a file where bootstrap.sh looks for it. Returns its checksum."""
    folder = ROOT / "downloads"
    folder.mkdir(exist_ok=True)
    (folder / name).write_bytes(content)
    return hashlib.sha256(content).hexdigest()


def main():
    path = ROOT / "fork.json"
    text = path.read_text()
    fork = json.loads(text)
    old = fork["firefox"]
    version = checked(sys.argv[1]) if len(sys.argv) > 1 else current()
    if version == old["version"]:
        sys.exit(f"Already on Firefox {version}")

    print(f"downloading Firefox for iOS {version} (about 90 MB)", flush=True)
    source = SOURCE.format(version)
    changes = {
        old["source"]: source,
        old["sha256"]: keep(read(source), f"firefox-ios-{version}.tar.gz"),
        f'"version": "{old["version"]}"': f'"version": "{version}"',
    }

    # Mozilla takes whatever version of this script is current when it builds Firefox.
    listed = subprocess.run(["git", "ls-remote", SERVICES, "HEAD"], check=True, capture_output=True, text=True)
    script = NIMBUS.format(listed.stdout.split()[0])
    content = read(script)
    sha256 = hashlib.sha256(content).hexdigest()
    if sha256 != fork["nimbusScript"]["sha256"]:
        changes[fork["nimbusScript"]["source"]] = script
        changes[fork["nimbusScript"]["sha256"]] = keep(content, f"nimbus-fml-{sha256[:12]}.sh")

    for before, after in changes.items():
        if text.count(before) != 1:
            sys.exit(f"fork.json does not have {before} exactly once")
        text = text.replace(before, after)
    path.write_text(text)
    print(f"Firefox {old['version']} -> {version}")


if __name__ == "__main__":
    if sys.argv[1:] == ["--current"]:
        print(current())
    else:
        main()
