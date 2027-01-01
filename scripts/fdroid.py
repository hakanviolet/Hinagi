#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""fdroid.py <apk> <folder>

Makes a repository for F-Droid that offers the given package, and puts it into a new folder. The package has to be named
like those on the releases page, and its date counts as the day it came out.

Takes F-Droid's tools (fdroid/requirements.txt), a JDK, and the key for the index:
  FDROID_KEY        a keystore with the alias "fdroid", in base64
  FDROID_PASSWORD   its password
"""

import base64
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from fdroidserver.common import get_apk_id
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
APP = "app.hinagi.browser"
CONFIG = """\
repo_url: https://hakanviolet.github.io/Hinagi/fdroid/repo
repo_name: Hinagi
repo_description: Hinagi, a browser for Android with a sidebar. This repository comes from the project itself.
repo_icon: icon.png
keystore: key.jks
repo_keyalias: fdroid
keystorepass: {env: FDROID_PASSWORD}
keypass: {env: FDROID_PASSWORD}
# The tool's own numbers, but with more room for what is new.
char_limits: {author: 256, name: 50, summary: 80, description: 4000, video: 256, whatsNew: 4000}
"""


def news(version):
    """What CHANGELOG.md says about a version, as plain text."""
    sections = re.split(r"^## (.+)\n", (ROOT / "CHANGELOG.md").read_text(), flags=re.MULTILINE)
    text = dict(zip(sections[1::2], sections[2::2])).get(version, "")
    return f"Hinagi {version}\n\n{text.replace('*', '').strip()}".strip() + "\n"


def draw_phones(folder):
    """Every picture on the website shows two phones next to each other. F-Droid wants them one by one."""
    folder.mkdir(parents=True)
    for name in ("sidebar-peek", "split-editor"):
        both = Image.open(ROOT / f"docs/screens/{name}.webp")
        middle = both.width // 2
        for side, left in enumerate((0, middle), start=1):
            phone = both.crop((left, 0, left + middle, both.height))
            phone.crop(phone.getbbox()).save(folder / f"{name}-{side}.png")


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    apk, target = Path(sys.argv[1]), Path(sys.argv[2])
    named = re.fullmatch(r"hinagi-([0-9.]+)-.+\.apk", apk.name)
    if not named:
        sys.exit(f"{apk.name} is not named like a release of Hinagi.")
    if target.exists():
        sys.exit(f"{target} is already there.")
    for secret in ("FDROID_KEY", "FDROID_PASSWORD"):
        if not os.environ.get(secret):
            sys.exit(f"{secret} is missing. The README tells how to make the key.")

    with tempfile.TemporaryDirectory() as folder:
        work = Path(folder)
        shutil.copytree(ROOT / "fdroid", work, dirs_exist_ok=True)
        (work / "repo/icons").mkdir(parents=True)
        shutil.copy(ROOT / "fdroid/icon.png", work / "repo/icons/icon.png")
        shutil.copy2(apk, work / "repo")

        texts = work / "metadata" / APP / "en-US"
        shutil.copy(ROOT / "fdroid/icon.png", texts / "icon.png")
        draw_phones(texts / "phoneScreenshots")
        (texts / "changelogs").mkdir()
        (texts / "changelogs/default.txt").write_text(news(named[1]))

        # What is new only gets into the index for a version that the metadata names.
        _, code, firefox = get_apk_id(str(apk))
        with (work / f"metadata/{APP}.yml").open("a") as metadata:
            metadata.write(f"Builds:\n  - versionName: {firefox}\n    versionCode: {code}\n    commit: v{named[1]}\n")

        for name, content in (
            ("config.yml", CONFIG.encode()),
            ("key.jks", base64.b64decode(re.sub(r"\s", "", os.environ["FDROID_KEY"]))),
        ):
            (work / name).touch(mode=0o600)
            (work / name).write_bytes(content)

        command = ["fdroid", "update", "--use-date-from-apk"]
        run = subprocess.run(command, cwd=work, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
        print(run.stdout)
        # The tool goes on after most errors, and just leaves out a text or a package with a wrong signature.
        if run.returncode or " ERROR: " in run.stdout:
            sys.exit("F-Droid's tool ran into an error.")
        if f'"/{apk.name}"' not in (work / "repo/index-v2.json").read_text():
            sys.exit(f"{apk.name} did not get into the repository.")
        shutil.rmtree(work / "repo/status", ignore_errors=True)
        shutil.copytree(work / "repo", target)


main()
