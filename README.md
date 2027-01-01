# Hinagi

*[Türkçe](README.tr.md)*

A browser for Android with a layout inspired by Zen Browser. It is an independent fork of Firefox for Android (Fenix) 162.0.2. The engine is GeckoView as published by Mozilla; the interface is the code in this repository. The build replaces Firefox's name and logo inside the engine's archive with Hinagi's. A version for [iPhone and iPad](#iphone-and-ipad) is being tested.

It is not a product of Mozilla or of the Zen Browser project, and it is not affiliated with either.

<p align="center">
  <img src="docs/screens/sidebar-peek.webp" width="400" alt="Left: the sidebar over a page, with the address, Essentials, pinned sites, tabs and Spaces. Right: a link opened in Peek, on a card over the page.">
  <img src="docs/screens/split-editor.webp" width="400" alt="Left: two pages in split view, one above the other. Right: the Space editor by night, with symbols, colours, depth and texture.">
</p>
<p align="center"><sub>Sidebar, Peek, split view and Space editor. Drawn from the app's own code, with sample pages.</sub></p>

## What it does

- **Sidebar.** Tabs live in a vertical list. On a phone it opens when you swipe up from the bar at the bottom. Swipe sideways on that bar to go to the next tab of the Space. On a tablet it stays next to the page, unless compact mode hides it. The address, its buttons and Essentials can move below the tabs, within reach of your thumb, and the whole sidebar to the right.
- **Media.** What plays in another tab gets a card in the sidebar, with buttons for it. A tap on the speaker next to a tab mutes it.
- **Spaces.** Each has its own tabs, pinned sites, symbol and colours, and separate logins if you like. A site can always open in the same one, also from a link in another app.
- **Essentials.** Sites that show up in every Space.
- **Folders.** They keep pinned sites together. A closed folder still shows the page that is on screen.
- **Live folders.** They fill themselves with the newest stories of a site, or the versions of a repository on GitHub. Hinagi finds the RSS or Atom feed from the address, and asks it for news every half hour at most, without cookies and only while the sidebar is open. Feeds behind a login do not work.
- **Archive.** Tabs you have not opened for a while are put away, if you like: after 12 hours, a day, a week or 30 days. A tap brings one back to its Space. Pinned sites and Essentials always stay.
- **Peek.** Hold a link to see the page on a card, without opening a tab. Select words on a page and tap *Search* to see the results the same way.
- **Split view.** Two pages on the screen at once, with a handle between them to change their size. In the sidebar, their tabs stand together in one frame.
- **Windows.** Several windows at once, side by side on a phone or tablet, or freely on a desktop such as Samsung DeX. Each has its own tab and Space. Open one from a tab, a link, the menu of a Space or the app's icon.
- **Space editor.** Colours, depth, texture, name and symbol.
- **Page menu.** A floating card with quick buttons, the icons of your extensions and short rows. What an extension shows for its icon opens on a small card as well.
- **Dialogs and settings.** Extension installs, permissions, site dialogs, sharing, settings, bookmarks, history, downloads and error pages take on the colours of the Space and sit on the same cards.
- From Firefox: extensions, tracking protection, private tabs, passwords, bookmarks, reader view, translation, sync.

![A tablet, with the sidebar next to the page](docs/screens/tablet.webp)

## Installing

Download `hinagi-<version>-arm64-v8a.apk` from [Releases](../../releases) on the phone and open it. Android asks you to let the browser or file manager "install unknown apps". You need Android 8.0 or newer.

The app does not update itself, but the sidebar says when a new version is out. To know, it asks GitHub once a day, without cookies. GitHub sees your IP address, as on any visit. *Settings → Tell me about new versions* turns that off. A new version installs over the old one only if both are signed with the same key.

### With Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) is a free app that watches the releases on GitHub, tells you about new ones and installs them. That way you get Firefox's security fixes without looking for them yourself.

1. Install Obtainium.
2. On the phone, open [Add Hinagi to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2Fhakanviolet%2FHinagi). Or choose *Add App* in Obtainium and enter `https://github.com/hakanviolet/Hinagi`.
3. Add the app and install it from there.

If you already installed Hinagi from Releases, you can add it the same way and keep your tabs and Spaces. You can then turn off Hinagi's own notice about new versions.

### With F-Droid

Hinagi has a repository of its own for [F-Droid](https://f-droid.org). F-Droid's main one does not have it, because Firefox uses some libraries from Google that are not free software.

1. On the phone, open [the page of the repository](https://hakanviolet.github.io/Hinagi/fdroid/repo/) and tap the address. Or choose *Settings → Repositories → +* in F-Droid and enter `https://hakanviolet.github.io/Hinagi/fdroid/repo`.
2. Add the repository and install Hinagi from it.

The package is the one from Releases, so here as well you keep your tabs and Spaces. The version F-Droid shows is that of Firefox. Hinagi's own stands with what is new.

## iPhone and iPad

The version for iOS is a fork of Firefox for iOS. It has the sidebar, Spaces, Essentials, folders, live folders, Peek, split view, the Space editor, the page menu and the controls for what plays in another tab, and several windows on an iPad. It is being tested with TestFlight, so there is no public download yet.

Some things are different from Android:

- The engine is WebKit, the one that comes with iOS. Firefox uses it there as well.
- There are no extensions, because Firefox for iOS has none.
- Sound that a page makes without an audio or video element, as some games do, is neither shown nor muted.
- It needs iOS 15, and separate logins for a Space need iOS 17.
- Hinagi cannot be the default browser until Apple allows it.

## Building

You need Linux or macOS, JDK 25, Python 3, Git, about 20 GB of free disk space, 16 GB of memory and an Android SDK that `ANDROID_HOME` points to (`platforms;android-37.2`, `build-tools;37.0.0`).

```sh
scripts/bootstrap.sh            # downloads Firefox's source and applies the patches
scripts/build.sh                # build/hinagi-<version>-arm64-v8a.apk
scripts/build.sh debug x86_64   # for the emulator
scripts/test.sh                 # Hinagi's own tests
scripts/screenshots.sh          # draws the pictures on this page again
```

For iOS you need a Mac with Xcode 27, Python 3 and Node:

```sh
ios/scripts/bootstrap.sh        # downloads Firefox for iOS and applies the patches
ios/scripts/build.sh            # ios/build/Hinagi.app, for the simulator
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

These workflows run on GitHub's machines:

- **Tests** runs Hinagi's own tests when code reaches `main` and for pull requests.
- **Release** builds the version named in `fork.json`, signs it and publishes it under [Releases](../../releases). Raise `version` first and say what is new under a heading with that number in `CHANGELOG.md`, then choose *Actions → Release → Run workflow*. If the heading is missing, the release lists the commits instead.
- **Website** puts `docs` on GitHub Pages when it changes and after every release, together with the repository for F-Droid. *Settings → Pages → Source* has to be *GitHub Actions* for that.
- **Firefox** looks for a new version of Firefox every day. If there is one, it moves the patches to it, runs the tests and opens a pull request. If something is in the way, it opens an issue that names it.
- **iOS** builds the version for iPhone and iPad and runs its tests when something in `ios` changes. For pull requests it also takes pictures in the simulator and tries the gestures on an iPad, which takes about an hour. *Run workflow* does all of it for any branch.
- **TestFlight** builds that version for real devices, signs it and sends it to TestFlight. It only runs when you start it. The secrets it takes are listed at the top of `.github/workflows/testflight.yml`.
- **Firefox for iOS** does for `ios` what *Firefox* does for Android.

For the pull requests, *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests* has to be on. Without it, the workflow opens an issue with a link instead.

Release takes the signing key from two secrets (*Settings → Secrets and variables → Actions → New repository secret*):

| Name | Value |
| --- | --- |
| `SIGNING_KEY` | What `base64 -w0 hinagi.jks` prints (on macOS `base64 -i hinagi.jks`) |
| `SIGNING_PASSWORD` | The `storePassword` in `signing.properties` |

GitHub stores them encrypted, and only this workflow reads them. The key has to have the alias `hinagi` and the same password as its file.

The list of apps in the repository for F-Droid is signed with another key. This makes one and asks for a new password:

```sh
keytool -genkeypair -keystore fdroid.jks -alias fdroid -keyalg RSA -keysize 4096 -validity 10000 -dname CN=Hinagi
```

*Website* takes it from two more secrets. Back this key up as well. With another one, everybody has to add the repository again.

| Name | Value |
| --- | --- |
| `FDROID_KEY` | What `base64 -w0 fdroid.jks` prints (on macOS `base64 -i fdroid.jks`) |
| `FDROID_PASSWORD` | Its password |

## What is where

| Path | What is in it |
| --- | --- |
| `src/main` | Hinagi's interface (Kotlin, Compose) |
| `src/brand` | Name, icons, colours, error pages and layouts that replace those of Firefox |
| `src/engine` | Scripts that run inside Firefox's engine |
| `src/test` | Tests, and scenes that take pictures of the screens |
| `patches` | Changes to Firefox's files, one patch for each |
| `scripts` | Download, build, test, draw the pictures for this page |
| `CHANGELOG.md` | What is new in each version |
| `docs` | The website, and those pictures in `docs/screens` |
| `fdroid` | What F-Droid says about Hinagi, and the version of its tools |
| `ios` | The version for iPhone and iPad, with its own `src`, `brand`, `patches`, `scripts` and `fork.json` |
| `.github` | The workflows for tests and releases |
| `fork.json` | Versions, languages, the repository that is asked for new versions, and files taken out of the source |
| `engine` | Firefox's source, created by `bootstrap.sh` and not part of the repository |

After changing a file in `engine`, run `scripts/export-patches.py` to write the change to `patches`.

### Moving to a new version of Firefox

The workflow *Firefox* does this by itself as long as Mozilla has not rewritten the places Hinagi changes. If it has, which is to be expected for a new major version, some files need a hand:

1. Run `scripts/update-firefox.py`. It writes the current version to `fork.json`. Do not commit that yet, because the next step compares it with the last commit.
2. Move `engine` away and run `scripts/bootstrap.sh`. It merges the patches with Mozilla's changes and names those that do not fit.
3. Fix those files in `engine`. Places that both have changed are marked with `<<<<<<<`.
4. Run `scripts/prepare.py`, renew the patches with `scripts/export-patches.py` and run the tests.

Security fixes come this way, too. Mozilla releases a new version every two weeks, and a browser that falls behind is not safe for everyday use.

The version for iOS moves the same way. The top of `ios/scripts/update-firefox.py` describes the steps by hand.

### Adding a language

Firefox comes in more than a hundred languages, but its texts mention Firefox by name. Only languages that have been checked for that go into the package: English and Turkish. To add one, put its code into `languages` in `fork.json` and its translations into `src/main/res` and `src/brand/res`.

## How it differs from Firefox

Turned off: telemetry, crash reports, Mozilla's experiments and notifications, sponsored content, onboarding screens, tab groups (Spaces take their place) and features that need Mozilla's own keys (VPN, email masks, page summaries). Mozilla's logos, mascots and the hidden fox game are taken out of the source as well.

The app opens with your last tab instead of the new tab page, no matter how long you were away. Settings → Homepage changes that.

Sync with a Mozilla account and extensions from Mozilla's store keep working.

## Website

The site is the folder `docs`, in English and Turkish, without a build step. GitHub serves it once *Settings → Pages* is set to *Deploy from a branch*, `main`, `/docs`. To look at it before that, run `python3 -m http.server -d docs`.

Its colours come from `docs/site/field.js`, a translation of `src/main/java/app/hinagi/color`. Change both together.

## License

[Mozilla Public License 2.0](LICENSE). Firefox and Mozilla are trademarks of the Mozilla Foundation.
