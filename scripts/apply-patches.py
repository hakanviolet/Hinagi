#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Apply patches/ to a fresh engine/.

If fork.json names another version of Firefox than the last commit, the patches were made for that one. Those that no
longer fit are then merged with what Mozilla has changed since. For that the old version of each file is downloaded.
"""

import json
import subprocess
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PATCHES = ROOT / "patches"
OLD_FILE = "https://raw.githubusercontent.com/mozilla-firefox/firefox/FIREFOX_{}_RELEASE/{}"


def git(*arguments, **options):
    return subprocess.run(["git", "-C", ROOT / "engine", *arguments], capture_output=True, **options)


def version_of_patches():
    last = subprocess.run(["git", "-C", ROOT, "show", "HEAD:fork.json"], capture_output=True)
    return json.loads(last.stdout)["firefox"]["version"] if last.returncode == 0 else None


def merge(patch, name, version):
    """Leaves conflict markers in the file if both have changed the same place."""
    with urllib.request.urlopen(OLD_FILE.format(version.replace(".", "_"), name), timeout=60) as response:
        git("hash-object", "-w", "--stdin", input=response.read(), check=True)
    return git("apply", "--3way", patch).returncode == 0


def main():
    old = version_of_patches()
    is_new = old not in (None, json.loads((ROOT / "fork.json").read_text())["firefox"]["version"])
    added, merged, failed = [], [], []
    for patch in sorted(PATCHES.rglob("*.patch")):
        name = str(patch.relative_to(PATCHES).with_suffix(""))
        adds = b"\nnew file mode " in patch.read_bytes()
        if git("apply", patch).returncode == 0:
            if adds:
                added.append(name)
        elif is_new and not adds and merge(patch, name, old):
            merged.append(name)
        else:
            failed.append(name)

    # Merging stages files. Files that are new have to be known to Git, or export-patches.py would not see them.
    git("reset", "--quiet")
    if added:
        git("add", "--force", "--intent-to-add", "--", *added, check=True)
    for name in merged:
        print(f"merged: {name}")
    for name in failed:
        print(f"does not fit: {name}")
    if failed:
        sys.exit(
            f"{len(failed)} patches do not fit. Change those files in engine/ by hand, "
            "then run scripts/prepare.py and scripts/export-patches.py."
        )


if __name__ == "__main__":
    main()
