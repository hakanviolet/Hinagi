#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Sends build/Hinagi.xcarchive to TestFlight, which "build.sh archive" leaves. Needs a Mac with Xcode, and TEAM_ID.
#
#   testflight.sh prepare   writes down in the archive what the app may do. This still needs engine/.
#   testflight.sh send      signs the archive and uploads it.
#
# The latter needs a key for App Store Connect with the role Admin: KEY_FILE is the .p8 file, KEY_ID its id, and ISSUER_ID
# stands above the list of keys. Certificates and profiles stay with Apple.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${TEAM_ID:?}"
archive=build/Hinagi.xcarchive
app=$archive/Products/Applications/Client.app

if [ "${1:-}" = prepare ]; then
    # The archive is not signed, but Xcode takes what the app may do from its signature. So it gets one that is worth
    # nothing yet, from the inside out.
    sign() { codesign --force --sign - --timestamp=none "$@"; }
    find "$app" -name '*.framework' -prune -o -name '*.dylib' -print | while read -r library; do sign "$library"; done
    find "$app" -name '*.framework' -prune | while read -r framework; do sign "$framework"; done
    for bundle in "$app"/PlugIns/*.appex "$app"; do
        python3 scripts/entitlements.py "$bundle" "$TEAM_ID" >build/entitlements.plist
        sign --entitlements build/entitlements.plist --generate-entitlement-der "$bundle"
    done
    codesign --verify --deep --strict "$app"
    exit 0
elif [ "${1:-}" != send ]; then
    echo "usage: $0 prepare|send" >&2
    exit 1
fi

: "${KEY_FILE:?}" "${KEY_ID:?}" "${ISSUER_ID:?}"
# Copying them easily adds a space.
KEY_ID=${KEY_ID//[[:space:]]/}
ISSUER_ID=${ISSUER_ID//[[:space:]]/}
cat >build/export.plist <<END
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>method</key>
	<string>app-store-connect</string>
	<key>destination</key>
	<string>export</string>
	<key>signingStyle</key>
	<string>automatic</string>
	<key>teamID</key>
	<string>$TEAM_ID</string>
	<key>manageAppVersionAndBuildNumber</key>
	<false/>
</dict>
</plist>
END
rm -rf build/signed
if ! xcodebuild -exportArchive \
    -archivePath "$archive" \
    -exportOptionsPlist build/export.plist \
    -exportPath build/signed \
    -allowProvisioningUpdates \
    -authenticationKeyPath "$(cd "$(dirname "$KEY_FILE")" && pwd)/$(basename "$KEY_FILE")" \
    -authenticationKeyID "$KEY_ID" \
    -authenticationKeyIssuerID "$ISSUER_ID"
then
    # What Xcode says about this leads astray.
    echo "If it says \"Authentication failed\" although appstore.py accepts the key, one of the identifiers is not in the" \
        "App Group yet, see appstore.py." >&2
    exit 1
fi

# Xcode leaves out what the profile does not allow. Better to hear about that here than to find passwords missing later.
rm -rf build/unpacked
unzip -q build/signed/*.ipa -d build/unpacked
signed=build/unpacked/Payload/Client.app
allowed() { codesign --display --entitlements - --xml "$1" 2>/dev/null; }
for bundle in "$signed"/PlugIns/*.appex "$signed"; do
    allowed "$app${bundle#"$signed"}" >build/wanted.plist
    allowed "$bundle" >build/signed.plist
    python3 - "$(basename "$bundle")" <<'END'
import plistlib, sys
wanted, signed = (
    plistlib.loads(open(f"build/{name}.plist", "rb").read() or plistlib.dumps({})) for name in ("wanted", "signed")
)
missing = [key for key, value in wanted.items() if signed.get(key) != value]
if missing:
    sys.exit(f"{sys.argv[1]} was signed without {', '.join(missing)}")
print(f"{sys.argv[1]} may do what it should")
END
done

# altool looks for the key under this name.
keys=$(mktemp -d)
trap 'rm -rf "$keys"' EXIT
cp "$KEY_FILE" "$keys/AuthKey_$KEY_ID.p8"
API_PRIVATE_KEYS_DIR=$keys xcrun altool --upload-package build/signed/*.ipa --api-key "$KEY_ID" --api-issuer "$ISSUER_ID"
