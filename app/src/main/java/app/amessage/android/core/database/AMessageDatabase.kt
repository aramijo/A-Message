package app.amessage.android.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.amessage.android.core.security.DatabaseKeyProvider
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.NotificationMode
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        BlockedPatternEntity::class,
        ContactReferenceEntity::class,
        CategoryEntity::class,
        FolderEntity::class,
        TagEntity::class,
        MessageTagCrossRef::class,
        FilterRuleEntity::class,
        TrustedSenderEntity::class,
        BlockedSenderEntity::class,
        NotificationProfileEntity::class,
        EmailAccountEntity::class,
        EmailMessageEntity::class,
        AttachmentMetadataEntity::class,
        ClassificationFeedbackEntity::class,
        DraftEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AMessageDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun folderAndTagDao(): FolderAndTagDao
    abstract fun filterAndSenderDao(): FilterAndSenderDao
    abstract fun notificationAndContactDao(): NotificationAndContactDao
    abstract fun emailAndDraftDao(): EmailAndDraftDao

    companion object {
        const val DB_NAME = "amessage_local.db"

        /**
         * Lossless forward migration from v1 to v2 preserving every existing SMS,
         * conversation, trusted/blocked sender, and user preference row.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN attentionScore REAL NOT NULL DEFAULT 75.0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN openCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN replyCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN lastOpenedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN isWhitelisted INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE messages ADD COLUMN localReaction TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN scheduledForMillis INTEGER")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS blocked_patterns (
                        id TEXT NOT NULL PRIMARY KEY,
                        pattern TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        isUserAdded INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_blocked_patterns_kind_pattern ON blocked_patterns (kind, pattern)")
                seedDefaultBlockedPatterns(db)
            }
        }

        fun buildEncrypted(context: Context): AMessageDatabase {
            val appContext = context.applicationContext
            val keyResult = try {
                System.loadLibrary("sqlcipher")
                DatabaseKeyProvider.loadOrCreatePassphrase(appContext)
            } catch (e: Throwable) {
                RedactingLogger.e("Database", "SQLCipher native init failed", e)
                DatabaseKeyProvider.KeyResult(null, keyWasReset = false)
            }

            val builder = Room.databaseBuilder(
                appContext,
                AMessageDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        seedDefaults(db)
                        seedDefaultBlockedPatterns(db)
                    }
                })

            if (keyResult.passphrase != null) {
                builder.openHelperFactory(SupportOpenHelperFactory(keyResult.passphrase))
                RedactingLogger.d("Database", "Using SQLCipher encrypted database")
            } else {
                RedactingLogger.w("Database", "SQLCipher passphrase unavailable")
            }

            return builder.build()
        }

        fun seedDefaults(db: SupportSQLiteDatabase) {
            BuiltInCategories.allSeeds.forEachIndexed { index, seed ->
                db.execSQL(
                    "INSERT OR IGNORE INTO categories (id, name, colorHex, iconKey, isBuiltIn) VALUES (?, ?, ?, ?, 1)",
                    arrayOf<Any>(seed.id, seed.label, seed.colorHex, seed.iconKey)
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO folders (id, name, colorHex, iconKey, isBuiltIn, sortOrder) VALUES (?, ?, ?, ?, 1, ?)",
                    arrayOf<Any>(seed.id, seed.label, seed.colorHex, seed.iconKey, index)
                )
            }

            val defaultProfiles: List<Array<Any>> = listOf(
                arrayOf<Any>("personal", "Personal", "Balanced notifications", 0, 1, 0, NotificationMode.ALWAYS_NOTIFY.name, 1),
                arrayOf<Any>("sleep", "Whitelist Only", "Only whitelisted senders notify", 1, 1, 0, NotificationMode.NEVER_NOTIFY.name, 1)
            )
            defaultProfiles.forEach { row ->
                db.execSQL(
                    "INSERT OR IGNORE INTO notification_profiles (id, name, description, allowTrustedOnly, allowOtpThrough, allowPromotions, defaultMode, isBuiltIn) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    row
                )
            }
        }

        fun seedDefaultBlockedPatterns(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            val defaultKeywords = listOf(
                "لغو11", "لغو۱۱", "لغو 11", "لغو۱۱", "تخفیف", "جشنواره", "فروش ویژه",
                "قرعه کشی", "حراج", "کد تخفیف", "پیشنهاد ویژه", "رایگان", "هدیه ویژه",
                "indirim", "kampanya", "çekiliş", "bedava", "fırsat",
                "خصم", "عروض", "مسابقة", "مجانا", "إلغاء الاشتراك",
                "unsubscribe", "reply stop", "claim your prize", "lottery", "special offer", "limited time offer"
            )
            val defaultPrefixes = listOf(
                "1000", "2000", "3000", "5000", "9000", "981000", "982000", "983000", "985000"
            )
            defaultKeywords.forEachIndexed { idx, kw ->
                db.execSQL(
                    "INSERT OR IGNORE INTO blocked_patterns (id, pattern, kind, enabled, isUserAdded, createdAt) VALUES (?, ?, 'KEYWORD', 1, 0, ?)",
                    arrayOf<Any>("seed_kw_$idx", kw, now + idx)
                )
            }
            defaultPrefixes.forEachIndexed { idx, pfx ->
                db.execSQL(
                    "INSERT OR IGNORE INTO blocked_patterns (id, pattern, kind, enabled, isUserAdded, createdAt) VALUES (?, ?, 'PREFIX', 1, 0, ?)",
                    arrayOf<Any>("seed_pfx_$idx", pfx, now + 100 + idx)
                )
            }
        }
    }
}
