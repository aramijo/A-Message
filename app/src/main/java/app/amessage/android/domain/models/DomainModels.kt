package app.amessage.android.domain.models

enum class MessageSource {
    SMS,
    MMS,
    EMAIL
}

enum class MessageDirection {
    INCOMING,
    OUTGOING
}

enum class DeliveryStatus {
    NONE,
    PENDING,
    SENT,
    DELIVERED,
    FAILED
}

enum class FilterStatus {
    NORMAL,
    IMPORTANT,
    PROMOTIONS,
    LOW_PRIORITY,
    QUARANTINE,
    TRASH
}

enum class NotificationMode {
    ALWAYS_NOTIFY,
    SILENT,
    NEVER_NOTIFY
}

enum class InboxFilter {
    ALL,
    UNREAD,
    PERSONAL,
    IMPORTANT,
    BUSINESS,
    TRANSACTIONS,
    PROMOTIONS,
    UNKNOWN
}

enum class RuleMatchType {
    EXACT_SENDER,
    SENDER_PREFIX,
    NUMBER_PATTERN,
    KEYWORD,
    PHRASE,
    REGEX,
    HAS_LINK,
    REPEATED_CONTENT,
    LANGUAGE,
    UNKNOWN_SENDER
}

enum class RuleCombineMode {
    AND,
    OR
}

enum class RuleActionType {
    ALLOW_TRUSTED,
    NOTIFY,
    DELIVER_SILENTLY,
    CATEGORIZE,
    MOVE_TO_PROMOTIONS,
    MOVE_TO_LOW_PRIORITY,
    MOVE_TO_QUARANTINE,
    MARK_SUSPICIOUS
}

enum class DecisionSource {
    TRUSTED_SENDER,
    BLOCKED_SENDER,
    USER_RULE,
    KNOWN_CONTACT,
    LOCAL_AI,
    USER_OVERRIDE,
    DEFAULT_POLICY
}

enum class DetectedLanguage {
    ENGLISH,
    PERSIAN,
    TURKISH,
    ARABIC,
    FINGLISH,
    MIXED,
    UNKNOWN
}

enum class EmailProviderType {
    GMAIL,
    MICROSOFT
}

data class Conversation(
    val id: String,
    val threadId: Long?,
    val peerAddress: String,
    val displayName: String,
    val lastMessagePreview: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val source: MessageSource,
    val categoryId: String,
    val filterStatus: FilterStatus,
    val notificationMode: NotificationMode = NotificationMode.ALWAYS_NOTIFY,
    val isTrusted: Boolean = false,
    val isBlocked: Boolean = false,
    val simSubscriptionId: Int = -1,
    val tags: List<String> = emptyList(),
    val lastDecisionReason: String? = null,
    val attentionScore: Float = 75f,
    val isWhitelisted: Boolean = false
)

data class Message(
    val id: String,
    val providerId: String?,
    val conversationId: String,
    val threadId: Long?,
    val senderAddress: String,
    val recipientAddress: String,
    val body: String,
    val timestamp: Long,
    val source: MessageSource,
    val direction: MessageDirection,
    val isRead: Boolean,
    val isStarred: Boolean,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val categoryId: String,
    val filterStatus: FilterStatus,
    val simSubscriptionId: Int,
    val deliveryStatus: DeliveryStatus,
    val decisionSource: DecisionSource = DecisionSource.DEFAULT_POLICY,
    val decisionReason: String = "",
    val decisionConfidence: Float = 1f,
    val detectedLanguage: DetectedLanguage = DetectedLanguage.UNKNOWN,
    val isSuspicious: Boolean = false,
    val deletedAtMillis: Long? = null,
    val tags: List<String> = emptyList(),
    val reminderTimeMillis: Long? = null,
    val localReaction: String? = null,
    val scheduledForMillis: Long? = null
)

enum class BlockedPatternKind {
    KEYWORD,
    PREFIX,
    NUMBER
}

data class BlockedPattern(
    val id: String,
    val pattern: String,
    val kind: BlockedPatternKind,
    val enabled: Boolean = true,
    val isUserAdded: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class ContactItem(
    val id: String,
    val displayName: String,
    val phoneNumbers: List<String>,
    val emailAddresses: List<String>,
    val isFavorite: Boolean,
    val isTrusted: Boolean,
    val isBlocked: Boolean,
    val notificationMode: NotificationMode,
    val categoryId: String?
)

data class FolderItem(
    val id: String,
    val name: String,
    val colorHex: String,
    val iconKey: String,
    val isBuiltIn: Boolean,
    val messageCount: Int = 0
)

data class TagItem(
    val id: String,
    val name: String,
    val colorHex: String
)

data class RuleCondition(
    val matchType: RuleMatchType,
    val value: String,
    val caseSensitive: Boolean = false
)

data class FilterRule(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val priority: Int,
    val combineMode: RuleCombineMode,
    val conditions: List<RuleCondition>,
    val action: RuleActionType,
    val targetCategoryId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class FilterDecision(
    val filterStatus: FilterStatus,
    val categoryId: String,
    val notificationMode: NotificationMode,
    val isSuspicious: Boolean,
    val decisionSource: DecisionSource,
    val matchedRuleId: String? = null,
    val reason: String,
    val confidence: Float,
    val detectedLanguage: DetectedLanguage = DetectedLanguage.UNKNOWN,
    val suggestedTags: List<String> = emptyList()
)

data class NotificationProfile(
    val id: String,
    val name: String,
    val description: String,
    val allowTrustedOnly: Boolean,
    val allowOtpThrough: Boolean,
    val allowPromotions: Boolean,
    val defaultMode: NotificationMode,
    val isBuiltIn: Boolean
)

data class EmailAccount(
    val id: String,
    val provider: EmailProviderType,
    val address: String,
    val displayName: String,
    val isConnected: Boolean,
    val lastSyncMillis: Long?
)

data class EmailMessage(
    val id: String,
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

data class InsightsSummary(
    val totalMessages: Int = 0,
    val receivedToday: Int = 0,
    val receivedThisWeek: Int = 0,
    val promotionalCount: Int = 0,
    val quarantinedCount: Int = 0,
    val importantCount: Int = 0,
    val trashedCount: Int = 0,
    val userCorrectionsCount: Int = 0,
    val topSenders: List<Pair<String, Int>> = emptyList()
)

data class SearchFilters(
    val query: String = "",
    val source: MessageSource? = null,
    val categoryId: String? = null,
    val folderId: String? = null,
    val tag: String? = null,
    val unreadOnly: Boolean = false,
    val starredOnly: Boolean = false,
    val pinnedOnly: Boolean = false,
    val fromTimestamp: Long? = null,
    val toTimestamp: Long? = null
)

data class SimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String
)

object BuiltInCategories {
    const val PERSONAL = "personal"
    const val FAMILY = "family"
    const val WORK = "work"
    const val FINANCIAL = "financial"
    const val BANKING = "banking"
    const val OTP = "otp"
    const val SHOPPING = "shopping"
    const val DELIVERY = "delivery"
    const val TRAVEL = "travel"
    const val EDUCATION = "education"
    const val PROMOTIONS = "promotions"
    const val NEWSLETTERS = "newsletters"
    const val SOCIAL = "social"
    const val UNKNOWN = "unknown"
    const val BUSINESS = "business"
    const val TRANSACTIONS = "transactions"

    data class Seed(val id: String, val label: String, val colorHex: String, val iconKey: String)

    val allSeeds: List<Seed> = listOf(
        Seed(PERSONAL, "Personal", "#8F1D3D", "person"),
        Seed(FAMILY, "Family", "#7A1833", "family"),
        Seed(WORK, "Work", "#55555D", "work"),
        Seed(FINANCIAL, "Financial", "#2E6B4F", "wallet"),
        Seed(BANKING, "Banking", "#2E6B4F", "bank"),
        Seed(OTP, "OTP", "#8C5A14", "key"),
        Seed(SHOPPING, "Shopping", "#6E532B", "shopping"),
        Seed(DELIVERY, "Delivery", "#5A5A62", "shipping"),
        Seed(TRAVEL, "Travel", "#5D404B", "travel"),
        Seed(EDUCATION, "Education", "#4E4E56", "school"),
        Seed(PROMOTIONS, "Promotions", "#8C5A14", "tag"),
        Seed(NEWSLETTERS, "Newsletters", "#55555D", "newspaper"),
        Seed(SOCIAL, "Social", "#651329", "group"),
        Seed(UNKNOWN, "Unknown", "#717178", "help")
    )
}
