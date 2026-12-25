#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Draws the pictures in docs/screens again. They show the scenes in src/test, so this takes no phone.
set -euo pipefail
cd "$(dirname "$0")/.."
screens=$(mktemp -d)
trap 'rm -rf "$screens"' EXIT
(
    cd engine/mobile/android/fenix
    HINAGI_SCREENS=$screens ./gradlew :app:testDebugUnitTest -PhinagiTests -PallowWarnings -PdisableLeakCanary \
        --tests 'app.hinagi.screens.ScreensTest'
)
mkdir -p docs/screens
cp "$screens"/*.webp docs/screens/
