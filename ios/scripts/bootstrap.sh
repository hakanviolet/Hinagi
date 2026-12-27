#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Downloads the version of Firefox for iOS named in fork.json, unpacks it into engine/, turns it into Hinagi and applies
# patches/. Needs Node. Runs on macOS and Linux, but only macOS can build the result.
set -euo pipefail
cd "$(dirname "$0")/.."

setting() { python3 -c "import json; print(json.load(open('fork.json'))['$1']['$2'])"; }
version=$(setting firefox version)
archive="downloads/firefox-ios-$version.tar.gz"

fetch() { # section, file
    if [ ! -f "$2" ]; then
        mkdir -p downloads
        curl --fail --location --retry 3 --silent --show-error --output "$2.part" "$(setting "$1" source)"
        mv "$2.part" "$2"
    fi
    echo "$(setting "$1" sha256)  $2" | shasum -a 256 --check --quiet
}

if [ -e engine ]; then
    echo "engine/ is already there. Move it away to start over." >&2
    exit 1
fi

echo "downloading Firefox for iOS $version (about 90 MB)"
fetch firefox "$archive"
nimbus="downloads/nimbus-fml-$(setting nimbusScript sha256 | cut -c 1-12).sh"
fetch nimbusScript "$nimbus"

echo "unpacking"
rm -rf engine.part
mkdir engine.part
tar -xzf "$archive" -C engine.part --strip-components=1 --exclude='*/focus-ios'
# Mozilla's own bootstrap.sh takes whatever version of this script is current.
cp "$nimbus" engine.part/firefox-ios/bin/nimbus-fml.sh
chmod +x engine.part/firefox-ios/bin/nimbus-fml.sh

echo "turning it into Hinagi"
python3 scripts/brand.py engine.part

# A repository of its own, so that scripts/export-patches.sh can tell what was changed.
git -C engine.part init --quiet --initial-branch hinagi
git -C engine.part add --all
git -C engine.part -c user.name=Hinagi -c user.email=hinagi@localhost commit --quiet --message "Firefox $version as Hinagi"
git -C engine.part tag pristine
mv engine.part engine

echo "patching"
find patches -name '*.patch' | sort | while read -r patch; do
    git -C engine apply "../$patch" || { echo "does not fit: $patch" >&2; exit 1; }
done
git -C engine add --all --intent-to-add

# The scripts that run inside of web pages are not part of the source, they are put together with Node.
echo "building the scripts for web pages"
(cd engine && npm ci --ignore-scripts --no-audit --no-fund --loglevel=error && npm run --silent build)
