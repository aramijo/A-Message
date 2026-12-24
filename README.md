# A Message

> **Clean, quiet SMS built for calm messaging.**

A Message is a native Android **SMS-only** messaging application built with **Kotlin** and **Jetpack Compose**, designed around a **Charcoal & Dark Cherry** palette, local-first encryption, silent spam blocking (`Shitty ones`), Whitelist Only notifications, and full multilingual support (**English**, **Persian**, **Turkish**, **Arabic**).

## Current Version

- **Version:** `4.0.0` (`versionCode = 5`)
- **Package ID:** `app.amessage.android`
- **Android Support:** `minSdk = 26` (Android 8.0) → `targetSdk = 35` (Android 15)
- **Download:** Debug/test APK built via `assembleCompactDebug` (~6.8 MB, `arm64-v8a` & `armeabi-v7a`)

## Features in v4.0.0

- **Modern One UI-Inspired UI:**
  - Smooth collapsing viewing-area header (`Messages` / `پیام‌ها` + unread count)
  - Borderless tonal `24dp` rounded cards on `#F2F2F4` (Light) and OLED Charcoal `#0B0B0D` (Dark)
  - Curated warm neutral / Dark Cherry contact avatar palette (zero navy/blue)
  - Safe edge-to-edge `WindowInsets` (`statusBars` + `displayCutout` + `navigationBars` + `ime`) and dynamic Light/Dark system bar icon contrast
  - Push navigation with horizontal slide transitions (no bulky bottom tab bar)
- **Adaptive Launcher Icon:** Crisp velvety Dark Cherry gradient background with the Warm Ivory 3-dot speech bubble extracted cleanly inside the Android adaptive icon safe zone (plus full `mdpi`–`xxxhdpi` legacy icons).
- **Silent Spam Vault (`Shitty ones` / `آشغال‌دونی`):**
  - Blocked keywords, promotional short-code prefixes (`1000`, `2000`, `3000`, `5000`, `9000`, etc.), blocked numbers, and low-attention threads go silently into **Shitty ones** — zero notifications, zero lost messages.
  - One-tap **Filter existing SMS** rescans your inbox at any time and rescues any OTP messages mistakenly filtered earlier.
- **Smart OTP Protection & One-Tap Copy:**
  - Verification codes bypass prefix/keyword spam rules so login codes are never buried.
  - Avoids false-positive year matches (e.g., `سال 1406`).
  - Adds a **Copy code: XXXX** action button directly on the incoming **Android notification** and inside the chat bubble.
- **Whitelist Only Notifications:** Silent by default — only explicitly whitelisted senders (and optional OTP codes) trigger alerts.
- **Dual-SIM Awareness:** Clearly shows **`SIM 1` / `SIM 2`** on inbox rows and under every message bubble, with SIM selection when sending.
- **Rich Messaging Extras:** Emoji reactions (local), emoji/sticker drawer, scheduled SMS via `WorkManager`, in-conversation search, suspicious link warnings, and draft persistence.
- **Clean Settings with Focused Bottom Sheets:** Tinted rounded icon badges (`TintedIconBadge`) with clean sheets for **Blocked keywords**, **Blocked prefixes**, **Blocked numbers**, **Tags**, **Attention Score threshold**, **Theme**, and **Language**.
- **Localized Creator & Support (Settings):**
  - **About the Creator:** *Created by Aram* with localized bio in all 4 languages and GitHub link ([github.com/aramijo](https://github.com/aramijo)).
  - **Buy me a coffee:** Opens [coffeebede.com/aramijo](https://www.coffeebede.com/aramijo) cleanly in Custom Tabs / external browser.
- **Encrypted Local Storage:** Room database (v2, lossless `MIGRATION_1_2`) encrypted via **SQLCipher for Android** with an **Android Keystore** AES-256-GCM wrapped passphrase.

## Project Structure

```text
app/src/main/java/app/amessage/android/
  AppConfig.kt             # App identity, creator name, GitHub & CoffeeBede URLs
  AMessageApp.kt           # Hilt Application + WorkManager + notification channels
  MainActivity.kt          # Theme, dynamic Light/Dark system bar icons, Biometric lock, intents
  core/
    common/                # PhoneUtils, TextUtilities (OTP extraction, SMS segments, dates)
    database/              # Room v2 entities, DAOs, SQLCipher, MIGRATION_1_2
    design/                # Charcoal & Dark Cherry Theme, InitialsAvatar, TintedIconBadge
    localization/          # Per-app locale manager (en, fa, tr, ar) & bidi helpers
    notifications/         # Whitelist Only policy engine & notification Copy OTP action
    permissions/           # Default SMS RoleManager & runtime permission checks
    preferences/           # DataStore user preferences
    security/              # Android Keystore, SQLCipher key provider, BiometricPrompt, logger
  domain/                  # Domain models & built-in category seeds
  ai/                      # Multilingual normalizer, language detector, spam heuristics, classifier
  data/                    # Telephony SMS/MMS reader, ContactsContract, RuleEngine, MessageRepository
  sms/                     # SmsDeliverReceiver, MmsWapPushReceiver, HeadlessSmsSendService, RealSmsSender
  worker/                  # TrashCleanupWorker, SmsSyncWorker, ReminderNotificationWorker, ScheduledSmsWorker
  navigation/              # Push-navigation Compose NavHost
  features/
    onboarding/            # Minimal single-screen welcome setup
    inbox/                 # One UI collapsing header inbox, filters, tags, swipe actions, SIM badges
    conversation/          # Modern bubbles, RTL/LTR auto-direction, OTP copy, reactions, stickers, SIMs
    compose/               # SMS-only compose with phone contact autocomplete & scheduling
    shitty/                # Shitty ones / آشغال‌دونی silent spam vault
    settings/              # Modern grouped settings with focused bottom sheets
    creator/               # About the Creator, Buy me a coffee, About A Message
```

## Build & Install

```bash
# Run automated unit & Room database tests
./gradlew testDebugUnitTest

# Build compact R8-shrunk APK (arm64-v8a & armeabi-v7a)
./gradlew assembleCompactDebug -Pcompact=true -PcompactAbis=arm64-v8a,armeabi-v7a

# Install via ADB
adb install -r app/build/outputs/apk/compactDebug/app-compactDebug.apk
```

> **Android 15/16 sideload note:** If Android shows *"App was denied access to be default SMS app"*, open **Settings → Apps → A Message → ⋮ → Allow restricted settings**, confirm with your PIN/fingerprint, then set A Message as the default SMS app.

## Documentation

- [BUILD_STATUS.md](BUILD_STATUS.md) — Current `v4.0.0` build, test results, and APK verification
- [ARCHITECTURE.md](ARCHITECTURE.md) — Technical architecture and filtering pipeline
- [TESTING.md](TESTING.md) — Automated tests and physical-device checklist
- [PRIVACY_AND_PERMISSIONS.md](PRIVACY_AND_PERMISSIONS.md) — Encryption details and permissions
- [APP_CONFIGURATION.md](APP_CONFIGURATION.md) — Creator attribution, bio localization, and support URL
