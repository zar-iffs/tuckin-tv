# Tuck-In TV

<p align="center"><img src="docs/banner.png" width="420" alt="Tuck-In TV"></p>

Tucks your Android TV in at bedtime and keeps YouTube Shorts behind a parent PIN.

A small, open-source app for Google TV / Android TV. No account, no internet access, no ads.

## Why Tuck-In TV

- **Simple.** Set a PIN and switch it on. There are no kids profiles, supervised accounts or Family Link to set up,
  and the kids can keep using your own account.
- **Only what you want gated.** Normal YouTube videos play as usual; only Shorts ask for a parent PIN.
- **One PIN for both parents,** for the Shorts gate and the night lock.
- **A bedtime you choose.** Pick anything from 21:00 to 23:30 in the app (PIN needed); the reminders follow.
- **Parent choices instead of a hard stop.** Allow Shorts for 30 minutes or 1 hour; remind again in 30 minutes,
  1 hour, or switch the night lock off for the night.
- **Private.** No account, no internet permission, no ads. The code is here to read.
- **TV only, by design.** It does one job on one device.

Installing is a sideload (it is not on the Play Store): get the APK with the Downloader app and switch on two permissions (see Install).

## Screenshots

| Home screen | Settings screen |
|---|---|
| ![Tuck-In TV in the apps row on the TV's home screen](docs/screenshots/home-banner.png) | ![Settings screen: status headline, Recent list, the Shorts gate and Night lock switches and the Bedtime button](docs/screenshots/settings.png) |

| Shorts gate | After the PIN |
|---|---|
| ![PIN screen shown when a Short starts](docs/screenshots/shorts-pin.png) | ![Choice to allow Shorts for 30 minutes or 1 hour](docs/screenshots/shorts-allow.png) |

| Bedtime choice |
|---|
| <img src="docs/screenshots/bedtime.png" alt="Bedtime choices after entering the PIN" width="50%"> |

Taken on a 4K Google TV (TCL 55C655). The TV draws its interface at 1920x1080, so the screenshots are 1080p. The settings screen shows the status on the left (headline, the rows and the Recent list) and the two switches, the Bedtime button and the buttons on the right. This shot was taken after a parent had entered the PIN, so the Shorts gate reads "Allowed until 00:03" and Night lock "Paused until 00:00"; normally they read "ON" and "ON. Locks at 23:00, opens at 06:00".

## What it does

**Night lock**
- Reminder banners 60 and 30 minutes before bedtime (22:00 and 22:30 with the default 23:00 bedtime),
  a card with the app's icon reading "TV locks at 23:00" and "30 minutes left".
- From bedtime to 06:00 it pauses playback and puts a PIN screen over whatever is on.
- After a correct PIN a parent chooses: remind again in 30 minutes, remind again in 1 hour,
  or off for the rest of the night (until 06:00).

**Shorts gate**
- When the YouTube TV app plays a Short, it is paused and a PIN screen appears.
- After a correct PIN a parent chooses to allow Shorts for 30 minutes or 1 hour.
  Back on the PIN screen leaves the Short and returns to YouTube.
- Tip: turn off video previews in YouTube on the TV (menu, **Settings**, **Previews**, **Off**). A preview of a
  video 3 minutes or shorter looks the same to the app as a Short, so it can bring up the PIN screen.

**Settings screen**
- Two switches, "Night lock" and "Shorts gate", styled like Android TV's own settings.
  Turning one off needs the PIN; turning one on does not.
- A **Bedtime** button: a parent picks 21:00, 21:30, 22:00, 22:30, 23:00 (default) or 23:30 after entering the PIN.
  The reminders follow automatically. Handy for a stricter night, such as before exams. The wake-up time stays 06:00.
- A short status on the left: a headline ("All set" or "Needs attention", with what to press to fix it), whether the
  Shorts gate and the night lock are on, the reminder times, and a **Recent** list of the last three things that
  happened (a reminder shown, Shorts allowed for 30 minutes, the bedtime changed, and so on).
- Technical details for bug reports stay out of sight: select the "Tuck-In TV" title five times to show or hide them.

One PIN (4 to 8 digits), stored only as a salted PBKDF2 hash. Five wrong tries in a row lock the pad
for 5 minutes, then 10, 20, 40 and 60.

The wake-up time, snooze lengths and Shorts allowances are in
[`Config.kt`](app/src/main/java/my/tuckin/tv/logic/Config.kt). Times use the TV's own clock and time zone.
The bedtime is one setting for every night; there is no per-weekday schedule yet.

## How it works, and what it can see

| Part | Permission | What it sees |
|---|---|---|
| Night lock | Accessibility service | Which app is in front (window changes only). It does not read screen content. |
| Shorts gate | Notification access | What the YouTube TV app reports as "now playing": playing or paused, and which buttons it offers. It never reads a notification. |

YouTube TV draws its own screen, so the screen cannot be read to spot a Short. Instead the Shorts gate uses a
measured rule: a **playing** YouTube session that offers **neither previous nor next** and is **at most 3 minutes
long** is a Short. On the test TV a Short reported 334 for its available actions and a normal video 382 (the same plus
previous and next). The previews that autoplay on the home screen also report 334, but with the full video's length.
The rule is a heuristic. A short video (3 minutes or less) that offers neither, including the home-screen preview of
one, would ask for the PIN; a Short that offers them, or reports no length, would not be caught.

Nothing leaves the device: the app declares no internet permission.

## Requirements

- Android TV or Google TV on Android 8.0 or newer. Developed and tested on one TV (TCL 55C655, Google TV).
- Only the TV and its remote for the main install below. The `adb` route needs a computer on the same network
  (Developer options and network debugging on).

## Install

**Panduan dalam Bahasa Melayu (PDF, 2 muka surat, dengan gambar):** [docs/Panduan-Pasang-Tuck-In-TV-BM.pdf](docs/Panduan-Pasang-Tuck-In-TV-BM.pdf). This PDF guide is in Malay.

You only need the TV and its remote. The permission steps depend on your TV maker's Settings and have not been
tested on every TV, so use the `adb` route below if one of them is missing.

1. On the TV, install **Downloader** (by AFTVnews) from the Play Store and open it.
2. In its URL box type the code **`6265664`** and press Go. It always downloads the newest version
   (`github.com/zar-iffs/tuckin-tv/raw/main/releases/TuckInTV-latest.apk`, which you can also type in full).
3. Press Install. If Android blocks it, allow "Install unknown apps" for Downloader, then go back and press Install.
   Open the app (it is also in the apps row). Using a USB drive and a file manager app works the same way.
4. Press **Set or change PIN** and enter the PIN twice.
5. Press **Open Accessibility settings** and switch **Tuck-In TV** on (this runs the night lock). If Android says
   "restricted setting", go to Settings > Apps > See all apps > Tuck-In TV > menu > **Allow restricted settings**, then try again.
6. Press **Open notification access** and switch **Tuck-In TV** on (this runs the Shorts gate). If your TV has no such
   screen, use the `adb` command in the section below. Without it the night lock still works but Shorts are not checked.
7. The settings screen should say "All set. Tuck-In TV is watching." with a green dot. If it says "Needs attention", the line in amber tells you which button to press.

## Install with a computer (adb)

Prefer a computer, or a step above did not work? Download the ready-made APK, no need to build it yourself:
[`releases/TuckInTV-0.5.10.apk`](releases/TuckInTV-0.5.10.apk)
(SHA-256 `00cd40a710c3fb6b616892f327be685b721259751e5f6d040ccd71603eaed7a3`). Then, from a computer in the same folder:

```
adb connect <TV-IP>:5555
adb install -r TuckInTV-0.5.10.apk
adb shell am start -n my.tuckin.tv/.SetupActivity
```

Then on the TV (the app also appears in the apps row):

1. **Set or change PIN**: enter a PIN twice.
2. **Accessibility service**: Settings > Accessibility > Tuck-In TV > On. Or with adb, only if the value is empty:
   ```
   adb shell settings get secure enabled_accessibility_services
   adb shell settings put secure enabled_accessibility_services my.tuckin.tv/my.tuckin.tv.TuckInService
   adb shell settings put secure accessibility_enabled 1
   ```
   If the first command prints anything other than `null` or a blank line, add
   `:my.tuckin.tv/my.tuckin.tv.TuckInService` to the end of the existing value instead of replacing it.
   If Android says "restricted setting", open Settings > Apps > Tuck-In TV > menu > "Allow restricted settings".
3. **Notification access** (for the Shorts gate):
   ```
   adb shell settings get secure enabled_notification_listeners
   adb shell cmd notification allow_listener my.tuckin.tv/my.tuckin.tv.MediaWatcher
   ```
   `allow_listener` adds to the list; it does not overwrite other apps' entries.
4. The settings screen should show: PIN set, Service ON, Night lock ON, Shorts gate ON.

<details>
<summary><b>Want an AI assistant to guide you through the install?</b></summary>

Paste this into any AI chat assistant (Claude, ChatGPT, Gemini and so on), then follow along and paste back
what your computer or TV prints.

```
I want to install Tuck-In TV on my Google TV / Android TV. It is an open-source parental app
(https://github.com/zar-iffs/tuckin-tv) that locks the TV at night behind a parent PIN and
puts YouTube Shorts behind the same PIN. It is installed from a computer with adb; it is not on
the Play Store. Please guide me one step at a time. Give me one step, wait for me to say it
worked (or paste the output), then give the next one. Keep it short and plain.

Facts to use, please do not invent others:
- Package: my.tuckin.tv. The app has no internet permission.
- The APK to install is releases/TuckInTV-0.5.10.apk in the repo (download it first).
- Install: adb connect <TV-IP>:5555, then adb install -r TuckInTV-0.5.10.apk, then
  adb shell am start -n my.tuckin.tv/.SetupActivity
- On the TV, in the app: Set or change PIN (enter it twice).
- Accessibility service (night lock): Settings > Accessibility > Tuck-In TV > On. If Android
  says "restricted setting", go to Settings > Apps > Tuck-In TV > menu > Allow restricted settings.
  With adb, first run: adb shell settings get secure enabled_accessibility_services
  Only if that prints null or a blank line may I set it with:
  adb shell settings put secure enabled_accessibility_services my.tuckin.tv/my.tuckin.tv.TuckInService
  and adb shell settings put secure accessibility_enabled 1
  If it prints anything else, I must ADD :my.tuckin.tv/my.tuckin.tv.TuckInService to the end
  of the existing value and never replace it, because other apps may depend on it.
- Notification access (Shorts gate):
  adb shell cmd notification allow_listener my.tuckin.tv/my.tuckin.tv.MediaWatcher
- The settings screen should then show: PIN set, Service ON, Night lock ON, Shorts gate ON.
- To test: "Test the lock screen", then play a Short and a normal video. To see the real lock early, set the Bedtime to a time that has already passed this evening (needs the PIN), then set it back.
- To undo: adb uninstall my.tuckin.tv

Start by asking: which computer I use (Windows, Mac or Linux), whether adb is installed,
and how to turn on Developer options and network debugging on my TV. Then ask for my TV's IP address
(Settings > Network) and continue from there. If something fails, ask me to paste the exact error.
Do not tell me to run any command that is not listed above without explaining what it does first.
```

</details>

## Try it before relying on it

- **Test the lock screen** checks the PIN pad (remote number keys and the on-screen keypad).
- To see the real lock without waiting for bedtime: in the evening, set the **Bedtime** to a time that has already
  passed (for example 21:00 at 21:30). The lock appears within about 20 seconds over whatever is on screen. A correct
  PIN then lets you snooze or turn it off for the night, and you can set the bedtime back.
- Play a Short and a normal video to see the Shorts gate. Check once that the 23:00 lock still appears after the
  TV has been in standby (not yet verified on every TV).

## Limitations

- **Tested on one TV only** (TCL 55C655, Google TV). There, normal videos and a live stream played without the PIN
  screen, and a Short paused, asked for the PIN and resumed after "Allow 30 minutes". Premieres and other unusual
  videos have not been tried; if one is 3 minutes or less and offers neither previous nor next, it would be treated as a Short and ask for the PIN.
- **Shorts detection is a heuristic** that depends on what the YouTube TV app reports (see above). A YouTube update
  could change it. Only the YouTube TV app is checked.
- **Pausing is best effort;** some apps ignore it.
- HDMI inputs, live TV and the TV's own power button sit outside Android, so they cannot be locked.
- Someone who can open Settings can switch the services off. At night Settings is locked too, but not during the day.
- It works on the TV only: no phone app, no remote control of the settings, no per-child profiles, and one shared PIN.
- This is a family tool, not a security product. It is not affiliated with Google or YouTube.

## If something goes wrong

- Turn the Shorts gate off with its switch, or: `adb shell cmd notification disallow_listener my.tuckin.tv/my.tuckin.tv.MediaWatcher`
- Remove everything: `adb uninstall my.tuckin.tv` (this also clears the PIN).
- If the accessibility setting was empty before you installed:
  `adb shell settings delete secure enabled_accessibility_services`
- Forgotten PIN: uninstall and reinstall.
- To report a problem, open the settings, select the "Tuck-In TV" title five times, and send the Details that appear along with what you saw.

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

Needs JDK 17 and the Android SDK (platform 34). The APK is `app/build/outputs/apk/release/app-release.apk`.

**Signing.** Put your own key next to the project and describe it in `keystore.properties`
(both are ignored by git):

```
storeFile=my.keystore
storePassword=...
keyAlias=...
keyPassword=...
```

With the same key, a newer build installs over an older one with `adb install -r`. Without `keystore.properties`
the release build is signed with the standard Android debug key, which is fine for trying it out.

## Project layout

- `logic/`: plain Kotlin with unit tests: schedule, PIN hashing and lock-out, the Shorts rule, the status headline and the Recent list.
- `TuckInService`: the accessibility service (night lock, reminders, launches the PIN screen).
- `MediaWatcher`: the notification listener that reads YouTube's playback state.
- `PinActivity`, `SetupActivity`, `TvSwitch`, `Ui`: the screens, built in code for D-pad use.

## Licence

MIT. See [LICENSE](LICENSE). The title font is Poppins Bold (Indian Type Foundry), used under the SIL Open Font License 1.1.
