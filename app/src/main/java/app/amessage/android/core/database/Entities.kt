package app.amessage.android.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "conversations",
    indices = [
        Index(value = ["peerAddress"]),
        Index(value = ["lastMessageTimestamp"]),
        Index(value = ["filterStatus"]),
        Index(value = ["categoryId"])
    ]
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val threadId: Long?,
    val peerAddress: String,
    val normalizedAddress: String,
    val displayName: String,
    val lastMessagePreview: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val source: String,
    val categoryId: String,
    val filterStatus: String,
    val notificationMode: String,
    val simSubscriptionId: Int,
    val lastDecisionReason: String?,
    val attentionScore: Float = 75f,
    val openCount: Int = 0,
    val replyCount: Int = 0,
    val lastOpenedAt: Long = 0L,
    val isWhitelisted: Boolean = false
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["conversationId"]),
        Index(value = ["timestamp"]),
        Index(value = ["senderAddress"]),
        Index(value = ["filterStatus"]),
        Index(value = ["categoryId"]),
        Index(value = ["providerId", "source"], unique = false),
        Index(value = ["dedupKey"], unique = true)
    ]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val providerId: String?,
    val dedupKey: String?,
    val conversationId: String,
    val threadId: Long?,
    val senderAddress: String,
    val recipientAddress: String,
    val body: String,
    val timestamp: Long,
    val source: String,
    val direction: String,
    val isRead: Boolean,
    val isStarred: Boolean,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val categoryId: String,
    val filterStatus: String,
    val simSubscriptionId: Int,
    val deliveryStatus: String,
    val decisionSource: String,
    val decisionReason: String,
    val decisionConfidence: Float,
    val detectedLanguage: String,
    val isSuspicious: Boolean,
    val deletedAtMillis: Long?,
    val reminderTimeMillis: Long?,
    val localReaction: String? = null,
    val scheduledForMillis: Long? = null
)

@Entity(
    tableName = "blocked_patterns",
    indices = [Index(value = ["kind", "pattern"], unique = true)]
)
data class BlockedPatternEntity(
    @PrimaryKey val id: String,
    val pattern: String,
    val kind: String, // "KEYWORD", "PREFIX", "NUMBER"
    val enabled: Boolean = true,
    val isUserAdded: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "contact_references",
    indices = [Index(value = ["normalizedAddress"], unique = true)]
)
data class ContactReferenceEntity(
    @PrimaryKey val id: String,
    val androidContactId: String?,
    val displayName: String,
    val address: String,
    val normalizedAddress: String,
    val emailAddress: String?,
    val isFavorite: Boolean,
    val notificationMode: String,
    val categoryId: String?
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
    val iconKey: String,
    val isBuiltIn: Boolean
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
    val iconKey: String,
    val isBuiltIn: Boolean,
    val sortOrder: Int
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String
)

@Entity(
    tableName = "message_tags",
    primaryKeys = ["messageId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tagId")]
)
data class MessageTagCrossRef(
    val messageId: String,
    val tagId: String
)

@Entity(tableName = "filter_rules")
data class FilterRuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val enabled: Boolean,
    val priority: Int,
    val combineMode: String,
    val conditionsJson: String,
    val action: String,
    val targetCategoryId: String?,
    val createdAt: Long
)

@Entity(
    tableName = "trusted_senders",
    indices = [Index(value = ["normalizedAddress"], unique = true)]
)
data class TrustedSenderEntity(
    @PrimaryKey val id: String,
    val address: String,
    val normalizedAddress: String,
    val label: String,
    val addedAt: Long
)

@Entity(
    tableName = "blocked_senders",
    indices = [Index(value = ["normalizedAddress"], unique = true)]
)
data class BlockedSenderEntity(
    @PrimaryKey val id: String,
    val address: String,
    val normalizedAddress: String,
    val reason: String,
    val addedAt: Long
)

@Entity(tableName = "notification_profiles")
data class NotificationProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val allowTrustedOnly: Boolean,
    val allowOtpThrough: Boolean,
    val allowPromotions: Boolean,
    val defaultMode: String,
    val isBuiltIn: Boolean
)

@Entity(tableName = "email_accounts")
data class EmailAccountEntity(
    @PrimaryKey val id: String,
    val provider: String,
    val address: String,
    val displayName: String,
    val isConnected: Boolean,
    val lastSyncMillis: Long?
)

@Entity(
    tableName = "email_messages",
    indices = [Index(value = ["accountId"]), Index(value = ["timestamp"])]
)
data class EmailMessageEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val remoteId: String,
    val fromAddress: String,
    val fromName: String,
    val toAddresses: String,
    val subject: String,
    val bodyPreview: String,
    val bodyText: String,
    val timestamp: Long,
    val isRead: Boolean,
    val isArchived: Boolean,
    val hasAttachments: Boolean
)

@Entity(
    tableName = "attachment_metadata",
    indices = [Index(value = ["messageId"])]
)
data class AttachmentMetadataEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localEncryptedPath: String,
    val isEncrypted: Boolean,
    val createdAt: Long
)

@Entity(
    tableName = "classification_feedback",
    indices = [Index(value = ["senderNormalized"]), Index(value = ["timestamp"])]
)
data class ClassificationFeedbackEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val senderNormalized: String,
    val originalStatus: String,
    val correctedStatus: String,
    val originalCategory: String,
    val correctedCategory: String,
    val tokenSnapshot: String,
    val timestamp: Long
)

@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val conversationKey: String,
    val recipientAddress: String,
    val body: String,
    val source: String,
    val simSubscriptionId: Int,
    val updatedAt: Long
)
