#!/usr/bin/env python3
# This Source Code Form is subject to the terms of the Mozilla Public
# License, v. 2.0. If a copy of the MPL was not distributed with this
# file, You can obtain one at http://mozilla.org/MPL/2.0/.
"""Turn a fresh engine/ into Hinagi: name, identifiers, texts, pictures and languages.

This runs before patches/ is applied. It holds what follows a rule and would only make for long patches that break with
every new version of Firefox. It stops if Firefox's source no longer looks the way a rule expects.
"""

import json
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FORK = json.loads((ROOT / "fork.json").read_text())
BRAND = ROOT / "brand"
SOURCE = Path(sys.argv[1] if len(sys.argv) > 1 else ROOT / "engine").resolve()
APP = SOURCE / "firefox-ios"
PROJECT = APP / "Client.xcodeproj/project.pbxproj"

NAME = FORK["name"]
BUNDLE = FORK["bundleId"]
EXTENSIONS = ("ActionExtension", "NotificationService", "ShareTo")

# Mozilla's services, and Firefox on a computer, keep their names.
KEPT_NAMES = re.compile(
    r"Firefox (?:Sync|Accounts?|Hesab\w*|Relay)|[Ff]irefox\.com"
    r"|(?:Open|open) Firefox on your computer|Bilgisayarınızda Firefox’u"
    r"|open in Firefox on your other devices|Diğer cihazlarınızdaki Firefox’larda"
)
# Turkish endings follow the last vowel of the name.
ENDINGS = {
    "a": "ye", "ı": "yi", "u": "yi", "ın": "nin", "un": "nin", "da": "de", "ta": "de", "dan": "den", "tan": "den",
    "la": "yle", "taki": "deki", "tur": "dir", "e": "ye", "i": "yi", "in": "nin", "te": "de", "ten": "den", "le": "yle",
}


def stop(message):
    sys.exit(f"brand.py: {message}")


def change(path, *rules):
    """Every rule has to match, or Firefox has changed and somebody should look."""
    text = path.read_text()
    for pattern, new in rules:
        text, count = re.subn(pattern, new, text, flags=re.MULTILINE)
        if not count:
            stop(f"nothing like {pattern!r} in {path.relative_to(SOURCE)}")
    path.write_text(text)


def renamed(text):
    """Firefox's name in a text for people."""
    kept = []

    def keep(match):
        kept.append(match[0])
        return f"\0{len(kept) - 1}\0"

    def ending(match):
        if match[2] not in ENDINGS:
            stop(f"unknown ending in {text!r}")
        return f"{NAME}{match[1]}{ENDINGS[match[2]]}"

    text = KEPT_NAMES.sub(keep, text)
    # The same as on Android.
    text = text.replace("Firefox Suggest", "Suggestions").replace("Firefox Önerileri", "Öneriler")
    text = re.sub(r"Firefox([’'])(?!s\b)(\w+)", ending, text)
    text = text.replace("Firefox", NAME)
    return re.sub(r"\0(\d+)\0", lambda match: kept[int(match[1])], text)


def texts():
    entry = re.compile(r'^(\s*(?:"(?:[^"\\]|\\.)*"|\w+)\s*=\s*")((?:[^"\\]|\\.)*)(";)', re.MULTILINE)
    for path in APP.rglob("*.strings"):
        if "firefox-ios-tests" in path.parts:
            continue
        # Some of Mozilla's tools save these as UTF-16, which starts with a mark of its own.
        encoding = "utf-16" if path.read_bytes()[:2] in (b"\xff\xfe", b"\xfe\xff") else "utf-8"
        old = path.read_text(encoding)
        new = entry.sub(lambda match: match[1] + renamed(match[2]) + match[3], old)
        if new != old:
            path.write_text(new, encoding)

    # The English texts stand in the code. Keys and tables are left alone, the translations are found by them.
    strings = APP / "Shared/Strings.swift"
    value = re.compile(r'(\bvalue:\s*")((?:[^"\\]|\\.)*)(")')
    strings.write_text(value.sub(lambda match: match[1] + renamed(match[2]) + match[3], strings.read_text()))

    change(SOURCE / "BrowserKit/Sources/Shared/AppName.swift", (r'shortName = "Firefox"', f'shortName = "{NAME}"'))
    change(APP / "CredentialProvider/CredentialListViewController.swift", (r'title = "Firefox"', f'title = "{NAME}"'))
    for name in ("Client/Info.plist", "Extensions/ActionExtension/Info.plist"):
        change(APP / name, (r"(<string>[^<]*)\bFirefox\b", rf"\g<1>{NAME}"))


def identifiers():
    release = r"org\.mozilla\.ios\.Firefox(?![A-Za-z])"
    debug = r"org\.mozilla\.ios\.Fennec(?![A-Za-z.]*nterprise)(?![A-Za-z])"
    both = ((release, BUNDLE), (debug, f"{BUNDLE}.debug"))
    change(PROJECT, *both)
    for path in APP.rglob("*.entitlements"):
        text = path.read_text()
        for pattern, new in both:
            text = re.sub(pattern, new, text)
        # Apple grants these to Mozilla's app, not to this one.
        for key in ("browser.app-installation", "applesignin", "associated-domains", "networking.multipath"):
            text = re.sub(
                rf"\t<key>com\.apple\.developer\.{re.escape(key)}</key>\n\t(?:<true/>|<array/>|<array>.*?</array>)\n",
                "", text, flags=re.DOTALL,
            )
        # Messages from Mozilla's push server only reach Mozilla's own app.
        text = re.sub(r"\t<key>aps-environment</key>\n\t<string>\w+</string>\n", "", text)
        path.write_text(text)

    settings = APP / "Client/Configuration"
    change(
        settings / "Common.xcconfig",
        (r"^MOZ_PUBLIC_URL_SCHEME = firefox$", f"MOZ_PUBLIC_URL_SCHEME = {FORK['urlScheme']}"),
        (r"= Firefox - Search$", f"= {NAME} - Search"),
        (r"^DEVELOPMENT_TEAM = .*$", "DEVELOPMENT_TEAM ="),
        (r"^PRODUCT_BUNDLE_IDENTIFIER = org\.mozilla\.ios\.", f"PRODUCT_BUNDLE_IDENTIFIER = {BUNDLE}."),
    )
    change(
        settings / "Firefox.xcconfig",
        (r"^MOZ_BUNDLE_DISPLAY_NAME = .*$", f"MOZ_BUNDLE_DISPLAY_NAME = {NAME}"),
        (r"^MOZ_BUNDLE_ID = .*$", f"MOZ_BUNDLE_ID = {BUNDLE}"),
        (r"^MOZ_INTERNAL_URL_SCHEME = .*$", f"MOZ_INTERNAL_URL_SCHEME = {FORK['urlScheme']}-internal"),
    )
    change(
        settings / "Fennec.xcconfig",
        (r"^MOZ_BUNDLE_DISPLAY_NAME = .*$", f"MOZ_BUNDLE_DISPLAY_NAME = {NAME}"),
        (r"^MOZ_BUNDLE_ID = .*$", f"MOZ_BUNDLE_ID = {BUNDLE}.debug"),
        (r"^MOZ_TODAY_WIDGET_SEARCH_DISPLAY_NAME = .*$", f"MOZ_TODAY_WIDGET_SEARCH_DISPLAY_NAME = {NAME} - Search"),
        (r"^MOZ_INTERNAL_URL_SCHEME = .*$", f"MOZ_INTERNAL_URL_SCHEME = {FORK['urlScheme']}-debug"),
    )
    # Websites, Mozilla's services and the app's own migrations go by the version of Firefox.
    change(
        settings / "version.xcconfig",
        (r"^APP_VERSION = (.*)$", rf"APP_VERSION = {FORK['version']}\nFIREFOX_VERSION = \1\nBUILD_NUMBER = 1\n"),
    )
    # Apple takes every build only once, and an extension has to have the number of its app.
    for name in ("Client", "CredentialProvider", "WidgetKit", *(f"Extensions/{name}" for name in EXTENSIONS)):
        change(APP / name / "Info.plist", (r"(\t<key>CFBundleVersion</key>\n\t<string>)1<", r"\1$(BUILD_NUMBER)<"))
    change(
        APP / "Client/Info.plist",
        (r"^\t<key>CFBundleVersion</key>$",
         "\t<key>FirefoxVersion</key>\n\t<string>$(FIREFOX_VERSION)</string>\n\t<key>CFBundleVersion</key>"),
        (r"\$\(MOZ_PRODUCT_NAME\)", "$(MOZ_BUNDLE_DISPLAY_NAME)"),
        # Reports about ads that led to an installation, and a shortcut to Firefox's other icons.
        (r"\t<key>AttributionCopyEndpoint</key>\n\t<string>.*\n", ""),
        (r"\t<key>NSAdvertisingAttributionReportEndpoint</key>\n\t<string>.*\n", ""),
        (r"\t<key>SKAdNetworkItems</key>\n\t<array>\n(?:\t\t.*\n)*\t</array>\n", ""),
        (r"\t\t<dict>\n(?:\t\t\t.*\n){4}\t\t\t<key>UIApplicationShortcutItemType</key>\n\t\t\t<string>.*\.AppIcon</string>\n"
         r"\t\t</dict>\n", ""),
        (r"\t\t<string>remote-notification</string>\n", ""),
        # What a new window starts with, see src/window/Windows.swift.
        (r"^(\t<key>NSUserActivityTypes</key>\n\t<array>\n)", r"\1\t\t<string>app.hinagi.window</string>\n"),
    )
    change(APP / "Extensions/ShareTo/ShareViewController.swift", (r'"firefox://open-', f'"{FORK["urlScheme"]}://open-'))


def signing(text):
    """The team is given when building. Xcode then finds the certificates and profiles by itself."""
    text = re.sub(r'(DEVELOPMENT_TEAM(?:\[sdk=\w+\*\]")? = )\w+;', r'\1"";', text)
    text = re.sub(r'(PROVISIONING_PROFILE_SPECIFIER(?:\[sdk=\w+\*\]")? = )"[^"]*";', r'\1"";', text)
    text = re.sub(r'(CODE_SIGN_IDENTITY(?:\[sdk=[\w*]+\]")? = )"[^"]*";', r'\1"Apple Development";', text)
    return re.sub(r"CODE_SIGN_STYLE = Manual;", "CODE_SIGN_STYLE = Automatic;", text)


def languages(text):
    """Only languages whose texts have been checked for Firefox's name go into the app."""
    wanted = {*FORK["languages"], "Base"}
    references = re.findall(
        r'^\t\t([0-9A-F]{24}) /\* .* \*/ = \{isa = PBXFileReference;.* path = "?([\w-]+)\.lproj/.*$', text, re.MULTILINE
    )
    dropped = {identifier for identifier, language in references if language not in wanted}
    if not dropped:
        stop("no languages to drop")
    lines = [
        line for line in text.split("\n")
        if not ((match := re.match(r"\t+([0-9A-F]{24}) /\*", line)) and match[1] in dropped)
    ]
    text = "\n".join(lines)
    text = re.sub(
        r"(knownRegions = \(\n)(.*?)(\t\t\t\);)",
        lambda match: match[1] + "".join(f'\t\t\t\t"{language}",\n' for language in sorted(wanted)) + match[3],
        text, count=1, flags=re.DOTALL,
    )
    for path in list(APP.rglob("*.lproj")):
        if path.stem not in wanted:
            shutil.rmtree(path)
    return text


def without_file(text, name):
    """Takes a file out of the project, everywhere it is listed."""
    text, count = re.subn(rf"^\t+[0-9A-F]{{24}} /\* {re.escape(name)}(?: in \w+)? \*/.*\n", "", text, flags=re.MULTILINE)
    return text if count else stop(f"{name} is not in the project")


def without_extension(text, name):
    """Leaves an extension out of the app. Nothing builds it once the app no longer asks for it."""
    target = re.search(rf"^\t\t([0-9A-F]{{24}}) /\* {name} \*/ = \{{\n\t\t\tisa = PBXNativeTarget;", text, re.MULTILINE)
    dependency = target and re.search(
        rf"^\t\t([0-9A-F]{{24}}) /\* PBXTargetDependency \*/ = \{{\n\t\t\tisa = PBXTargetDependency;\n\t\t\ttarget = {target[1]} ",
        text, re.MULTILINE,
    )
    if not dependency:
        stop(f"{name} is not where it was")
    text = text.replace(f"\t\t\t\t{dependency[1]} /* PBXTargetDependency */,\n", "")
    return without_file(text, f"{name}.appex in Embed App Extensions")


def without_test_pages(text):
    """Only Mozilla's UI tests open these pages. They are 19 MB, which nobody should have to download with the app."""
    text, count = re.subn(
        r'(shellScript = ")(fixtures=)', r'\1[ \\"$CONFIGURATION\\" != Firefox ] || exit 0\\n\2', text,
    )
    return text if count else stop("the pages for tests are not where they were")


def with_own_sources(text):
    """Hinagi's own code lies outside of Firefox: src/ goes into the app, tests/ and ui-tests/ into its tests, HinagiKit/
    into the app and the former."""
    def key(number):
        return f"48494E414749{number:012X}"

    def section(kind, entries):
        nonlocal text
        text, count = re.subn(rf"^/\* End {kind} section \*/$", lambda end: entries + end[0], text, flags=re.MULTILINE)
        return count or stop(f"the project has no {kind}")

    def listed(owner, names, entry):
        """Puts an entry into the list called names of the object called owner."""
        nonlocal text
        text, count = re.subn(
            rf"(^\t\t{owner} (?:/\* \w+ \*/ )?= \{{\n(?:\t\t\t.*\n)*?\t\t\t{names} = \(\n)",
            lambda start: f"{start[0]}\t\t\t\t{entry},\n", text, count=1, flags=re.MULTILINE,
        )
        return count or stop(f"{owner} has no {names}")

    def target(name):
        found = re.search(rf"^\t\t([0-9A-F]{{24}}) /\* {name} \*/ = \{{\n\t\t\tisa = PBXNativeTarget;", text, re.MULTILINE)
        return found[1] if found else stop(f"there is no target {name}")

    package, product, linked, code, tests, gestures = (key(number) for number in range(1, 7))
    client = target("Client")
    main_group = re.search(r"mainGroup = (\w+);", text)[1]
    frameworks = re.search(rf"\t\t{client} /\* Client \*/ = \{{.*?(\w{{24}}) /\* Frameworks \*/", text, re.DOTALL)[1]

    section("PBXFileReference", f"\t\t{package} /* HinagiKit */ = {{isa = PBXFileReference; lastKnownFileType = wrapper; "
                                'name = HinagiKit; path = ../../HinagiKit; sourceTree = "<group>"; };\n')
    section("XCSwiftPackageProductDependency", f"\t\t{product} /* HinagiKit */ = {{\n"
            "\t\t\tisa = XCSwiftPackageProductDependency;\n\t\t\tproductName = HinagiKit;\n\t\t};\n")
    section("PBXBuildFile", f"\t\t{linked} /* HinagiKit in Frameworks */ = {{isa = PBXBuildFile; "
                            f"productRef = {product} /* HinagiKit */; }};\n")
    listed(main_group, "children", f"{package} /* HinagiKit */")
    listed(client, "packageProductDependencies", f"{product} /* HinagiKit */")
    listed(frameworks, "files", f"{linked} /* HinagiKit in Frameworks */")
    for identifier, folder, owner in (
        (code, "src", client), (tests, "tests", target("ClientTests")), (gestures, "ui-tests", target("XCUITests")),
    ):
        section("PBXFileSystemSynchronizedRootGroup", f"\t\t{identifier} /* {folder} */ = {{"
                "isa = PBXFileSystemSynchronizedRootGroup; explicitFileTypes = {}; explicitFolders = (); "
                f'name = "Hinagi {folder}"; path = ../../{folder}; sourceTree = "<group>"; }};\n')
        listed(main_group, "children", f"{identifier} /* {folder} */")
        listed(owner, "fileSystemSynchronizedGroups", f"{identifier} /* {folder} */")
    return text


def project():
    text = PROJECT.read_text()
    text = signing(text)
    text = languages(text)
    # The stickers show Mozilla's mascots, and the other one waits for messages from Mozilla's push server.
    for name in ("Sticker", "NotificationService"):
        text = without_extension(text, name)
    text = without_test_pages(text)
    for name in ("AppIcon_Beta.icon", "AppIcon_Developer.icon", "easterEggGif.gif"):
        text = without_file(text, name)
    text = re.sub(r'ASSETCATALOG_COMPILER_ALTERNATE_APPICON_NAMES = "[^"]*";', 'ASSETCATALOG_COMPILER_ALTERNATE_APPICON_NAMES = "";', text)
    text = re.sub(r"ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon_\w+;", "ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon;", text)
    text = text.replace("ASSETCATALOG_COMPILER_INCLUDE_ALL_APPICON_ASSETS = YES;", "ASSETCATALOG_COMPILER_INCLUDE_ALL_APPICON_ASSETS = NO;")
    text = with_own_sources(text)
    text = text.replace("Copyright © 2025 Mozilla. All rights reserved.", "")
    PROJECT.write_text(text)


def mark(width, height, sun, line):
    """Hinagi's sun above the water, in the middle of a picture of this size."""
    size = min(width, height)
    left, top = (width - size) / 2, (height - size) / 2
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}">'
        f'<g transform="translate({left:g} {top:g}) scale({size / 40:g})">'
        f'<path fill="{sun}" d="M4,20.32A16,16 0 0 1 36,20.32Z"/>'
        f'<g fill="none" stroke="{line}" stroke-width="2.69" stroke-linecap="round"><path d="M7.36,25.55H32.64"/>'
        f'<path opacity="0.7" d="M12,30.78H28"/><path opacity="0.42" d="M16.8,36.02H23.2"/></g></g></svg>\n'
    )


def write_images(folder, files, **properties):
    """files: name of the file by appearance, None for the usual one."""
    images = []
    for appearance, name in files.items():
        image = {"filename": name, "idiom": "universal"}
        if appearance:
            image["appearances"] = [{"appearance": "luminosity", "value": appearance}]
        images.append(image | properties.get("each", {}))
    contents = {"images": images, "info": {"author": "xcode", "version": 1}}
    if folder.suffix == ".imageset":
        contents["properties"] = {"preserves-vector-representation": True}
    (folder / "Contents.json").write_text(json.dumps(contents, indent=2) + "\n")


def emptied(folder):
    for path in folder.iterdir():
        if path.is_file():
            path.unlink()


def pictures():
    sets = {}
    for base in (APP, SOURCE / "BrowserKit/Sources"):
        for folder in base.rglob("*.imageset"):
            if "firefox-ios-tests" not in folder.parts:
                sets.setdefault(folder.stem, []).append(folder)

    for name, (width, height) in json.loads((BRAND / "images.json").read_text()).items():
        for folder in sets.get(name) or stop(f"there is no picture called {name}"):
            emptied(folder)
            (folder / "light.svg").write_text(mark(width, height, "#D9582F", "#1F2347"))
            (folder / "dark.svg").write_text(mark(width, height, "#F08A5D", "#EFE9E1"))
            write_images(folder, {None: "light.svg", "dark": "dark.svg"})
    for folder in sets["fxHomeHeaderLogoText"]:
        emptied(folder)
        shutil.copy(BRAND / "wordmark.svg", folder)
        write_images(folder, {None: "wordmark.svg"})

    square = {"each": {"platform": "ios", "size": "1024x1024"}}
    for folder in (
        APP / "Client/Assets/AppIcons.xcassets/AppIcon.appiconset",
        APP / "Extensions/ActionExtension/Media.xcassets/AppIconExtension-iOS.appiconset",
    ):
        emptied(folder)
        for name in ("light", "dark", "tinted"):
            shutil.copy(BRAND / f"icon/{name}.png", folder)
        write_images(folder, {None: "light.png", "dark": "dark.png", "tinted": "tinted.png"}, **square)
    icon = APP / "Client/Assets/LiquidGlassAppIcons/AppIcon.icon"
    shutil.rmtree(icon)
    shutil.copytree(BRAND / "AppIcon.icon", icon)

    # Every other icon to choose from is Firefox's.
    for folder in (APP / "Client/Assets/AppIcons.xcassets").glob("appIconAlternate_*.imageset"):
        if folder.stem != "appIconAlternate_default":
            shutil.rmtree(folder)


def take_out():
    for pattern in FORK["remove"]:
        paths = list(SOURCE.glob(pattern)) or stop(f"nothing to remove at {pattern}")
        for path in paths:
            shutil.rmtree(path) if path.is_dir() else path.unlink()


def main():
    if not PROJECT.is_file():
        stop(f"no Firefox source in {SOURCE}")
    identifiers()
    project()
    texts()
    pictures()
    take_out()


if __name__ == "__main__":
    main()
