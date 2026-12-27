#!/usr/bin/env bash
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
#
# Starts a simulator that opens Hinagi's addresses without a question, and prints its identifier. It does not wait until
# the simulator is ready: the first start takes minutes, which may as well pass while the app is built.
set -euo pipefail
cd "$(dirname "$0")/.."

device=${1:-iPhone 18 Pro}
read -r udid state < <(xcrun simctl list devices available -j | python3 -c "
import json, sys
print(next(d['udid'] + ' ' + d['state'] for r in json.load(sys.stdin)['devices'].values() for d in r if d['name'] == sys.argv[1]))" "$device")

if [ "$state" = Shutdown ]; then
    # iOS would ask whether the address may be opened in Hinagi, and nobody is there to answer.
    python3 - "$HOME/Library/Developer/CoreSimulator/Devices/$udid/data/Library/Preferences" <<'END'
import json, pathlib, plistlib, sys
fork = json.loads(pathlib.Path("fork.json").read_text())
folder = pathlib.Path(sys.argv[1])
folder.mkdir(parents=True, exist_ok=True)
approvals = {f"com.apple.CoreSimulator.CoreSimulatorBridge-->{fork['urlScheme']}-debug": f"{fork['bundleId']}.debug"}
(folder / "com.apple.launchservices.schemeapproval.plist").write_bytes(plistlib.dumps(approvals))
END
    xcrun simctl boot "$udid"
fi
echo "$udid"
