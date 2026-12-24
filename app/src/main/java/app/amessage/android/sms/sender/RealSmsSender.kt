package app.amessage.android.sms.sender

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import app.amessage.android.core.permissions.PermissionHelper
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.sms.receiver.SmsDeliveredReceiver
import app.amessage.android.sms.receiver.SmsSentReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

sealed class SmsSendResult {
    data object Submitted : SmsSendResult()
    data class Error(val reason: String) : SmsSendResult()
}

@Singleton
class RealSmsSender @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Submits a real SMS via Android SmsManager with optional SIM subscription selection
     * and real SENT / DELIVERED PendingIntent broadcasts.
     * Does NOT claim carrier delivery before the system broadcast arrives.
     */
    fun sendSms(
        localMessageId: String,
        recipientAddress: String,
        body: String,
        subscriptionId: Int = -1
    ): SmsSendResult {
        if (!PermissionHelper.hasSmsSendPermission(context)) {
            return SmsSendResult.Error("SMS send permission is not granted.")
        }
        val trimmedRecipient = recipientAddress.trim()
        if (trimmedRecipient.isEmpty()) {
            return SmsSendResult.Error("Recipient address is empty.")
        }
        if (body.isBlank()) {
            return SmsSendResult.Error("Message text is empty.")
        }

        val smsManager = resolveSmsManager(subscriptionId)
            ?: return SmsSendResult.Error("No SMS service is available on this device.")

        return try {
            val parts = smsManager.divideMessage(body)
            val sentIntent = PendingIntent.getBroadcast(
                context,
                (localMessageId + "_sent").hashCode(),
                Intent(context, SmsSentReceiver::class.java).apply {
                    putExtra(SmsSentReceiver.EXTRA_MESSAGE_ID, localMessageId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val deliveredIntent = PendingIntent.getBroadcast(
                context,
                (localMessageId + "_deliv").hashCode(),
                Intent(context, SmsDeliveredReceiver::class.java).apply {
                    putExtra(SmsDeliveredReceiver.EXTRA_MESSAGE_ID, localMessageId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (parts.size <= 1) {
                smsManager.sendTextMessage(
                    trimmedRecipient,
                    null,
                    body,
                    sentIntent,
                    deliveredIntent
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>(parts.size).apply {
                    repeat(parts.size) { add(sentIntent) }
                }
                val deliveredIntents = ArrayList<PendingIntent>(parts.size).apply {
                    repeat(parts.size) { add(deliveredIntent) }
                }
                smsManager.sendMultipartTextMessage(
                    trimmedRecipient,
                    null,
                    parts,
                    sentIntents,
                    deliveredIntents
                )
            }
            RedactingLogger.d("SmsSender", "Submitted SMS (${parts.size} part(s))")
            SmsSendResult.Submitted
        } catch (e: SecurityException) {
            RedactingLogger.w("SmsSender", "Permission denied sending SMS", e)
            SmsSendResult.Error("Permission denied by Android.")
        } catch (e: IllegalArgumentException) {
            RedactingLogger.w("SmsSender", "Invalid SMS argument", e)
            SmsSendResult.Error("Invalid recipient number or message.")
        } catch (e: Exception) {
            RedactingLogger.e("SmsSender", "Failed to submit SMS", e)
            SmsSendResult.Error("Carrier or radio error. Check SIM and signal.")
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(subscriptionId: Int): SmsManager? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java) ?: return null
                if (subscriptionId >= 0) base.createForSubscriptionId(subscriptionId) else base
            } else {
                if (subscriptionId >= 0) SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
                else SmsManager.getDefault()
            }
        } catch (e: Exception) {
            RedactingLogger.w("SmsSender", "Could not resolve SmsManager", e)
            null
        }
    }
}
