package app.amessage.android.di

import android.content.Context
import app.amessage.android.core.database.AMessageDatabase
import app.amessage.android.core.database.ConversationDao
import app.amessage.android.core.database.EmailAndDraftDao
import app.amessage.android.core.database.FilterAndSenderDao
import app.amessage.android.core.database.FolderAndTagDao
import app.amessage.android.core.database.MessageDao
import app.amessage.android.core.database.NotificationAndContactDao
import app.amessage.android.data.filters.RuleEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AMessageDatabase =
        AMessageDatabase.buildEncrypted(context)

    @Provides fun provideConversationDao(db: AMessageDatabase): ConversationDao = db.conversationDao()
    @Provides fun provideMessageDao(db: AMessageDatabase): MessageDao = db.messageDao()
    @Provides fun provideFolderAndTagDao(db: AMessageDatabase): FolderAndTagDao = db.folderAndTagDao()
    @Provides fun provideFilterAndSenderDao(db: AMessageDatabase): FilterAndSenderDao = db.filterAndSenderDao()
    @Provides fun provideNotificationAndContactDao(db: AMessageDatabase): NotificationAndContactDao = db.notificationAndContactDao()
    @Provides fun provideEmailAndDraftDao(db: AMessageDatabase): EmailAndDraftDao = db.emailAndDraftDao()

    @Provides
    @Singleton
    fun provideRuleEngine(): RuleEngine = RuleEngine()

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
}
