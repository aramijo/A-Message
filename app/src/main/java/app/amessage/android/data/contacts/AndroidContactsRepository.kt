package app.amessage.android.data.contacts

import android.content.Context
import android.provider.ContactsContract
import app.amessage.android.core.common.PhoneUtils
import app.amessage.android.core.database.ContactReferenceEntity
import app.amessage.android.core.database.FilterAndSenderDao
import app.amessage.android.core.database.NotificationAndContactDao
import app.amessage.android.core.permissions.PermissionHelper
import app.amessage.android.core.security.RedactingLogger
import app.amessage.android.domain.models.ContactItem
import app.amessage.android.domain.models.NotificationMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidContactsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationAndContactDao: NotificationAndContactDao,
    private val filterAndSenderDao: FilterAndSenderDao
) {
    /**
     * Reads real device contacts keyed strictly by Android CONTACT_ID (never merges
     * separate contacts solely because display names match).
     */
    suspend fun loadContacts(): List<ContactItem> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasContactsPermission(context)) return@withContext emptyList()

        val trustedSet = filterAndSenderDao.getAllTrustedSenders().map { it.normalizedAddress }.toSet()
        val blockedSet = filterAndSenderDao.getAllBlockedSenders().map { it.normalizedAddress }.toSet()
        val refsByNorm = mutableMapOf<String, ContactReferenceEntity>()

        val contactsMap = linkedMapOf<String, MutableContactBuilder>()
        try {
            // Query phone numbers
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.STARRED
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1).orEmpty().ifBlank { "Unnamed" }
                    val number = cursor.getString(2).orEmpty().trim()
                    val starred = cursor.getInt(3) == 1
                    val builder = contactsMap.getOrPut(id) { MutableContactBuilder(id, name, starred) }
                    if (number.isNotBlank() && number !in builder.phones) {
                        builder.phones.add(number)
                    }
                    if (starred) builder.isFavorite = true
                }
            }

            // Query email addresses
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Email.ADDRESS,
                    ContactsContract.CommonDataKinds.Email.STARRED
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1).orEmpty().ifBlank { "Unnamed" }
                    val email = cursor.getString(2).orEmpty().trim()
                    val starred = cursor.getInt(3) == 1
                    val builder = contactsMap.getOrPut(id) { MutableContactBuilder(id, name, starred) }
                    if (email.isNotBlank() && email !in builder.emails) {
                        builder.emails.add(email)
                    }
                    if (starred) builder.isFavorite = true
                }
            }
        } catch (e: SecurityException) {
            RedactingLogger.w("Contacts", "READ_CONTACTS permission denied", e)
        } catch (e: Exception) {
            RedactingLogger.e("Contacts", "Failed querying Android contacts", e)
        }

        // Load saved notification/category overrides
        contactsMap.values.forEach { b ->
            b.phones.firstOrNull()?.let { p ->
                val norm = PhoneUtils.normalizeAddress(p)
                notificationAndContactDao.getContactRef(norm)?.let { ref ->
                    refsByNorm[norm] = ref
                }
            }
        }

        contactsMap.values.map { b ->
            val primaryNorm = b.phones.firstOrNull()?.let { PhoneUtils.normalizeAddress(it) }
            val ref = primaryNorm?.let { refsByNorm[it] }
            val isTrusted = b.phones.any { p ->
                val n = PhoneUtils.normalizeAddress(p)
                trustedSet.any { PhoneUtils.addressesMatch(it, n) }
            }
            val isBlocked = b.phones.any { p ->
                val n = PhoneUtils.normalizeAddress(p)
                blockedSet.any { PhoneUtils.addressesMatch(it, n) }
            }
            ContactItem(
                id = b.id,
                displayName = b.displayName,
                phoneNumbers = b.phones,
                emailAddresses = b.emails,
                isFavorite = b.isFavorite || (ref?.isFavorite == true),
                isTrusted = isTrusted,
                isBlocked = isBlocked,
                notificationMode = ref?.notificationMode?.let {
                    runCatching { NotificationMode.valueOf(it) }.getOrDefault(NotificationMode.ALWAYS_NOTIFY)
                } ?: NotificationMode.ALWAYS_NOTIFY,
                categoryId = ref?.categoryId
            )
        }.sortedWith(compareByDescending<ContactItem> { it.isFavorite }.thenBy { it.displayName.lowercase() })
    }

    suspend fun resolveDisplayName(address: String): String? = withContext(Dispatchers.IO) {
        val norm = PhoneUtils.normalizeAddress(address)
        if (norm.isEmpty()) return@withContext null
        notificationAndContactDao.getContactRef(norm)?.displayName?.takeIf { it.isNotBlank() }?.let {
            return@withContext it
        }
        if (!PermissionHelper.hasContactsPermission(context)) return@withContext null
        return@withContext try {
            val lookupUri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                .appendPath(address)
                .build()
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveContactPreferences(
        contact: ContactItem,
        notificationMode: NotificationMode,
        categoryId: String?
    ) = withContext(Dispatchers.IO) {
        val primary = contact.phoneNumbers.firstOrNull() ?: return@withContext
        val norm = PhoneUtils.normalizeAddress(primary)
        notificationAndContactDao.upsertContactRef(
            ContactReferenceEntity(
                id = "contact_${contact.id}_$norm",
                androidContactId = contact.id,
                displayName = contact.displayName,
                address = primary,
                normalizedAddress = norm,
                emailAddress = contact.emailAddresses.firstOrNull(),
                isFavorite = contact.isFavorite,
                notificationMode = notificationMode.name,
                categoryId = categoryId
            )
        )
    }

    private class MutableContactBuilder(
        val id: String,
        val displayName: String,
        var isFavorite: Boolean,
        val phones: MutableList<String> = mutableListOf(),
        val emails: MutableList<String> = mutableListOf()
    )
}
