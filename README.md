# Where'd It Go?

An Android app that holds you to account for your time. Every 15 minutes (or whatever you pick) inside your
active hours the phone buzzes for 2 seconds and asks one question:

**What did you do in the last 15 minutes?**

You write one honest line. Stars for how well it went are optional. Every answer is kept on the phone,
so at the end of the day you can see exactly where your time went.

An optional second part, **Scroll**, counts the reels, posts, stories, Shorts and pins you scroll past on
Instagram, YouTube, Snapchat, Pinterest and X. Use either part alone, or both.

## What it does
The app has two parts, each with its own tab and colour: **Time** (orange) and **Scroll** (indigo), plus **Settings**.

- **First-run setup**: a welcome screen with a preview of both parts, then "What do you want to track?" with
  Time and Scroll as two cards (pick one or both). Only the steps for the parts you picked follow:
  - Time: how often (− / + or 15, 30, 45, 60 min, or any number from 1 to 240), active hours and days, then phone permissions.
  - Scroll: which apps to count and whether to show the count when you open one, then turning on the counter
    (or "Do it later").
  A "You're set" screen sums up each part. A part you skip can be set up later from its own tab.

### Time
- **Buzzes at the end of each block**: with a 9:00 start and 15 min, the first buzz is at 9:15 and asks about 9:00 to 9:15.
- **Check-in screen** (dark, full screen, also over the lock screen): a big note box, quick answers
  (*Same as before*, *Break*, *Wasted it*), optional 1 to 5 stars, **Save** and **Skip this one**.
  Each check-in arrives as a notification; tap it to write.
- **Today / History** inside the Time tab: countdown to the next check-in, a bar for each slot of the day,
  written / missed / average tiles, "Log what I just did" and the day's notes; or a week or month with a bar per day.
- **Pause and resume**: a *Pause* button at the top right of Time and Settings opens a sheet (30 minutes, 1 hour,
  2 hours, until tomorrow, until I resume). A timed pause starts again by itself.
- An unanswered check-in becomes "Missed" when the next one rings; you can still write it late.
- Survives reboots, app updates, time and time-zone changes. It doesn't ask for exact alarms (Google Play keeps those for alarm apps), so with the screen off a buzz can come a few minutes late.
- Check-ins can be switched off entirely in Settings (the Time tab then offers to set them up).

### Scroll
- Counts per app: Instagram reels, posts and stories; YouTube Shorts; Snapchat Spotlight videos and stories;
  Pinterest pins; X posts and videos. Each app can be switched off.
- The Scroll tab shows today's total, a row per app with what it was ("37 reels, 16 posts and 7 stories"),
  the change against yesterday, and the last 7 days.
- Optional small card with today's count for a few seconds when you open one of the apps.
- Daily limit (hard lock): when today's count reaches it, any reel, post or story sends you to the home screen
  and a lock screen until midnight. Chats and search still work. While locked, the limit can only go down.
- Feed posts are counted by how far the feed moves (about one post per 80% of the feed's height), not by list
  rows, since each post is several rows and photo carousels scroll sideways.
- It is an Accessibility service that only watches those five apps, notices when a feed moves to a new item,
  and never reads what is on screen. Counts are estimates. Snapchat, Pinterest, X, Instagram posts and stories are
  recognised by the names of their screens, which have not been checked on a real phone; if a count stays at 0,
  Settings > "What it sees" shows the screen names it saw, so the names in `ScrollCount.java` can be fixed.

### Both
- Light motion that turns off with the phone's "Remove animations" setting.
- No account. Everything stays on the phone.

### Home screen widget
Shows how much you've scrolled today (Free: reels; Pro: across every app counted), a bar toward your daily limit
that turns red once the feeds are locked (Pro), how today compares with yesterday, and the next check-in.
It updates as you scroll and opens the app when tapped. Everything comes from what's already on the phone.

### Backup with a 12-word phrase (no account)
- Settings → Back up to a file: shows a 12-word recovery phrase (standard BIP39 English list, 132 bits, made once per phone) and saves one `.wig` file where the user picks (Drive, storage, laptop).
- The file is AES-256-GCM, key from PBKDF2-HMAC-SHA256 (210,000 rounds) over the phrase with a random salt. It holds check-ins, scroll counts, limits, settings and setup answers. Not Pro (Google Play restores it) and not the counter's consent (asked again on the new phone).
- Restore: on the welcome screen ("New phone? Restore from a backup") or in Settings. Pick the file, type the 12 words, confirm. A wrong word fails the GCM check, so nothing half-restores.
- Pitch: no account, no servers, no ads; nothing leaves the phone unless the user saves a backup or exports a CSV.

### Free and Pro
- Free: Time check-ins, and Scroll counts Instagram Reels only, with the last 7 days of history in view.
- Pro: everything in all five apps (posts, stories, Shorts, Snapchat, Pinterest, X), the hard lock at a daily limit, all history (7 days, 30 days or every day since the first check-in) and CSV export.
- History is never deleted on Free or Pro; Free only shows the last 7 days.
- Pricing: full price ₹199 a month or ₹1,499 a year, with a launch offer of about ₹1 a day (₹30 a month, ₹365 for the first year). The paywall shows the full price struck through, the launch price as the headline, the per-day figure small, and in the fine print how long the launch price lasts and what it renews at. Every figure comes from Google Play, so the struck price is always the real renewal price. A Google Play subscription "pro" with base plans "yearly" and "monthly"; an offer with a cheaper first phase shows as the launch offer, and a free phase shows as a trial. The offer opens once after the pledge, then only from locked spots.
- Billing code is in `app/src/billing` (Google Play Billing Library 9.2.1) and only goes into the Gradle build. `build.sh` makes a test build without it, where the offer says Pro isn't available.
- Before release: in Play Console, create the subscription "pro" with base plans "yearly" (₹1,499) and "monthly" (₹199). Add a launch offer to each for new customers: a 7-day free trial if you want one, then a discounted phase (₹365 for 1 year on yearly, ₹30 a month for as many months as you choose on monthly). End the offer in Play Console when the launch period is over; the app stops showing it on its own. Test with license testers on a testing track.
- Keep the offer honest: show ₹199 and ₹1,499 struck through only while those are the prices people renew at, and don't add countdowns or "ends today" lines unless the offer really ends then.

## Look

A light "paper" design, after award-winning apps (Apple Design Awards, Mobbin's picks, Opal):

- Warm off-white page, white cards, near-black text, and one colour per part: ember for Time, violet for Scroll.
- Headlines and numbers in Instrument Serif, with one word in italics; body text in Inter. Both fonts are open source (licences in `app/src/main/assets/fonts`).
- Time's home is a ring that counts down to the next check-in. Scroll's home is today's total as one big number, with a bar that splits it by app.
- A floating tab bar at the bottom.

Motion (off when the phone's animations are turned off):

- The logo draws its ring, then the dot drops in with a bounce. Headlines rise in word by word.
- The countdown's digits roll like an odometer, and the ring sweeps in, with a soft ping around its dot.
- The Scroll total counts up and the app bar grows in, segment by segment.
- The colour pill behind the chosen tab glides to the next tab.
- Soft colour glows drift slowly behind each page. Confetti goes off when setup finishes and when a check-in is saved.
- `run-shots.sh` with `SHOT_CLASSES=com.selfcheck.pulse.Motion` draws the animations frame by frame to `build/motion`.

## Install (sideload)
1. Copy `WheredItGo.apk` to the phone and open it.
2. Allow "Install unknown apps" for the app you opened it from (Files, Chrome, etc.) when Android asks.
3. Pick your interval, hours and days, tap **Next**, then tap **Allow** on each row:
   Notifications and No battery limits.
4. Tap **Start**. Settings > "Send a test check-in now" shows the buzz and notification straight away.

To count what you scroll, tap **Turn it on** on the Scroll tab, then **Open settings** and switch on *Where'd It Go?*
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

## Security before a Play release
Pro is checked on the phone, because the app has no server. These steps make that hard to get around:

- **Purchase signatures:** paste the app's licensing key (Play Console, Monetize, Monetization setup) into
  `Verify.PLAY_KEY`. Pro then turns on only for purchases Google Play signed for this app and the `pro` product,
  so fake billing apps can't unlock it. While the key is empty, signatures aren't checked.
- **Smaller, harder to read code:** the Gradle release build runs R8 (`minifyEnabled`, `shrinkResources`,
  `app/proguard-rules.pro`).
- **Automatic integrity protection:** turn it on in Play Console (Release, App integrity). Play then adds checks that
  stop copies that were changed or installed from outside Play.
- **Signing:** sign the bundle with a private upload key that is never committed, and let Play App Signing hold the
  app key. `keystore/` is gitignored.
- **Source code:** while this repository is public, anyone can read the code and build their own copy. Make it private
  before launch if that matters.

Backups can't unlock Pro: the Pro flag is never written to a backup file, and a restore only writes the app's own
history and settings. Other apps can't open the paywall or backup screens, because they aren't exported.
