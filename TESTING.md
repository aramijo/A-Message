# Testing Guide — A Message

## Automated JVM & Robolectric Tests

Run all automated tests with:

```bash
./gradlew testDebugUnitTest
```

### Covered in `FilteringAndAiTest.kt`
- Trusted sender precedence over blocklists, rules, and spam keywords
- Blocked sender routing to Quarantine (never silently deleted)
- Rule priority ordering and `AND`/`OR` condition evaluation
- Wildcard number patterns (`500*`)
- Regex safety (nested quantifier ReDoS rejection, max length, timeout execution)
- Persian normalization (Yeh/Kaf unification, ZWNJ half-space, Persian digits)
- Arabic normalization (diacritics/tashkeel removal, Alef/Teh Marbuta/Yeh/Kaf, Arabic-Indic digits)
- Turkish normalization (`İ`/`I` dotted/dotless casing and ASCII folding)
- Language detection for English, Persian, Turkish, Arabic, Finglish, and mixed-script text
- Multilingual OTP extraction (English, Persian, Turkish, Arabic digits)
- On-device classifier (OTP, scam/phishing quarantine, known contact protection)
- Suspicious link analyzer (shorteners, unencrypted HTTP, safe HTTPS) and duplicate detector
- `NotificationPolicyEngine` (Quarantine suppression, Sleep profile, OTP override, trusted override)
- `PhoneUtils` matching, initials, and GSM-7/UCS-2 SMS segment estimation
- `AppConfig` creator (`Aram`), empty support URL check, and honest unconfigured email/cloud AI boundaries

### Covered in `DatabaseTest.kt` (Robolectric + In-Memory Room)
- Idempotent deduplication via unique `dedupKey`
- Independent Quarantine and Trash restore flows
- Room search by content and starred flag
- Trash retention purge deleting only expired records

## Manual Physical-Device Checklist (Requires SIM / Android Phone)

Automated sandbox tests cannot verify live carrier radio behavior. After installing `release/A-Message-debug.apk`:

1. Cold launch & complete onboarding (try English, Persian RTL, Turkish, Arabic RTL).
2. Accept and decline the Default SMS role; confirm the Inbox banner appears when declined.
3. Grant/deny Contacts and Notifications permissions; confirm the app remains usable when denied.
4. Sync existing SMS from device; verify zero duplicates on repeated sync.
5. Send/receive SMS using a controlled test number; verify `PENDING → SENT/DELIVERED` status (or `FAILED` in airplane mode).
6. Test dual-SIM picker if the device has two active SIMs.
7. Verify Light, Dark (Charcoal + Dark Cherry), and System themes.
8. Verify Quarantine restore (*Not spam*) and Trash restore independently.
9. Verify **Settings → About the Creator** displays *Created by Aram*.
10. Verify **Settings → Buy me a coffee** shows *Support link coming soon* when `SUPPORT_URL` is empty.
11. Restart the app and device; confirm local data and scheduled Trash cleanup persist.
12. Test TalkBack labels, large font scaling, and small screen layouts.
