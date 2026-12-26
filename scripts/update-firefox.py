#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""update-firefox.py [version]

Writes another version of Firefox to fork.json, the current one unless told otherwise. A beta like 163.0b7 will do, too.
Its source ends up in downloads/, where bootstrap.sh finds it. If Hinagi's own version is out already, that is raised as well.
"""

import json
import re
import shutil
import subprocess
import sys
import tarfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CURRENT = "https://product-details.mozilla.org/1.0/mobile_versions.json"
RELEASE = "https://archive.mozilla.org/pub/firefox/releases/{}/"

# Files in Firefox's source that name what is needed to build it.
STAMP = "sourcestamp.txt"
PACKAGES = "python/mozboot/mozboot/android-packages.txt"
REQUIREMENTS = "third_party/python/requirements.txt"


def read(url):
    with urllib.request.urlopen(url, timeout=60) as response:
        return response.read().decode()


def download(url, path):
    if path.exists():
        return
    path.parent.mkdir(exist_ok=True)
    part = path.with_name(path.name + ".part")
    with urllib.request.urlopen(url, timeout=60) as response, part.open("wb") as file:
        shutil.copyfileobj(response, file)
    part.rename(path)


def look_into(archive):
    wanted = {STAMP, PACKAGES, REQUIREMENTS}
    found = {}
    with tarfile.open(archive, "r|xz") as source:
        for member in source:
            name = member.name.partition("/")[2]
            if name in wanted:
                found[name] = source.extractfile(member).read().decode()
                if len(found) == len(wanted):
                    return found
    sys.exit(f"Not in the source of Firefox: {', '.join(wanted - found.keys())}")


def only(pattern, text):
    match = re.search(pattern, text, re.MULTILINE)
    return match[1] if match else sys.exit(f"Firefox's source has nothing like {pattern}")


def is_out(version):
    tag = f"refs/tags/v{version}"
    listed = subprocess.run(["git", "-C", ROOT, "ls-remote", "--tags", "origin", tag], check=True, capture_output=True)
    return bool(listed.stdout)


def replace(text, changes):
    for old, new in changes.items():
        text = text.replace(old, new)
    return text


def main():
    path = ROOT / "fork.json"
    text = path.read_text()
    fork = json.loads(text)
    firefox, android = fork["firefox"], fork["android"]
    version = sys.argv[1] if len(sys.argv) > 1 else json.loads(read(CURRENT))["version"]
    if not re.fullmatch(r"\d+(\.\d+)+(b\d+)?", version):
        sys.exit(f"Not a version of Firefox: {version}")
    if version == firefox["version"]:
        sys.exit(f"Already on Firefox {version}")

    name = f"source/firefox-{version}.source.tar.xz"
    sums = read(RELEASE.format(version) + "SHA256SUMS")
    sha256 = only(rf"^([0-9a-f]{{64}})  {re.escape(name)}$", sums)
    archive = ROOT / "downloads" / f"firefox-{version}.source.tar.xz"
    print(f"downloading Firefox {version} (about 830 MB)", flush=True)
    download(RELEASE.format(version) + name, archive)
    files = look_into(archive)

    glean_parser = only(r"^glean-parser==(\S+)", files[REQUIREMENTS])
    build_tools = only(r"^build-tools;(.+)$", files[PACKAGES])
    in_readmes = {
        firefox["version"]: version,
        android["platform"]: only(r"^(platforms;.+)$", files[PACKAGES]),
        f"build-tools;{android['buildTools']}": f"build-tools;{build_tools}",
    }
    in_fork = {
        **in_readmes,
        f'"channel": "{firefox["channel"]}"': f'"channel": "{"beta" if "b" in version else "release"}"',
        firefox["buildId"]: only(r"^(\d{14})$", files[STAMP]),
        firefox["sha256"]: sha256,
        f'"buildTools": "{android["buildTools"]}"': f'"buildTools": "{build_tools}"',
        f'"gleanParser": "{fork["gleanParser"]}"': f'"gleanParser": "{glean_parser}"',
    }
    text = replace(text, in_fork)
    if is_out(fork["version"]):
        start, _, last = fork["version"].rpartition(".")
        text = text.replace(f'"version": "{fork["version"]}"', f'"version": "{start}.{int(last) + 1}"')
    path.write_text(text)
    for readme in ROOT.glob("README*.md"):
        readme.write_text(replace(readme.read_text(), in_readmes))
    print(f"Firefox {firefox['version']} -> {version}, Hinagi {json.loads(text)['version']}")


if __name__ == "__main__":
    main()
