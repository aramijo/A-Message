# Testing Guide — A Message

## Automated Tests

Run all automated JVM and Robolectric database tests with:

```bash
./gradlew testDebugUnitTest
```

### Latest Result (`v4.0.0`): **20 / 20 passed**

#### `FilteringAndAiTest.kt` (16 tests)
- Trusted/whitelisted sender precedence over blocklists, rules, and spam keywords
- Blocked sender routing silently to `Shitty ones` (never deleted)
- Rule priority ordering and `AND`/`OR` conditions
- Wildcard number patterns (`500*`)
- ReDoS-safe regex validation and timeout execution
- Persian normalization (Yeh/Kaf, ZWNJ half-space, Persian digits)
- Arabic normalization (diacritics/tashkeel, Alef/Teh Marbuta/Yeh/Kaf, Arabic-Indic digits)
- Turkish normalization (`İ`/`I` dotted/dotless casing and ASCII folding)
- Language detection (English, Persian, Turkish, Arabic, Finglish, mixed-script)
- Multilingual OTP extraction (English, Persian, Turkish, Arabic)
- **Blocked Persian keyword (`لغو۱۱`) & prefix (`3000`) routing to `Shitty ones`**
- **OTP bypass of prefix blocking (`CODE: 9363` from `+9830001266`)**
- **False-positive year rejection (`سال 1406` is NOT treated as an OTP)**
- Classifier heuristics (OTP, scam/phishing quarantine, known contact protection)
- Suspicious link analyzer and duplicate detector
- `NotificationPolicyEngine` (Whitelist Only mode, OTP toggle, Quarantine suppression)
- `PhoneUtils` matching, initials, and GSM-7/UCS-2 SMS segment estimation
- `AppConfig` verification (`Aram`, CoffeeBede URL, GitHub URL)

#### `DatabaseTest.kt` (4 Robolectric + Room tests)
- Idempotent deduplication via unique `dedupKey`
- Independent Quarantine and Trash restore flows
- Room search by content and starred flag
- Trash retention purge deleting only expired records

## Physical-Device Verification Checklist

1. Confirm adaptive launcher icon renders crisply with Dark Cherry gradient and Warm Ivory 3-dot bubble (zero white corners).
2. Check Light Mode and Dark Mode (OLED Charcoal) — verify clock/signal/battery icons are dark in Light Mode and white in Dark Mode.
3. Verify collapsing `Messages` header, punch-hole camera clearance, and bottom composer spacing above the gesture bar.
4. Confirm `SIM 1` / `SIM 2` badges appear on Inbox rows and under message bubbles.
5. Verify **Settings → Filter existing SMS** rescues OTP codes from `Shitty ones` and moves promo SMS silently.
6. Verify incoming OTP notification shows a working **Copy code: XXXX** button.
7. Verify **About the Creator** displays the bio in English when set to English, and Persian when set to Persian, with working **CoffeeBede** and **GitHub** links.
