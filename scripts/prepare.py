#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Stand in for `./mach configure`.

Fenix is plain Gradle, but its scripts read a `config.status.json` that mach
normally writes, plus a few generated sources. Because the engine (GeckoView)
comes prebuilt from maven.mozilla.org, none of the C++/Rust toolchain that mach
would insist on is needed. This writes just those files into engine/obj-hinagi.
"""

import json
import os
import runpy
import shutil
import subprocess
import sys
import venv
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FORK = json.loads((ROOT / "fork.json").read_text())
ENGINE = Path(os.environ.get("HINAGI_ENGINE", ROOT / "engine")).resolve()
OBJDIR = ENGINE / "obj-hinagi"

MAVEN_REPOSITORIES = {
    "mozilla": "https://maven.mozilla.org/maven2/",
    "google": "https://maven.google.com/",
    # Google's copy of Maven Central. Central itself turns away machines that share their address with many others.
    "central-copy": "https://maven-central.storage-download.googleapis.com/maven2/",
    "central": "https://repo.maven.apache.org/maven2/",
    "plugins": "https://plugins.gradle.org/m2/",
}


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.exists() or path.read_text() != text:
        path.write_text(text)


def android_sdk():
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(var):
            return os.environ[var]
    sys.exit("ANDROID_HOME is not set. Point it at an Android SDK.")


def glean_venv():
    """The Glean Gradle plugin runs glean_parser out of this virtualenv."""
    path = OBJDIR / "_glean_venv"
    python = path / "bin" / "python"
    wanted = f"glean_parser=={FORK['gleanParser']}"
    if not python.exists():
        print(f"creating {path.relative_to(ENGINE)}")
        venv.create(path, with_pip=True)
    probe = subprocess.run(
        [python, "-c", "import importlib.metadata as m; print(m.version('glean_parser'))"],
        capture_output=True,
        text=True,
    )
    if probe.stdout.strip() != FORK["gleanParser"]:
        subprocess.run([python, "-m", "pip", "install", "-q", wanted], check=True)
    return path


def maven_repositories():
    """HINAGI_MAVEN_MIRROR points the build at a mirror serving /<name>/ for each repository."""
    mirror = os.environ.get("HINAGI_MAVEN_MIRROR")
    if not mirror:
        return list(MAVEN_REPOSITORIES.values())
    return [f"{mirror.rstrip('/')}/{name}" for name in MAVEN_REPOSITORIES]


def config_status(venv_path):
    firefox = FORK["firefox"]
    config = {
        "topsrcdir": str(ENGINE),
        "topobjdir": str(OBJDIR),
        "defines": {},
        "substs": {
            "MOZ_BUILD_APP": "mobile/android",
            # Betas go by the number of the release they lead to.
            "MOZ_APP_VERSION": firefox["version"].partition("b")[0],
            "MOZ_UPDATE_CHANNEL": firefox["channel"],
            # A truthy value selects the published multi-architecture AAR
            # instead of a locally built -SNAPSHOT.
            "MOZ_ANDROID_FAT_AAR_ARCHITECTURES": ["armeabi-v7a", "arm64-v8a", "x86_64"],
            "MOZ_CRASHREPORTER": "1",
            "ANDROID_SDK_ROOT": android_sdk(),
            "ANDROID_BUILD_TOOLS_VERSION": FORK["android"]["buildTools"],
            "ANDROID_NDK_MAJOR_VERSION": "30",
            "ANDROID_NDK_MINOR_VERSION": "0",
            "GRADLE_MAVEN_REPOSITORIES": maven_repositories(),
            "GRADLE_GLEAN_PARSER_VENV": str(venv_path),
        },
    }
    if any(url.startswith("http://") for url in config["substs"]["GRADLE_MAVEN_REPOSITORIES"]):
        config["substs"]["ALLOW_INSECURE_GRADLE_REPOSITORIES"] = "1"
    write(OBJDIR / "config.status.json", json.dumps(config, indent=2, sort_keys=True))
    write(OBJDIR / "buildid.h", f"#define MOZ_BUILDID {firefox['buildId']}\n")


def crash_annotations():
    source = ENGINE / "toolkit/crashreporter/annotations"
    validated = OBJDIR / "toolkit/crashreporter/annotations/validated.yaml"
    output = (
        OBJDIR
        / "mobile/android/android-components/components/lib/crash/src/main/java"
        / "mozilla/components/lib/crash/service/CrashReport.kt"
    )
    validated.parent.mkdir(parents=True, exist_ok=True)
    output.parent.mkdir(parents=True, exist_ok=True)
    with validated.open("w") as fd:
        runpy.run_path(str(source / "load.py"))["main"](fd)
    with output.open("w") as fd:
        runpy.run_path(str(source / "generate.py"))["main"](fd, str(validated))


def webcompat_addon():
    source = ENGINE / "browser/extensions/webcompat"
    output = OBJDIR / "mobile/android/webcompat_addon_generated_files"
    (output / "injections/generated").mkdir(parents=True, exist_ok=True)
    # The .mozbuild file is a single Python list assignment.
    files = runpy.run_path(str(source / "preprocessed_intervention_files.mozbuild"))[
        "preprocessed_intervention_files"
    ]
    codegen = runpy.run_path(str(source / "codegen.py"))
    with (output / "run.js").open("w") as fd:
        codegen["generate_run_js_and_files"](
            fd,
            str(source / "run.js"),
            str(source / "data/interventions"),
            str(source / "codegen.py"),
            *files,
        )


def take_out():
    """Take out Mozilla's logos and mascots, and the game that one of them stars in. src/brand has other
    pictures, but Android prefers variants for a screen density or for night, and only Firefox has those."""
    for pattern in FORK["remove"]:
        for path in list(ENGINE.glob(pattern)):
            shutil.rmtree(path) if path.is_dir() else path.unlink()


def main():
    if not (ENGINE / "mobile/android/fenix").is_dir():
        sys.exit(f"No Firefox source in {ENGINE}. Run scripts/bootstrap.sh first.")
    # mozbuild/mozpack and friends are vendored in the Firefox tree.
    vendored = ENGINE / "third_party/python"
    sys.path[:0] = [str(ENGINE / "python/mozbuild")] + [
        str(p) for p in sorted(vendored.iterdir()) if p.is_dir()
    ]
    OBJDIR.mkdir(parents=True, exist_ok=True)
    config_status(glean_venv())
    crash_annotations()
    webcompat_addon()
    take_out()
    print(f"ready: {OBJDIR}")


if __name__ == "__main__":
    main()
