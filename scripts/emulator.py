#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Uses Hinagi in a running emulator and takes pictures of it with real pages.

emulator.py <apk for x86_64> <folder for the pictures>

The emulator has to be one without Google Play, because the sites in the sidebar are written to the app's own files.
Next to each picture lies a list of what is on the screen, to look things up when something is not found.
"""

import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ElementTree
from pathlib import Path

APP = "app.hinagi.browser"
HOME = f"/data/data/{APP}"
WIKI = "https://en.wikipedia.org/wiki/"

apk, pictures = sys.argv[1], Path(sys.argv[2])
pictures.mkdir(parents=True, exist_ok=True)


def adb(*arguments, check=True):
    return subprocess.run(["adb", *arguments], check=check, stdout=subprocess.PIPE, timeout=300).stdout


def shell(command, check=True):
    return adb("shell", command, check=check).decode(errors="replace")


def screen():
    """Everything on the screen as pairs of its text and its bounds."""
    for _ in range(8):
        shell("rm -f /sdcard/screen.xml; uiautomator dump /sdcard/screen.xml", check=False)
        dump = shell("cat /sdcard/screen.xml", check=False)
        if dump.startswith("<?xml"):
            found = []
            for node in ElementTree.fromstring(dump).iter("node"):
                bounds = [int(number) for number in re.findall(r"-?\d+", node.get("bounds"))]
                for text in {node.get("text"), node.get("content-desc")} - {"", None}:
                    found.append((text, bounds))
            return found
        time.sleep(2)
    raise SystemExit("The screen cannot be read")


def find(text, seconds=30, last=False):
    end = time.time() + seconds
    while True:
        found = [bounds for name, bounds in screen() if re.fullmatch(text, name) and bounds[2] > bounds[0]]
        if found:
            left, top, right, bottom = found[-1 if last else 0]
            return (left + right) // 2, (top + bottom) // 2
        if time.time() > end:
            shoot("missing")
            raise SystemExit(f"Not on the screen: {text}")
        time.sleep(1)


def tap(text, **options):
    x, y = find(text, **options)
    shell(f"input tap {x} {y}")
    time.sleep(1.5)


def hold(text, **options):
    x, y = find(text, **options)
    shell(f"input swipe {x} {y} {x} {y} 1200")
    time.sleep(1.5)


def shoot(name):
    (pictures / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    lines = [f"{bounds} {text}" for text, bounds in screen()]
    (pictures / f"{name}.txt").write_text("\n".join(lines) + "\n")
    print("took", name, flush=True)


def visit(url, seconds=12):
    shell(f"am start -W -a android.intent.action.VIEW -d '{url}' -p {APP}")
    time.sleep(seconds)


def field(depth, *tints, texture="GRAIN", strength=0.4):
    tints = [{"hue": hue, "vivid": vivid} for hue, vivid in tints]
    return {"tints": tints, "depth": depth, "texture": texture, "textureStrength": strength}


def pin(url, title, space=None, folder=None):
    return {"id": title, "url": url, "title": title, "spaceId": space, "folderId": folder}


# The same colours as Preset.DAWN, TIDE and HARVEST.
LAYOUT = {
    "spaces": [
        {"id": "personal", "name": "Personal", "symbol": "SUN", "field": field(0.72, (52, 0.92), (18, 0.7), (300, 0.55))},
        {"id": "work", "name": "Work", "symbol": "WORK", "field": field(0.66, (205, 0.8), (168, 0.6))},
        {"id": "trip", "name": "Japan", "symbol": "⛩️",
         "field": field(0.66, (86, 0.88), (58, 0.75), texture="LINEN", strength=0.3)},
    ],
    "activeId": "personal",
    "folders": [{"id": "reading", "name": "Reading", "spaceId": "personal"}],
    "pins": [
        pin("https://www.wikipedia.org/", "Wikipedia"),
        pin("https://github.com/", "GitHub"),
        pin("https://www.reddit.com/", "Reddit"),
        pin("https://www.youtube.com/", "YouTube"),
        pin("https://news.ycombinator.com/", "Hacker News", "personal", "reading"),
        pin("https://www.theguardian.com/", "The Guardian", "personal", "reading"),
        pin("https://www.openstreetmap.org/", "OpenStreetMap", "personal"),
    ],
}


def seed():
    """Puts the Spaces and sites into the app while it is not running."""
    shell(f"am force-stop {APP}")
    layout = pictures / "spaces.json"
    layout.write_text(json.dumps(LAYOUT))
    adb("push", str(layout), "/data/local/tmp/spaces.json")
    layout.unlink()
    owner = shell(f"stat -c %u:%g {HOME}").strip()
    shell(f"mkdir -p {HOME}/files/hinagi && cp /data/local/tmp/spaces.json {HOME}/files/hinagi/spaces.json"
          f" && chown -R {owner} {HOME}/files && restorecon -R {HOME}/files")


adb("wait-for-device")
adb("root")
adb("wait-for-device")
# A status bar like in the pictures of other apps.
shell("settings put global sysui_demo_allowed 1")
for command in ("enter", "clock -e hhmm 0941", "battery -e level 100 -e plugged false", "notifications -e visible false",
                "network -e wifi show -e level 4 -e fully true", "network -e mobile hide"):
    shell(f"am broadcast -a com.android.systemui.demo -e command {command}")
adb("install", "-r", "-g", apk)

# The first start creates the app's files.
shell(f"monkey -p {APP} -c android.intent.category.LAUNCHER 1")
time.sleep(25)
shoot("first-start")
seed()

for page in ("Origami", "Hokusai", "Kyoto"):
    visit(WIKI + page, seconds=20)
shoot("page")

tap("Show the sidebar")
time.sleep(3)
shoot("sidebar")

hold("Hokusai.*", last=True)
shoot("tab-menu")
tap("Open in split view")
time.sleep(8)
shoot("split")

tap("Show the sidebar")
time.sleep(2)
shoot("sidebar-split")
tap("Options for Personal")
tap("Edit Space")
time.sleep(2)
shoot("editor")
tap("Done")

visit(WIKI + "Washi", seconds=15)
hold("paper", last=False)
shoot("link-menu")
tap("Peek")
time.sleep(12)
shoot("peek")
