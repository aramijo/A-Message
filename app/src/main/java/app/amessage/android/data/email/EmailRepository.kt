package app.amessage.android.data.email

import app.amessage.android.AppConfig
import app.amessage.android.core.database.EmailAccountEntity
import app.amessage.android.core.database.EmailAndDraftDao
import app.amessage.android.core.database.EmailMessageEntity
import app.amessage.android.domain.models.EmailAccount
import app.amessage.android.domain.models.EmailMessage
import app.amessage.android.domain.models.EmailProviderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class EmailProviderStatus(
    val provider: EmailProviderType,
    val isConfigured: Boolean,
    val requiredScopes: List<String>,
    val setupReason: String
)

sealed class EmailOperationResult<out T> {
    data class Success<T>(val data: T) : EmailOperationResult<T>()
    data class ConfigurationRequired(val message: String) : EmailOperationResult<Nothing>()
    data class Error(val message: String) : EmailOperationResult<Nothing>()
}

/**
 * Clean abstraction boundary for unified email providers.
 * Gmail (Gmail API) and Microsoft (Microsoft Graph) require registered OAuth 2.0
 * public client IDs and PKCE flows — never embed private client secrets in the APK.
 */
interface EmailProvider {
    val providerType: EmailProviderType
    fun status(): EmailProviderStatus
    suspend fun fetchInbox(accountId: String): EmailOperationResult<List<EmailMessage>>
    suspend fun sendEmail(accountId: String, to: String, subject: String, body: String): EmailOperationResult<Unit>
}

class GmailApiProvider : EmailProvider {
    override val providerType = EmailProviderType.GMAIL

    override fun status(): EmailProviderStatus {
        val configured = AppConfig.isGmailConfigured
        return EmailProviderStatus(
            provider = EmailProviderType.GMAIL,
            isConfigured = configured,
            requiredScopes = listOf(
                "https://www.googleapis.com/auth/gmail.readonly",
                "https://www.googleapis.com/auth/gmail.send",
                "https://www.googleapis.com/auth/gmail.modify"
            ),
            setupReason = if (configured) {
                "OAuth client ID configured. Ready for PKCE sign-in flow."
            } else {
                "Gmail OAuth 2.0 client ID is not configured in AppConfig.EMAIL_GMAIL_CLIENT_ID. See EMAIL_SETUP.md."
            }
        )
    }

    override suspend fun fetchInbox(accountId: String): EmailOperationResult<List<EmailMessage>> {
        if (!AppConfig.isGmailConfigured) {
            return EmailOperationResult.ConfigurationRequired(status().setupReason)
        }
        return EmailOperationResult.ConfigurationRequired(
            "Complete OAuth 2.0 PKCE browser authorization before syncing Gmail."
        )
    }

    override suspend fun sendEmail(accountId: String, to: String, subject: String, body: String): EmailOperationResult<Unit> {
        if (!AppConfig.isGmailConfigured) {
            return EmailOperationResult.ConfigurationRequired(status().setupReason)
        }
        return EmailOperationResult.ConfigurationRequired(
            "Gmail account is not authorized yet."
        )
    }
}

class MicrosoftGraphProvider : EmailProvider {
    override val providerType = EmailProviderType.MICROSOFT

    override fun status(): EmailProviderStatus {
        val configured = AppConfig.isMicrosoftConfigured
        return EmailProviderStatus(
            provider = EmailProviderType.MICROSOFT,
            isConfigured = configured,
            requiredScopes = listOf("Mail.ReadWrite", "Mail.Send", "offline_access"),
            setupReason = if (configured) {
                "OAuth client ID configured. Ready for PKCE sign-in flow."
            } else {
                "Microsoft Graph OAuth 2.0 client ID is not configured in AppConfig.EMAIL_MICROSOFT_CLIENT_ID. See EMAIL_SETUP.md."
            }
        )
    }

    override suspend fun fetchInbox(accountId: String): EmailOperationResult<List<EmailMessage>> {
        if (!AppConfig.isMicrosoftConfigured) {
            return EmailOperationResult.ConfigurationRequired(status().setupReason)
        }
        return EmailOperationResult.ConfigurationRequired(
            "Complete Microsoft OAuth 2.0 PKCE authorization before syncing mail."
        )
    }

    override suspend fun sendEmail(accountId: String, to: String, subject: String, body: String): EmailOperationResult<Unit> {
        if (!AppConfig.isMicrosoftConfigured) {
            return EmailOperationResult.ConfigurationRequired(status().setupReason)
        }
        return EmailOperationResult.ConfigurationRequired(
            "Microsoft account is not authorized yet."
        )
    }
}

@Singleton
class EmailRepository @Inject constructor(
    private val emailAndDraftDao: EmailAndDraftDao
) {
    private val gmailProvider = GmailApiProvider()
    private val microsoftProvider = MicrosoftGraphProvider()

    fun providerStatuses(): List<EmailProviderStatus> = listOf(
        gmailProvider.status(),
        microsoftProvider.status()
    )

    fun observeAccounts(): Flow<List<EmailAccount>> =
        emailAndDraftDao.observeAccounts().map { list -> list.map { it.toDomain() } }

    fun observeEmails(): Flow<List<EmailMessage>> =
        emailAndDraftDao.observeEmails().map { list -> list.map { it.toDomain() } }

    suspend fun disconnectAccount(accountId: String) {
        emailAndDraftDao.deleteEmailsForAccount(accountId)
        emailAndDraftDao.deleteAccount(accountId)
    }

    suspend fun sendEmail(provider: EmailProviderType, accountId: String, to: String, subject: String, body: String): EmailOperationResult<Unit> {
        return when (provider) {
            EmailProviderType.GMAIL -> gmailProvider.sendEmail(accountId, to, subject, body)
            EmailProviderType.MICROSOFT -> microsoftProvider.sendEmail(accountId, to, subject, body)
        }
    }

    private fun EmailAccountEntity.toDomain() = EmailAccount(
        id = id,
        provider = runCatching { EmailProviderType.valueOf(provider) }.getOrDefault(EmailProviderType.GMAIL),
        address = address,
        displayName = displayName,
        isConnected = isConnected,
        lastSyncMillis = lastSyncMillis
    )

    private fun EmailMessageEntity.toDomain() = EmailMessage(
        id = id,
        accountId = accountId,
        remoteId = remoteId,
        fromAddress = fromAddress,
        fromName = fromName,
        toAddresses = toAddresses,
        subject = subject,
        bodyPreview = bodyPreview,
        bodyText = bodyText,
        timestamp = timestamp,
        isRead = isRead,
        isArchived = isArchived,
        hasAttachments = hasAttachments
    )
}
