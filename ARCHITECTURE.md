# Architecture — A Message

A Message follows **MVVM + Unidirectional Data Flow** with clean package boundaries inside a single `:app` Gradle module to maximize build reliability while maintaining strict separation of concerns.

## Layer Overview

- **Presentation (`features/*`, `navigation/*`, `core/design/*`)**
  - Jetpack Compose UI backed by Hilt `ViewModel`s exposing immutable `StateFlow` UI states.
  - Composables never query Room, `ContentResolver`, or Telephony APIs directly.
- **Domain (`domain/models/*`)**
  - Pure Kotlin models for `Conversation`, `Message`, `ContactItem`, `FolderItem`, `TagItem`, `FilterRule`, `FilterDecision`, `NotificationProfile`, `EmailAccount`, `EmailMessage`, `InsightsSummary`, and `SearchFilters`.
- **AI & Filtering (`ai/*`, `data/filters/*`)**
  - `MultilingualTextNormalizer`: NFKC, Persian Yeh/Kaf unification, Arabic Alef/Teh Marbuta/diacritics removal, Persian ZWNJ handling, Persian/Arabic-Indic digit conversion, Turkish dotted/dotless `I`.
  - `LanguageDetector`: English, Persian, Turkish, Arabic, Finglish, and mixed-script detection.
  - `SuspiciousLinkAnalyzer` & `DuplicateDetector`: Unencrypted HTTP, URL shorteners, numeric IPs, punycode, deep subdomains, suspicious TLDs, normalized content fingerprints.
  - `OnDeviceMessageClassifier`: Implements replaceable `MessageClassifier` interface; never claims certainty when signals are weak.
  - `CloudAiGateway`: Strictly disabled by default; requires explicit consent and configured endpoint.
  - `RuleEngine`: Deterministic priority chain (Trusted → Blocked → User Rules → Local AI → Default Policy) with ReDoS-protected regex execution using a single-thread executor and timeout.
- **Data & Platform (`core/database/*`, `data/*`, `sms/*`, `worker/*`)**
  - Room database (`AMessageDatabase`, v1) with 16 entities, schema export enabled (`app/schemas/`), and SQLCipher encryption using a Keystore-wrapped random passphrase.
  - `DeviceSmsContentResolverDataSource`: Syncs real SMS and basic MMS text records.
  - `RealSmsSender`: Sends real multipart SMS via `SmsManager` with SIM subscription selection and `SENT`/`DELIVERED` broadcasts.
  - `AndroidContactsRepository`: Reads real contacts keyed strictly by `CONTACT_ID` (never merges by display name).
  - `EmailRepository`: Separate storage entities (`email_accounts`, `email_messages`) and OAuth 2.0 PKCE-checked provider interfaces (`GmailApiProvider`, `MicrosoftGraphProvider`).
  - `TrashCleanupWorker`, `SmsSyncWorker`, `ReminderNotificationWorker`: Deferrable background tasks via WorkManager + Hilt.

## Deduplication & Integrity

- Every message carries a distinct local UUID (`id`), optional telephony `providerId`, and a unique SHA-256 `dedupKey`.
- Repeated `SMS_DELIVER` broadcasts or repeated `ContentResolver` syncs are ignored idempotently via `OnConflictStrategy.IGNORE`.
- **Quarantine** and **Trash** are distinct `FilterStatus` states and never conflated. Automatic filtering never permanently deletes messages.

## Sync Strategy

**Local only.** Each phone operates independently with no mandatory backend or cross-device sync.
