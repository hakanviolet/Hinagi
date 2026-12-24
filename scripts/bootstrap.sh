#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Downloads the version of Firefox named in fork.json, unpacks it into engine/ and applies patches/.
set -euo pipefail
cd "$(dirname "$0")/.."

setting() { python3 -c "import json; print(json.load(open('fork.json'))['firefox']['$1'])"; }
version=$(setting version)
archive="downloads/firefox-$version.source.tar.xz"

if [ -e engine ]; then
    echo "engine/ is already there. Move it away to start over." >&2
    exit 1
fi

if [ ! -f "$archive" ]; then
    mkdir -p downloads
    echo "downloading Firefox $version (about 830 MB)"
    curl --fail --location --retry 3 --output "$archive.part" "$(setting source)"
    mv "$archive.part" "$archive"
fi
echo "$(setting sha256)  $archive" | sha256sum --check --quiet

# The engine itself comes prebuilt from maven.mozilla.org. Leaving out the bulk of its source saves a few gigabytes.
echo "unpacking"
mkdir engine.part
tar --extract --file "$archive" --directory engine.part --strip-components=1 \
    --exclude='*/browser/components' \
    --exclude='*/browser/locales' \
    --exclude='*/devtools/client' \
    --exclude='*/dom/canvas/test' \
    --exclude='*/dom/media/test' \
    --exclude='*/gfx/angle' \
    --exclude='*/gfx/skia' \
    --exclude='*/intl/icu' \
    --exclude='*/js/src/jit-test' \
    --exclude='*/js/src/octane' \
    --exclude='*/js/src/tests' \
    --exclude='*/layout/reftests' \
    --exclude='*/security/nss' \
    --exclude='*/testing/talos' \
    --exclude='*/testing/web-platform' \
    --exclude='*/third_party/libwebrtc' \
    --exclude='*/third_party/rust'

# A repository of its own, so that scripts/export-patches.py can tell what was changed.
git -C engine.part init --quiet --initial-branch hinagi
git -C engine.part add --force mobile/android gradle browser/extensions/webcompat
git -C engine.part -c user.name=Hinagi -c user.email=hinagi@localhost commit --quiet --message "Firefox $version"
git -C engine.part tag pristine
mv engine.part engine

echo "patching"
find patches -name '*.patch' -print0 | sort --zero-terminated |
    while IFS= read -r -d '' patch; do git -C engine apply "../$patch"; done
python3 scripts/prepare.py
