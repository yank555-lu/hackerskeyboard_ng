# Hacker's Keyboard NG

<img src="app/src/main/res/drawable-nodpi/about_avatar.webp" alt="Yank555.lu avatar" width="96" align="right">

A personal, modernized fork of [Hacker's Keyboard](https://github.com/klausw/hackerskeyboard) by Klaus Weidner, maintained by Jean-Pierre Rasquin (yank555.lu@gmail.com). Upstream has been inactive since 2019; NG keeps the keyboard working on current Android versions.

Claude, Anthropic's AI, does the heavy lifting on NG: code, translations and builds. Jean-Pierre brings the ideas, tests everything and makes the decisions.

<img src="docs/screenshot-plain-black.jpg" alt="Plain Black theme, Luxembourgish layout" width="49%"> <img src="docs/screenshot-material-dark.jpg" alt="Material Dark theme, Luxembourgish layout" width="49%">

*Luxembourgish full layout in the Plain Black (left) and Material Dark (right) themes.*

## What's different from upstream

NG differs from the last official Hacker's Keyboard, v1.41.1 by Klaus Weidner (2019), in the areas below. It includes everything in 1.41.1 plus the later upstream Esperanto alternate characters, so this list covers only what NG adds or changes.

### Platform, speed and size

- Runs on Android 9 (API 28) and newer and is built for Android 17 (targetSdk 37).
- Works edge-to-edge with both gesture and 3-button navigation.
- Modern build: Gradle wrapper, Android Gradle Plugin 9, AndroidX, NDK with 16 KB memory page support.
- Drawing on the GPU by default, with less work per key press. On e-ink only the keys that change are redrawn. Appearance > Drawing method can switch back to software drawing.
- Emoji and their search words load in the background when the keyboard first shows, so the emoji panel opens without a pause.
- Download is about 14 MB, 10 MB of it dictionaries, thanks to R8 code shrinking, vector key icons, ARM-only builds and compactly stored emoji search words.

### Settings app

- The app is the settings. The old main page with its buttons and dictionary-pack links is gone.
- A short top level with icons: Setup, Languages, Appearance, Layout, Typing, Sound & vibration, Gestures & keys, Emoji, Backup & restore, Updates, About. Each entry's summary shows its current state (layouts and app language, theme and height, swipe actions, last backup, ...).
- Setup switches the keyboard on, makes it the current one and has two test fields, one for text and one for numbers (it accepts every number pad key). The app opens there until the keyboard is in use.
- About shows the maintainer's avatar, the version, the NG story with a short feature list, and links to the NG and original project pages.
- Light and dark theme with an orange accent (AndroidX Preference).

### Look: themes and e-ink

- E-ink mode for e-paper screens: white keys, black labels, thin frames, no key preview, no animations, only changed keys redrawn. It switches on by itself on Onyx Boox.
- On Onyx Boox the keyboard uses the fast refresh modes of the Onyx SDK (Normal, Fast or Fastest, set in Appearance), with an optional ghosting cleanup each time it opens.
- New Plain Black theme: the e-ink look in black and dark grey, with normal animations.
- Theme names are translated, and so is the optional keyboard notification, which stays put once it's shown.
- The keyboard is stretched evenly to the full screen width, with equal margins left and right.
- The Fn layer uses the same label sizes as the letters, so keys both have (Esc, Ctrl, Alt, Del, ...) look the same.

### Keys and layouts

- Luxembourgish (lb) and Swiss French (fr-CH) layouts, plus a Luxembourgish function keyboard. Luxembourgish also has a 4-row layout (QWERTZ, accents on long press, digits on long press of the top row).
- New number pad (phone number fields), computer style (7 8 9 on top), five columns: big centred digits, Del and backspace side by side, space and -, cursor keys ◁ ▷, Tab and Done. 0 always shows + in its corner (long-press for +); long-press . for , : ;
- A symbols page in the same shape (keys both pages share stay in place): ( / ) * # % = € : , . with grey corner hints for their long-press extras ([ { < on (, ] } > on ), \ | on /, ^ on *, ~ on #, & on %, + on -, ! on =, $ £ on €, ; on :). The old dialer keys N, Pause and Wait are gone.
- All number pad keys are plain text, no pictures.
- Setting "Fn key opens" (Gestures & keys): the Fn keys (default) or the number pad, with a long press doing the other (Fn shows a small 123 hint, or reads 123 with an Fn hint; on the Fn layer it reads ABC). So the number pad can be opened in any field; a long press on *#( or 123 on the number pad goes back to the letters (both show an ABC hint). On the 4-row layouts, a long press on ?123 (or ABC) opens the number pad too.
- The smiley key and, optionally, the settings key open the emoji panel.
- Long presses that switch panels (Fn, settings/emoji key, ?123 and the number pad's *#( / 123) open a small popup showing what they do (123, ABC, Fn, settings or emoji). It works like any long-press popup: lift on it to switch, slide off and lift elsewhere to do nothing. Fn is a panel switch too: a tap switches to the Fn layer (and ABC back); it is no longer held like Shift.
- The number pad always uses the normal long-press delay (the longer delay for sliding from ?123 stays on the 4-row layouts).
- The settings key of the 4-row layouts follows "Settings key opens" too: it shows the settings or emoji icon and a long-press hint.

### Dictionaries and suggestions

- Dictionaries for 35 languages are included; the original needed extra apps for them: Luxembourgish, French, German, English, Arabic, Bulgarian, Catalan, Croatian, Czech, Danish, Dutch, Filipino, Finnish, Greek, Hebrew, Hungarian, Indonesian, Italian, Latvian, Lithuanian, Norwegian, Persian, Polish, Portuguese, Romanian, Russian, Serbian, Slovak, Slovenian, Spanish, Swedish, Tamil, Turkish, Ukrainian and Vietnamese. By default, words are suggested in the language of the current layout.
- Add your own languages with + under Typing > Dictionaries to get suggestions in all of them at the same time, whatever the layout. Drag your preferred ones up: their words come first when several fit about equally well, while the languages of your last words count more. − removes a language; without any, the layout's language is used again.
- Accents and capitals don't have to be typed: "ecole" suggests "école", "strasse" suggests "Straße". Words after a short beginning like d', l', qu' or dell' are found too.
- Two neighbouring letters typed in the wrong order are corrected too: "thnak" suggests "thank", "Hasu" suggests "Haus".
- Picking or saving a word in the suggestion row vibrates and clicks like a key, following the Sound & vibration settings.
- With a Luxembourgish layout, a colon stands apart from the word: the space before it stays after a picked word, as it already does in French, and "Test:" becomes "Test :" when you type the space after it. Backspace right after undoes that; switching off Quick fixes turns it off.
- "Touch to correct words" (Typing, off by default) shows suggestions for a finished word when you put the cursor in it; picking one replaces the word.
- Words you save (long-press the first word of the suggestion row) and words the keyboard has learned go into Android's personal dictionary for all languages, so they are suggested with every layout. Typing > Save words for can limit them to the current layout's language.
- Typing > Learned words lists the words the keyboard is still learning, with their language, and can delete wrong ones. A button there opens Android's personal dictionary, where words go once you have used them about 12 times.
- The add-on dictionary apps still work for the layouts without an included dictionary (Armenian, Georgian, Lao, Romansh, Sinhala, Thai).

### Typing and popups

- Long-press popups are centred on the row above the pressed key and never cover the row you type on, whatever the key height (number pad, tablets).
- While your finger stays in the pressed key's row, lifting it types the highlighted popup key. The range is measured in keys, so big tablets work as well as phones.
- Popup speed and popup duration settings.
- Slow swiping and AutoCaps fixes.
- Enter right after an underlined word no longer repeats the word on the new line in some newer apps (those made with Jetpack Compose).
- Swipes (or volume keys) set to change the keyboard height go up to 75%, like the setting. The change is temporary: once the keyboard has been closed for more than 30 seconds, it opens at the height from the settings again.
- Fewer questions to the app per typed letter (capitals, word before the cursor), which helps in slow apps and over remote connections.
- Optional name suggestions from your contacts (Typing > Suggest names from contacts). The contacts permission is asked only when you switch it on.

### Emoji

- New emoji panel with all Unicode 17.0 emoji, sorted in categories. It takes the place of the keys and the suggestion row, so the keyboard keeps its height.
- Search by keyword, in English and the keyboard's language, using the normal keyboard with a search strip above it.
- Recently used emoji (100 remembered, scrollable, always ending on a full row); long-press one to remove it.
- One global skin tone setting instead of a popup per emoji.
- Under the category tabs, a row of keys like the keyboard's: ABC (back to the keys), ◁, space, ▷, Del and backspace; the arrows, Del and backspace repeat while held.
- Emoji the device's font can't draw are hidden.

### Languages

- Settings fully translated into 28 languages, including Luxembourgish, French, German and Italian.
- An App language setting overrides the system language for everything the app shows: settings, notifications, emoji panel, hints and the Enter key's label (Next, Done...).
- Upstream's Esperanto alternate characters, released after 1.41.1, are included.

### Backup, updates and privacy

- Settings backup and restore to a folder you choose: nightly, manual and after-change backups, each kind with its own keep count. Every backup is read back and checked ("checked ✓" behind the last backup); older ones are only deleted after a good one. If an automatic backup still fails after a few tries, you get a notification. "Encrypt backups" locks them with a password, in the open [age](https://age-encryption.org) format (`age -d backup.json.age > backup.json` opens one without the keyboard). Encrypted backups also hold your words: the ones you added and what the keyboard learned. A restore only adds words, it never removes any. The nightly backup starts at its set time, also while the phone sleeps. After-change backups are planned through WorkManager, so they happen even if Android stops the keyboard.
- Optional in-app updates from the public releases repo (`hackerskeyboard_ng-releases`), with release notes, download and install (Android asks to confirm), and a daily check that can be switched off. A test build (`-dev`) is offered the release with the same number.
- Privacy first: the app only goes online after you switch on Settings > Updates > "Use the internet for updates" (off by default). Until then, "Check now" opens the release page in your browser.
- Only the updater uses the internet. The keyboard itself never goes online, and nothing you type is ever sent.

### Removed

- The old main page, its "More" button and the dictionary-pack links (dictionaries are included now).
- Android versions older than 9.
- The dialer keys N, Pause and Wait on the number pad.
- Unused code, old icons and leftover strings.

Versions are named `vX.Y.Z NG (Yank555.lu)`.

## Installing

Download the APK from the [latest release](https://github.com/yank555-lu/hackerskeyboard_ng-releases/releases/latest) and install it on the device. New versions install over old ones because every build is signed with the same key. After that, Settings > Updates can fetch new versions for you once you allow it to use the internet, or open the release download page in your browser.

After the first install, open the app: it starts on the Setup screen, which switches the keyboard on in Android and makes it the current keyboard.

### Moving from 3.8.1 or older

The app now has its own name on the device, `lu.yank555.hackerskeyboard`, instead of the original project's `org.pocketworkstation.pckeyboard`. Android sees it as a different app, so this step can't be done by the in-app update:

1. In the old app, under Settings > Backup & restore, switch on "Encrypt backups" and set a password: only encrypted backups also hold your words. Then tap Back up now.
2. Install the new version from the [latest release](https://github.com/yank555-lu/hackerskeyboard_ng-releases/releases/latest). Both apps are now on the device, with the same name and icon.
3. Open the new one, follow the Setup screen, then pick the same backup folder under Backup & restore and restore the backup; it asks for the password. Follow Setup first: Android only accepts your added words once the keyboard is switched on.
4. Uninstall the old app.

## Building

Builds run on GitHub Actions; no local Android Studio setup is needed.

- **Build** (`.github/workflows/build.yml`) runs only on request: Actions > Build > Run workflow (pick the branch). It uploads the release APK as an artifact (kept 7 days) and keeps only the 5 newest builds. These test builds are numbered one above the latest release (e.g. `v2.1.2-dev` after 2.1.1), so they install over it. When that release comes out, the app's update check offers it over the test build.
- **Release** (`.github/workflows/release.yml`): Actions > Release > Run workflow, enter a version such as `2.2.0`. It tags the commit `v2.2.0-ng`, builds the signed APK and publishes it as a release in `hackerskeyboard_ng-releases`. A version that failed before publishing can be run again; a version that is already published is refused.

Repository secrets used by the workflows:

- `SIGNING_NEW_KEYSTORE_B64`: the signing keystore (PKCS12, key alias `hackerskeyboard-ng`), base64 encoded. Without it, builds fall back to a throwaway debug key (Release refuses to run).
- `SIGNING_NEW_PASSWORD`: the keystore's password.
- `RELEASES_TOKEN`: a fine-grained token with "Contents: read and write" on `hackerskeyboard_ng-releases` only.

To build locally anyway: JDK 17 or newer and the Android SDK (with NDK and CMake), then `./gradlew assembleDebug`.

## Dictionaries

The word lists in `app/src/main/assets/dict` are made by [`tools/dictionaries/generate.py`](tools/dictionaries/generate.py), which describes the steps. Everyday Luxembourgish words that are missing or come too late can be added to [`lb_everyday.txt`](tools/dictionaries/lb_everyday.txt) before running it again. The sources and their licences are listed in [`NOTICE.txt`](app/src/main/assets/dict/NOTICE.txt), which is also in the app.

## Branches

- `master-ng`: development branch (default). All work goes here through pull requests.
- `v1.41.1ng`: the 2019 state this fork started from, kept untouched.
- `master`: Klaus Weidner's original code, an exact 1:1 copy of [klausw/hackerskeyboard](https://github.com/klausw/hackerskeyboard) master (9202d9d), kept untouched for reference.

## License

Apache License 2.0, see [LICENSE](LICENSE), except for the word lists, see [NOTICE.txt](app/src/main/assets/dict/NOTICE.txt). Encrypted backups use Bouncy Castle, see [its license](app/src/main/assets/bouncycastle-LICENSE.txt). Based on the AOSP Gingerbread keyboard and Hacker's Keyboard ([original project](https://github.com/klausw/hackerskeyboard)).

---

## Original upstream description

*Kept from Klaus Weidner's README. Play Store, wiki and discussion group links were removed: they describe the original app, not NG.*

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

## Additional resources ##

Application developers: see [the page about keyboard support in applications](https://github.com/klausw/hackerskeyboard/wiki/KeyboardSupportInApplications) if you want to enable the additional keys in your Android application, the same method also works for hardware USB or Bluetooth keyboards.
