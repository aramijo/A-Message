# Build Status — A Message

**Status:** Build passing · All 20 automated tests passing · `v4.0.0` APK verified and uploaded

- **Last updated:** 2026-12-24
- **Application ID:** `app.amessage.android`
- **Version:** `4.0.0` (`versionCode = 5`)
- **SDK targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, `buildToolsVersion = 35.0.0`
- **Gradle / AGP / Kotlin:** Gradle `8.9`, AGP `8.7.3`, Kotlin `2.1.0`, KSP `2.1.0-1.0.29`

## Automated Test Results

- `./gradlew testDebugUnitTest assembleCompactDebug`: **BUILD SUCCESSFUL**
- **Tests:** **20 / 20 passed**, `0` failed, `0` skipped
  - `FilteringAndAiTest`: **16 / 16 passed**
  - `DatabaseTest` (Robolectric SDK 34 + in-memory Room): **4 / 4 passed**
- **Room schemas exported:** `app/schemas/app.amessage.android.core.database.AMessageDatabase/1.json`, `2.json`

## Verified v4.0.0 APK

- **Build variant:** `compactDebug` (R8 minified, resource-shrunk, compressed native SQLCipher libs, signed with Android Debug key for personal device testing)
- **Supported ABIs:** `arm64-v8a`, `armeabi-v7a`
- **File size:** `7,173,676` bytes (~6.8 MB)
- **SHA-256:** `e4487822500cb595ee458dea4df19fa9385ca0aedb86fec1d9e3b375be2e2972`

## Implementation Status

| Area | Status | Notes |
| --- | --- | --- |
| Adaptive + legacy launcher icon | Complete | Velvety Dark Cherry gradient + extracted Warm Ivory 3-dot bubble |
| One UI collapsing header & modern 24dp cards | Complete | Borderless tonal surfaces, curated avatars, tinted icon badges |
| Light / Dark / System themes | Complete | OLED Charcoal `#0B0B0D` dark mode + dynamic system bar icon contrast |
| Safe edge-to-edge insets | Complete | `WindowInsets.safeDrawing` / `statusBars + displayCutout` + `imePadding` |
| 4 languages (en, fa, tr, ar) | Complete | Default English; full RTL support; localized creator bio |
| Default SMS role & real SMS/MMS | Complete | `SMS_DELIVER`, `WAP_PUSH_DELIVER`, `HeadlessSmsSendService`, `SmsManager` |
| `Shitty ones` / `آشغال‌دونی` spam vault | Complete | Silent blocking via keywords, prefixes, numbers, and Attention Score |
| OTP protection & Copy Code action | Complete | Bypasses prefix/keyword blocking; skips year `1406`; notification Copy button |
| Dual-SIM badges | Complete | `SIM 1` / `SIM 2` shown in Inbox rows and under every chat bubble |
| Settings bottom sheets | Complete | Clean sheets for Keywords, Prefixes, Numbers, Tags, Attention, Theme, Language |
| Creator attribution & support | Complete | *Created by Aram*, localized bio, GitHub & CoffeeBede links |
| Encrypted local DB | Complete | Room v2 + SQLCipher + Android Keystore + lossless `MIGRATION_1_2` |

## Version History

- **v4.0.0 (`versionCode = 5`):** Ground-up modern UI overhaul, crisp adaptive & legacy icons from user artwork, borderless tonal 24dp cards, curated avatars, OLED Charcoal dark mode, tinted icon badges, and Settings bottom sheets.
- **v3.1.0 (`versionCode = 4`):** Dynamic Light/Dark status & navigation bar icon contrast fix, localized creator bio across all 4 languages, `WindowInsets.safeDrawing` across all screens.
- **v3.0.0 (`versionCode = 3`):** Samsung One UI collapsing header redesign, cutout-safe insets, SIM badges, OTP protection against promo prefixes, year false-positive fix, notification Copy Code action, Persian bidi fix, CoffeeBede & GitHub links.
- **v2.0.0 (`versionCode = 2`):** SMS-only minimal redesign, `Shitty ones` / `آشغال‌دونی`, Whitelist Only notifications, editable blocked keywords/prefixes/numbers, Attention Score, reactions, stickers, scheduled SMS.
- **v1.0.0 (`versionCode = 1`):** Initial native Android architecture, Room + SQLCipher, Default SMS role, 4-language resources.
