package app.amessage.android.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.amessage.android.core.notifications.AMessageNotificationManager
import app.amessage.android.core.preferences.UserPreferencesRepository
import app.amessage.android.data.repositories.MessageRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class TrashCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: MessageRepository,
    private val preferencesRepository: UserPreferencesRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val prefs = preferencesRepository.preferences.first()
            repository.purgeExpiredTrash(prefs.trashRetentionDays)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "amessage_trash_cleanup"
    }
}

@HiltWorker
class SmsSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: MessageRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            repository.syncFromDeviceTelephony()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "amessage_sms_sync"
    }
}

@HiltWorker
class ReminderNotificationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val notificationManager: AMessageNotificationManager,
    private val preferencesRepository: UserPreferencesRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val messageId = inputData.getString(KEY_MESSAGE_ID) ?: return Result.success()
        val sender = inputData.getString(KEY_SENDER_NAME).orEmpty()
        val preview = inputData.getString(KEY_PREVIEW).orEmpty()
        val prefs = preferencesRepository.preferences.first()
        notificationManager.showReminderNotification(messageId, sender, preview, prefs.hideNotificationPreviews)
        return Result.success()
    }

    companion object {
        const val KEY_MESSAGE_ID = "message_id"
        const val KEY_SENDER_NAME = "sender_name"
        const val KEY_PREVIEW = "preview"
    }
}

@HiltWorker
class ScheduledSmsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: MessageRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val recipient = inputData.getString(KEY_RECIPIENT) ?: return Result.failure()
        val body = inputData.getString(KEY_BODY) ?: return Result.failure()
        val simId = inputData.getInt(KEY_SIM_ID, -1)
        return try {
            repository.sendOutgoingSms(recipient, body, simId)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_RECIPIENT = "recipient"
        const val KEY_BODY = "body"
        const val KEY_SIM_ID = "sim_id"
    }
}
