# Architecture — A Message

A Message uses **MVVM + Unidirectional Data Flow** inside a single `:app` Gradle module with clean separation between UI, domain models, filtering/AI, encrypted storage, and Android telephony.

## Layers

- **Presentation (`features/*`, `navigation/*`, `core/design/*`)**
  - Jetpack Compose UI backed by Hilt `ViewModel`s exposing immutable `StateFlow` states.
  - Push navigation (`AMessageNavHost`) with horizontal slide transitions — no bottom navigation bar.
  - Active screens: `onboarding`, `inbox`, `conversation`, `compose`, `shitty` (`Shitty ones`), `settings`, and `creator`.
  - Composables never query Room, `ContentResolver`, or Telephony APIs directly.
- **Domain (`domain/models/*`)**
  - Pure Kotlin models for `Conversation`, `Message`, `BlockedPattern`, `ContactItem`, `TagItem`, `FilterRule`, `FilterDecision`, `NotificationProfile`, `SimInfo`, and `SearchFilters`.
- **Filtering & On-Device AI (`ai/*`, `data/filters/*`)**
  - `RuleEngine` enforces strict priority:
    1. Explicit **Whitelisted / Trusted** sender address
    2. Explicit **Blocked** sender address (`blocked_senders`) → `Shitty ones`
    3. **OTP / Verification Code Protection** → always rescued to `IMPORTANT` / `OTP` (never buried by promo prefixes like `1000`/`2000`/`3000`/`5000`/`9000` or keywords)
    4. User-editable **`blocked_patterns`** (keywords, prefixes, numbers) & custom `filter_rules` → silent `Shitty ones`
    5. `OnDeviceMessageClassifier` (multilingual normalization + spam/transaction/delivery heuristics + local feedback bias)
    6. Attention Score decay for ignored non-contact threads older than 7 days
  - `MultilingualTextNormalizer`: Unicode NFKC, Persian Yeh/Kaf & ZWNJ unification, Arabic Alef/Teh Marbuta/diacritics removal, Persian/Arabic-Indic digit conversion, Turkish dotted/dotless `I`.
  - `TextUtilities.extractOtpCode()`: Multilingual OTP extraction with contextual priority and protection against false-positive solar/Gregorian years (e.g., `سال 1406`).
- **Notifications (`core/notifications/*`)**
  - `NotificationPolicyEngine` defaults to **Whitelist Only** mode: blocked/`Shitty ones` and non-whitelisted senders stay silent unless the sender is whitelisted or OTP notifications are enabled.
  - Incoming OTP notifications include a one-tap **Copy code** action (`NotificationActionReceiver.ACTION_COPY_OTP`).
- **Data & Platform (`core/database/*`, `data/*`, `sms/*`, `worker/*`)**
  - Room database (`AMessageDatabase`, **version 2**) with lossless **`MIGRATION_1_2`**, schema export (`app/schemas/`), and **SQLCipher** encryption using an Android Keystore AES-256-GCM wrapped passphrase.
  - `DeviceSmsContentResolverDataSource`: Syncs real SMS and basic MMS text records idempotently via SHA-256 `dedupKey`.
  - `RealSmsSender`: Sends real multipart SMS via `SmsManager` with dual-SIM subscription selection and `SENT`/`DELIVERED` broadcasts.
  - `SimSubscriptionHelper`: Maps `subscriptionId` → `SIM 1` / `SIM 2` across Inbox rows and Conversation bubbles.
  - `TrashCleanupWorker`, `SmsSyncWorker`, `ReminderNotificationWorker`, and `ScheduledSmsWorker` run via WorkManager + Hilt.

## Scope

**SMS-only, local-first.** No mandatory backend, no cloud sync, no hidden uploads, and no active email UI in the app. (Legacy `data/email/EmailRepository.kt` remains unreferenced from UI and navigation.)
