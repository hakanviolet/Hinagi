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

xcrun simctl boot "$device" 2>/dev/null || true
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
xcrun simctl openurl "$device" "hinagi-debug://open-url?url=https%3A%2F%2Fexample.com"
shoot page 20
opened
xcrun simctl terminate "$device" "$bundle"

xcrun simctl ui "$device" appearance dark
xcrun simctl launch "$device" "$bundle" -AppleLanguages "(tr)" -AppleLocale tr_TR
shoot dark-turkish 20
opened
xcrun simctl terminate "$device" "$bundle"
shoot icon 5
