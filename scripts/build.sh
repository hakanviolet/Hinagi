#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# build.sh [release|debug] [arm64-v8a|armeabi-v7a|x86_64]
set -euo pipefail
cd "$(dirname "$0")/.."

variant=${1:-release}
abi=${2:-arm64-v8a}
version=$(python3 -c "import json; print(json.load(open('fork.json'))['version'])")

if [ "$variant" = release ] && [ ! -f signing.properties ]; then
    if [ "${HINAGI_ALLOW_DEBUG_SIGNING:-0}" = "1" ]; then
        echo "No signing.properties: HINAGI_ALLOW_DEBUG_SIGNING=1 is set, signing with the debug key." >&2
    else
        echo "No signing.properties found for release build. Add signing.properties or set HINAGI_ALLOW_DEBUG_SIGNING=1." >&2
        exit 1
    fi
fi

options=(-PhinagiAbi="$abi" -PallowWarnings -PdisableLeakCanary)
if [ "$variant" = release ]; then
    # Lint takes long and mostly has something to say about Firefox's own code.
    options+=(-x lintVitalRelease -x lintVitalAnalyzeRelease -x lintVitalReportRelease)
fi

python3 scripts/prepare.py
(cd engine/mobile/android/fenix && ./gradlew ":app:assemble${variant^}" "${options[@]}")

mkdir -p build
apk="build/hinagi-$version-$abi$([ "$variant" = release ] || echo "-$variant").apk"
cp "engine/obj-hinagi/gradle/build/mobile/android/fenix/app/outputs/apk/$variant/app-$abi-$variant.apk" "$apk"
echo "$apk"
