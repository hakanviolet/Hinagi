#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Runs Hinagi's own tests. HINAGI_SCREENS=<folder> also saves the pictures they take.
set -euo pipefail
cd "$(dirname "$0")/../engine/mobile/android/fenix"
./gradlew :app:testDebugUnitTest -PhinagiTests -PallowWarnings -PdisableLeakCanary --tests 'app.hinagi.*'
