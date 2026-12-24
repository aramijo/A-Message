# Privacy, Security & Permissions — A Message

## What IS Encrypted

- **Local Room Database (`amessage_local.db`)**: Encrypted with **SQLCipher for Android (`net.zetetic:sqlcipher-android`)** using a randomly generated 32-byte passphrase.
- **Database Passphrase**: Wrapped with a 256-bit **AES/GCM/NoPadding** key stored in **Android Keystore** (`amessage_db_master_key_v1`) and saved in private `SharedPreferences`.
- **Encrypted Attachment Helper (`AttachmentCipher`)**: Encrypts locally saved sensitive attachments with AES-256-GCM using Android Keystore (`amessage_attachment_key_v1`).
- **Auto-Backup Disabled**: `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` exclude databases, preferences, and app files from unconsented cloud backups and device transfers.
- **Logging**: `RedactingLogger` logs only component names and high-level events — never message bodies, email bodies, auth tokens, or phone numbers.

## What Is NOT Encrypted / Known Limitations

- **Android System SMS Provider**: When A Message is the default SMS app, Android's OS-level Telephony provider (`content://sms`) maintains its own OS-managed storage outside SQLCipher.
- **User-Consented JSON Exports**: When you explicitly choose *Settings → Export messages*, a temporary JSON file is written to `cache/exports/` for sharing via `FileProvider`. Use *Clear cache* afterward if desired.
- **DataStore Preferences**: Non-content settings (theme, language, retention days) are stored in standard app-private DataStore.
- **Keystore Loss Recovery**: If the Android Keystore key is invalidated (e.g., certain OS-level credential resets), `DatabaseKeyProvider` logs the failure and does **not** silently wipe your database.

## Android Permissions Used

| Permission | Why It Is Requested |
| --- | --- |
| `RECEIVE_SMS`, `READ_SMS`, `SEND_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` | Required for genuine Default SMS app functionality and syncing device SMS/MMS |
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | Dual-SIM subscription detection and SIM selection |
| `READ_CONTACTS` | Optional, requested contextually in Contacts to show names, favorites, emails, and per-contact notification rules |
| `POST_NOTIFICATIONS` | Optional (Android 13+) for incoming message and reminder alerts |
| `USE_BIOMETRIC` | Optional local app lock via `BiometricPrompt` (biometric or device PIN) |
| `RECEIVE_BOOT_COMPLETED` | Reschedules periodic Trash cleanup after reboot |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Reserved for optional user-configured email OAuth and safe external links; zero hidden analytics or uploads |

No hidden analytics, ad SDKs, or cloud uploads are included.
