package app.amessage.android.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations WHERE filterStatus NOT IN ('TRASH', 'QUARANTINE', 'PROMOTIONS') AND isArchived = 0 ORDER BY isPinned DESC, lastMessageTimestamp DESC")
    fun observeInboxConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE filterStatus IN ('QUARANTINE', 'PROMOTIONS') ORDER BY lastMessageTimestamp DESC")
    fun observeShittyConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT COUNT(*) FROM conversations WHERE filterStatus IN ('QUARANTINE', 'PROMOTIONS')")
    fun observeShittyCount(): Flow<Int>

    @Query("SELECT * FROM conversations WHERE isArchived = 1 AND filterStatus != 'TRASH' ORDER BY lastMessageTimestamp DESC")
    fun observeArchivedConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE filterStatus = :status ORDER BY lastMessageTimestamp DESC")
    fun observeByFilterStatus(status: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE categoryId = :categoryId AND filterStatus NOT IN ('TRASH', 'QUARANTINE', 'PROMOTIONS') ORDER BY isPinned DESC, lastMessageTimestamp DESC")
    fun observeByCategory(categoryId: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE filterStatus != 'TRASH'")
    suspend fun getAllNonTrash(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE normalizedAddress = :normalized LIMIT 1")
    suspend fun getByNormalizedAddress(normalized: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE conversations SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("UPDATE conversations SET isWhitelisted = :whitelisted, notificationMode = :mode WHERE id = :id")
    suspend fun setWhitelisted(id: String, whitelisted: Boolean, mode: String)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE conversations SET unreadCount = :count WHERE id = :id")
    suspend fun setUnreadCount(id: String, count: Int)

    @Query("UPDATE conversations SET notificationMode = :mode WHERE id = :id")
    suspend fun setNotificationMode(id: String, mode: String)

    @Query("UPDATE conversations SET filterStatus = :status, lastDecisionReason = :reason WHERE id = :id")
    suspend fun setFilterStatusWithReason(id: String, status: String, reason: String?)

    @Query("UPDATE conversations SET filterStatus = :status WHERE id = :id")
    suspend fun setFilterStatus(id: String, status: String)

    @Query("UPDATE conversations SET categoryId = :categoryId WHERE id = :id")
    suspend fun setCategory(id: String, categoryId: String)

    @Query("UPDATE conversations SET attentionScore = :score, openCount = :openCount, replyCount = :replyCount, lastOpenedAt = :lastOpenedAt WHERE id = :id")
    suspend fun updateAttention(id: String, score: Float, openCount: Int, replyCount: Int, lastOpenedAt: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT SUM(unreadCount) FROM conversations WHERE filterStatus NOT IN ('TRASH', 'QUARANTINE', 'PROMOTIONS') AND isArchived = 0")
    fun observeTotalUnread(): Flow<Int?>
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId AND filterStatus != 'TRASH' ORDER BY timestamp ASC")
    fun observeMessagesForConversation(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestForConversation(conversationId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun getByDedupKey(dedupKey: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE filterStatus = :status ORDER BY timestamp DESC")
    fun observeByFilterStatus(status: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE filterStatus IN ('QUARANTINE', 'PROMOTIONS') ORDER BY timestamp DESC")
    fun observeShittyMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE categoryId = :categoryId AND filterStatus NOT IN ('TRASH', 'QUARANTINE', 'PROMOTIONS') ORDER BY timestamp DESC")
    fun observeByCategory(categoryId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE filterStatus != 'TRASH' ORDER BY timestamp DESC")
    suspend fun getAllActive(): List<MessageEntity>

    @Query("SELECT * FROM messages ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE senderAddress = :sender AND body = :body AND timestamp >= :sinceMillis")
    suspend fun countRecentDuplicates(sender: String, body: String, sinceMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Query("UPDATE messages SET deliveryStatus = :status WHERE id = :id")
    suspend fun updateDeliveryStatus(id: String, status: String)

    @Query("UPDATE messages SET localReaction = :reaction WHERE id = :id")
    suspend fun setReaction(id: String, reaction: String?)

    @Query("UPDATE messages SET isRead = :read WHERE conversationId = :conversationId")
    suspend fun setReadForConversation(conversationId: String, read: Boolean)

    @Query("UPDATE messages SET isRead = :read WHERE id = :id")
    suspend fun setRead(id: String, read: Boolean)

    @Query("UPDATE messages SET isStarred = :starred WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean)

    @Query("UPDATE messages SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE messages SET filterStatus = :status, deletedAtMillis = :deletedAt WHERE id = :id")
    suspend fun setFilterStatus(id: String, status: String, deletedAt: Long? = null)

    @Query("UPDATE messages SET filterStatus = :status, decisionSource = :source, decisionReason = :reason WHERE id = :id")
    suspend fun updateFilterDecision(id: String, status: String, source: String, reason: String)

    @Query("UPDATE messages SET filterStatus = 'TRASH', deletedAtMillis = :deletedAt WHERE conversationId = :conversationId")
    suspend fun trashConversation(conversationId: String, deletedAt: Long)

    @Query("UPDATE messages SET filterStatus = 'NORMAL', deletedAtMillis = NULL WHERE conversationId = :conversationId AND filterStatus = 'TRASH'")
    suspend fun restoreConversationFromTrash(conversationId: String)

    @Query("UPDATE messages SET filterStatus = 'QUARANTINE', decisionSource = 'USER_OVERRIDE', decisionReason = :reason WHERE conversationId = :conversationId")
    suspend fun moveConversationToShitty(conversationId: String, reason: String)

    @Query("UPDATE messages SET filterStatus = 'NORMAL', categoryId = :categoryId, decisionSource = 'USER_OVERRIDE', decisionReason = :reason WHERE conversationId = :conversationId AND filterStatus IN ('QUARANTINE', 'PROMOTIONS')")
    suspend fun restoreConversationFromShitty(conversationId: String, categoryId: String, reason: String)

    @Query("UPDATE messages SET filterStatus = 'NORMAL', categoryId = :categoryId, decisionSource = 'USER_OVERRIDE', decisionReason = :reason WHERE id = :id")
    suspend fun restoreFromQuarantine(id: String, categoryId: String, reason: String)

    @Query("UPDATE messages SET reminderTimeMillis = :timeMillis WHERE id = :id")
    suspend fun setReminder(id: String, timeMillis: Long?)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM messages WHERE filterStatus = 'TRASH' AND deletedAtMillis IS NOT NULL AND deletedAtMillis < :cutoffMillis")
    suspend fun purgeOldTrash(cutoffMillis: Long): Int

    @Query("DELETE FROM messages WHERE filterStatus = 'TRASH'")
    suspend fun emptyTrash(): Int

    @Query("SELECT COUNT(*) FROM messages WHERE filterStatus != 'TRASH'")
    suspend fun countActiveMessages(): Int

    @Query("SELECT COUNT(*) FROM messages WHERE filterStatus != 'TRASH' AND direction = 'INCOMING' AND timestamp >= :sinceMillis")
    suspend fun countIncomingSince(sinceMillis: Long): Int

    @Query("SELECT COUNT(*) FROM messages WHERE filterStatus = :status")
    suspend fun countByFilterStatus(status: String): Int

    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :conversationId AND isRead = 0 AND filterStatus NOT IN ('TRASH', 'QUARANTINE', 'PROMOTIONS')")
    suspend fun countUnreadInConversation(conversationId: String): Int

    @Query(
        """
        SELECT * FROM messages 
        WHERE filterStatus != 'TRASH'
        AND (:query = '' OR body LIKE '%' || :query || '%' OR senderAddress LIKE '%' || :query || '%')
        AND (:source IS NULL OR source = :source)
        AND (:categoryId IS NULL OR categoryId = :categoryId)
        AND (:unreadOnly = 0 OR isRead = 0)
        AND (:starredOnly = 0 OR isStarred = 1)
        AND (:pinnedOnly = 0 OR isPinned = 1)
        AND (:fromTs IS NULL OR timestamp >= :fromTs)
        AND (:toTs IS NULL OR timestamp <= :toTs)
        ORDER BY timestamp DESC
        LIMIT 200
        """
    )
    suspend fun search(
        query: String,
        source: String?,
        categoryId: String?,
        unreadOnly: Boolean,
        starredOnly: Boolean,
        pinnedOnly: Boolean,
        fromTs: Long?,
        toTs: Long?
    ): List<MessageEntity>
}

@Dao
interface FolderAndTagDao {
    @Query("SELECT * FROM folders ORDER BY isBuiltIn DESC, sortOrder ASC, name ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFoldersIgnore(folders: List<FolderEntity>)

    @Query("DELETE FROM folders WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomFolder(id: String)

    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>)

    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTag(tag: TagEntity)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attachTag(crossRef: MessageTagCrossRef)

    @Query("DELETE FROM message_tags WHERE messageId = :messageId AND tagId = :tagId")
    suspend fun detachTag(messageId: String, tagId: String)

    @Query("SELECT t.name FROM tags t INNER JOIN message_tags mt ON t.id = mt.tagId WHERE mt.messageId = :messageId")
    suspend fun getTagNamesForMessage(messageId: String): List<String>

    @Query("SELECT COUNT(*) FROM messages WHERE categoryId = :categoryId AND filterStatus NOT IN ('TRASH', 'QUARANTINE', 'PROMOTIONS')")
    suspend fun countMessagesInCategory(categoryId: String): Int
}

@Dao
interface FilterAndSenderDao {
    @Query("SELECT * FROM blocked_patterns ORDER BY kind ASC, createdAt DESC")
    fun observeBlockedPatterns(): Flow<List<BlockedPatternEntity>>

    @Query("SELECT * FROM blocked_patterns WHERE enabled = 1")
    suspend fun getEnabledBlockedPatterns(): List<BlockedPatternEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedPattern(pattern: BlockedPatternEntity)

    @Query("UPDATE blocked_patterns SET enabled = :enabled WHERE id = :id")
    suspend fun setBlockedPatternEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM blocked_patterns WHERE id = :id")
    suspend fun deleteBlockedPattern(id: String)

    @Query("SELECT * FROM filter_rules ORDER BY priority ASC, createdAt ASC")
    fun observeRules(): Flow<List<FilterRuleEntity>>

    @Query("SELECT * FROM filter_rules WHERE enabled = 1 ORDER BY priority ASC, createdAt ASC")
    suspend fun getEnabledRules(): List<FilterRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: FilterRuleEntity)

    @Query("UPDATE filter_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setRuleEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM filter_rules WHERE id = :id")
    suspend fun deleteRule(id: String)

    @Query("SELECT * FROM trusted_senders ORDER BY addedAt DESC")
    fun observeTrustedSenders(): Flow<List<TrustedSenderEntity>>

    @Query("SELECT * FROM trusted_senders")
    suspend fun getAllTrustedSenders(): List<TrustedSenderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrusted(sender: TrustedSenderEntity)

    @Query("DELETE FROM trusted_senders WHERE normalizedAddress = :normalized")
    suspend fun removeTrusted(normalized: String)

    @Query("SELECT * FROM blocked_senders ORDER BY addedAt DESC")
    fun observeBlockedSenders(): Flow<List<BlockedSenderEntity>>

    @Query("SELECT * FROM blocked_senders")
    suspend fun getAllBlockedSenders(): List<BlockedSenderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlocked(sender: BlockedSenderEntity)

    @Query("DELETE FROM blocked_senders WHERE normalizedAddress = :normalized")
    suspend fun removeBlocked(normalized: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedback(feedback: ClassificationFeedbackEntity)

    @Query("SELECT COUNT(*) FROM classification_feedback")
    suspend fun countFeedback(): Int

    @Query("SELECT * FROM classification_feedback ORDER BY timestamp DESC LIMIT 200")
    suspend fun getRecentFeedback(): List<ClassificationFeedbackEntity>
}

@Dao
interface NotificationAndContactDao {
    @Query("SELECT * FROM notification_profiles ORDER BY isBuiltIn DESC, name ASC")
    fun observeProfiles(): Flow<List<NotificationProfileEntity>>

    @Query("SELECT * FROM notification_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): NotificationProfileEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfilesIgnore(profiles: List<NotificationProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: NotificationProfileEntity)

    @Query("SELECT * FROM contact_references")
    fun observeContactRefs(): Flow<List<ContactReferenceEntity>>

    @Query("SELECT * FROM contact_references WHERE normalizedAddress = :normalized LIMIT 1")
    suspend fun getContactRef(normalized: String): ContactReferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContactRef(ref: ContactReferenceEntity)
}

@Dao
interface EmailAndDraftDao {
    @Query("SELECT * FROM email_accounts ORDER BY address ASC")
    fun observeAccounts(): Flow<List<EmailAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: EmailAccountEntity)

    @Query("DELETE FROM email_accounts WHERE id = :id")
    suspend fun deleteAccount(id: String)

    @Query("SELECT * FROM email_messages ORDER BY timestamp DESC")
    fun observeEmails(): Flow<List<EmailMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmail(email: EmailMessageEntity)

    @Query("DELETE FROM email_messages WHERE accountId = :accountId")
    suspend fun deleteEmailsForAccount(accountId: String)

    @Query("SELECT * FROM drafts WHERE conversationKey = :key LIMIT 1")
    suspend fun getDraft(key: String): DraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: DraftEntity)

    @Query("DELETE FROM drafts WHERE conversationKey = :key")
    suspend fun deleteDraft(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttachment(attachment: AttachmentMetadataEntity)

    @Query("SELECT * FROM attachment_metadata WHERE messageId = :messageId")
    suspend fun getAttachmentsForMessage(messageId: String): List<AttachmentMetadataEntity>
}
