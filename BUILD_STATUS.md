# Build Status — A Message

**Status:** Build passing · All automated unit & Room DB tests passing · Debug APK verified

- **Last updated:** 2026-12-24
- **Application ID:** `app.amessage.android`
- **Version:** `1.0.0` (`versionCode = 1`)
- **SDK targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, `buildToolsVersion = 35.0.0`
- **Gradle / AGP / Kotlin:** Gradle `8.9`, AGP `8.7.3`, Kotlin `2.1.0`, KSP `2.1.0-1.0.29`

## Build & Test Results

- `./gradlew testDebugUnitTest assembleDebug`: **BUILD SUCCESSFUL**
- **Test suites:** 19 tests run, **19 passed**, **0 failed**, **0 skipped**
  - `FilteringAndAiTest`: **15 / 15 passed**
  - `DatabaseTest` (Robolectric SDK 34 + in-memory Room): **4 / 4 passed**
- **Room schema exported:** `app/schemas/app.amessage.android.core.database.AMessageDatabase/1.json`

## Verified Debug APK Artifacts

- **Primary Gradle output:** `/home/antigravity/app/build/outputs/apk/debug/app-debug.apk`
- **Delivery copy:** `/home/antigravity/release/A-Message-debug.apk`
- **Size:** ~41 MB (includes native SQLCipher libraries for `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`)
- **SHA-256:** `17ebd792d7d50e56b7b15cffad073b9dc993e1cc9e916278c0f03d8143e64566`
- **Signing:** Android Debug certificate (`apksigner verify` passed)

> **Warning:** This is a **debug APK** intended for testing on personal Android phones. It is not a Play Store signed release build.

## Implementation Summary

| Area | Status | Notes |
| --- | --- | --- |
| Charcoal & Dark Cherry Material 3 theme | Complete | Zero navy/blue; Light, Dark, and System modes |
| 5-tab navigation (Inbox, Folders, Smart, Contacts, Settings) | Complete | Clean Compose Navigation host |
| Localization (en, fa RTL, tr, ar RTL) | Complete | Zero hard-coded UI strings in Composables; `locales_config.xml` |
| Room + SQLCipher + Android Keystore | Complete | 16 entities, schema export, AES-256-GCM key wrapping |
| Default SMS role components & `RealSmsSender` | Complete | `SMS_DELIVER`, `WAP_PUSH_DELIVER`, `HeadlessSmsSendService`, `sms:`/`smsto:` intents, dual-SIM picker |
| Multilingual AI normalizer & language detector | Complete | Persian/Arabic/Turkish/Finglish/mixed-script |
| Deterministic rule engine & ReDoS-safe regex | Complete | Strict priority + timeout wrapper |
| Quarantine vs Trash separation & insights | Complete | Restore flows, WorkManager retention cleanup, real DB stats |
| Notification policy engine | Complete | Personal/Work/Sleep/Focus profiles, inline reply, privacy preview hiding |
| Creator & Support inside Settings | Complete | **Created by Aram**, **Buy me a coffee** (`SUPPORT_URL` empty → coming soon state) |
| Unified Email (Gmail & Microsoft) | Boundary ready | OAuth 2.0 PKCE config required in `AppConfig.kt` (see `EMAIL_SETUP.md`) |
| Cloud AI | Boundary ready | Strictly off by default; no endpoint bundled |
| On-device translation model | Notice shown | Preserves original text; model not bundled to keep APK lightweight |
| Live SMS/MMS & ADB device install | Requires device | No Android phone or emulator attached in this sandbox |

## Remaining Items Requiring External Setup or Physical Hardware

1. **Physical device testing:** Live carrier SMS/MMS send/receive, dual-SIM selection, airplane mode error states, and real TalkBack inspection require an Android phone with a SIM card.
2. **Email OAuth credentials:** Register Android OAuth client IDs in Google Cloud Console / Microsoft Entra ID and set `EMAIL_GMAIL_CLIENT_ID` / `EMAIL_MICROSOFT_CLIENT_ID` in `AppConfig.kt` (and complete the browser PKCE token exchange flow).
3. **Creator links & Support URL:** Optionally fill `CREATOR_BIO`, `CREATOR_WEBSITE_URL`, `CREATOR_SOCIAL_URLS`, `SUPPORT_URL`, and `PRIVACY_POLICY_URL` in `AppConfig.kt`.
4. **Release signing:** Configure a private release keystore outside source control before Play Store publishing.
