#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Builds Hinagi for the simulator. The app ends up in build/. Needs a Mac with Xcode.
#
# With "test" it runs Hinagi's own tests instead, on the simulator in DESTINATION.
set -euo pipefail
cd "$(dirname "$0")/.."

mkdir -p build
# No certificate is needed for the simulator, but without a signature the app and its extensions could not share files.
if [ "${1:-build}" = test ]; then
    action=(test -testPlan UnitTest $(sed -n 's/^final class \(.*\): .*/-only-testing:ClientTests\/\1/p' tests/*.swift))
else
    action=(build)
fi
xcodebuild "${action[@]}" \
    -project engine/firefox-ios/Client.xcodeproj \
    -scheme Fennec \
    -configuration Debug \
    -destination "${DESTINATION:-generic/platform=iOS Simulator}" \
    -derivedDataPath build/derived \
    -skipMacroValidation \
    -skipPackagePluginValidation \
    ARCHS=arm64 \
    COMPILER_INDEX_STORE_ENABLE=NO \
    CODE_SIGN_STYLE=Manual \
    CODE_SIGN_IDENTITY=- \
    DEVELOPMENT_TEAM= \
    PROVISIONING_PROFILE_SPECIFIER= 2>&1 | tee build/xcodebuild.log | { xcbeautify --quiet --renderer "${RENDERER:-terminal}" 2>/dev/null || cat; }
[ "${action[0]}" = build ] || exit 0

rm -rf build/Hinagi.app
cp -R build/derived/Build/Products/Debug-iphonesimulator/Client.app build/Hinagi.app
