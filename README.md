# Where'd It Go?

An Android app that holds you to account for your time. Every 15 minutes (or whatever you pick) inside your
active hours the phone buzzes for 2 seconds and asks one question:

**What did you do in the last 15 minutes?**

You write one honest line. Stars for how well it went are optional. Every answer is kept on the phone,
so at the end of the day you can see exactly where your time went.

## What it does
- **First-run setup**: a welcome screen with a live example, then three short steps (how often: − / + or 15, 30, 45,
  60 min, or any number from 1 to 240; active hours and days; phone permissions) and a "You're set" screen that says
  when the first buzz comes, with a button to try one right away. Everything can be changed later.
- **Buzzes at the end of each block**: with a 9:00 start and 15 min, the first buzz is at 9:15 and asks about 9:00 to 9:15.
- **Check-in screen** (dark, full screen, also over the lock screen): a big note box, quick answers
  (*Same as before*, *Break*, *Wasted it*), optional 1 to 5 stars, **Save** and **Skip this one**.
  With "Display over other apps" it pops up on top of whatever you're using.
- **Pause and resume, the same on every screen**: a *Pause* button at the top right of Today, History and Settings
  opens a sheet (30 minutes, 1 hour, 2 hours, until tomorrow, until I resume). While paused it turns into a black
  *Resume* button, and Today shows a "Paused" card with *Resume now*. A timed pause starts again by itself.
- **Today**: countdown to the next check-in (shrinks to fit any phone width), a bar for each slot of the day,
  written / missed / average tiles, "Log what I just did", and the day's notes.
- **History**: week or month, average and how many you wrote, a bar per day, and each day's notes. Export as CSV.
- **Settings**: schedule, buzz (vibrate / sound, 1 to 5 seconds), pop-up on or off, phone access, test check-in,
  export, delete all.
- An unanswered check-in becomes "Missed" when the next one rings; you can still write it late.
  Each time block has one row only: a second ring or a test for the same block reuses it.
- Light motion: pages slide in, cards rise in, the waiting dot breathes, buttons press in. All of it turns off
  when the phone's "Remove animations" setting is on.
- Survives reboots, app updates, time and time-zone changes. Uses exact alarm-clock alarms so Doze doesn't delay it.
- **Reels and Shorts counter** (optional): counts the Instagram Reels and YouTube Shorts you scroll each day,
  shows the count on Today and in Settings, and pops a small card with today's count for a few seconds when you
  open Instagram (can be switched off). It is an Accessibility service that only watches Instagram and YouTube,
  only notices when the full-screen Reels or Shorts player moves to a new video, and never reads what is on screen.
  The count is an estimate, and an Instagram or YouTube update that renames those screens can stop it until the
  names in `ScrollCount.java` are updated.
- No internet permission, no account. Everything stays in a local SQLite database.

## Install (sideload)
1. Copy `WheredItGo.apk` to the phone and open it.
2. Allow "Install unknown apps" for the app you opened it from (Files, Chrome, etc.) when Android asks.
3. Pick your interval, hours and days, tap **Next**, then tap **Allow** on each row:
   Notifications, Exact alarms, Display over other apps, No battery limits, and on Android 14+ Full-screen alerts.
4. Tap **Start**. Settings > "Send a test check-in now" shows the buzz and pop-up straight away.

To count Reels and Shorts, tap **Turn it on** on Today, then **Open settings** and switch on *Where'd It Go?*
under Accessibility (often in Downloaded apps). On Android 13 and up, an app installed from an APK file first
shows "Restricted setting": open Settings > Apps > Where'd It Go?, tap the ⋮ menu, tap **Allow restricted
settings**, then switch it on again.

On Xiaomi, Oppo, Vivo, Realme, OnePlus and Samsung phones also allow **Autostart** and set battery to
**Unrestricted** for the app in the phone's own settings, or the phone may stop the reminders.

The package id is still `com.selfcheck.pulse`, so this version installs over the earlier "Pulse Check" build and keeps its history,
as long as it is signed with the same key.

## Build
`./build.sh` builds `build/WheredItGo.apk` with aapt, javac, dx, zipalign and apksigner
(Ubuntu: `sudo apt install aapt dalvik-exchange zipalign apksigner default-jdk`). It needs an Android 14 framework jar
and downloads one from Maven Central if `tools/android-all-14.jar` is missing. If `keystore/debug.keystore` is missing
it makes a new debug key; a build signed with a different key can't install over an existing one, so keep your key.
The app is plain Java on the Android framework (no AndroidX), min Android 8.0 (API 26), target Android 14 (API 34).

`./run-tests.sh` runs 11 scheduling unit tests and 18 Robolectric tests that drive the real screens and receivers on
a simulated Android 14 phone. `app/src/test/stubs` holds tiny test-only stand-ins for androidx.test:monitor.

`./run-shots.sh` draws every screen to `build/shots/*.png` (set `NATIVE_JAR` to
org.robolectric:nativeruntime-dist-compat 1.0.12).

The Gradle files are there so the project opens in Android Studio; they were not used to build this APK.
