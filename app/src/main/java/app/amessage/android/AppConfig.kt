package app.amessage.android

/**
 * Single source of truth for configurable brand, creator, support, and optional
 * external integration settings.
 */
object AppConfig {
    const val APP_NAME: String = "A Message"
    const val APP_SHORT_DESCRIPTION: String = "Clean, quiet SMS built for calm messaging."
    const val PACKAGE_NAME: String = BuildConfig.APPLICATION_ID
    const val VERSION_NAME: String = BuildConfig.VERSION_NAME
    const val VERSION_CODE: Int = BuildConfig.VERSION_CODE

    // Creator attribution (About the Creator in Settings — bio is localized via R.string.creator_bio_text)
    const val CREATOR_DISPLAY_NAME: String = "Aram"
    const val CREATOR_BIO: String = ""
    const val CREATOR_WEBSITE_URL: String = ""
    val CREATOR_SOCIAL_URLS: Map<String, String> = mapOf(
        "GitHub" to "https://github.com/aramijo"
    )

    // Support / Buy me a coffee
    const val SUPPORT_URL: String = "https://www.coffeebede.com/aramijo"

    // Privacy policy URL (displayed only when non-empty and valid https://)
    const val PRIVACY_POLICY_URL: String = ""

    // Optional Email OAuth 2.0 public client IDs (kept unused in SMS-only build)
    const val EMAIL_GMAIL_CLIENT_ID: String = ""
    const val EMAIL_MICROSOFT_CLIENT_ID: String = ""
    const val EMAIL_REDIRECT_URI: String = "app.amessage.android://oauth2redirect"

    // Local-first defaults
    const val DEFAULT_TRASH_RETENTION_DAYS: Int = 30
    const val MAX_REGEX_PATTERN_LENGTH: Int = 200
    const val REGEX_TIMEOUT_MS: Long = 50L
    const val DUPLICATE_WINDOW_MS: Long = 10 * 60 * 1000L

    fun isValidExternalHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        return (trimmed.startsWith("https://") && trimmed.length > "https://".length)
    }

    val isSupportUrlConfigured: Boolean
        get() = isValidExternalHttpsUrl(SUPPORT_URL)

    val isGmailConfigured: Boolean
        get() = EMAIL_GMAIL_CLIENT_ID.isNotBlank()

    val isMicrosoftConfigured: Boolean
        get() = EMAIL_MICROSOFT_CLIENT_ID.isNotBlank()
}
