package app.amessage.android.sms.receiver

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.app.RemoteInput
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.domain.models.DeliveryStatus
import app.amessage.android.domain.models.MessageSource
import app.amessage.android.worker.TrashCleanupWorker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Default SMS role receiver for incoming SMS messages (android.provider.Telephony.SMS_DELIVER).
 * Combines multipart PDU segments into one logical message before idempotent ingestion.
 */
@AndroidEntryPoint
class SmsDeliverReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: MessageRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val sender = messages.firstOrNull()?.displayOriginatingAddress
            ?: messages.firstOrNull()?.originatingAddress
            ?: return
        val timestamp = messages.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
        val body = buildString {
            messages.forEach { sms ->
                append(sms.messageBody.orEmpty())
            }
        }
        val subId = intent.getIntExtra("subscription", -1)

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                repository.ingestIncomingMessage(
                    senderAddress = sender,
                    body = body,
                    timestamp = timestamp,
                    source = MessageSource.SMS,
                    simSubscriptionId = subId,
                    notifyUser = true
                )
            } catch (e: Exception) {
                RedactingLogger.e("SmsDeliver", "Failed to process incoming SMS", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Default SMS role receiver for incoming MMS WAP Push broadcasts.
 * Records receipt safely and attempts provider sync when available.
 */
@AndroidEntryPoint
class MmsWapPushReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: MessageRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Attempt reading MMS persisted by platform telephony provider
                repository.syncFromDeviceTelephony(limit = 10)
            } catch (e: Exception) {
                RedactingLogger.w("MmsPush", "MMS WAP push handling limited on this device", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Required service for Default SMS role (ACTION_RESPOND_VIA_MESSAGE).
 */
@AndroidEntryPoint
class HeadlessSmsSendService : Service() {
    @Inject lateinit var repository: MessageRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE") {
            val recipient = intent.data?.schemeSpecificPart?.substringBefore("?").orEmpty()
            val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (recipient.isNotBlank() && body.isNotBlank()) {
                serviceScope.launch {
                    try {
                        repository.sendOutgoingSms(recipient, body)
                    } finally {
                        stopSelf(startId)
                    }
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

@AndroidEntryPoint
class SmsSentReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: MessageRepository

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID) ?: return
        val status = when (resultCode) {
            Activity.RESULT_OK -> DeliveryStatus.SENT
            SmsManager.RESULT_ERROR_NO_SERVICE,
            SmsManager.RESULT_ERROR_RADIO_OFF,
            SmsManager.RESULT_ERROR_GENERIC_FAILURE,
            SmsManager.RESULT_ERROR_NULL_PDU -> DeliveryStatus.FAILED
            else -> DeliveryStatus.FAILED
        }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                repository.updateMessageDeliveryStatus(messageId, status)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_MESSAGE_ID = "extra_message_id"
    }
}

@AndroidEntryPoint
class SmsDeliveredReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: MessageRepository

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID) ?: return
        val status = if (resultCode == Activity.RESULT_OK) DeliveryStatus.DELIVERED else DeliveryStatus.FAILED
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                repository.updateMessageDeliveryStatus(messageId, status)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_MESSAGE_ID = "extra_message_id"
    }
}

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: MessageRepository

    override fun onReceive(context: Context, intent: Intent) {
        val convId = intent.getStringExtra(EXTRA_CONVERSATION_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_COPY_OTP -> {
                        val otp = intent.getStringExtra(EXTRA_OTP_CODE).orEmpty()
                        if (otp.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("OTP", otp))
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(app.amessage.android.R.string.otp_copied) + ": " + otp,
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                            repository.markConversationRead(convId)
                        }
                    }
                    ACTION_MARK_READ -> repository.markConversationRead(convId)
                    ACTION_REPLY -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(KEY_TEXT_REPLY)
                            ?.toString()
                            .orEmpty()
                        val recipient = intent.getStringExtra(EXTRA_RECIPIENT_ADDRESS).orEmpty()
                        if (replyText.isNotBlank() && recipient.isNotBlank()) {
                            repository.sendOutgoingSms(recipient, replyText)
                            repository.markConversationRead(convId)
                        }
                    }
                }
            } catch (e: Exception) {
                RedactingLogger.e("NotifAction", "Notification action failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_COPY_OTP = "app.amessage.android.ACTION_COPY_OTP"
        const val ACTION_MARK_READ = "app.amessage.android.ACTION_MARK_READ"
        const val ACTION_REPLY = "app.amessage.android.ACTION_REPLY"
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_RECIPIENT_ADDRESS = "extra_recipient_address"
        const val EXTRA_OTP_CODE = "extra_otp_code"
        const val KEY_TEXT_REPLY = "key_text_reply"
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val request = PeriodicWorkRequestBuilder<TrashCleanupWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                TrashCleanupWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
