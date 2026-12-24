package app.amessage.android.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import app.amessage.android.MainActivity
import app.amessage.android.R
import app.amessage.android.core.permissions.PermissionHelper
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.FilterDecision
import app.amessage.android.domain.models.FilterStatus
import app.amessage.android.domain.models.NotificationMode
import app.amessage.android.domain.models.NotificationProfile
import app.amessage.android.sms.receiver.NotificationActionReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class NotificationEvaluationResult(
    val shouldNotify: Boolean,
    val silent: Boolean,
    val channelId: String,
    val reason: String
)

/**
 * Pure, testable notification policy engine combining:
 * 1. Explicit per-conversation/contact mode
 * 2. Quarantine/Trash suppression (always stored, never alerts)
 * 3. Active Notification Profile (Personal/Work/Sleep/Focus/Custom)
 * 4. Filter decision mode
 */
object NotificationPolicyEngine {
    const val CHANNEL_MESSAGES = "amessage_messages"
    const val CHANNEL_IMPORTANT = "amessage_important"
    const val CHANNEL_SILENT = "amessage_silent"
    const val CHANNEL_REMINDERS = "amessage_reminders"

    fun evaluate(
        decision: FilterDecision,
        isTrustedSender: Boolean,
        conversationOverride: NotificationMode?,
        activeProfile: NotificationProfile?,
        whitelistOnly: Boolean = true,
        allowOtpThrough: Boolean = true
    ): NotificationEvaluationResult {
        // Blocked / Shitty ones / Promotions / Trash NEVER notify
        if (decision.filterStatus == FilterStatus.QUARANTINE ||
            decision.filterStatus == FilterStatus.PROMOTIONS ||
            decision.filterStatus == FilterStatus.TRASH
        ) {
            return NotificationEvaluationResult(
                shouldNotify = false,
                silent = true,
                channelId = CHANNEL_SILENT,
                reason = "Blocked into Shitty ones silently with zero notification"
            )
        }

        if (conversationOverride == NotificationMode.NEVER_NOTIFY) {
            return NotificationEvaluationResult(
                shouldNotify = false,
                silent = true,
                channelId = CHANNEL_SILENT,
                reason = "Muted by conversation notification preference"
            )
        }

        val isOtp = decision.categoryId == BuiltInCategories.OTP

        // Whitelist-only mode: ONLY explicitly whitelisted senders (or OTP if enabled) alert!
        if (whitelistOnly) {
            if (isTrustedSender) {
                return NotificationEvaluationResult(
                    shouldNotify = true,
                    silent = false,
                    channelId = CHANNEL_IMPORTANT,
                    reason = "Sender is on your whitelist"
                )
            }
            if (isOtp && allowOtpThrough) {
                return NotificationEvaluationResult(
                    shouldNotify = true,
                    silent = false,
                    channelId = CHANNEL_IMPORTANT,
                    reason = "OTP verification code allowed"
                )
            }
            return NotificationEvaluationResult(
                shouldNotify = false,
                silent = true,
                channelId = CHANNEL_SILENT,
                reason = "Silent (Whitelist Only mode is active)"
            )
        }

        if (conversationOverride == NotificationMode.SILENT) {
            return NotificationEvaluationResult(
                shouldNotify = true,
                silent = true,
                channelId = CHANNEL_SILENT,
                reason = "Delivered silently by conversation preference"
            )
        }

        if (activeProfile != null) {
            if (isOtp && activeProfile.allowOtpThrough) {
                return NotificationEvaluationResult(
                    shouldNotify = true,
                    silent = false,
                    channelId = CHANNEL_IMPORTANT,
                    reason = "OTP allowed through by profile ${activeProfile.name}"
                )
            }
            if (isTrustedSender) {
                return NotificationEvaluationResult(
                    shouldNotify = true,
                    silent = false,
                    channelId = CHANNEL_IMPORTANT,
                    reason = "Trusted sender allowed by profile ${activeProfile.name}"
                )
            }
            if (activeProfile.allowTrustedOnly || activeProfile.defaultMode == NotificationMode.NEVER_NOTIFY) {
                return NotificationEvaluationResult(
                    shouldNotify = false,
                    silent = true,
                    channelId = CHANNEL_SILENT,
                    reason = "Profile ${activeProfile.name} only alerts for whitelisted senders"
                )
            }
            if (activeProfile.defaultMode == NotificationMode.SILENT && !isOtp) {
                return NotificationEvaluationResult(
                    shouldNotify = true,
                    silent = true,
                    channelId = CHANNEL_SILENT,
                    reason = "Profile ${activeProfile.name} delivers quietly"
                )
            }
        }

        return when (decision.notificationMode) {
            NotificationMode.NEVER_NOTIFY -> NotificationEvaluationResult(
                shouldNotify = false,
                silent = true,
                channelId = CHANNEL_SILENT,
                reason = "Suppressed by filter decision"
            )
            NotificationMode.SILENT -> NotificationEvaluationResult(
                shouldNotify = true,
                silent = true,
                channelId = CHANNEL_SILENT,
                reason = "Delivered silently by filter decision"
            )
            NotificationMode.ALWAYS_NOTIFY -> NotificationEvaluationResult(
                shouldNotify = true,
                silent = false,
                channelId = if (decision.filterStatus == FilterStatus.IMPORTANT) CHANNEL_IMPORTANT else CHANNEL_MESSAGES,
                reason = "Delivered normally"
            )
        }
    }
}

@Singleton
class AMessageNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                NotificationPolicyEngine.CHANNEL_MESSAGES,
                context.getString(R.string.notif_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_messages_desc)
            },
            NotificationChannel(
                NotificationPolicyEngine.CHANNEL_IMPORTANT,
                context.getString(R.string.notif_channel_important),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_important_desc)
            },
            NotificationChannel(
                NotificationPolicyEngine.CHANNEL_SILENT,
                context.getString(R.string.notif_channel_silent),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
                description = context.getString(R.string.notif_channel_silent_desc)
            },
            NotificationChannel(
                NotificationPolicyEngine.CHANNEL_REMINDERS,
                context.getString(R.string.notif_channel_reminders),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_reminders_desc)
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    fun showIncomingMessageNotification(
        conversationId: String,
        senderName: String,
        peerAddress: String,
        messageBody: String,
        policy: NotificationEvaluationResult,
        hidePreview: Boolean
    ) {
        if (!policy.shouldNotify) return
        if (!PermissionHelper.hasNotificationPermission(context)) {
            RedactingLogger.d("Notifications", "POST_NOTIFICATIONS not granted; skipping alert")
            return
        }
        ensureChannels()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_CONVERSATION_ID, conversationId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_READ
            putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            (conversationId + "_read").hashCode(),
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_TEXT_REPLY)
            .setLabel(context.getString(R.string.action_reply))
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_REPLY
            putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
            putExtra(NotificationActionReceiver.EXTRA_RECIPIENT_ADDRESS, peerAddress)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            (conversationId + "_reply").hashCode(),
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val displayBody = if (hidePreview) {
            context.getString(R.string.notif_hidden_preview)
        } else {
            messageBody
        }

        val otpCode = if (!hidePreview) {
            app.amessage.android.core.common.TextUtilities.extractOtpCode(messageBody)
        } else {
            // Even when previews are hidden for privacy, extract OTP code only if we offer quick copy without exposing the body
            app.amessage.android.core.common.TextUtilities.extractOtpCode(messageBody)
        }

        val builder = NotificationCompat.Builder(context, policy.channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(0xFF7A1833.toInt())
            .setContentTitle(if (hidePreview) context.getString(R.string.app_name) else senderName)
            .setContentText(displayBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (policy.silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setSilent(policy.silent)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setVisibility(if (hidePreview) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)

        if (otpCode != null) {
            val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_COPY_OTP
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(NotificationActionReceiver.EXTRA_OTP_CODE, otpCode)
            }
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                (conversationId + "_otp_$otpCode").hashCode(),
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                0,
                "${context.getString(R.string.action_copy_otp)}: $otpCode",
                copyPendingIntent
            )
        }

        builder
            .addAction(
                0,
                context.getString(R.string.action_mark_read),
                markReadPendingIntent
            )
            .addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.action_reply),
                    replyPendingIntent
                ).addRemoteInput(remoteInput).build()
            )

        val notification = builder.build()

        runCatching {
            NotificationManagerCompat.from(context).notify(conversationId.hashCode(), notification)
        }.onFailure {
            RedactingLogger.w("Notifications", "Unable to post notification", it)
        }
    }

    fun showReminderNotification(
        messageId: String,
        senderName: String,
        preview: String,
        hidePreview: Boolean
    ) {
        if (!PermissionHelper.hasNotificationPermission(context)) return
        ensureChannels()
        val text = if (hidePreview) context.getString(R.string.notif_hidden_preview) else preview
        val notification = NotificationCompat.Builder(context, NotificationPolicyEngine.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(0xFF8F1D3D.toInt())
            .setContentTitle(context.getString(R.string.reminder_title_prefix, senderName))
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(messageId.hashCode(), notification)
        }
    }

    fun cancelConversationNotification(conversationId: String) {
        NotificationManagerCompat.from(context).cancel(conversationId.hashCode())
    }
}
