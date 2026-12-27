#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Opens build/Hinagi.app in a simulator and takes pictures of it into build/screenshots/.
set -euo pipefail
cd "$(dirname "$0")/.."

device=${1:-iPhone 18 Pro}
app=build/Hinagi.app
bundle=$(/usr/libexec/PlistBuddy -c "Print CFBundleIdentifier" "$app/Info.plist")
mkdir -p build/screenshots

scheme=$(/usr/libexec/PlistBuddy -c "Print CFBundleURLTypes:0:CFBundleURLSchemes:1" "$app/Info.plist")
udid=$(xcrun simctl list devices available -j | python3 -c "
import json, sys
print(next(d['udid'] for r in json.load(sys.stdin)['devices'].values() for d in r if d['name'] == sys.argv[1]))" "$device")

# iOS would ask whether the address may be opened in Hinagi, and nobody is there to answer.
xcrun simctl shutdown "$udid" 2>/dev/null || true
approvals="$HOME/Library/Developer/CoreSimulator/Devices/$udid/data/Library/Preferences/com.apple.launchservices.schemeapproval.plist"
mkdir -p "$(dirname "$approvals")"
python3 -c "
import plistlib, sys
plistlib.dump({'com.apple.CoreSimulator.CoreSimulatorBridge-->' + sys.argv[2]: sys.argv[3]}, open(sys.argv[1], 'wb'))" "$approvals" "$scheme" "$bundle"

device=$udid
xcrun simctl boot "$device"
xcrun simctl bootstatus "$device" -b > /dev/null
xcrun simctl install "$device" "$app"

shoot() { # name, seconds to wait
    sleep "$2"
    xcrun simctl io "$device" screenshot "build/screenshots/$1.png"
}
opened() {
    xcrun simctl spawn "$device" launchctl list | grep -q "$bundle" || { echo "Hinagi is not running" >&2; exit 1; }
}

xcrun simctl ui "$device" appearance light
xcrun simctl launch "$device" "$bundle"
shoot start 30
opened
xcrun simctl openurl "$device" "$scheme://open-url?url=https%3A%2F%2Fexample.com"
shoot page 20
opened
xcrun simctl terminate "$device" "$bundle"

# Another Space, in the file where Hinagi keeps them.
spaces="$(xcrun simctl get_app_container "$device" "$bundle" data)/Library/Application Support/hinagi/spaces.json"
python3 -c "
import json, sys
layout = json.load(open(sys.argv[1]))
layout |= {'activeId': layout['spaces'][1]['id'], 'homes': {}, 'recent': {}}
json.dump(layout, open(sys.argv[1], 'w'))" "$spaces"
xcrun simctl launch "$device" "$bundle"
sleep 10
xcrun simctl openurl "$device" "$scheme://deep-link?url=homepanel/new-tab"
shoot space 10
opened
xcrun simctl terminate "$device" "$bundle"

xcrun simctl ui "$device" appearance dark
xcrun simctl launch "$device" "$bundle" -AppleLanguages "(tr)" -AppleLocale tr_TR
shoot dark-turkish 20
opened
xcrun simctl terminate "$device" "$bundle"
shoot icon 5
