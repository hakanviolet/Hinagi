#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Write what was changed in engine/ back to patches/, one patch for each of Firefox's files.

Files that are only taken out are listed in fork.json instead.
"""

import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PATCHES = ROOT / "patches"


def git(*arguments):
    return subprocess.run(
        ["git", "-C", ROOT / "engine", *arguments], check=True, capture_output=True
    ).stdout


def main():
    changed = git("diff", "pristine", "--name-only", "--diff-filter=AM", "-z").decode().split("\0")
    wanted = {PATCHES / f"{name}.patch": name for name in changed if name}
    for path in PATCHES.rglob("*.patch"):
        if path not in wanted:
            path.unlink()
    for path, name in wanted.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(git("diff", "--no-color", "--no-ext-diff", "pristine", "--", name))
    for folder in sorted((p for p in PATCHES.rglob("*") if p.is_dir()), reverse=True):
        if not any(folder.iterdir()):
            folder.rmdir()
    print(f"{len(wanted)} patches")


if __name__ == "__main__":
    main()
