# TIMEWELL 2.0.1

A local-first Android screen-time limiter. Philosophy: *don't remind me to stop scrolling, make scrolling unavailable
when I've reached my limit.* No accounts, no cloud, no ads, no analytics, and the app has no network permission.

## What it does
**Limiting (the core)**
- Real usage from Android's UsageStats, de-duplicated (simultaneous apps never double-count)
- Weekly commitment: 1-5 h shared daily budget plus per-app limits, locked for 7 days with no edit path, no extra time
- Two layers: an app hitting its limit blocks that app; the shared budget hitting zero blocks all restricted apps; earliest wins
- Daily allowances reset at **06:00 local time** (usage from 00:00-05:59 counts toward the previous day)
- Blocking: Device Owner suspension (strongest) or Accessibility blocker with an un-skippable LOCKED screen
- Essentials: calls, emergency, Settings and your launcher are always protected; you also pick your own essential apps
- Tamper-aware clock; lock, limits and progress persist across restarts and reboots; corrupt-database recovery
- Warnings before an app locks, and a loud alert if enforcement gets switched off

**Gamification** (rewards healthy behaviour only; a missed day never takes anything away)
- XP, 8 levels (Beginner to Legend), streaks, 5 achievements, daily + weekly challenges, focus sessions
- Balance Coins and a cosmetics shop: themes, avatars, frames, layouts, badge styles, wallpapers. Cosmetic only, never time
- Everything is awarded only from verified usage data, with unique award keys and write-once day results

**Insight**
- Statistics: day / week / month, hourly usage, per-app breakdown, estimated opens, trends, recreational vs essential, date picker
- "No data" is shown distinctly from zero usage
- Weekly report ceremony: totals, averages, top apps, days within limits, XP/coins/achievements/challenges, comparison with earlier weeks
- Export / restore backup (additive, checksummed), settings for theme, notifications, privacy, recovery

## Build with GitHub Actions (no local setup)
1. Create a GitHub repo and upload this folder's contents (keep the hidden `.github` folder).
2. Actions tab > "Build TIMEWELL" runs on every push: core tests, then the debug APK.
3. Open the run, download artifact **TIMEWELL-apks**, install the debug APK (allow "install unknown apps").
4. Signed release (optional): add secrets KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.
5. A release tagged `v2.0.0` attaches the APKs automatically.
6. Device tests (Room, recovery): Actions > Build TIMEWELL > Run workflow.

Or open the folder in Android Studio and press Run. Versions live in `gradle/libs.versions.toml`.

## Your own icon and wallpapers
- **Icon:** replace `app/src/main/res/drawable/ic_launcher_foreground.xml` (a placeholder ring). In Android Studio use
  *New > Image Asset* to generate a full adaptive icon, or drop in your own foreground drawable. The background colour
  is `ic_launcher_background` in `res/values/colors.xml`. The same foreground is used for the themed (monochrome) icon.
- **Wallpapers:** put images named `wallpaper_01.jpg` ... `wallpaper_06.jpg` (or .png/.webp) in
  `app/src/main/res/drawable-nodpi/`. A wallpaper appears in the Shop (400 coins each) only if its file exists.
  Portrait, around 1080x2400. A dark scrim is laid over it so text stays readable. To change prices or add more,
  edit `ShopCatalog` in `core/.../Shop.kt`.

## Enforcement modes (be clear-eyed)
| Mode | How | Weakness |
|---|---|---|
| Device Owner | Android itself suspends blocked apps; TIMEWELL can't be uninstalled or force-stopped | Needs a fresh/factory-reset phone and a one-time setup. Removing it means factory reset |
| Standard | Usage access + Accessibility blocker service | You can switch the service off in Accessibility settings. TIMEWELL alerts you when that happens |

No ordinary Android app can be tamper-proof; only Device Owner comes close. If neither is active, TIMEWELL says so.
The blocker **fails open**: no commitment, no usage access, or any error means nothing is blocked, and emergency/dialer apps are never touched.
Setting the clock *forward* across a reboot can't be detected; rewinding is ignored.

## Device Owner provisioning
Android only allows this when the device has no accounts, so it needs a fresh or factory-reset phone.
1. Factory reset. In the setup wizard skip adding Google/other accounts. Enable Developer options and USB debugging, connect to a computer.
2. Install the APK (`adb install TIMEWELL-debug.apk`).
3. Run: `adb shell dpm set-device-owner com.timewell.app/.enforce.TimewellAdminReceiver`
4. Open TIMEWELL: Settings > Device enforcement should read "Device Owner".
5. Add your accounts afterwards. (On some phones, e.g. ColorOS, an extra "allow USB debugging (security settings)" toggle is required.)
Alternative: QR-code provisioning at the setup screen (tap 6 times), which needs the APK hosted at a URL with its checksum.

## Removing Device Owner mode (emergencies only)
1. **In the app:** Settings > Release Device Owner. With no commitment locked it is immediate. While one is locked you
   request it, wait 24 hours (`ReleasePolicy.COOLDOWN_MS`, change it in `core/.../ReleasePolicy.kt`), then confirm.
   It un-suspends every app, removes the self-protection and gives up Device Owner, after which TIMEWELL can be uninstalled normally.
   Android labels the underlying call (`clearDeviceOwnerApp`) deprecated and best-effort, so on some versions it may refuse.
2. **Factory reset** always works and is never blocked by TIMEWELL (including from the recovery menu). It wipes the phone.
   After a reset Android's Factory Reset Protection asks for a Google account that was on the phone, so know those passwords first.
3. While Device Owner is active TIMEWELL can't be uninstalled, force-stopped or booted around (safe mode is disabled).

## Oppo / ColorOS notes
Allow Auto-launch and set battery to Unrestricted for TIMEWELL, or Android may kill background sync and skip boot broadcasts.

## Tests
- `core` (pure Kotlin, 63 tests, run in CI): shared budget, per-app limits, earliest-wins, simultaneous usage, 06:00 resets,
  DST and time-zone changes, clock changes, commitment lock, event folding, XP/levels/streaks, duplicate-award prevention,
  challenges, focus rules, shop rules, stats aggregation, unavailable-vs-zero data, weekly report, commitment codec.
- `app/src/androidTest` (needs a device/emulator): restart persistence, immutable commitments, duplicate-interval and
  duplicate-award rejection, coin balance, write-once day results, corrupt-database recovery.

## Honest limits
- The Android app code was written without being compiled in the authoring environment; the first CI run may need small fixes.
- Window-switch blocking can lag by a moment; limits are checked at the exact limit time and every 30 s.
- Backup checksums deter casual editing only; this is a single-user local app, not a security boundary.
- Opens are estimated from foreground sessions; Android doesn't expose true launch counts.
