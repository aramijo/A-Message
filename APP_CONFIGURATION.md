# App Configuration — A Message

All creator, support, policy, and optional OAuth configuration lives in a single file:

`app/src/main/java/app/amessage/android/AppConfig.kt`

## Creator Attribution (Settings → About the Creator)

| Constant | Default | Purpose |
| --- | --- | --- |
| `CREATOR_DISPLAY_NAME` | `"Aram"` | Displayed as **Created by Aram** |
| `CREATOR_BIO` | `""` | Optional short creator biography |
| `CREATOR_WEBSITE_URL` | `""` | Optional `https://` website link |
| `CREATOR_SOCIAL_URLS` | `emptyMap()` | Optional map of `"Label" to "https://..."` links |

No surname, company, biography, website, or social handles are invented.

## Support / Buy me a coffee (Settings → Buy me a coffee)

| Constant | Default | Purpose |
| --- | --- | --- |
| `SUPPORT_URL` | `""` | Valid `https://` URL opened safely in Custom Tabs |

When `SUPPORT_URL` is empty or invalid, tapping **Buy me a coffee** shows a friendly **"Support link coming soon"** dialog rather than opening a broken link.

## Optional Email OAuth 2.0 (Public Client IDs Only)

| Constant | Default | Purpose |
| --- | --- | --- |
| `EMAIL_GMAIL_CLIENT_ID` | `""` | Google OAuth 2.0 Android/PKCE client ID |
| `EMAIL_MICROSOFT_CLIENT_ID` | `""` | Microsoft Entra ID / Graph public client ID |
| `EMAIL_REDIRECT_URI` | `"app.amessage.android://oauth2redirect"` | OAuth redirect URI |

Never commit private client secrets or API keys into `AppConfig.kt` or version control.
