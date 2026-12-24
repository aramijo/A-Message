# Privacy, Security & Permissions — A Message

A Message is **local-first**, **offline-first**, and **SMS-only**. No message content is sent to any external server, analytics service, or cloud AI endpoint.

## What IS Encrypted

- **Local Room Database (`amessage_local.db`):** Encrypted with **SQLCipher for Android (`net.zetetic:sqlcipher-android`)** using a random 32-byte passphrase.
- **Database Passphrase:** Wrapped with a 256-bit **AES/GCM/NoPadding** key stored in **Android Keystore** (`amessage_db_master_key_v1`).
- **Auto-Backup Disabled:** `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` exclude local databases, preferences, and app files from unconsented cloud backups.
- **Redacting Logs:** `RedactingLogger` never logs message bodies or unredacted personal phone numbers.

## Limitations (Transparent Disclosure)

- Android's OS-level Telephony provider (`content://sms`) maintains its own OS-managed database outside SQLCipher.
- User-triggered JSON exports are temporarily written to `cache/exports/` for sharing via `FileProvider`.
- Non-content preferences (theme, language, Whitelist Only toggle, Attention threshold) are stored in app-private DataStore.

## Android Permissions Used

| Permission | Purpose |
| --- | --- |
| `RECEIVE_SMS`, `READ_SMS`, `SEND_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` | Default SMS app functionality and silent spam blocking before notifications |
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | Dual-SIM detection (`SIM 1` / `SIM 2` badges and SIM selection) |
| `READ_CONTACTS` | Optional — shows contact names in Inbox and Compose |
| `POST_NOTIFICATIONS` | Optional (Android 13+) — Whitelist Only & OTP alerts with Copy Code action |
| `USE_BIOMETRIC` | Optional local app lock via `BiometricPrompt` |
| `RECEIVE_BOOT_COMPLETED` | Reschedules periodic background Trash cleanup after reboot |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Only for safe external links user explicitly taps (CoffeeBede, GitHub, SMS links) |
