#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Look after the key for App Store Connect, which is in KEY, KEY_ID and ISSUER_ID.

    appstore.py check   asks Apple whether the three fit together, and says what is wrong if not
    appstore.py key     prints the key as a proper file, whatever copying it has done to its lines
    appstore.py register
                        makes the identifiers that are missing for the app and its extensions. TEAM_ID is the team they
                        should belong to

Needs openssl. Only "key" ever prints any of the three.

One thing has to be done by hand at https://developer.apple.com/account/resources/identifiers: the App Group, and which
identifiers are in it. A key cannot do that, and Xcode only says "Authentication failed" when it comes across it.
"""

import base64
import json
import os
import re
import subprocess
import sys
import tempfile
import textwrap
import time
import urllib.error
import urllib.request
from pathlib import Path

FORK = json.loads((Path(__file__).resolve().parent.parent / "fork.json").read_text())
API = "https://api.appstoreconnect.apple.com/v1"

# The app and its extensions, and what Apple has to turn on for them. It goes with entitlements.py.
GROUP, PASSWORDS = "APP_GROUPS", "AUTOFILL_CREDENTIAL_PROVIDER"
PARTS = {
    "": (GROUP, PASSWORDS),
    "ActionExtension": (),
    "CredentialProvider": (GROUP, PASSWORDS),
    "ShareTo": (GROUP,),
    "WidgetKit": (GROUP,),
}


def stop(message):
    # GitHub shows lines like this one above the log.
    print(f"::error::{message}" if os.environ.get("GITHUB_ACTIONS") else message, file=sys.stderr)
    sys.exit(1)


def key_file():
    text = os.environ.get("KEY", "")
    found = re.search(r"-----BEGIN PRIVATE KEY-----(.*?)-----END PRIVATE KEY-----", text, re.DOTALL)
    if not found:
        stop("APPSTORE_KEY is not the content of a .p8 file. It starts with -----BEGIN PRIVATE KEY----- and ends with "
             "-----END PRIVATE KEY-----, and both lines belong to it.")
    body = re.sub(r"\\n|\s", "", found[1])
    return "\n".join(["-----BEGIN PRIVATE KEY-----", *textwrap.wrap(body, 64), "-----END PRIVATE KEY-----", ""])


def encoded(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def signature(message, pem):
    with tempfile.NamedTemporaryFile("w", suffix=".p8") as file:
        file.write(pem)
        file.flush()
        result = subprocess.run(["openssl", "dgst", "-sha256", "-sign", file.name], input=message, capture_output=True)
    if result.returncode:
        stop("APPSTORE_KEY cannot be read as a key. Some of it is probably missing, so copy the whole .p8 file again.")
    # openssl puts the two numbers into a structure of its own, Apple wants them side by side.
    der, numbers, at = result.stdout, [], 2
    for _ in range(2):
        length = der[at + 1]
        numbers.append(int.from_bytes(der[at + 2:at + 2 + length], "big"))
        at += 2 + length
    return b"".join(number.to_bytes(32, "big") for number in numbers)


def token(pem, key_id, who):
    now = int(time.time())
    header = {"alg": "ES256", "kid": key_id, "typ": "JWT"}
    payload = {**who, "iat": now, "exp": now + 600, "aud": "appstoreconnect-v1"}
    message = ".".join(encoded(json.dumps(part).encode()) for part in (header, payload))
    return f"{message}.{encoded(signature(message.encode(), pem))}"


def ask(path, bearer, new=None):
    """Reads something, or makes something new."""
    request = urllib.request.Request(
        f"{API}/{path}", None if new is None else json.dumps({"data": new}).encode(),
        {"Authorization": f"Bearer {bearer}", "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        try:
            return error.code, json.load(error)
        except ValueError:
            return error.code, {}


def refused(what, status, answer):
    reasons = [error.get("detail") or error.get("title", "") for error in answer.get("errors", [])]
    stop(f"Apple refuses {what} ({status}): {' '.join(reasons) or 'no reason given'}")


def check():
    """Returns what the other requests need."""
    pem = key_file()
    key_id, issuer = (os.environ.get(name, "").strip() for name in ("KEY_ID", "ISSUER_ID"))
    if not re.fullmatch(r"[A-Z0-9]{10}", key_id):
        stop("APPSTORE_KEY_ID does not look like a key's id, which has 10 capital letters and digits.")
    if not re.fullmatch(r"[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}", issuer):
        stop("APPSTORE_ISSUER_ID does not look like an issuer's id, which has 36 characters like "
             "57246542-96fe-1a63-e053-0824d011072a.")

    # Apple puts both halves of the key into the file, so a letter that went wrong shows.
    result = subprocess.run(["openssl", "pkey", "-check", "-noout"], input=pem.encode(), capture_output=True)
    if result.returncode:
        stop("APPSTORE_KEY was damaged on the way: something in it has changed. Copy the .p8 file again.")

    apps = f"apps?filter[bundleId]={FORK['bundleId']}"
    bearer = token(pem, key_id, {"iss": issuer})
    status, answer = ask(apps, bearer)
    if status == 401:
        if ask(apps, token(pem, key_id, {"sub": "user"}))[0] != 401:
            stop("This is an individual key, which cannot sign. Make one under Team Keys instead.")
        stop("Apple does not accept the key, though each of the three looks right by itself. APPSTORE_KEY_ID has to be the "
             "id in the name of the very file that is in APPSTORE_KEY, AuthKey_<id>.p8. APPSTORE_ISSUER_ID has to be the "
             "one above the list of Team Keys. Or the key has been revoked.")
    if status != 200:
        refused("to list the apps, though it accepts the key", status, answer)
    print("Apple accepts the key.")
    if not any(app["attributes"]["bundleId"] == FORK["bundleId"] for app in answer["data"]):
        print(f"There is no app with the bundle ID {FORK['bundleId']} in App Store Connect yet, or this key may not see it.")
    return bearer


def register():
    bearer = check()
    status, answer = ask(f"bundleIds?filter[identifier]={FORK['bundleId']}&limit=200", bearer)
    if status != 200:
        refused("to list the identifiers", status, answer)
    known = {entry["attributes"]["identifier"]: entry for entry in answer["data"]}
    in_group, news = [], False
    for part, wanted in PARTS.items():
        identifier = ".".join(filter(None, (FORK["bundleId"], part)))
        entry = known.get(identifier)
        if not entry:
            status, answer = ask("bundleIds", bearer, {"type": "bundleIds", "attributes": {
                "identifier": identifier, "name": f"{FORK['name']} {part}".strip(), "platform": "IOS",
            }})
            if status != 201:
                refused(f"the identifier {identifier}", status, answer)
            entry, news = answer["data"], True
            print(f"{identifier}: new")
        if (team := os.environ.get("TEAM_ID", "").strip()) != entry["attributes"].get("seedId", team):
            stop("The key belongs to another team than the one in APPLE_TEAM_ID.")

        status, answer = ask(f"bundleIds/{entry['id']}/bundleIdCapabilities", bearer)
        if status != 200:
            refused(f"to say what {identifier} may do", status, answer)
        has = {capability["attributes"]["capabilityType"] for capability in answer["data"]}
        for capability in wanted:
            if capability not in has:
                status, answer = ask("bundleIdCapabilities", bearer, {
                    "type": "bundleIdCapabilities", "attributes": {"capabilityType": capability},
                    "relationships": {"bundleId": {"data": {"type": "bundleIds", "id": entry["id"]}}},
                })
                if status != 201:
                    refused(f"{capability} for {identifier}", status, answer)
                news = news or capability == GROUP
        if GROUP in wanted:
            in_group.append(identifier)
    if news:
        stop(f"The identifiers are there now. Put these into the App Group group.{FORK['bundleId']} by hand, at "
             f"https://developer.apple.com/account/resources/identifiers, and start again: {', '.join(in_group)}")
    print("All identifiers are there.")


if __name__ == "__main__":
    command = sys.argv[1:]
    if command == ["check"]:
        check()
    elif command == ["register"]:
        register()
    elif command == ["key"]:
        sys.stdout.write(key_file())
    else:
        sys.exit(__doc__)
