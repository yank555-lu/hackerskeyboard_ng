# Hacker's Keyboard NG

<img src="app/src/main/res/drawable-nodpi/about_avatar.webp" alt="Yank555.lu avatar" width="96" align="right">

A personal, modernized fork of [Hacker's Keyboard](https://github.com/klausw/hackerskeyboard) by Klaus Weidner, maintained by Jean-Pierre Rasquin (yank555.lu@gmail.com). Upstream has been inactive since 2019; NG keeps the keyboard working on current Android versions.

Claude, Anthropic's AI, does the heavy lifting on NG: code, translations and builds. Jean-Pierre brings the ideas, tests everything and makes the decisions.

## What's different from upstream

- Runs on Android 9 (API 28) and newer, built for Android 17 (targetSdk 37), including edge-to-edge and the gesture or 3-button navigation bar.
- Modern build: Gradle wrapper, Android Gradle Plugin 9, AndroidX, NDK with 16 KB page support.
- The app is the settings: no separate main page. A short top level with icons (Setup, Languages, Appearance, Layout, Typing, Sound & vibration, Gestures & keys, Emoji, Backup & restore, Updates, About) opens one screen per group, and each entry's summary shows its current state (layouts and app language, theme and height, swipe actions, last backup, ...). Setup switches the keyboard on, makes it the current one and has a field to try it; the app opens there until the keyboard is in use. About shows the maintainer's avatar, the version, the NG story and links to the NG and original project pages. Built with AndroidX Preference, light and dark theme, orange accent.
- Extra layouts and tweaks: Luxembourgish (lb) and Swiss French (fr-CH) layouts, lb function keyboard, popup speed and duration settings, slow swiping, AutoCaps fixes.
- Emoji panel with search (Unicode emoji 17.0 with keywords), recently used emoji and one global skin tone. The settings key or the smiley key opens it. The emoji and search words load in the background when the keyboard first shows, so the panel opens without a pause.
- E-ink mode for e-paper devices (switches on by itself on Onyx Boox): black and white keys, no key preview, no animations, only changed keys redrawn. On Onyx Boox the keyboard also uses a fast refresh waveform through the Onyx SDK (Fast or Fastest, set in Appearance), with an optional ghosting cleanup each time it opens.
- Plain Black theme: the e-ink look in black and dark grey, with normal animations. Theme names are translated.
- Keyboard stretched evenly to the full screen width, with equal side margins.
- Hardware-accelerated drawing (GPU) by default, with less work per key press; Appearance > Drawing method can switch back to software drawing.
- Smaller download: release builds are shrunk with R8, key icons are sharp vector drawings, only ARM processors are built for, and the emoji search words are stored compactly.
- Optional name suggestions from your contacts (Typing > Suggest names from contacts; asks for the contacts permission only when switched on).
- Settings backup and restore to a folder of your choice: nightly, manual and after-change backups, each with its own keep count. After-change backups are planned through WorkManager, so they happen even if Android stops the keyboard.
- Optional in-app updates from the public releases repo (`hackerskeyboard_ng-releases`). Privacy first: the app only goes online after you switch on Settings > Updates > "Use the internet for updates" (off by default); until then "Check now" simply opens the releases page in your browser. Once on, the Updates screen shows the installed version, checks for a new one, shows its release notes and downloads and installs it (Android asks to confirm), and a daily check (can be switched off) shows a notification when a new version is out. Only the updater uses the internet permission; the keyboard itself never goes online, and nothing you type is ever sent.
- Settings and main page translated into 28 languages, with an App language setting to override the system language.
- Includes all upstream changes up to v1.41.1, Material Black theme and the Esperanto alternate characters.

Versions are named `vX.Y.Z NG (Yank555.lu)`.

## Installing

Download the APK from the latest release in the releases repository and install it on the device. New versions install over old ones because every build is signed with the same key.

After the first install, open the app: it starts on the Setup screen, which switches the keyboard on in Android and makes it the current keyboard.

## Building

Builds run on GitHub Actions; no local Android Studio setup is needed.

- **Build** (`.github/workflows/build.yml`) runs on every push to `master-ng`, on pull requests, and by hand. It uploads debug and release APKs as artifacts and keeps only the 5 newest builds, deleting older ones so the free plan's Actions storage doesn't fill up. These test builds are numbered one above the latest release (e.g. `v2.1.2-dev` after 2.1.1), so they install over it.
- **Release** (`.github/workflows/release.yml`): Actions > Release > Run workflow, enter a version such as `2.2.0`. It tags the commit `v2.2.0-ng`, builds the signed APK and publishes it as a release in `hackerskeyboard_ng-releases`. A version that failed before publishing can be run again; a version that is already published is refused.

Repository secrets used by the workflows:

- `SIGNING_KEYSTORE_B64`: the signing keystore, base64 encoded. Without it, builds fall back to a throwaway debug key (Release refuses to run).
- `RELEASES_TOKEN`: a fine-grained token with "Contents: read and write" on `hackerskeyboard_ng-releases` only.
- `SIGNING_NEW_KEYSTORE_B64` and `SIGNING_NEW_PASSWORD`: the new 4096-bit release key (PKCS12, alias `hackerskeyboard-ng`) and its password. When both are set, every APK is signed with **key rotation** (`tools/signing/sign-rotated.sh`): the old key (a 1024-bit Android debug key) hands over to the new one through APK Signature Scheme v3, so installed keyboards update without uninstalling, and Android 9+ trusts only the new key afterwards. Keep the old key secret too: it is needed to sign the rotation lineage.

To build locally anyway: JDK 17 or newer and the Android SDK (with NDK and CMake), then `./gradlew assembleDebug`.

## Branches

- `master-ng`: development branch (default). All work goes here through pull requests.
- `v1.41.1ng`: the 2019 state this fork started from, kept untouched.
- `master`: old branch, not used.

## License

Apache License 2.0, see [LICENSE](LICENSE). Based on the AOSP Gingerbread keyboard and Hacker's Keyboard; see [README-hackerskeyboard.txt](README-hackerskeyboard.txt) for the original notes.

---

## Original upstream description

### Overview

Are you missing the key layout you're used to from your computer when using an Android device? This software keyboard has separate number keys, punctuation in the usual places, and arrow keys. It is based on the AOSP Gingerbread soft keyboard, so it supports multitouch for the modifier keys.

This keyboard is especially useful if you use ConnectBot for SSH access. It provides working Tab/Ctrl/Esc keys, and the arrow keys are essential for devices such as the Xoom tablet or Nexus S that don't have a trackball or D-Pad.

The supported keyboard layouts include Armenian (Հայերեն), Arabic (العربية),
British (en\_GB), Bulgarian (български език), Czech (Čeština), Danish (dansk),
Carpalx English (language "en-CX"), Dvorak English (language "en-DV"), English
(QWERTY), Finnish (Suomi), French (Français, AZERTY), German (Deutsch, QWERTZ),
German Neo2 (Deutsch, language "de-NE"),
Greek (ελληνικά), Hebrew (עברית), Hungarian (Magyar), Italian (Italiano), Lao
(ພາສາລາວ), Norwegian (Norsk bokmål), Persian (فارسی), Portuguese (Português),
Romanian (Română), Russian (Русский), Russian phonetic (Русский, ru-rPH),
Serbian (Српски), Slovak (Slovenčina), Slovenian
(Slovenščina)/Bosnian/Croatian/Latin Serbian, Spanish (Español, Español
Latinoamérica), Swedish (Svenska), Tamil (தமிழ்), Thai (ไทย), Turkish (Türkçe),
and Ukrainian (українська мова).

To install, get **[Hacker's
Keyboard](https://play.google.com/store/apps/details?id=org.pocketworkstation.pckeyboard)**
from the Play Store, plus optional [dictionary
packs](https://play.google.com/store/apps/developer?id=Klaus+Weidner).

## Additional resources ##

See the **[Release Notes](https://github.com/klausw/hackerskeyboard/wiki/ReleaseNotes)** for changes in the Play Store released versions.

Having problems? See the **[User's Guide](https://github.com/klausw/hackerskeyboard/wiki/UsersGuide)** and **[FAQ](https://github.com/klausw/hackerskeyboard/wiki/FrequentlyAskedQuestions)**, and check the [issue tracker](https://github.com/klausw/hackerskeyboard/issues) for known bugs or filing new ones.

Comments, requests, or contributions? Join the [discussion group](http://groups.google.com/group/hackerskeyboard/).

Application developers: see [the page about keyboard support in applications](https://github.com/klausw/hackerskeyboard/wiki/KeyboardSupportInApplications) if you want to enable the additional keys in your Android application, the same method also works for hardware USB or Bluetooth keyboards.

![hk-5row-en-s.png](hk-5row-en-s.png)
