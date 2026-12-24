package app.amessage.android.data.sms

import android.annotation.SuppressLint
import android.content.Context
import android.database.Cursor
import android.provider.Telephony
import android.telephony.SubscriptionManager
import app.amessage.android.core.permissions.PermissionHelper
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.domain.models.DeliveryStatus
import app.amessage.android.domain.models.MessageDirection
import app.amessage.android.domain.models.MessageSource
import app.amessage.android.domain.models.SimInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceRawMessage(
    val providerId: String,
    val threadId: Long?,
    val address: String,
    val body: String,
    val timestamp: Long,
    val direction: MessageDirection,
    val isRead: Boolean,
    val source: MessageSource,
    val simSubscriptionId: Int,
    val deliveryStatus: DeliveryStatus
)

@Singleton
class SimSubscriptionHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimInfo> {
        if (!PermissionHelper.hasPhoneStatePermission(context)) return emptyList()
        return try {
            val subManager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
            val list = subManager.activeSubscriptionInfoList.orEmpty()
            list.map { info ->
                SimInfo(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    displayName = info.displayName?.toString().orEmpty().ifBlank { "SIM ${info.simSlotIndex + 1}" },
                    carrierName = info.carrierName?.toString().orEmpty()
                )
            }
        } catch (e: SecurityException) {
            RedactingLogger.w("SIM", "Subscription info permission denied", e)
            emptyList()
        } catch (e: Exception) {
            RedactingLogger.w("SIM", "Could not query SIM subscriptions", e)
            emptyList()
        }
    }
}

@Singleton
class DeviceSmsContentResolverDataSource @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun readSmsMessages(limit: Int = 500): List<DeviceRawMessage> {
        if (!PermissionHelper.hasSmsReadPermission(context)) return emptyList()
        val results = mutableListOf<DeviceRawMessage>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID
        )
        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )
            cursor?.let { c ->
                val idCol = c.getColumnIndex(Telephony.Sms._ID)
                val threadCol = c.getColumnIndex(Telephony.Sms.THREAD_ID)
                val addrCol = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyCol = c.getColumnIndex(Telephony.Sms.BODY)
                val dateCol = c.getColumnIndex(Telephony.Sms.DATE)
                val typeCol = c.getColumnIndex(Telephony.Sms.TYPE)
                val readCol = c.getColumnIndex(Telephony.Sms.READ)
                val statusCol = c.getColumnIndex(Telephony.Sms.STATUS)
                val subCol = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                while (c.moveToNext() && results.size < limit) {
                    val providerId = if (idCol >= 0) c.getString(idCol) else continue
                    val address = if (addrCol >= 0) c.getString(addrCol).orEmpty() else ""
                    if (address.isBlank()) continue
                    val body = if (bodyCol >= 0) c.getString(bodyCol).orEmpty() else ""
                    val date = if (dateCol >= 0) c.getLong(dateCol) else System.currentTimeMillis()
                    val type = if (typeCol >= 0) c.getInt(typeCol) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val isRead = if (readCol >= 0) c.getInt(readCol) == 1 else true
                    val statusInt = if (statusCol >= 0) c.getInt(statusCol) else Telephony.Sms.STATUS_NONE
                    val subId = if (subCol >= 0) c.getInt(subCol) else -1
                    val threadId = if (threadCol >= 0 && !c.isNull(threadCol)) c.getLong(threadCol) else null

                    val direction = if (type == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                        MessageDirection.INCOMING
                    } else {
                        MessageDirection.OUTGOING
                    }
                    val delivery = when {
                        type == Telephony.Sms.MESSAGE_TYPE_FAILED -> DeliveryStatus.FAILED
                        statusInt == Telephony.Sms.STATUS_COMPLETE -> DeliveryStatus.DELIVERED
                        direction == MessageDirection.OUTGOING && type == Telephony.Sms.MESSAGE_TYPE_SENT -> DeliveryStatus.SENT
                        direction == MessageDirection.OUTGOING -> DeliveryStatus.PENDING
                        else -> DeliveryStatus.NONE
                    }

                    results.add(
                        DeviceRawMessage(
                            providerId = providerId,
                            threadId = threadId,
                            address = address,
                            body = body,
                            timestamp = date,
                            direction = direction,
                            isRead = isRead,
                            source = MessageSource.SMS,
                            simSubscriptionId = subId,
                            deliveryStatus = delivery
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            RedactingLogger.w("SmsSync", "READ_SMS permission denied", e)
        } catch (e: Exception) {
            RedactingLogger.e("SmsSync", "Failed reading SMS provider", e)
        } finally {
            cursor?.close()
        }
        return results
    }

    /**
     * Reads basic MMS metadata and text parts when supported by the device provider.
     * Complex carrier-specific MMS payloads degrade gracefully.
     */
    fun readMmsMessages(limit: Int = 100): List<DeviceRawMessage> {
        if (!PermissionHelper.hasSmsReadPermission(context)) return emptyList()
        val results = mutableListOf<DeviceRawMessage>()
        val projection = arrayOf(
            Telephony.Mms._ID,
            Telephony.Mms.THREAD_ID,
            Telephony.Mms.DATE,
            Telephony.Mms.MESSAGE_BOX,
            Telephony.Mms.READ,
            Telephony.Mms.SUBSCRIPTION_ID
        )
        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Mms.DATE} DESC"
            )
            cursor?.let { c ->
                val idCol = c.getColumnIndex(Telephony.Mms._ID)
                val threadCol = c.getColumnIndex(Telephony.Mms.THREAD_ID)
                val dateCol = c.getColumnIndex(Telephony.Mms.DATE)
                val boxCol = c.getColumnIndex(Telephony.Mms.MESSAGE_BOX)
                val readCol = c.getColumnIndex(Telephony.Mms.READ)
                val subCol = c.getColumnIndex(Telephony.Mms.SUBSCRIPTION_ID)

                while (c.moveToNext() && results.size < limit) {
                    val mmsId = if (idCol >= 0) c.getString(idCol) else continue
                    val threadId = if (threadCol >= 0 && !c.isNull(threadCol)) c.getLong(threadCol) else null
                    // Telephony.Mms.DATE is in seconds
                    val dateSec = if (dateCol >= 0) c.getLong(dateCol) else 0L
                    val timestamp = if (dateSec in 1..10_000_000_000L) dateSec * 1000L else System.currentTimeMillis()
                    val msgBox = if (boxCol >= 0) c.getInt(boxCol) else Telephony.Mms.MESSAGE_BOX_INBOX
                    val isRead = if (readCol >= 0) c.getInt(readCol) == 1 else true
                    val subId = if (subCol >= 0) c.getInt(subCol) else -1

                    val address = queryMmsAddress(mmsId) ?: continue
                    val body = queryMmsTextBody(mmsId).ifBlank { "[MMS Attachment]" }

                    results.add(
                        DeviceRawMessage(
                            providerId = "mms_$mmsId",
                            threadId = threadId,
                            address = address,
                            body = body,
                            timestamp = timestamp,
                            direction = if (msgBox == Telephony.Mms.MESSAGE_BOX_INBOX) MessageDirection.INCOMING else MessageDirection.OUTGOING,
                            isRead = isRead,
                            source = MessageSource.MMS,
                            simSubscriptionId = subId,
                            deliveryStatus = if (msgBox == Telephony.Mms.MESSAGE_BOX_INBOX) DeliveryStatus.NONE else DeliveryStatus.SENT
                        )
                    )
                }
            }
        } catch (e: Exception) {
            RedactingLogger.w("MmsSync", "MMS provider read unavailable on this device", e)
        } finally {
            cursor?.close()
        }
        return results
    }

    private fun queryMmsAddress(mmsId: String): String? {
        return try {
            val uri = Telephony.Mms.CONTENT_URI.buildUpon().appendPath(mmsId).appendPath("addr").build()
            context.contentResolver.query(uri, arrayOf("address", "type"), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val addr = c.getString(0).orEmpty()
                    if (addr.isNotBlank() && addr != "insert-address-token") {
                        return addr
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryMmsTextBody(mmsId: String): String {
        return try {
            val uri = android.net.Uri.parse("content://mms/part")
            context.contentResolver.query(uri, arrayOf("ct", "text"), "mid=?", arrayOf(mmsId), null)?.use { c ->
                val sb = StringBuilder()
                while (c.moveToNext()) {
                    val ct = c.getString(0).orEmpty()
                    if (ct == "text/plain") {
                        sb.append(c.getString(1).orEmpty())
                    }
                }
                sb.toString().trim()
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}
