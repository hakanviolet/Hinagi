#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Look after the key for App Store Connect, which is in KEY, KEY_ID and ISSUER_ID.

    appstore.py check   asks Apple whether the three fit together, and says what is wrong if not
    appstore.py key     prints the key as a proper file, whatever copying it has done to its lines

Needs openssl. It never prints any of the three in "check".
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


def ask(path, bearer):
    request = urllib.request.Request(f"{API}/{path}", headers={"Authorization": f"Bearer {bearer}"})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        try:
            return error.code, json.load(error)
        except ValueError:
            return error.code, {}


def check():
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
    status, answer = ask(apps, token(pem, key_id, {"iss": issuer}))
    if status == 401:
        if ask(apps, token(pem, key_id, {"sub": "user"}))[0] != 401:
            stop("This is an individual key, which cannot sign. Make one under Team Keys instead.")
        stop("Apple does not accept the key, though each of the three looks right by itself. APPSTORE_KEY_ID has to be the "
             "id in the name of the very file that is in APPSTORE_KEY, AuthKey_<id>.p8. APPSTORE_ISSUER_ID has to be the "
             "one above the list of Team Keys. Or the key has been revoked.")
    if status != 200:
        reasons = [error.get("detail") or error.get("title", "") for error in answer.get("errors", [])]
        stop(f"Apple accepts the key but refuses the request ({status}): {' '.join(reasons) or 'no reason given'}")
    print("Apple accepts the key.")
    if not any(app["attributes"]["bundleId"] == FORK["bundleId"] for app in answer["data"]):
        print(f"There is no app with the bundle ID {FORK['bundleId']} in App Store Connect yet, or this key may not see it.")


if __name__ == "__main__":
    command = sys.argv[1:]
    if command == ["check"]:
        check()
    elif command == ["key"]:
        sys.stdout.write(key_file())
    else:
        sys.exit(__doc__)
