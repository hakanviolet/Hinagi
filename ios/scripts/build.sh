#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Builds Hinagi for the simulator. The app ends up in build/. Needs a Mac with Xcode.
#
# With "test" it runs Hinagi's own tests instead, on the simulator in DESTINATION. With "gestures" it runs those that use
# the app the way a hand would, and leaves their pictures in build/gestures/.
set -euo pipefail
cd "$(dirname "$0")/.."

mkdir -p build
# No certificate is needed for the simulator, but without a signature the app and its extensions could not share files.
own() { # folder, target
    sed -n "s/^final class \(.*\): .*/-only-testing:$2\/\1/p" "$1"/*.swift
}
if [ "${1:-build}" = test ]; then
    action=(test -testPlan UnitTest $(own tests ClientTests))
elif [ "${1:-build}" = gestures ]; then
    rm -rf build/gestures build/gestures.xcresult
    trap 'xcrun xcresulttool export attachments --path build/gestures.xcresult --output-path build/gestures' EXIT
    action=(test -testPlan AccessibilityTestPlan -resultBundlePath build/gestures.xcresult $(own ui-tests XCUITests))
else
    action=(build)
fi
project=(
    -project engine/firefox-ios/Client.xcodeproj
    -scheme Fennec
    -derivedDataPath build/derived
    -skipMacroValidation
    -skipPackagePluginValidation
)
# Downloads break off now and then. What is there already is not fetched again.
for attempt in 1 2 3; do
    ! xcodebuild -resolvePackageDependencies "${project[@]}" >build/packages.log 2>&1 || break
    tail -5 build/packages.log
    [ "$attempt" != 3 ] || exit 1
done
xcodebuild "${action[@]}" \
    "${project[@]}" \
    -configuration Debug \
    -destination "${DESTINATION:-generic/platform=iOS Simulator}" \
    ARCHS=arm64 \
    COMPILER_INDEX_STORE_ENABLE=NO \
    CODE_SIGN_STYLE=Manual \
    CODE_SIGN_IDENTITY=- \
    DEVELOPMENT_TEAM= \
    PROVISIONING_PROFILE_SPECIFIER= 2>&1 | tee build/xcodebuild.log | { xcbeautify --quiet --renderer "${RENDERER:-terminal}" 2>/dev/null || cat; }
[ "${action[0]}" = build ] || exit 0

rm -rf build/Hinagi.app
cp -R build/derived/Build/Products/Debug-iphonesimulator/Client.app build/Hinagi.app
