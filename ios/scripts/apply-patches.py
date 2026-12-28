#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Apply patches/ to a fresh engine/.

If fork.json names another version of Firefox than the last commit, the patches were made for that one. Those that no
longer fit are then merged with what Mozilla has changed since. For that the old version is downloaded as well, and turned
into Hinagi the way it was in the last commit, because that is what the patches were made from.
"""

import hashlib
import io
import json
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PATCHES = ROOT / "patches"


def git(*arguments, **options):
    return subprocess.run(["git", "-C", ROOT / "engine", *arguments], capture_output=True, **options)


def firefox_of_patches():
    last = subprocess.run(["git", "-C", ROOT, "show", "HEAD:./fork.json"], capture_output=True)
    return json.loads(last.stdout)["firefox"] if last.returncode == 0 else None


def download(firefox):
    path = ROOT / "downloads" / f"firefox-ios-{firefox['version']}.tar.gz"
    if not path.exists():
        part = path.with_name(path.name + ".part")
        subprocess.run(
            ["curl", "--fail", "--location", "--silent", "--show-error", "--retry", "6", "--output", part, firefox["source"]],
            check=True,
        )
        part.rename(path)
    if hashlib.sha256(path.read_bytes()).hexdigest() != firefox["sha256"]:
        sys.exit(f"{path} is not what fork.json says")
    return path


def remember_old_files(names, firefox):
    """Gives engine/ the files the patches were made from, so that Git can merge."""
    print(f"unpacking Firefox {firefox['version']} to compare", flush=True)
    archive = download(firefox)
    with tempfile.TemporaryDirectory() as folder:
        source = Path(folder, "source")
        source.mkdir()
        subprocess.run(
            ["tar", "-xzf", archive, "-C", source, "--strip-components=1", "--exclude=*/focus-ios"], check=True,
        )
        last = subprocess.run(
            ["git", "archive", "HEAD", "fork.json", "brand", "scripts/brand.py"], cwd=ROOT, check=True, capture_output=True,
        )
        with tarfile.open(fileobj=io.BytesIO(last.stdout)) as files:
            files.extractall(Path(folder, "last"), filter="data")
        subprocess.run([sys.executable, Path(folder, "last/scripts/brand.py"), source], check=True)
        for name in names:
            if (source / name).is_file():
                git("hash-object", "-w", "--no-filters", source / name, check=True)


def main():
    old = firefox_of_patches()
    is_new = old and old["version"] != json.loads((ROOT / "fork.json").read_text())["firefox"]["version"]
    patches = {str(path.relative_to(PATCHES).with_suffix("")): path for path in sorted(PATCHES.rglob("*.patch"))}
    failed = [name for name, patch in patches.items() if git("apply", patch).returncode]
    merged = []
    if failed and is_new:
        remember_old_files(failed, old)
        # This leaves conflict markers in the file if both have changed the same place.
        merged = [name for name in failed if git("apply", "--3way", patches[name]).returncode == 0]
        failed = [name for name in failed if name not in merged]

    # Merging stages files. Files that are new have to be known to Git, or export-patches.sh would not see them.
    git("reset", "--quiet")
    git("add", "--all", "--intent-to-add", check=True)
    for name in merged:
        print(f"merged: {name}")
    for name in failed:
        print(f"does not fit: {name}")
    if failed:
        sys.exit(f"{len(failed)} patches do not fit. Change those files in engine/ by hand, then run scripts/export-patches.sh.")


if __name__ == "__main__":
    main()
