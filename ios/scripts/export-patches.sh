#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Writes what was changed in engine/ back to patches/, one patch for each of Firefox's files.
set -euo pipefail
cd "$(dirname "$0")/.."

git -C engine add --all --intent-to-add
rm -rf patches
mkdir patches
git -C engine diff pristine --name-only -z | while IFS= read -r -d '' name; do
    mkdir -p "patches/$(dirname "$name")"
    git -C engine diff --no-color --no-ext-diff pristine -- "$name" > "patches/$name.patch"
done
echo "$(find patches -name '*.patch' | wc -l | tr -d ' ') patches"
