package app.amessage.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.amessage.android.core.database.AMessageDatabase
import app.amessage.android.core.database.ConversationEntity
import app.amessage.android.core.database.MessageEntity
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.DeliveryStatus
import app.amessage.android.domain.models.DecisionSource
import app.amessage.android.domain.models.DetectedLanguage
import app.amessage.android.domain.models.FilterStatus
import app.amessage.android.domain.models.MessageDirection
import app.amessage.android.domain.models.MessageSource
import app.amessage.android.domain.models.NotificationMode
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseTest {
    private lateinit var db: AMessageDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AMessageDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun duplicateDedupKeyIsIgnoredIdempotently() = runTest {
        val msg = sampleMessage(id = "m1", dedupKey = "dup_123", body = "Hello")
        val duplicate = sampleMessage(id = "m2", dedupKey = "dup_123", body = "Hello")
        assertThat(db.messageDao().insertIgnore(msg)).isGreaterThan(-1L)
        assertThat(db.messageDao().insertIgnore(duplicate)).isEqualTo(-1L)
        assertThat(db.messageDao().countActiveMessages()).isEqualTo(1)
    }

    @Test
    fun quarantineAndTrashRestoreWorkIndependently() = runTest {
        val conv = ConversationEntity(
            id = "c1", threadId = 1L, peerAddress = "+15550001111", normalizedAddress = "+15550001111",
            displayName = "Test", lastMessagePreview = "Msg", lastMessageTimestamp = 1000L,
            unreadCount = 1, isPinned = false, isArchived = false, source = MessageSource.SMS.name,
            categoryId = BuiltInCategories.UNKNOWN, filterStatus = FilterStatus.QUARANTINE.name,
            notificationMode = NotificationMode.ALWAYS_NOTIFY.name, simSubscriptionId = -1, lastDecisionReason = null
        )
        db.conversationDao().upsert(conv)
        db.messageDao().insertIgnore(sampleMessage(id = "q1", dedupKey = "dk_q1", filterStatus = FilterStatus.QUARANTINE))
        db.messageDao().insertIgnore(sampleMessage(id = "t1", dedupKey = "dk_t1", filterStatus = FilterStatus.TRASH, deletedAt = 1000L))

        assertThat(db.messageDao().countByFilterStatus(FilterStatus.QUARANTINE.name)).isEqualTo(1)
        assertThat(db.messageDao().countByFilterStatus(FilterStatus.TRASH.name)).isEqualTo(1)

        db.messageDao().restoreFromQuarantine("q1", BuiltInCategories.PERSONAL, "User restored")
        assertThat(db.messageDao().getById("q1")?.filterStatus).isEqualTo(FilterStatus.NORMAL.name)
        assertThat(db.messageDao().countByFilterStatus(FilterStatus.TRASH.name)).isEqualTo(1)

        db.messageDao().setFilterStatus("t1", FilterStatus.NORMAL.name, null)
        assertThat(db.messageDao().getById("t1")?.filterStatus).isEqualTo(FilterStatus.NORMAL.name)
    }

    @Test
    fun searchMatchesBodyAndSenderAndFiltersByFlags() = runTest {
        db.messageDao().insertIgnore(sampleMessage(id = "s1", dedupKey = "dk_s1", body = "Your bank balance is ready", isStarred = true))
        db.messageDao().insertIgnore(sampleMessage(id = "s2", dedupKey = "dk_s2", body = "See you at dinner", isStarred = false))

        val byQuery = db.messageDao().search("balance", null, null, false, false, false, null, null)
        assertThat(byQuery.map { it.id }).containsExactly("s1")

        val byStar = db.messageDao().search("", null, null, false, true, false, null, null)
        assertThat(byStar.map { it.id }).containsExactly("s1")
    }

    @Test
    fun trashPurgeOnlyDeletesExpiredItems() = runTest {
        db.messageDao().insertIgnore(sampleMessage(id = "old", dedupKey = "dk_old", filterStatus = FilterStatus.TRASH, deletedAt = 1000L))
        db.messageDao().insertIgnore(sampleMessage(id = "new", dedupKey = "dk_new", filterStatus = FilterStatus.TRASH, deletedAt = 10_000L))

        val purged = db.messageDao().purgeOldTrash(cutoffMillis = 5000L)
        assertThat(purged).isEqualTo(1)
        assertThat(db.messageDao().observeByFilterStatus(FilterStatus.TRASH.name).first().map { it.id }).containsExactly("new")
    }

    private fun sampleMessage(
        id: String,
        dedupKey: String,
        body: String = "Test body",
        filterStatus: FilterStatus = FilterStatus.NORMAL,
        isStarred: Boolean = false,
        deletedAt: Long? = null
    ) = MessageEntity(
        id = id,
        providerId = null,
        dedupKey = dedupKey,
        conversationId = "c1",
        threadId = 1L,
        senderAddress = "+15550001111",
        recipientAddress = "me",
        body = body,
        timestamp = 1000L,
        source = MessageSource.SMS.name,
        direction = MessageDirection.INCOMING.name,
        isRead = false,
        isStarred = isStarred,
        isPinned = false,
        isArchived = false,
        categoryId = BuiltInCategories.PERSONAL,
        filterStatus = filterStatus.name,
        simSubscriptionId = -1,
        deliveryStatus = DeliveryStatus.NONE.name,
        decisionSource = DecisionSource.DEFAULT_POLICY.name,
        decisionReason = "",
        decisionConfidence = 1f,
        detectedLanguage = DetectedLanguage.ENGLISH.name,
        isSuspicious = false,
        deletedAtMillis = deletedAt,
        reminderTimeMillis = null
    )
}
