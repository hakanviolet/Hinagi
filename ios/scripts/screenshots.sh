#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Opens build/Hinagi.app in a simulator and takes pictures of it into build/screenshots/. Takes the name of the device,
# or "iPad" for whichever large one there is.
set -euo pipefail
cd "$(dirname "$0")/.."

device=${1:-iPhone 18 Pro}
if [ "$device" = iPad ]; then
    devices=$(xcrun simctl list devices available)
    device=$(sed -n 's/^ *\(iPad Pro 1[13]-inch.*\) ([0-9A-F-]*) .*/\1/p' <<< "$devices" | sort -r | sed -n 1p)
    [ -n "$device" ] || { echo "There is no iPad" >&2; exit 1; }
fi
app=build/Hinagi.app
bundle=$(/usr/libexec/PlistBuddy -c "Print CFBundleIdentifier" "$app/Info.plist")
mkdir -p build/screenshots

scheme=$(/usr/libexec/PlistBuddy -c "Print CFBundleURLTypes:0:CFBundleURLSchemes:1" "$app/Info.plist")

# Every step is logged with the seconds that have passed.
PS4='+ ${SECONDS}s '
set -x
xcrun simctl boot "$device" 2>/dev/null || true
xcrun simctl bootstatus "$device" -b > /dev/null
# iOS would ask whether the address may be opened in Hinagi, and nobody is there to answer.
xcrun simctl spawn "$device" defaults write com.apple.launchservices.schemeapproval \
    "com.apple.CoreSimulator.CoreSimulatorBridge-->$scheme" -string "$bundle"
xcrun simctl install "$device" "$app"

shoot() { # name, seconds to wait
    sleep "$2"
    xcrun simctl io "$device" screenshot "build/screenshots/$1.png"
}
opened() {
    local running
    running=$(xcrun simctl spawn "$device" launchctl list)
    [[ $running == *"$bundle"* ]] || { echo "Hinagi is not running" >&2; exit 1; }
}

# Changes the file where Hinagi keeps the Spaces, while it is not running.
change() { # a line of Python about the layout
    local spaces
    spaces="$(xcrun simctl get_app_container "$device" "$bundle" data)/Library/Application Support/hinagi/spaces.json"
    python3 -c "
import json, sys
layout = json.load(open(sys.argv[1]))
home, other = [space['id'] for space in layout['spaces'][:2]]
$1
json.dump(layout, open(sys.argv[1], 'w'))" "$spaces"
}
visit() { # part of the app, name
    sleep 10
    xcrun simctl openurl "$device" "$scheme://deep-link?url=homepanel/$1"
    shoot "$2" 10
    opened
}
again() { # arguments for the app
    xcrun simctl terminate "$device" "$bundle" 2>/dev/null || true
    xcrun simctl launch "$device" "$bundle" "$@"
}
turkish=(-AppleLanguages "(tr)" -AppleLocale tr_TR)
[[ $device == iPad* ]] && suffix=-ipad || suffix=

xcrun simctl ui "$device" appearance light
xcrun simctl launch "$device" "$bundle"
shoot "start$suffix" 30
opened
xcrun simctl openurl "$device" "$scheme://open-url?url=https%3A%2F%2Fexample.com"
shoot "page$suffix" 20
opened
xcrun simctl openurl "$device" "$scheme://open-url?url=https%3A%2F%2Fwww.wikipedia.org"
sleep 15
xcrun simctl terminate "$device" "$bundle"

change "
def pin(name, url, space, folder=None):
    places = {'spaceId': space, 'folderId': folder}
    return {'id': name, 'title': name, 'url': url} | {key: value for key, value in places.items() if value}
layout['folders'] = [
    {'id': 'reading', 'name': 'Reading', 'spaceId': home},
    {'id': 'holidays', 'name': 'Holidays', 'spaceId': home, 'isOpen': False},
]
layout['pins'] = [
    pin('GitHub', 'https://github.com', None),
    pin('Mozilla', 'https://www.mozilla.org', None),
    pin('MDN', 'https://developer.mozilla.org', None),
    pin('Apple', 'https://www.apple.com', home),
    pin('Swift', 'https://www.swift.org', home, 'reading'),
    pin('WebKit', 'https://webkit.org', home, 'reading'),
    pin('OpenStreetMap', 'https://www.openstreetmap.org', home, 'holidays'),
]"

if [[ $device == iPad* ]]; then
    again
    shoot docked-ipad 25
    opened
    visit space-editor space-editor-ipad
    again
    visit split-view split-view-ipad
    xcrun simctl terminate "$device" "$bundle"

    xcrun simctl spawn "$device" defaults write "$bundle" hinagi.compact -bool true
    xcrun simctl launch "$device" "$bundle"
    shoot compact-ipad 20
    opened
    xcrun simctl terminate "$device" "$bundle"
    xcrun simctl spawn "$device" defaults delete "$bundle" hinagi.compact

    change "layout |= {'activeId': other, 'homes': {}, 'recent': {}, 'windows': {}, 'splits': []}"
    xcrun simctl ui "$device" appearance dark
    xcrun simctl launch "$device" "$bundle" "${turkish[@]}"
    sleep 15
    xcrun simctl openurl "$device" "$scheme://deep-link?url=homepanel/new-tab"
    shoot dark-turkish-ipad 10
    opened
    exit 0
fi

xcrun simctl launch "$device" "$bundle"
visit sidebar sidebar
again
visit page-menu page-menu
again
visit peek peek
again
visit space-editor space-editor
again
visit split-view split-view
again
visit sidebar sidebar-pair
xcrun simctl terminate "$device" "$bundle"

change "
import time
def archived(title, url, space, hours):
    seen = round((time.time() - hours * 3600) * 1000)
    return {'id': title, 'title': title, 'url': url, 'spaceId': space, 'seenAt': seen}
layout['archiveAfter'] = 24
layout['archive'] = [
    archived('Swift.org - Welcome to Swift.org', 'https://www.swift.org', home, 26),
    archived('OpenStreetMap', 'https://www.openstreetmap.org', home, 50),
    archived('WebKit', 'https://webkit.org', other, 75),
    archived('MDN Web Docs', 'https://developer.mozilla.org', other, 200),
]"
xcrun simctl launch "$device" "$bundle"
visit archive archive
xcrun simctl terminate "$device" "$bundle"

change "layout |= {'activeId': other, 'homes': {}, 'recent': {}, 'windows': {}, 'splits': []}"
xcrun simctl launch "$device" "$bundle"
sleep 10
xcrun simctl openurl "$device" "$scheme://deep-link?url=homepanel/new-tab"
shoot space 10
opened
xcrun simctl terminate "$device" "$bundle"

xcrun simctl ui "$device" appearance dark
xcrun simctl launch "$device" "$bundle" "${turkish[@]}"
shoot dark-turkish 20
opened
visit sidebar sidebar-dark-turkish
again "${turkish[@]}"
visit space-editor space-editor-dark-turkish
again "${turkish[@]}"
visit archive archive-dark-turkish
again "${turkish[@]}"
sleep 5
xcrun simctl openurl "$device" "$scheme://open-url?url=https%3A%2F%2Fexample.com"
visit page-menu page-menu-dark-turkish
xcrun simctl terminate "$device" "$bundle"
shoot icon 5
