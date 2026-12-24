# A Message

> **A thoughtful, intelligent home for your messages.**

A Message is a native Android SMS/MMS messaging application with an optional unified email integration boundary, designed with a **Charcoal & Dark Cherry** editorial aesthetic, local-first privacy, multilingual support (English, Persian, Turkish, Arabic), deterministic rule-based filtering, and lightweight on-device intelligence.

## Key Capabilities

- **Native Android SMS/MMS**: Implements the Android Default SMS role (`RoleManager.ROLE_SMS` / `ACTION_CHANGE_DEFAULT`), `SMS_DELIVER`, `WAP_PUSH_DELIVER`, `HeadlessSmsSendService`, real `SmsManager` multipart sending with `SENT`/`DELIVERED` status broadcasts, dual-SIM awareness, drafts, and `sms:`/`smsto:` intents.
- **Charcoal & Dark Cherry Design System**: Custom Material 3-derived palette built strictly around warm Charcoal (`#171719`–`#55555D`), Warm White (`#FAF9F7`), Soft Gray (`#F0EFED`), and deep Dark Cherry (`#651329`–`#A62649`) — no navy or blue accents. Supports Light, Dark, and System themes.
- **5-Tab Navigation**: `Inbox`, `Folders`, `Smart`, `Contacts`, `Settings`.
- **Smart Filtering & Local-First AI**: Strict priority engine (Trusted Sender → Blocked Sender → User Rules → Known Contact → On-Device Classifier → Default Policy). Includes Persian/Arabic/Turkish/Finglish normalization, ReDoS-safe regex with timeouts, OTP extraction, transaction detection, suspicious link warnings, duplicate detection, and local user-correction feedback.
- **Separate Quarantine & Trash**: Suspicious/filtered messages go to **Quarantine** for review and restoration. User-deleted messages go to **Trash** with configurable retention cleanup via WorkManager.
- **Encrypted Local Storage**: Room database encrypted with **SQLCipher for Android** using a random 32-byte key wrapped by **Android Keystore** AES-256-GCM.
- **Localization & RTL**: Complete UI localization for English (LTR), Persian (RTL), Turkish (LTR), and Arabic (RTL) with Unicode bidi isolates for mixed-script text.
- **Unified Email Boundary**: Clean `EmailProvider` abstraction for Gmail API and Microsoft Graph with OAuth 2.0 + PKCE configuration checks. Never fabricates connections when OAuth client IDs are absent.
- **Creator & Support**: Inside **Settings**, includes **About the Creator** (*Created by Aram*), **Buy me a coffee** (configurable via `AppConfig.SUPPORT_URL`), and **About A Message**.

## Project Layout

```text
app/src/main/java/app/amessage/android/
  AppConfig.kt             # Creator, support, and optional OAuth config
  AMessageApp.kt           # Hilt Application + WorkManager + channels
  MainActivity.kt          # Theme, Biometric app lock, Onboarding, intents
  core/                    # design, database, security, localization, permissions, preferences, notifications, common
  domain/                  # Domain models & built-in category seeds
  ai/                      # Multilingual normalizer, language detector, spam heuristics, on-device classifier
  data/                    # SMS/MMS ContentResolver, ContactsContract, RuleEngine, Email boundary, MessageRepository
  sms/                     # Default SMS receivers, HeadlessSmsSendService, RealSmsSender
  worker/                  # TrashCleanupWorker, SmsSyncWorker, ReminderNotificationWorker
  navigation/              # 5-tab Compose NavigationHost
  features/                # onboarding, inbox, conversation, compose, folders, smart, contacts, search, email, settings, creator
```

## Build & Install

```bash
# Run unit & Room database tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

Debug APK output locations:
- `app/build/outputs/apk/debug/app-debug.apk`
- `release/A-Message-debug.apk` (copy for easy sideloading)

Install on a connected device with ADB:

```bash
adb install -r release/A-Message-debug.apk
```

> **Note:** The generated APK is a **debug APK** intended for personal testing on your Android device. It is not signed for Google Play Store release.

## Documentation

- [BUILD_STATUS.md](BUILD_STATUS.md) — Current build, test, and APK verification summary
- [ARCHITECTURE.md](ARCHITECTURE.md) — Technical architecture and data flow
- [TESTING.md](TESTING.md) — Automated tests and physical-device test checklist
- [PRIVACY_AND_PERMISSIONS.md](PRIVACY_AND_PERMISSIONS.md) — Encryption guarantees, permissions, and data control
- [EMAIL_SETUP.md](EMAIL_SETUP.md) — Configuring Gmail & Microsoft OAuth 2.0 PKCE
- [APP_CONFIGURATION.md](APP_CONFIGURATION.md) — Updating creator details, support link, and defaults
