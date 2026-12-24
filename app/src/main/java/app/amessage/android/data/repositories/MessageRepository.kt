package app.amessage.android.data.repositories

import android.content.Context
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.amessage.android.AppConfig
import app.amessage.android.core.common.PhoneUtils
import app.amessage.android.core.database.BlockedPatternEntity
import app.amessage.android.core.database.BlockedSenderEntity
import app.amessage.android.core.database.ClassificationFeedbackEntity
import app.amessage.android.core.database.ConversationDao
import app.amessage.android.core.database.ConversationEntity
import app.amessage.android.core.database.DraftEntity
import app.amessage.android.core.database.EmailAndDraftDao
import app.amessage.android.core.database.FilterAndSenderDao
import app.amessage.android.core.database.FilterRuleEntity
import app.amessage.android.core.database.FolderAndTagDao
import app.amessage.android.core.database.FolderEntity
import app.amessage.android.core.database.MessageDao
import app.amessage.android.core.database.MessageEntity
import app.amessage.android.core.database.MessageTagCrossRef
import app.amessage.android.core.database.NotificationAndContactDao
import app.amessage.android.core.database.NotificationProfileEntity
import app.amessage.android.core.database.TagEntity
import app.amessage.android.core.database.TrustedSenderEntity
import app.amessage.android.core.notifications.AMessageNotificationManager
import app.amessage.android.core.notifications.NotificationPolicyEngine
import app.amessage.android.core.preferences.UserPreferencesRepository
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.data.contacts.AndroidContactsRepository
import app.amessage.android.data.filters.RuleEngine
import app.amessage.android.data.filters.RuleEvaluationInput
import app.amessage.android.data.sms.DeviceRawMessage
import app.amessage.android.data.sms.DeviceSmsContentResolverDataSource
import app.amessage.android.domain.models.BlockedPattern
import app.amessage.android.domain.models.BlockedPatternKind
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.Conversation
import app.amessage.android.domain.models.DecisionSource
import app.amessage.android.domain.models.DeliveryStatus
import app.amessage.android.domain.models.DetectedLanguage
import app.amessage.android.domain.models.FilterRule
import app.amessage.android.domain.models.FilterStatus
import app.amessage.android.domain.models.FolderItem
import app.amessage.android.domain.models.InsightsSummary
import app.amessage.android.domain.models.Message
import app.amessage.android.domain.models.MessageDirection
import app.amessage.android.domain.models.MessageSource
import app.amessage.android.domain.models.NotificationMode
import app.amessage.android.domain.models.NotificationProfile
import app.amessage.android.domain.models.RuleActionType
import app.amessage.android.domain.models.RuleCombineMode
import app.amessage.android.domain.models.RuleCondition
import app.amessage.android.domain.models.RuleMatchType
import app.amessage.android.domain.models.SearchFilters
import app.amessage.android.domain.models.TagItem
import app.amessage.android.sms.sender.RealSmsSender
import app.amessage.android.sms.sender.SmsSendResult
import app.amessage.android.worker.ScheduledSmsWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SerializedRuleCondition(
    val matchType: String,
    val value: String,
    val caseSensitive: Boolean = false
)

@Singleton
class MessageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val folderAndTagDao: FolderAndTagDao,
    private val filterAndSenderDao: FilterAndSenderDao,
    private val notificationAndContactDao: NotificationAndContactDao,
    private val emailAndDraftDao: EmailAndDraftDao,
    private val contactsRepository: AndroidContactsRepository,
    private val deviceSmsDataSource: DeviceSmsContentResolverDataSource,
    private val smsSender: RealSmsSender,
    private val ruleEngine: RuleEngine,
    private val notificationManager: AMessageNotificationManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val json: Json
) {
    fun observeInboxConversations(): Flow<List<Conversation>> = combine(
        conversationDao.observeInboxConversations(),
        filterAndSenderDao.observeTrustedSenders(),
        filterAndSenderDao.observeBlockedSenders()
    ) { conversations, trusted, blocked ->
        val trustedNorms = trusted.map { it.normalizedAddress }.toSet()
        val blockedNorms = blocked.map { it.normalizedAddress }.toSet()
        conversations.map { entity ->
            val isTrusted = entity.isWhitelisted || trustedNorms.any { PhoneUtils.addressesMatch(it, entity.normalizedAddress) }
            entity.toDomain(
                isTrusted = isTrusted,
                isBlocked = blockedNorms.any { PhoneUtils.addressesMatch(it, entity.normalizedAddress) }
            )
        }
    }

    fun observeShittyConversations(): Flow<List<Conversation>> =
        conversationDao.observeShittyConversations().map { list -> list.map { it.toDomain() } }

    fun observeShittyCount(): Flow<Int> =
        conversationDao.observeShittyCount()

    fun observeArchivedConversations(): Flow<List<Conversation>> =
        conversationDao.observeArchivedConversations().map { list -> list.map { it.toDomain() } }

    fun observeConversation(id: String): Flow<Conversation?> = combine(
        conversationDao.observeById(id),
        filterAndSenderDao.observeTrustedSenders()
    ) { entity, trusted ->
        entity?.let {
            val trustedNorms = trusted.map { t -> t.normalizedAddress }.toSet()
            it.toDomain(
                isTrusted = it.isWhitelisted || trustedNorms.any { n -> PhoneUtils.addressesMatch(n, it.normalizedAddress) }
            )
        }
    }

    fun observeMessages(conversationId: String): Flow<List<Message>> =
        messageDao.observeMessagesForConversation(conversationId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeByFilterStatus(status: FilterStatus): Flow<List<Message>> =
        messageDao.observeByFilterStatus(status.name).map { list -> list.map { it.toDomain() } }

    fun observeByCategory(categoryId: String): Flow<List<Message>> =
        messageDao.observeByCategory(categoryId).map { list -> list.map { it.toDomain() } }

    fun observeTotalUnread(): Flow<Int> =
        conversationDao.observeTotalUnread().map { it ?: 0 }

    fun observeFolders(): Flow<List<FolderItem>> = folderAndTagDao.observeFolders().map { list ->
        list.map { entity ->
            FolderItem(
                id = entity.id,
                name = entity.name,
                colorHex = entity.colorHex,
                iconKey = entity.iconKey,
                isBuiltIn = entity.isBuiltIn,
                messageCount = folderAndTagDao.countMessagesInCategory(entity.id)
            )
        }
    }

    fun observeTags(): Flow<List<TagItem>> = folderAndTagDao.observeTags().map { list ->
        list.map { TagItem(it.id, it.name, it.colorHex) }
    }

    fun observeBlockedPatterns(): Flow<List<BlockedPattern>> =
        filterAndSenderDao.observeBlockedPatterns().map { list -> list.map { it.toDomain() } }

    fun observeRules(): Flow<List<FilterRule>> = filterAndSenderDao.observeRules().map { list ->
        list.map { it.toDomain() }
    }

    fun observeTrustedSenders(): Flow<List<TrustedSenderEntity>> =
        filterAndSenderDao.observeTrustedSenders()

    fun observeBlockedSenders(): Flow<List<BlockedSenderEntity>> =
        filterAndSenderDao.observeBlockedSenders()

    fun observeNotificationProfiles(): Flow<List<NotificationProfile>> =
        notificationAndContactDao.observeProfiles().map { list ->
            list.map { it.toDomain() }
        }

    /**
     * Converts enabled user-editable blocked_patterns (keywords, shortcode prefixes, numbers)
     * into high-priority rules that route matches silently into Shitty ones (QUARANTINE).
     */
    private suspend fun buildCombinedRules(): List<FilterRule> {
        val patternRules = filterAndSenderDao.getEnabledBlockedPatterns().mapIndexed { idx, p ->
            val matchType = when (p.kind) {
                BlockedPatternKind.PREFIX.name -> RuleMatchType.SENDER_PREFIX
                BlockedPatternKind.NUMBER.name -> RuleMatchType.EXACT_SENDER
                else -> RuleMatchType.KEYWORD
            }
            FilterRule(
                id = "bp_${p.id}",
                name = "Blocked ${p.kind.lowercase()}: ${p.pattern}",
                enabled = true,
                priority = 1 + (idx.coerceAtMost(99)),
                combineMode = RuleCombineMode.OR,
                conditions = listOf(RuleCondition(matchType, p.pattern)),
                action = RuleActionType.MOVE_TO_QUARANTINE,
                createdAt = p.createdAt
            )
        }
        val customRules = filterAndSenderDao.getEnabledRules().map { it.toDomain() }
        return patternRules + customRules
    }

    /**
     * Persists an incoming SMS/MMS idempotently, evaluates whitelist + blocked keywords/prefixes
     * + local AI, updates conversation metadata (Zero Loss!), and sends notifications strictly
     * according to Whitelist Only mode.
     */
    suspend fun ingestIncomingMessage(
        senderAddress: String,
        body: String,
        timestamp: Long,
        source: MessageSource = MessageSource.SMS,
        simSubscriptionId: Int = -1,
        providerId: String? = null,
        threadId: Long? = null,
        notifyUser: Boolean = true
    ): String? = withContext(Dispatchers.IO) {
        val normSender = PhoneUtils.normalizeAddress(senderAddress).ifBlank { senderAddress.trim() }
        val dedupKey = computeDedupKey(
            providerId = providerId,
            source = source.name,
            sender = normSender,
            body = body,
            timestampBucket = timestamp / 3000L
        )
        if (messageDao.getByDedupKey(dedupKey) != null) {
            RedactingLogger.d("Ingest", "Skipped duplicate broadcast message")
            return@withContext null
        }

        val prefs = preferencesRepository.preferences.first()
        val trustedEntities = filterAndSenderDao.getAllTrustedSenders()
        val blockedEntities = filterAndSenderDao.getAllBlockedSenders()
        val allRules = buildCombinedRules()
        val resolvedName = contactsRepository.resolveDisplayName(senderAddress)
        val isKnownContact = resolvedName != null
        val isRepeated = messageDao.countRecentDuplicates(
            sender = senderAddress,
            body = body,
            sinceMillis = timestamp - AppConfig.DUPLICATE_WINDOW_MS
        ) > 0

        val conversationId = getOrCreateConversationId(normSender)
        val existingConv = conversationDao.getById(conversationId)
        val trustedSet = trustedEntities.map { it.normalizedAddress }.toMutableSet()
        if (existingConv?.isWhitelisted == true) trustedSet.add(normSender)

        val senderBias = computeLocalFeedbackBias(normSender)
        val decision = ruleEngine.evaluate(
            RuleEvaluationInput(
                senderAddress = senderAddress,
                body = body,
                trustedAddresses = trustedSet,
                blockedAddresses = blockedEntities.map { it.normalizedAddress }.toSet(),
                rules = allRules,
                isKnownContact = isKnownContact,
                isRepeatedContent = isRepeated,
                localAiEnabled = prefs.localAiEnabled,
                senderCorrectionBias = senderBias
            )
        )

        // Promotions and Quarantine BOTH belong in Shitty ones (never delete, zero notification!)
        val finalStatus = if (decision.filterStatus == FilterStatus.PROMOTIONS) {
            FilterStatus.QUARANTINE
        } else {
            decision.filterStatus
        }

        val localMsgId = UUID.randomUUID().toString()
        val msgEntity = MessageEntity(
            id = localMsgId,
            providerId = providerId,
            dedupKey = dedupKey,
            conversationId = conversationId,
            threadId = threadId ?: existingConv?.threadId,
            senderAddress = senderAddress,
            recipientAddress = "me",
            body = body,
            timestamp = timestamp,
            source = source.name,
            direction = MessageDirection.INCOMING.name,
            isRead = false,
            isStarred = false,
            isPinned = false,
            isArchived = false,
            categoryId = decision.categoryId,
            filterStatus = finalStatus.name,
            simSubscriptionId = simSubscriptionId,
            deliveryStatus = DeliveryStatus.NONE.name,
            decisionSource = decision.decisionSource.name,
            decisionReason = decision.reason,
            decisionConfidence = decision.confidence,
            detectedLanguage = decision.detectedLanguage.name,
            isSuspicious = decision.isSuspicious,
            deletedAtMillis = null,
            reminderTimeMillis = null
        )

        val inserted = messageDao.insertIgnore(msgEntity)
        if (inserted == -1L) return@withContext null

        val unreadCount = messageDao.countUnreadInConversation(conversationId)
        val displayName = resolvedName ?: existingConv?.displayName ?: senderAddress
        val baseAttention = existingConv?.attentionScore ?: when {
            existingConv?.isWhitelisted == true -> 95f
            isKnownContact -> 75f
            finalStatus == FilterStatus.QUARANTINE -> 15f
            else -> 50f
        }
        val convStatus = when {
            finalStatus == FilterStatus.QUARANTINE && existingConv?.isWhitelisted != true -> FilterStatus.QUARANTINE.name
            existingConv?.filterStatus == FilterStatus.QUARANTINE.name && finalStatus == FilterStatus.QUARANTINE -> FilterStatus.QUARANTINE.name
            else -> finalStatus.name
        }

        conversationDao.upsert(
            ConversationEntity(
                id = conversationId,
                threadId = threadId ?: existingConv?.threadId,
                peerAddress = existingConv?.peerAddress ?: senderAddress,
                normalizedAddress = normSender,
                displayName = displayName,
                lastMessagePreview = body.take(140),
                lastMessageTimestamp = maxOf(timestamp, existingConv?.lastMessageTimestamp ?: 0L),
                unreadCount = unreadCount,
                isPinned = existingConv?.isPinned ?: false,
                isArchived = false,
                source = source.name,
                categoryId = decision.categoryId,
                filterStatus = convStatus,
                notificationMode = existingConv?.notificationMode ?: NotificationMode.ALWAYS_NOTIFY.name,
                simSubscriptionId = if (simSubscriptionId >= 0) simSubscriptionId else (existingConv?.simSubscriptionId ?: -1),
                lastDecisionReason = decision.reason,
                attentionScore = baseAttention,
                openCount = existingConv?.openCount ?: 0,
                replyCount = existingConv?.replyCount ?: 0,
                lastOpenedAt = existingConv?.lastOpenedAt ?: 0L,
                isWhitelisted = existingConv?.isWhitelisted ?: false
            )
        )

        if (notifyUser) {
            val activeProfile = notificationAndContactDao.getProfileById(prefs.activeNotificationProfileId)?.toDomain()
            val overrideMode = existingConv?.notificationMode?.let {
                runCatching { NotificationMode.valueOf(it) }.getOrNull()
            }?.takeIf { it != NotificationMode.ALWAYS_NOTIFY }
            val isWhitelistedSender = (existingConv?.isWhitelisted == true) ||
                trustedEntities.any { PhoneUtils.addressesMatch(it.normalizedAddress, normSender) }

            val policy = NotificationPolicyEngine.evaluate(
                decision = decision.copy(filterStatus = finalStatus),
                isTrustedSender = isWhitelistedSender,
                conversationOverride = overrideMode,
                activeProfile = activeProfile,
                whitelistOnly = prefs.whitelistOnlyNotifications,
                allowOtpThrough = prefs.allowOtpNotifications
            )
            notificationManager.showIncomingMessageNotification(
                conversationId = conversationId,
                senderName = displayName,
                peerAddress = senderAddress,
                messageBody = body,
                policy = policy,
                hidePreview = prefs.hideNotificationPreviews
            )
        }

        localMsgId
    }

    /**
     * Re-evaluates all existing non-trash conversations against your current blocked keywords,
     * prefixes, blocked numbers, whitelist, and Attention Score threshold so promo SMS move
     * into Shitty ones immediately without deleting anything!
     */
    suspend fun rescanAndFilterAllMessages(): Int = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val trustedEntities = filterAndSenderDao.getAllTrustedSenders()
        val blockedEntities = filterAndSenderDao.getAllBlockedSenders()
        val allRules = buildCombinedRules()
        val conversations = conversationDao.getAllNonTrash()
        var movedCount = 0
        val now = System.currentTimeMillis()
        val weekMillis = 7L * 24 * 60 * 60 * 1000L

        for (conv in conversations) {
            val trustedSet = trustedEntities.map { it.normalizedAddress }.toMutableSet()
            val isWhitelisted = conv.isWhitelisted || trustedSet.any { PhoneUtils.addressesMatch(it, conv.normalizedAddress) }
            if (isWhitelisted) {
                if (conv.filterStatus in setOf(FilterStatus.QUARANTINE.name, FilterStatus.PROMOTIONS.name)) {
                    conversationDao.setFilterStatusWithReason(conv.id, FilterStatus.NORMAL.name, "Whitelisted sender")
                    messageDao.restoreConversationFromShitty(conv.id, BuiltInCategories.PERSONAL, "Whitelisted sender")
                }
                continue
            }

            val latest = messageDao.getLatestForConversation(conv.id)
            val bodyToCheck = latest?.body ?: conv.lastMessagePreview
            val resolvedName = contactsRepository.resolveDisplayName(conv.peerAddress)
            val decision = ruleEngine.evaluate(
                RuleEvaluationInput(
                    senderAddress = conv.peerAddress,
                    body = bodyToCheck,
                    trustedAddresses = trustedSet,
                    blockedAddresses = blockedEntities.map { it.normalizedAddress }.toSet(),
                    rules = allRules,
                    isKnownContact = resolvedName != null,
                    isRepeatedContent = false,
                    localAiEnabled = prefs.localAiEnabled
                )
            )

            // Attention Score decay for ignored non-contact threads older than 7 days
            val ageMillis = now - conv.lastMessageTimestamp
            val decayedScore = if (conv.replyCount == 0 && conv.openCount == 0 && ageMillis > weekMillis && resolvedName == null) {
                (conv.attentionScore - 20f).coerceAtLeast(10f)
            } else {
                conv.attentionScore
            }

            val shouldBeShitty = decision.filterStatus in setOf(FilterStatus.QUARANTINE, FilterStatus.PROMOTIONS) ||
                (prefs.autoMoveLowAttention && decayedScore < prefs.attentionThreshold && !conv.isPinned && conv.replyCount == 0 && decision.categoryId != BuiltInCategories.OTP)

            if (decision.categoryId == BuiltInCategories.OTP) {
                if (conv.filterStatus in setOf(FilterStatus.QUARANTINE.name, FilterStatus.PROMOTIONS.name)) {
                    conversationDao.setFilterStatusWithReason(conv.id, FilterStatus.IMPORTANT.name, "OTP rescued from Shitty ones")
                    conversationDao.setCategory(conv.id, BuiltInCategories.OTP)
                    messageDao.restoreConversationFromShitty(conv.id, BuiltInCategories.OTP, "Verification code rescued")
                }
            } else if (shouldBeShitty) {
                val reason = if (decision.filterStatus in setOf(FilterStatus.QUARANTINE, FilterStatus.PROMOTIONS)) {
                    decision.reason
                } else {
                    "Low attention score (${decayedScore.toInt()})"
                }
                if (conv.filterStatus != FilterStatus.QUARANTINE.name) {
                    movedCount++
                }
                conversationDao.setFilterStatusWithReason(conv.id, FilterStatus.QUARANTINE.name, reason)
                conversationDao.setUnreadCount(conv.id, 0)
                messageDao.moveConversationToShitty(conv.id, reason)
            }
            conversationDao.updateAttention(conv.id, decayedScore, conv.openCount, conv.replyCount, conv.lastOpenedAt)
        }
        RedactingLogger.d("Filter", "Rescanned conversations; moved $movedCount to Shitty ones")
        movedCount
    }

    suspend fun sendOutgoingSms(
        recipientAddress: String,
        body: String,
        simSubscriptionId: Int = -1
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmedAddr = recipientAddress.trim()
        val trimmedBody = body.trim()
        if (trimmedAddr.isEmpty() || trimmedBody.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Recipient and message are required."))
        }
        val norm = PhoneUtils.normalizeAddress(trimmedAddr).ifBlank { trimmedAddr }
        val conversationId = getOrCreateConversationId(norm)
        val existingConv = conversationDao.getById(conversationId)
        val resolvedName = contactsRepository.resolveDisplayName(trimmedAddr) ?: existingConv?.displayName ?: trimmedAddr
        val now = System.currentTimeMillis()
        val localMsgId = UUID.randomUUID().toString()

        val sendResult = smsSender.sendSms(
            localMessageId = localMsgId,
            recipientAddress = trimmedAddr,
            body = trimmedBody,
            subscriptionId = simSubscriptionId
        )

        val initialStatus = when (sendResult) {
            is SmsSendResult.Submitted -> DeliveryStatus.PENDING
            is SmsSendResult.Error -> DeliveryStatus.FAILED
        }

        messageDao.upsert(
            MessageEntity(
                id = localMsgId,
                providerId = null,
                dedupKey = "out_$localMsgId",
                conversationId = conversationId,
                threadId = existingConv?.threadId,
                senderAddress = "me",
                recipientAddress = trimmedAddr,
                body = trimmedBody,
                timestamp = now,
                source = MessageSource.SMS.name,
                direction = MessageDirection.OUTGOING.name,
                isRead = true,
                isStarred = false,
                isPinned = false,
                isArchived = false,
                categoryId = existingConv?.categoryId ?: BuiltInCategories.PERSONAL,
                filterStatus = FilterStatus.NORMAL.name,
                simSubscriptionId = simSubscriptionId,
                deliveryStatus = initialStatus.name,
                decisionSource = DecisionSource.DEFAULT_POLICY.name,
                decisionReason = "Outgoing SMS",
                decisionConfidence = 1f,
                detectedLanguage = DetectedLanguage.UNKNOWN.name,
                isSuspicious = false,
                deletedAtMillis = null,
                reminderTimeMillis = null
            )
        )

        // Replying boosts Attention Score and restores from Shitty ones automatically!
        val boostedScore = ((existingConv?.attentionScore ?: 75f) + 15f).coerceAtMost(100f)
        messageDao.restoreConversationFromShitty(conversationId, BuiltInCategories.PERSONAL, "Replied by user")
        conversationDao.upsert(
            ConversationEntity(
                id = conversationId,
                threadId = existingConv?.threadId,
                peerAddress = trimmedAddr,
                normalizedAddress = norm,
                displayName = resolvedName,
                lastMessagePreview = trimmedBody.take(140),
                lastMessageTimestamp = now,
                unreadCount = 0,
                isPinned = existingConv?.isPinned ?: false,
                isArchived = false,
                source = MessageSource.SMS.name,
                categoryId = existingConv?.categoryId ?: BuiltInCategories.PERSONAL,
                filterStatus = FilterStatus.NORMAL.name,
                notificationMode = existingConv?.notificationMode ?: NotificationMode.ALWAYS_NOTIFY.name,
                simSubscriptionId = simSubscriptionId,
                lastDecisionReason = null,
                attentionScore = boostedScore,
                openCount = existingConv?.openCount ?: 0,
                replyCount = (existingConv?.replyCount ?: 0) + 1,
                lastOpenedAt = now,
                isWhitelisted = existingConv?.isWhitelisted ?: false
            )
        )
        clearDraft(conversationId)

        if (sendResult is SmsSendResult.Error) {
            Result.failure(IllegalStateException(sendResult.reason))
        } else {
            Result.success(conversationId)
        }
    }

    fun scheduleOutgoingSms(recipientAddress: String, body: String, delayMinutes: Long, simSubscriptionId: Int = -1) {
        val data = Data.Builder()
            .putString(ScheduledSmsWorker.KEY_RECIPIENT, recipientAddress)
            .putString(ScheduledSmsWorker.KEY_BODY, body)
            .putInt(ScheduledSmsWorker.KEY_SIM_ID, simSubscriptionId)
            .build()
        val req = OneTimeWorkRequestBuilder<ScheduledSmsWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }

    suspend fun updateMessageDeliveryStatus(messageId: String, status: DeliveryStatus) = withContext(Dispatchers.IO) {
        messageDao.updateDeliveryStatus(messageId, status.name)
    }

    suspend fun syncFromDeviceTelephony(limit: Int = 400): Int = withContext(Dispatchers.IO) {
        val rawSms = deviceSmsDataSource.readSmsMessages(limit)
        val rawMms = deviceSmsDataSource.readMmsMessages(limit / 4)
        val all = (rawSms + rawMms).sortedBy { it.timestamp }
        var imported = 0
        for (raw in all) {
            val inserted = if (raw.direction == MessageDirection.INCOMING) {
                ingestDeviceIncoming(raw)
            } else {
                ingestDeviceOutgoing(raw)
            }
            if (inserted) imported++
        }
        RedactingLogger.d("SmsSync", "Synced $imported new message(s) from device provider")
        imported
    }

    private suspend fun ingestDeviceIncoming(raw: DeviceRawMessage): Boolean {
        val id = ingestIncomingMessage(
            senderAddress = raw.address,
            body = raw.body,
            timestamp = raw.timestamp,
            source = raw.source,
            simSubscriptionId = raw.simSubscriptionId,
            providerId = raw.providerId,
            threadId = raw.threadId,
            notifyUser = false
        )
        if (id != null && raw.isRead) {
            messageDao.setRead(id, true)
            val norm = PhoneUtils.normalizeAddress(raw.address).ifBlank { raw.address.trim() }
            val convId = getOrCreateConversationId(norm)
            conversationDao.setUnreadCount(convId, messageDao.countUnreadInConversation(convId))
        }
        return id != null
    }

    private suspend fun ingestDeviceOutgoing(raw: DeviceRawMessage): Boolean {
        val norm = PhoneUtils.normalizeAddress(raw.address).ifBlank { raw.address.trim() }
        val dedupKey = computeDedupKey(raw.providerId, raw.source.name, "out_$norm", raw.body, raw.timestamp / 3000L)
        if (messageDao.getByDedupKey(dedupKey) != null) return false
        val convId = getOrCreateConversationId(norm)
        val existingConv = conversationDao.getById(convId)
        val localId = UUID.randomUUID().toString()
        val inserted = messageDao.insertIgnore(
            MessageEntity(
                id = localId,
                providerId = raw.providerId,
                dedupKey = dedupKey,
                conversationId = convId,
                threadId = raw.threadId,
                senderAddress = "me",
                recipientAddress = raw.address,
                body = raw.body,
                timestamp = raw.timestamp,
                source = raw.source.name,
                direction = MessageDirection.OUTGOING.name,
                isRead = true,
                isStarred = false,
                isPinned = false,
                isArchived = false,
                categoryId = existingConv?.categoryId ?: BuiltInCategories.PERSONAL,
                filterStatus = FilterStatus.NORMAL.name,
                simSubscriptionId = raw.simSubscriptionId,
                deliveryStatus = raw.deliveryStatus.name,
                decisionSource = DecisionSource.DEFAULT_POLICY.name,
                decisionReason = "Synced outgoing message",
                decisionConfidence = 1f,
                detectedLanguage = DetectedLanguage.UNKNOWN.name,
                isSuspicious = false,
                deletedAtMillis = null,
                reminderTimeMillis = null
            )
        ) != -1L
        if (inserted) {
            val displayName = contactsRepository.resolveDisplayName(raw.address) ?: existingConv?.displayName ?: raw.address
            if (existingConv == null || raw.timestamp >= existingConv.lastMessageTimestamp) {
                conversationDao.upsert(
                    ConversationEntity(
                        id = convId,
                        threadId = raw.threadId ?: existingConv?.threadId,
                        peerAddress = raw.address,
                        normalizedAddress = norm,
                        displayName = displayName,
                        lastMessagePreview = raw.body.take(140),
                        lastMessageTimestamp = raw.timestamp,
                        unreadCount = existingConv?.unreadCount ?: 0,
                        isPinned = existingConv?.isPinned ?: false,
                        isArchived = existingConv?.isArchived ?: false,
                        source = raw.source.name,
                        categoryId = existingConv?.categoryId ?: BuiltInCategories.PERSONAL,
                        filterStatus = existingConv?.filterStatus ?: FilterStatus.NORMAL.name,
                        notificationMode = existingConv?.notificationMode ?: NotificationMode.ALWAYS_NOTIFY.name,
                        simSubscriptionId = raw.simSubscriptionId,
                        lastDecisionReason = existingConv?.lastDecisionReason,
                        attentionScore = ((existingConv?.attentionScore ?: 75f) + 5f).coerceAtMost(100f),
                        openCount = existingConv?.openCount ?: 0,
                        replyCount = (existingConv?.replyCount ?: 0) + 1,
                        lastOpenedAt = existingConv?.lastOpenedAt ?: 0L,
                        isWhitelisted = existingConv?.isWhitelisted ?: false
                    )
                )
            }
        }
        return inserted
    }

    suspend fun getOrCreateConversationId(normalizedAddress: String): String {
        val existing = conversationDao.getByNormalizedAddress(normalizedAddress)
        if (existing != null) return existing.id
        return "conv_${sha256(normalizedAddress).take(16)}"
    }

    suspend fun openOrCreateConversationForAddress(address: String): String = withContext(Dispatchers.IO) {
        val norm = PhoneUtils.normalizeAddress(address).ifBlank { address.trim() }
        val id = getOrCreateConversationId(norm)
        if (conversationDao.getById(id) == null) {
            val display = contactsRepository.resolveDisplayName(address) ?: address
            conversationDao.upsert(
                ConversationEntity(
                    id = id,
                    threadId = null,
                    peerAddress = address,
                    normalizedAddress = norm,
                    displayName = display,
                    lastMessagePreview = "",
                    lastMessageTimestamp = System.currentTimeMillis(),
                    unreadCount = 0,
                    isPinned = false,
                    isArchived = false,
                    source = MessageSource.SMS.name,
                    categoryId = BuiltInCategories.PERSONAL,
                    filterStatus = FilterStatus.NORMAL.name,
                    notificationMode = NotificationMode.ALWAYS_NOTIFY.name,
                    simSubscriptionId = -1,
                    lastDecisionReason = null
                )
            )
        }
        id
    }

    suspend fun markConversationRead(conversationId: String) = withContext(Dispatchers.IO) {
        messageDao.setReadForConversation(conversationId, true)
        conversationDao.markRead(conversationId)
        conversationDao.getById(conversationId)?.let { conv ->
            val newScore = (conv.attentionScore + 5f).coerceAtMost(100f)
            conversationDao.updateAttention(
                conv.id, newScore, conv.openCount + 1, conv.replyCount, System.currentTimeMillis()
            )
        }
        notificationManager.cancelConversationNotification(conversationId)
    }

    suspend fun markConversationUnread(conversationId: String) = withContext(Dispatchers.IO) {
        conversationDao.setUnreadCount(conversationId, 1)
    }

    suspend fun togglePinConversation(conversationId: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        conversationDao.setPinned(conversationId, pinned)
    }

    suspend fun toggleWhitelistConversation(conversationId: String, whitelist: Boolean) = withContext(Dispatchers.IO) {
        val conv = conversationDao.getById(conversationId) ?: return@withContext
        conversationDao.setWhitelisted(
            conversationId,
            whitelist,
            if (whitelist) NotificationMode.ALWAYS_NOTIFY.name else NotificationMode.SILENT.name
        )
        if (whitelist) {
            addTrustedSender(conv.peerAddress, conv.displayName)
            conversationDao.setFilterStatusWithReason(conversationId, FilterStatus.NORMAL.name, "Whitelisted by you")
            messageDao.restoreConversationFromShitty(conversationId, BuiltInCategories.PERSONAL, "Whitelisted by you")
        } else {
            removeTrustedSender(conv.peerAddress)
        }
    }

    suspend fun moveConversationToShitty(conversationId: String, reason: String = "Moved by you") = withContext(Dispatchers.IO) {
        conversationDao.setFilterStatusWithReason(conversationId, FilterStatus.QUARANTINE.name, reason)
        conversationDao.setUnreadCount(conversationId, 0)
        messageDao.moveConversationToShitty(conversationId, reason)
    }

    suspend fun restoreConversationFromShitty(conversationId: String) = withContext(Dispatchers.IO) {
        conversationDao.setFilterStatusWithReason(conversationId, FilterStatus.NORMAL.name, "Restored by you")
        messageDao.restoreConversationFromShitty(conversationId, BuiltInCategories.PERSONAL, "Restored by you")
        conversationDao.getById(conversationId)?.let { conv ->
            conversationDao.updateAttention(conv.id, maxOf(conv.attentionScore, 70f), conv.openCount, conv.replyCount, System.currentTimeMillis())
        }
    }

    suspend fun setConversationCategory(conversationId: String, categoryId: String) = withContext(Dispatchers.IO) {
        conversationDao.setCategory(conversationId, categoryId)
    }

    suspend fun setArchivedConversation(conversationId: String, archived: Boolean) = withContext(Dispatchers.IO) {
        conversationDao.setArchived(conversationId, archived)
    }

    suspend fun setConversationNotificationMode(conversationId: String, mode: NotificationMode) = withContext(Dispatchers.IO) {
        conversationDao.setNotificationMode(conversationId, mode.name)
    }

    suspend fun moveConversationToTrash(conversationId: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        messageDao.trashConversation(conversationId, now)
        conversationDao.setFilterStatus(conversationId, FilterStatus.TRASH.name)
        conversationDao.setUnreadCount(conversationId, 0)
    }

    suspend fun restoreConversationFromTrash(conversationId: String) = withContext(Dispatchers.IO) {
        messageDao.restoreConversationFromTrash(conversationId)
        conversationDao.setFilterStatus(conversationId, FilterStatus.NORMAL.name)
    }

    suspend fun setLocalReaction(messageId: String, reaction: String?) = withContext(Dispatchers.IO) {
        messageDao.setReaction(messageId, reaction)
    }

    suspend fun toggleMessageStarred(messageId: String, starred: Boolean) = withContext(Dispatchers.IO) {
        messageDao.setStarred(messageId, starred)
    }

    suspend fun toggleMessagePinned(messageId: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        messageDao.setPinned(messageId, pinned)
    }

    suspend fun moveMessageToTrash(messageId: String) = withContext(Dispatchers.IO) {
        messageDao.setFilterStatus(messageId, FilterStatus.TRASH.name, System.currentTimeMillis())
    }

    suspend fun restoreMessageFromTrash(messageId: String) = withContext(Dispatchers.IO) {
        messageDao.setFilterStatus(messageId, FilterStatus.NORMAL.name, null)
        messageDao.getById(messageId)?.let { msg ->
            conversationDao.setFilterStatus(msg.conversationId, FilterStatus.NORMAL.name)
        }
    }

    suspend fun restoreMessageFromQuarantine(
        messageId: String,
        targetCategoryId: String = BuiltInCategories.PERSONAL,
        recordFeedback: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val msg = messageDao.getById(messageId) ?: return@withContext
        messageDao.restoreFromQuarantine(messageId, targetCategoryId, "Restored by you from Shitty ones")
        conversationDao.setFilterStatus(msg.conversationId, FilterStatus.NORMAL.name)
        if (recordFeedback) {
            filterAndSenderDao.insertFeedback(
                ClassificationFeedbackEntity(
                    id = UUID.randomUUID().toString(),
                    messageId = messageId,
                    senderNormalized = PhoneUtils.normalizeAddress(msg.senderAddress),
                    originalStatus = msg.filterStatus,
                    correctedStatus = FilterStatus.NORMAL.name,
                    originalCategory = msg.categoryId,
                    correctedCategory = targetCategoryId,
                    tokenSnapshot = msg.body.take(120),
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun moveMessageToQuarantine(messageId: String) = withContext(Dispatchers.IO) {
        val msg = messageDao.getById(messageId) ?: return@withContext
        messageDao.setFilterStatus(messageId, FilterStatus.QUARANTINE.name, null)
        filterAndSenderDao.insertFeedback(
            ClassificationFeedbackEntity(
                id = UUID.randomUUID().toString(),
                messageId = messageId,
                senderNormalized = PhoneUtils.normalizeAddress(msg.senderAddress),
                originalStatus = msg.filterStatus,
                correctedStatus = FilterStatus.QUARANTINE.name,
                originalCategory = msg.categoryId,
                correctedCategory = BuiltInCategories.UNKNOWN,
                tokenSnapshot = msg.body.take(120),
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun setMessageReminder(messageId: String, reminderTimeMillis: Long?) = withContext(Dispatchers.IO) {
        messageDao.setReminder(messageId, reminderTimeMillis)
    }

    suspend fun permanentlyDeleteMessage(messageId: String) = withContext(Dispatchers.IO) {
        messageDao.deleteById(messageId)
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        messageDao.emptyTrash()
    }

    suspend fun purgeExpiredTrash(retentionDays: Int): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - (retentionDays.toLong() * 24 * 60 * 60 * 1000L)
        messageDao.purgeOldTrash(cutoff)
    }

    // Blocked keywords / prefixes / numbers
    suspend fun addBlockedPattern(pattern: String, kind: BlockedPatternKind): Int = withContext(Dispatchers.IO) {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return@withContext 0
        filterAndSenderDao.upsertBlockedPattern(
            BlockedPatternEntity(
                id = "bp_${UUID.randomUUID().toString().take(12)}",
                pattern = trimmed,
                kind = kind.name,
                enabled = true,
                isUserAdded = true,
                createdAt = System.currentTimeMillis()
            )
        )
        rescanAndFilterAllMessages()
    }

    suspend fun toggleBlockedPattern(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        filterAndSenderDao.setBlockedPatternEnabled(id, enabled)
    }

    suspend fun deleteBlockedPattern(id: String) = withContext(Dispatchers.IO) {
        filterAndSenderDao.deleteBlockedPattern(id)
    }

    // Trusted / Blocked senders
    suspend fun addTrustedSender(address: String, label: String = "") = withContext(Dispatchers.IO) {
        val norm = PhoneUtils.normalizeAddress(address).ifBlank { return@withContext }
        filterAndSenderDao.removeBlocked(norm)
        filterAndSenderDao.upsertTrusted(
            TrustedSenderEntity(
                id = UUID.randomUUID().toString(),
                address = address.trim(),
                normalizedAddress = norm,
                label = label.ifBlank { address.trim() },
                addedAt = System.currentTimeMillis()
            )
        )
        conversationDao.getByNormalizedAddress(norm)?.let {
            conversationDao.setWhitelisted(it.id, true, NotificationMode.ALWAYS_NOTIFY.name)
        }
    }

    suspend fun removeTrustedSender(address: String) = withContext(Dispatchers.IO) {
        val norm = PhoneUtils.normalizeAddress(address)
        filterAndSenderDao.removeTrusted(norm)
        conversationDao.getByNormalizedAddress(norm)?.let {
            conversationDao.setWhitelisted(it.id, false, NotificationMode.SILENT.name)
        }
    }

    suspend fun addBlockedSender(address: String, reason: String = "Blocked by user") = withContext(Dispatchers.IO) {
        val norm = PhoneUtils.normalizeAddress(address).ifBlank { return@withContext }
        filterAndSenderDao.removeTrusted(norm)
        filterAndSenderDao.upsertBlocked(
            BlockedSenderEntity(
                id = UUID.randomUUID().toString(),
                address = address.trim(),
                normalizedAddress = norm,
                reason = reason,
                addedAt = System.currentTimeMillis()
            )
        )
        conversationDao.getByNormalizedAddress(norm)?.let {
            moveConversationToShitty(it.id, reason)
        }
    }

    suspend fun removeBlockedSender(address: String) = withContext(Dispatchers.IO) {
        filterAndSenderDao.removeBlocked(PhoneUtils.normalizeAddress(address))
    }

    // Rules
    suspend fun saveRule(rule: FilterRule) = withContext(Dispatchers.IO) {
        val serializedConditions = json.encodeToString(
            rule.conditions.map { SerializedRuleCondition(it.matchType.name, it.value, it.caseSensitive) }
        )
        filterAndSenderDao.upsertRule(
            FilterRuleEntity(
                id = rule.id,
                name = rule.name,
                enabled = rule.enabled,
                priority = rule.priority,
                combineMode = rule.combineMode.name,
                conditionsJson = serializedConditions,
                action = rule.action.name,
                targetCategoryId = rule.targetCategoryId,
                createdAt = rule.createdAt
            )
        )
    }

    suspend fun setRuleEnabled(ruleId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        filterAndSenderDao.setRuleEnabled(ruleId, enabled)
    }

    suspend fun deleteRule(ruleId: String) = withContext(Dispatchers.IO) {
        filterAndSenderDao.deleteRule(ruleId)
    }

    // Tags / Categories
    suspend fun createTag(name: String, colorHex: String = "#8F1D3D") = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@withContext
        val tagId = trimmed.lowercase().replace(Regex("[^a-z0-9\\p{L}]+"), "_")
        folderAndTagDao.upsertTag(TagEntity(tagId, trimmed, colorHex))
    }

    suspend fun deleteTag(tagId: String) = withContext(Dispatchers.IO) {
        folderAndTagDao.deleteTag(tagId)
    }

    suspend fun createFolder(name: String, colorHex: String, iconKey: String = "folder") = withContext(Dispatchers.IO) {
        val slug = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { UUID.randomUUID().toString().take(8) }
        folderAndTagDao.upsertFolder(
            FolderEntity("custom_$slug", name.trim(), colorHex, iconKey, isBuiltIn = false, sortOrder = 100)
        )
    }

    suspend fun deleteCustomFolder(id: String) = withContext(Dispatchers.IO) {
        folderAndTagDao.deleteCustomFolder(id)
    }

    suspend fun attachTagToMessage(messageId: String, tagName: String, colorHex: String = "#8F1D3D") = withContext(Dispatchers.IO) {
        val trimmed = tagName.trim()
        if (trimmed.isEmpty()) return@withContext
        val tagId = trimmed.lowercase().replace(Regex("[^a-z0-9\\p{L}]+"), "_")
        folderAndTagDao.upsertTag(TagEntity(tagId, trimmed, colorHex))
        folderAndTagDao.attachTag(MessageTagCrossRef(messageId, tagId))
    }

    // Drafts
    suspend fun saveDraft(conversationKey: String, recipient: String, body: String, source: MessageSource = MessageSource.SMS, simId: Int = -1) = withContext(Dispatchers.IO) {
        if (body.isBlank()) {
            emailAndDraftDao.deleteDraft(conversationKey)
        } else {
            emailAndDraftDao.saveDraft(
                DraftEntity(conversationKey, recipient, body, source.name, simId, System.currentTimeMillis())
            )
        }
    }

    suspend fun getDraft(conversationKey: String): DraftEntity? = withContext(Dispatchers.IO) {
        emailAndDraftDao.getDraft(conversationKey)
    }

    suspend fun clearDraft(conversationKey: String) = withContext(Dispatchers.IO) {
        emailAndDraftDao.deleteDraft(conversationKey)
    }

    // Search
    suspend fun searchMessages(filters: SearchFilters): List<Message> = withContext(Dispatchers.IO) {
        messageDao.search(
            query = filters.query.trim(),
            source = filters.source?.name,
            categoryId = filters.categoryId ?: filters.folderId,
            unreadOnly = filters.unreadOnly,
            starredOnly = filters.starredOnly,
            pinnedOnly = filters.pinnedOnly,
            fromTs = filters.fromTimestamp,
            toTs = filters.toTimestamp
        ).map { it.toDomain() }
    }

    suspend fun computeInsights(): InsightsSummary = withContext(Dispatchers.IO) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis
        val startOfWeek = startOfToday - (6L * 24 * 60 * 60 * 1000L)
        val allActive = messageDao.getAllActive()
        val topSenders = allActive
            .filter { it.direction == MessageDirection.INCOMING.name }
            .groupBy { it.senderAddress }
            .mapValues { it.value.size }
            .entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }

        InsightsSummary(
            totalMessages = messageDao.countActiveMessages(),
            receivedToday = messageDao.countIncomingSince(startOfToday),
            receivedThisWeek = messageDao.countIncomingSince(startOfWeek),
            promotionalCount = messageDao.countByFilterStatus(FilterStatus.PROMOTIONS.name),
            quarantinedCount = messageDao.countByFilterStatus(FilterStatus.QUARANTINE.name),
            importantCount = messageDao.countByFilterStatus(FilterStatus.IMPORTANT.name),
            trashedCount = messageDao.countByFilterStatus(FilterStatus.TRASH.name),
            userCorrectionsCount = filterAndSenderDao.countFeedback(),
            topSenders = topSenders
        )
    }

    suspend fun exportSelectedMessagesToCache(messageIds: Set<String>): File = withContext(Dispatchers.IO) {
        val messages = messageDao.getAllActive().filter { messageIds.isEmpty() || it.id in messageIds }
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "amessage_export_${System.currentTimeMillis()}.json")
        @Serializable
        data class ExportRow(val sender: String, val recipient: String, val body: String, val timestamp: Long, val category: String)
        outFile.writeText(json.encodeToString(messages.map { ExportRow(it.senderAddress, it.recipientAddress, it.body, it.timestamp, it.categoryId) }))
        outFile
    }

    suspend fun clearTemporaryCache(): Long = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports")
        var bytesFreed = 0L
        if (exportDir.exists()) exportDir.listFiles()?.forEach { bytesFreed += it.length(); it.delete() }
        bytesFreed
    }

    private suspend fun computeLocalFeedbackBias(normalizedSender: String): Float {
        val feedback = filterAndSenderDao.getRecentFeedback().filter { PhoneUtils.addressesMatch(it.senderNormalized, normalizedSender) }
        if (feedback.isEmpty()) return 0f
        var score = 0f
        feedback.take(5).forEach { entry ->
            when {
                entry.originalStatus == FilterStatus.QUARANTINE.name && entry.correctedStatus == FilterStatus.NORMAL.name -> score -= 0.25f
                entry.correctedStatus == FilterStatus.QUARANTINE.name -> score += 0.25f
            }
        }
        return score.coerceIn(-0.45f, 0.45f)
    }

    private fun computeDedupKey(providerId: String?, source: String, sender: String, body: String, timestampBucket: Long): String {
        val raw = if (!providerId.isNullOrBlank()) "pid:$source:$providerId" else "hash:$source:$sender:$timestampBucket:${body.trim()}"
        return sha256(raw)
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun ConversationEntity.toDomain(isTrusted: Boolean = false, isBlocked: Boolean = false) = Conversation(
        id = id,
        threadId = threadId,
        peerAddress = peerAddress,
        displayName = displayName,
        lastMessagePreview = lastMessagePreview,
        lastMessageTimestamp = lastMessageTimestamp,
        unreadCount = unreadCount,
        isPinned = isPinned,
        isArchived = isArchived,
        source = runCatching { MessageSource.valueOf(source) }.getOrDefault(MessageSource.SMS),
        categoryId = categoryId,
        filterStatus = runCatching { FilterStatus.valueOf(filterStatus) }.getOrDefault(FilterStatus.NORMAL),
        notificationMode = runCatching { NotificationMode.valueOf(notificationMode) }.getOrDefault(NotificationMode.ALWAYS_NOTIFY),
        isTrusted = isTrusted,
        isBlocked = isBlocked,
        simSubscriptionId = simSubscriptionId,
        lastDecisionReason = lastDecisionReason,
        attentionScore = attentionScore,
        isWhitelisted = isWhitelisted || isTrusted
    )

    private fun MessageEntity.toDomain() = Message(
        id = id,
        providerId = providerId,
        conversationId = conversationId,
        threadId = threadId,
        senderAddress = senderAddress,
        recipientAddress = recipientAddress,
        body = body,
        timestamp = timestamp,
        source = runCatching { MessageSource.valueOf(source) }.getOrDefault(MessageSource.SMS),
        direction = runCatching { MessageDirection.valueOf(direction) }.getOrDefault(MessageDirection.INCOMING),
        isRead = isRead,
        isStarred = isStarred,
        isPinned = isPinned,
        isArchived = isArchived,
        categoryId = categoryId,
        filterStatus = runCatching { FilterStatus.valueOf(filterStatus) }.getOrDefault(FilterStatus.NORMAL),
        simSubscriptionId = simSubscriptionId,
        deliveryStatus = runCatching { DeliveryStatus.valueOf(deliveryStatus) }.getOrDefault(DeliveryStatus.NONE),
        decisionSource = runCatching { DecisionSource.valueOf(decisionSource) }.getOrDefault(DecisionSource.DEFAULT_POLICY),
        decisionReason = decisionReason,
        decisionConfidence = decisionConfidence,
        detectedLanguage = runCatching { DetectedLanguage.valueOf(detectedLanguage) }.getOrDefault(DetectedLanguage.UNKNOWN),
        isSuspicious = isSuspicious,
        deletedAtMillis = deletedAtMillis,
        reminderTimeMillis = reminderTimeMillis,
        localReaction = localReaction,
        scheduledForMillis = scheduledForMillis
    )

    private fun BlockedPatternEntity.toDomain() = BlockedPattern(
        id = id,
        pattern = pattern,
        kind = runCatching { BlockedPatternKind.valueOf(kind) }.getOrDefault(BlockedPatternKind.KEYWORD),
        enabled = enabled,
        isUserAdded = isUserAdded,
        createdAt = createdAt
    )

    private fun FilterRuleEntity.toDomain(): FilterRule {
        val parsed = runCatching {
            json.decodeFromString<List<SerializedRuleCondition>>(conditionsJson).map {
                RuleCondition(RuleMatchType.valueOf(it.matchType), it.value, it.caseSensitive)
            }
        }.getOrDefault(emptyList())
        return FilterRule(
            id = id, name = name, enabled = enabled, priority = priority,
            combineMode = runCatching { RuleCombineMode.valueOf(combineMode) }.getOrDefault(RuleCombineMode.OR),
            conditions = parsed,
            action = runCatching { RuleActionType.valueOf(action) }.getOrDefault(RuleActionType.MOVE_TO_QUARANTINE),
            targetCategoryId = targetCategoryId, createdAt = createdAt
        )
    }

    private fun NotificationProfileEntity.toDomain() = NotificationProfile(
        id = id, name = name, description = description,
        allowTrustedOnly = allowTrustedOnly, allowOtpThrough = allowOtpThrough, allowPromotions = allowPromotions,
        defaultMode = runCatching { NotificationMode.valueOf(defaultMode) }.getOrDefault(NotificationMode.ALWAYS_NOTIFY),
        isBuiltIn = isBuiltIn
    )
}
