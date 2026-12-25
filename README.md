# Hinagi

*[Türkçe](README.tr.md)*

A browser for Android with a layout inspired by Zen Browser. It is an independent fork of Firefox for Android (Fenix) 162.0.2. The engine is GeckoView as published by Mozilla; the interface is the code in this repository. The build replaces Firefox's name and logo inside the engine's archive with Hinagi's.

It is not a product of Mozilla or of the Zen Browser project, and it is not affiliated with either.

<p align="center">
  <img src="docs/screens/sidebar-peek.webp" width="400" alt="Left: the sidebar over a page, with the address, Essentials, pinned sites, tabs and Spaces. Right: a link opened in Peek, on a card over the page.">
  <img src="docs/screens/split-editor.webp" width="400" alt="Left: two pages in split view, one above the other. Right: the Space editor by night, with symbols, colours, depth and texture.">
</p>
<p align="center"><sub>Sidebar, Peek, split view and Space editor. Drawn from the app's own code, with sample pages.</sub></p>

## What it does

- **Sidebar.** Tabs live in a vertical list. On a phone it opens when you swipe up from the bar at the bottom. On a tablet it stays next to the page, unless compact mode hides it.
- **Spaces.** Each has its own tabs, pinned sites, symbol and colours, and separate logins if you like.
- **Essentials.** Sites that show up in every Space.
- **Peek.** Hold a link to see the page on a card, without opening a tab.
- **Split view.** Two pages on the screen at once, with a handle between them to change their size.
- **Space editor.** Colours, depth, texture, name and symbol.
- **Page menu.** A floating card with quick buttons, the icons of your extensions and short rows. What an extension shows for its icon opens on a small card as well.
- **Dialogs and settings.** Extension installs, permissions, site dialogs, sharing, settings, bookmarks, history, downloads and error pages take on the colours of the Space and sit on the same cards.
- From Firefox: extensions, tracking protection, private tabs, passwords, bookmarks, reader view, translation, sync.

![A tablet, with the sidebar next to the page](docs/screens/tablet.webp)

## Installing

Download `hinagi-<version>-arm64-v8a.apk` from [Releases](../../releases) on the phone and open it. Android asks you to let the browser or file manager "install unknown apps". You need Android 8.0 or newer.

The app does not update itself. A new version installs over the old one only if both are signed with the same key.

## Building

You need Linux or macOS, JDK 25, Python 3, Git, about 20 GB of free disk space, 16 GB of memory and an Android SDK that `ANDROID_HOME` points to (`platforms;android-37.2`, `build-tools;37.0.0`).

```sh
scripts/bootstrap.sh            # downloads Firefox's source and applies the patches
scripts/build.sh                # build/hinagi-<version>-arm64-v8a.apk
scripts/build.sh debug x86_64   # for the emulator
scripts/test.sh                 # Hinagi's own tests
scripts/screenshots.sh          # draws the pictures on this page again
```

### Signing

Packages for release are signed with the key named in `signing.properties`. Without that file the build stops, unless you set `HINAGI_ALLOW_DEBUG_SIGNING=1` to use the debug key of your computer.

```properties
storeFile=hinagi.jks
storePassword=…
keyAlias=hinagi
keyPassword=…
```

Keep both files to yourself and back them up. If the key is lost, the installed app cannot be updated any more. It has to be removed and installed again.

## Building on GitHub

Two workflows run on GitHub's machines:

- **Tests** runs Hinagi's own tests when code reaches `main` and for pull requests.
- **Release** builds the version named in `fork.json`, signs it and publishes it under [Releases](../../releases). Raise `version` first, then choose *Actions → Release → Run workflow*.

Release takes the signing key from two secrets (*Settings → Secrets and variables → Actions → New repository secret*):

| Name | Value |
| --- | --- |
| `SIGNING_KEY` | What `base64 -w0 hinagi.jks` prints (on macOS `base64 -i hinagi.jks`) |
| `SIGNING_PASSWORD` | The `storePassword` in `signing.properties` |

GitHub stores them encrypted, and only this workflow reads them. The key has to have the alias `hinagi` and the same password as its file.

## What is where

| Path | What is in it |
| --- | --- |
| `src/main` | Hinagi's interface (Kotlin, Compose) |
| `src/brand` | Name, icons, colours, error pages and layouts that replace those of Firefox |
| `src/engine` | Scripts that run inside Firefox's engine |
| `src/test` | Tests, and scenes that take pictures of the screens |
| `patches` | Changes to Firefox's files, one patch for each |
| `scripts` | Download, build, test, draw the pictures for this page |
| `docs` | Those pictures |
| `.github` | The workflows for tests and releases |
| `fork.json` | Versions, languages and files taken out of the source |
| `engine` | Firefox's source, created by `bootstrap.sh` and not part of the repository |

After changing a file in `engine`, run `scripts/export-patches.py` to write the change to `patches`.

### Moving to a new version of Firefox

1. Update `version`, `buildId`, `source` and `sha256` in `fork.json`.
2. Remove `engine` and run `scripts/bootstrap.sh`. It names the patches that no longer fit.
3. Fix those files by hand, renew the patches with `scripts/export-patches.py` and run the tests.

Security fixes come this way, too. Mozilla releases a new version every two weeks, and a browser that falls behind is not safe for everyday use.

### Adding a language

Firefox comes in more than a hundred languages, but its texts mention Firefox by name. Only languages that have been checked for that go into the package: English and Turkish. To add one, put its code into `languages` in `fork.json` and its translations into `src/main/res` and `src/brand/res`.

## How it differs from Firefox

Turned off: telemetry, crash reports, Mozilla's experiments and notifications, sponsored content, onboarding screens, tab groups (Spaces take their place) and features that need Mozilla's own keys (VPN, email masks, page summaries). Mozilla's logos, mascots and the hidden fox game are taken out of the source as well.

The app opens with your last tab instead of the new tab page, no matter how long you were away. Settings → Homepage changes that.

Sync with a Mozilla account and extensions from Mozilla's store keep working.

## License

[Mozilla Public License 2.0](LICENSE). Firefox and Mozilla are trademarks of the Mozilla Foundation.
