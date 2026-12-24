# App Configuration — A Message

Brand, creator, and support configuration lives in two places:

1. **`app/src/main/java/app/amessage/android/AppConfig.kt`** — identity, links, and policy defaults.
2. **`app/src/main/res/values*/strings.xml`** — localized creator bio (`creator_bio_text`) for English, Persian, Turkish, and Arabic.

## Current Settings

| Setting | Value | Where |
| --- | --- | --- |
| `APP_NAME` | `"A Message"` | `AppConfig.kt` |
| `CREATOR_DISPLAY_NAME` | `"Aram"` | `AppConfig.kt` |
| `CREATOR_BIO` | `""` (uses localized `R.string.creator_bio_text`) | `AppConfig.kt` + `strings.xml` |
| `CREATOR_SOCIAL_URLS["GitHub"]` | `"https://github.com/aramijo"` | `AppConfig.kt` |
| `SUPPORT_URL` | `"https://www.coffeebede.com/aramijo"` | `AppConfig.kt` |
| `DEFAULT_TRASH_RETENTION_DAYS` | `30` | `AppConfig.kt` |

If `CREATOR_BIO` is left empty, the **About the Creator** screen automatically displays the localized biography matching the user's selected app language (`en`, `fa`, `tr`, `ar`).
