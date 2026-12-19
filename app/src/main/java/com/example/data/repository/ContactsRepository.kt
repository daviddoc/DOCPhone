package com.example.data.repository

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.AccountConfigEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.ContactCategoryEntity
import com.example.data.local.ContactOverrideEntity
import com.example.data.local.InkPhoneDao
import com.example.data.model.AccountProfile
import com.example.data.model.CategoryInfo
import com.example.data.model.ContactAccountLink
import com.example.data.model.ContactDraft
import com.example.data.model.ContactItem
import com.example.data.model.EmailEntry
import com.example.data.model.PhoneEntry
import com.example.data.model.RingtoneSource
import com.example.data.util.T9Matcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SaveContactResult(
    val success: Boolean,
    val updatedContactId: Long? = null,
    val updatedLookupKey: String? = null,
    val message: String? = null
)

class ContactsRepository(
    private val context: Context,
    private val dao: InkPhoneDao
) {
    fun hasReadContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasWriteContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun ensureDefaultSeeds() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            val existingCategories = dao.getAllCategories()
            if (existingCategories.isEmpty()) {
                listOf("Familia", "Médicos", "Trabajo", "Servicios").forEach { name ->
                    dao.upsertCategory(CategoryEntity(name = name))
                }
            } else {
                // Clean up any duplicate categories created by previous concurrent launches
                val seenNames = mutableSetOf<String>()
                existingCategories.sortedBy { it.id }.forEach { cat ->
                    val norm = cat.name.trim().lowercase()
                    if (!seenNames.add(norm)) {
                        dao.deleteContactLinksForCategory(cat.id)
                        dao.deleteCategory(cat.id)
                    }
                }
            }
            if (dao.getAllAccountConfigs().isEmpty()) {
                dao.upsertAccountConfig(
                    AccountConfigEntity(
                        accountKey = ContactDraft.LOCAL_ACCOUNT_KEY,
                        rawType = "",
                        rawName = "",
                        displayAlias = "Dispositivo",
                        isCustomLocal = true
                    )
                )
            }
        }
    }

    suspend fun loadContactsAndAccounts(): Pair<List<ContactItem>, List<AccountProfile>> =
        withContext(Dispatchers.IO) {
            ensureDefaultSeeds()

            val storedAccounts = dao.getAllAccountConfigs().associateBy { it.accountKey }.toMutableMap()
            val categories = dao.getAllCategories().associateBy { it.id }
            val contactCategoryLinks = dao.getAllContactCategories().groupBy { it.contactLookupKey }
            val overrides = dao.getAllContactOverrides().associateBy { it.contactLookupKey }

            if (!hasReadContactsPermission()) {
                val profiles = storedAccounts.values
                    .map { it.toProfile(0) }
                    .sortedBy { it.displayAlias.lowercase() }
                return@withContext emptyList<ContactItem>() to profiles
            }

            val resolver = context.contentResolver

            // 1. Read RawContacts -> map contactId -> list of raw accounts + metadata for Data filtering
            val rawAccountsByContact = mutableMapOf<Long, MutableList<ContactAccountLink>>()
            val discoveredAccounts = mutableMapOf<String, AccountConfigEntity>()
            val rawAccountKeyById = mutableMapOf<Long, String>()
            val rawIsReadOnlyMessenger = mutableMapOf<Long, Boolean>()
            val contactHasNonMessengerRaw = mutableMapOf<Long, MutableSet<String>>()

            runCatching {
                resolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(
                        ContactsContract.RawContacts._ID,
                        ContactsContract.RawContacts.CONTACT_ID,
                        ContactsContract.RawContacts.ACCOUNT_TYPE,
                        ContactsContract.RawContacts.ACCOUNT_NAME,
                        ContactsContract.RawContacts.DELETED
                    ),
                    "${ContactsContract.RawContacts.DELETED} = 0",
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                    val contactIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                    val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)

                    while (cursor.moveToNext()) {
                        val rawId = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                        val contactId = if (contactIdIdx >= 0) cursor.getLong(contactIdIdx) else continue
                        if (contactId <= 0L) continue

                        val rawType = if (typeIdx >= 0) cursor.getString(typeIdx).orEmpty() else ""
                        val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val accountKey = makeAccountKey(rawType, rawName)

                        val config = storedAccounts[accountKey] ?: discoveredAccounts.getOrPut(accountKey) {
                            AccountConfigEntity(
                                accountKey = accountKey,
                                rawType = rawType,
                                rawName = rawName,
                                displayAlias = inferDefaultAlias(rawType, rawName),
                                isCustomLocal = rawType.isBlank()
                            )
                        }

                        rawAccountKeyById[rawId] = accountKey
                        val isMessengerShadow = isMessengerAccountType(rawType)
                        rawIsReadOnlyMessenger[rawId] = isMessengerShadow
                        if (!isMessengerShadow) {
                            contactHasNonMessengerRaw.getOrPut(contactId) { mutableSetOf() }.add(accountKey)
                        }

                        val list = rawAccountsByContact.getOrPut(contactId) { mutableListOf() }
                        if (list.none { it.accountKey == accountKey }) {
                            list.add(
                                ContactAccountLink(
                                    rawContactId = rawId,
                                    accountKey = accountKey,
                                    rawType = rawType,
                                    rawName = rawName,
                                    displayAlias = config.displayAlias
                                )
                            )
                        }
                    }
                }
            }.onFailure { e ->
                Log.e(TAG, "Error querying RawContacts", e)
            }

            // Persist newly discovered real Android accounts so user can rename/configure ringtones for them
            for ((key, entity) in discoveredAccounts) {
                dao.upsertAccountConfig(entity)
                storedAccounts[key] = entity
            }

            // Determine which contacts have at least one enabled real agenda RawContact
            val contactHasEnabledAgendaRaw = contactHasNonMessengerRaw.mapValues { (_, keys) ->
                keys.any { key -> storedAccounts[key]?.isEnabled != false }
            }

            // 2. Read Contact base records
            data class BaseContact(
                val id: Long,
                val lookupKey: String,
                val displayName: String,
                val photoUri: String?,
                val starred: Boolean,
                val customRingtone: String?
            )

            val baseContacts = linkedMapOf<Long, BaseContact>()
            runCatching {
                resolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    arrayOf(
                        ContactsContract.Contacts._ID,
                        ContactsContract.Contacts.LOOKUP_KEY,
                        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                        ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
                        ContactsContract.Contacts.STARRED,
                        ContactsContract.Contacts.CUSTOM_RINGTONE
                    ),
                    null,
                    null,
                    "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    val lookupIdx = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
                    val starredIdx = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
                    val ringtoneIdx = cursor.getColumnIndex(ContactsContract.Contacts.CUSTOM_RINGTONE)

                    while (cursor.moveToNext()) {
                        val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                        val lookup = (if (lookupIdx >= 0) cursor.getString(lookupIdx) else null) ?: id.toString()
                        val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null).orEmpty().ifBlank { "Sin nombre" }
                        val photo = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                        val starred = if (starredIdx >= 0) cursor.getInt(starredIdx) == 1 else false
                        val ringtone = if (ringtoneIdx >= 0) cursor.getString(ringtoneIdx) else null
                        baseContacts[id] = BaseContact(id, lookup, name, photo, starred, ringtone)
                    }
                }
            }.onFailure { e ->
                Log.e(TAG, "Error querying Contacts", e)
            }

            // 3. Read Data rows (Phones, Emails, Postal, Org, Website, Birthday, Note)
            val phonesMap = mutableMapOf<Long, MutableList<PhoneEntry>>()
            val emailsMap = mutableMapOf<Long, MutableList<EmailEntry>>()
            val addressMap = mutableMapOf<Long, String>()
            val orgMap = mutableMapOf<Long, Pair<String, String>>()
            val websiteMap = mutableMapOf<Long, String>()
            val birthdayMap = mutableMapOf<Long, String>()
            val notesMap = mutableMapOf<Long, String>()

            runCatching {
                resolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(
                        ContactsContract.Data.CONTACT_ID,
                        ContactsContract.Data.RAW_CONTACT_ID,
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.Data.DATA1,
                        ContactsContract.Data.DATA2,
                        ContactsContract.Data.DATA3,
                        ContactsContract.Data.DATA4
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val contactIdIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                    val rawContactIdIdx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                    val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                    val d1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                    val d2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                    val d3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                    val d4Idx = cursor.getColumnIndex(ContactsContract.Data.DATA4)

                    while (cursor.moveToNext()) {
                        val cId = if (contactIdIdx >= 0) cursor.getLong(contactIdIdx) else continue
                        if (!baseContacts.containsKey(cId)) continue

                        val rawId = if (rawContactIdIdx >= 0) cursor.getLong(rawContactIdIdx) else -1L
                        val rawAccKey = if (rawId > 0L) rawAccountKeyById[rawId] else null
                        // Ignore data rows coming from accounts explicitly disabled by the user
                        if (rawAccKey != null && storedAccounts[rawAccKey]?.isEnabled == false) continue

                        val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null) ?: continue
                        val d1 = (if (d1Idx >= 0) cursor.getString(d1Idx) else null).orEmpty().trim()
                        if (d1.isBlank()) continue

                    // When the contact belongs to a real agenda account (kSync, Outlook, Google, Local),
                    // ignore stale Phone rows mirrored by read-only messenger shadows (WhatsApp/Telegram)
                    // so deleted phone numbers never ghost back.
                    val isShadowMessenger = rawIsReadOnlyMessenger[rawId] == true
                    if (isShadowMessenger && contactHasEnabledAgendaRaw[cId] == true &&
                        mime == ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    ) {
                        continue
                    }

                    when (mime) {
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val type = cursor.getInt(d2Idx)
                            val customLabel = cursor.getString(d3Idx)
                            val label = phoneTypeLabel(type, customLabel)
                            val list = phonesMap.getOrPut(cId) { mutableListOf() }
                            val normD1 = T9Matcher.normalizePhone(d1)
                            if (list.none { T9Matcher.normalizePhone(it.number) == normD1 }) {
                                list.add(PhoneEntry(d1, label, type))
                            }
                        }
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            val type = cursor.getInt(d2Idx)
                            val customLabel = cursor.getString(d3Idx)
                            val label = emailTypeLabel(type, customLabel)
                            val list = emailsMap.getOrPut(cId) { mutableListOf() }
                            if (list.none { it.address.equals(d1, ignoreCase = true) }) {
                                list.add(EmailEntry(d1, label, type))
                            }
                        }
                        ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                            if (!addressMap.containsKey(cId)) addressMap[cId] = d1
                        }
                        ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                            val jobTitle = cursor.getString(d4Idx).orEmpty().trim()
                            orgMap[cId] = d1 to jobTitle
                        }
                        ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE -> {
                            if (!websiteMap.containsKey(cId)) websiteMap[cId] = d1
                        }
                        ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE -> {
                            val eventType = cursor.getInt(d2Idx)
                            if (eventType == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY) {
                                birthdayMap[cId] = d1
                            }
                        }
                        ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                            if (!notesMap.containsKey(cId)) notesMap[cId] = d1
                        }
                    }
                }
            }
            }.onFailure { e ->
                Log.e(TAG, "Error querying ContactsContract.Data", e)
            }

            // 4. Assemble rich ContactItems with ringtone resolution, enabled origin filtering & account counts
            val accountCounts = mutableMapOf<String, Int>()
            val contacts = baseContacts.values.mapNotNull { base ->
                val override = overrides[base.lookupKey]
                val rawAccounts = rawAccountsByContact[base.id].orEmpty().toMutableList()

                // Apply virtual custom account override if user moved a local contact into a custom virtual account
                val allAssignedAccounts = if (!override?.customAccountKey.isNullOrBlank()) {
                    val customAcc = storedAccounts[override!!.customAccountKey]
                    if (customAcc != null) {
                        val existingRawId = rawAccounts.firstOrNull()?.rawContactId ?: 0L
                        listOf(
                            ContactAccountLink(
                                rawContactId = existingRawId,
                                accountKey = customAcc.accountKey,
                                rawType = customAcc.rawType,
                                rawName = customAcc.rawName,
                                displayAlias = customAcc.displayAlias
                            )
                        )
                    } else rawAccounts
                } else {
                    rawAccounts.ifEmpty {
                        val fallback = storedAccounts[ContactDraft.LOCAL_ACCOUNT_KEY]
                        listOf(
                            ContactAccountLink(
                                rawContactId = 0L,
                                accountKey = ContactDraft.LOCAL_ACCOUNT_KEY,
                                rawType = "",
                                rawName = "",
                                displayAlias = fallback?.displayAlias ?: "Dispositivo"
                            )
                        )
                    }
                }

                // Count total contacts per account regardless of enabled state (so Settings shows real counts)
                allAssignedAccounts.forEach { acc ->
                    accountCounts[acc.accountKey] = (accountCounts[acc.accountKey] ?: 0) + 1
                }

                // Keep only accounts enabled by the user; if all of a contact's origins are disabled, hide it
                val enabledLinks = allAssignedAccounts
                    .filter { link -> storedAccounts[link.accountKey]?.isEnabled != false }
                    .sortedBy { link -> accountDisplayPriority(link.rawType) }

                if (enabledLinks.isEmpty()) return@mapNotNull null

                val catIds = contactCategoryLinks[base.lookupKey].orEmpty().map { it.categoryId }
                val catEntities = catIds.mapNotNull { categories[it] }

                val (resolvedUri, resolvedTitle, source) = resolveRingtone(
                    override = override,
                    systemRingtoneUri = base.customRingtone,
                    categories = catEntities,
                    accounts = enabledLinks.mapNotNull { storedAccounts[it.accountKey] }
                )

                val orgPair = orgMap[base.id]
                ContactItem(
                    contactId = base.id,
                    lookupKey = base.lookupKey,
                    displayName = base.displayName,
                    phones = phonesMap[base.id].orEmpty(),
                    emails = emailsMap[base.id].orEmpty(),
                    address = addressMap[base.id].orEmpty(),
                    organization = orgPair?.first.orEmpty(),
                    jobTitle = orgPair?.second.orEmpty(),
                    website = websiteMap[base.id].orEmpty(),
                    birthday = birthdayMap[base.id].orEmpty(),
                    notes = notesMap[base.id].orEmpty(),
                    photoUri = base.photoUri,
                    isStarred = base.starred,
                    accounts = enabledLinks,
                    categoryIds = catIds,
                    categoryNames = catEntities.map { it.name },
                    systemRingtoneUri = base.customRingtone,
                    resolvedRingtoneUri = resolvedUri,
                    resolvedRingtoneTitle = resolvedTitle,
                    ringtoneSource = source
                )
            }

            val accountProfiles = storedAccounts.values
                .map { it.toProfile(accountCounts[it.accountKey] ?: 0) }
                .sortedWith(compareByDescending<AccountProfile> { it.contactCount }.thenBy { it.displayAlias.lowercase() })

            contacts to accountProfiles
        }

    suspend fun toggleStarred(contactId: Long, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!hasWriteContactsPermission()) return@withContext false
        runCatching {
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
            }
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            context.contentResolver.update(uri, values, null, null) > 0
        }.getOrDefault(false)
    }

    suspend fun saveContact(draft: ContactDraft): SaveContactResult = withContext(Dispatchers.IO) {
        if (!hasWriteContactsPermission()) {
            return@withContext SaveContactResult(
                success = false,
                message = "Concede permiso de escritura de contactos para guardar cambios"
            )
        }
        val cleanName = draft.displayName.trim()
        val validPhones = draft.phones.filter { it.number.isNotBlank() }
        if (cleanName.isBlank() && validPhones.isEmpty()) {
            return@withContext SaveContactResult(
                success = false,
                message = "Introduce al menos un nombre o un número de teléfono"
            )
        }

        val resolvedName = cleanName.ifBlank { validPhones.first().number.trim() }
        val accountConfig = dao.getAllAccountConfigs().firstOrNull { it.accountKey == draft.selectedAccountKey }
        val targetRawType = if (accountConfig?.isCustomLocal == true) null else accountConfig?.rawType?.takeIf { it.isNotBlank() }
        val targetRawName = if (accountConfig?.isCustomLocal == true) null else accountConfig?.rawName?.takeIf { it.isNotBlank() }

        val editingId = draft.editingContactId
        val result: SaveContactResult = if (editingId == null) {
            val inserted = insertNewContactWithIds(draft, resolvedName, targetRawType, targetRawName)
            if (inserted != null) {
                SaveContactResult(
                    success = true,
                    updatedContactId = inserted.first,
                    updatedLookupKey = inserted.second
                )
            } else {
                SaveContactResult(
                    success = false,
                    message = "No se pudo crear el contacto en la cuenta seleccionada"
                )
            }
        } else {
            updateExistingContact(editingId, draft, resolvedName, accountConfig)
        }

        if (!result.success) return@withContext result

        val resolvedLookupKey = result.updatedLookupKey ?: draft.editingLookupKey
        val resolvedContactId = result.updatedContactId ?: editingId ?: resolvedLookupKey?.let { lookupContactIdByKey(it) }

        if (resolvedLookupKey != null) {
            dao.clearCategoriesForContact(resolvedLookupKey)
            draft.selectedCategoryIds.forEach { catId ->
                dao.insertContactCategory(ContactCategoryEntity(resolvedLookupKey, catId))
            }

            val customAccKey = if (accountConfig?.isCustomLocal == true && accountConfig.accountKey != ContactDraft.LOCAL_ACCOUNT_KEY) {
                accountConfig.accountKey
            } else null

            dao.upsertContactOverride(
                ContactOverrideEntity(
                    contactLookupKey = resolvedLookupKey,
                    individualRingtoneUri = draft.individualRingtoneUri,
                    individualRingtoneTitle = draft.individualRingtoneTitle,
                    customAccountKey = customAccKey
                )
            )
            // Sync effective ringtone to Android ContactsProvider
            val categories = dao.getAllCategories().filter { it.id in draft.selectedCategoryIds }
            val (effectiveUri, _, _) = resolveRingtone(
                override = ContactOverrideEntity(
                    contactLookupKey = resolvedLookupKey,
                    individualRingtoneUri = draft.individualRingtoneUri,
                    individualRingtoneTitle = draft.individualRingtoneTitle
                ),
                systemRingtoneUri = null,
                categories = categories,
                accounts = listOfNotNull(accountConfig)
            )
            if (resolvedContactId != null) {
                applySystemRingtone(resolvedContactId, effectiveUri)
            }
        }
        result.copy(updatedContactId = resolvedContactId, updatedLookupKey = resolvedLookupKey)
    }

    private fun insertNewContact(
        draft: ContactDraft,
        name: String,
        accountType: String?,
        accountName: String?
    ): String? {
        return runCatching {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, accountName)
                    .withValue(ContactsContract.RawContacts.STARRED, if (draft.isStarred) 1 else 0)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build()
            )
            draft.phones.filter { it.number.isNotBlank() }.forEach { phone ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone.number.trim())
                        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phone.type)
                        .build()
                )
            }
            draft.emails.filter { it.address.isNotBlank() }.forEach { email ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email.address.trim())
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE, email.type)
                        .build()
                )
            }
            if (draft.address.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, draft.address.trim())
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.TYPE, ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME)
                        .build()
                )
            }
            if (draft.organization.isNotBlank() || draft.jobTitle.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, draft.organization.trim())
                        .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, draft.jobTitle.trim())
                        .build()
                )
            }
            if (draft.website.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Website.URL, draft.website.trim())
                        .build()
                )
            }
            if (draft.birthday.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Event.START_DATE, draft.birthday.trim())
                        .withValue(ContactsContract.CommonDataKinds.Event.TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY)
                        .build()
                )
            }
            if (draft.notes.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, draft.notes.trim())
                        .build()
                )
            }
            readPhotoBytes(draft.photoUri)?.let { photoBytes ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }

            val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            val rawUri = results.firstOrNull()?.uri ?: return null
            val rawId = ContentUris.parseId(rawUri)
            lookupKeyForRawContact(rawId)
        }.onFailure { e ->
            Log.e(TAG, "insertNewContact failed", e)
        }.getOrNull()
    }

    private fun insertNewContactWithIds(
        draft: ContactDraft,
        name: String,
        accountType: String?,
        accountName: String?
    ): Pair<Long?, String>? {
        val lookup = insertNewContact(draft, name, accountType, accountName) ?: return null
        val contactId = lookupContactIdByKey(lookup)
        return contactId to lookup
    }

    private data class RawContactInfo(
        val rawId: Long,
        val rawType: String,
        val rawName: String,
        val accountKey: String,
        val isReadOnly: Boolean
    )

    private fun queryRawContactsForContact(contactId: Long): List<RawContactInfo> {
        // Safely inspect read-only raw contact IDs from Data view (where RAW_CONTACT_IS_READ_ONLY is exposed)
        val readOnlyRawIds = mutableSetOf<Long>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.RAW_CONTACT_ID,
                    ContactsContract.Data.RAW_CONTACT_IS_READ_ONLY
                ),
                "${ContactsContract.Data.CONTACT_ID} = ?",
                arrayOf(contactId.toString()),
                null
            )?.use { cursor ->
                val rawIdx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                val roIdx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_IS_READ_ONLY)
                while (cursor.moveToNext()) {
                    if (rawIdx >= 0 && roIdx >= 0 && cursor.getInt(roIdx) == 1) {
                        readOnlyRawIds.add(cursor.getLong(rawIdx))
                    }
                }
            }
        }

        val result = mutableListOf<RawContactInfo>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts._ID,
                    ContactsContract.RawContacts.ACCOUNT_TYPE,
                    ContactsContract.RawContacts.ACCOUNT_NAME
                ),
                "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(contactId.toString()),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                val nameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                while (cursor.moveToNext()) {
                    val rawId = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val rawType = if (typeIdx >= 0) cursor.getString(typeIdx).orEmpty() else ""
                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    result.add(
                        RawContactInfo(
                            rawId = rawId,
                            rawType = rawType,
                            rawName = rawName,
                            accountKey = makeAccountKey(rawType, rawName),
                            isReadOnly = rawId in readOnlyRawIds
                        )
                    )
                }
            }
        }.onFailure { e ->
            Log.e(TAG, "queryRawContactsForContact failed for contactId=$contactId", e)
        }
        return result
    }

    private fun updateExistingContact(
        contactId: Long,
        draft: ContactDraft,
        name: String,
        targetAccountConfig: AccountConfigEntity?
    ): SaveContactResult {
        val allRaws = queryRawContactsForContact(contactId)
        if (allRaws.isEmpty()) {
            return SaveContactResult(
                success = false,
                message = "No se encontró el registro interno del contacto"
            )
        }

        // Prefer writable non-messenger raw contacts; fall back to any writable raw contact
        val writableAgendaRaws = allRaws.filter { !it.isReadOnly && !isMessengerAccountType(it.rawType) }
        val writableRaws = writableAgendaRaws.ifEmpty { allRaws.filter { !it.isReadOnly } }

        if (writableRaws.isEmpty()) {
            return SaveContactResult(
                success = false,
                message = "Este contacto pertenece a una cuenta de solo lectura y Android no permite modificarlo"
            )
        }

        // If user explicitly switched the contact to a different real sync account, move safely
        if (targetAccountConfig != null &&
            !targetAccountConfig.isCustomLocal &&
            allRaws.none { it.accountKey == targetAccountConfig.accountKey }
        ) {
            val inserted = insertNewContactWithIds(
                draft = draft,
                name = name,
                accountType = targetAccountConfig.rawType.takeIf { it.isNotBlank() },
                accountName = targetAccountConfig.rawName.takeIf { it.isNotBlank() }
            )
            if (inserted != null) {
                // Remove old writable raw contacts after confirmed insert
                writableRaws.forEach { oldRaw ->
                    runCatching {
                        context.contentResolver.delete(
                            ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, oldRaw.rawId),
                            null,
                            null
                        )
                    }
                }
                return SaveContactResult(
                    success = true,
                    updatedContactId = inserted.first,
                    updatedLookupKey = inserted.second
                )
            }
        }

        val primaryRaw = writableRaws.firstOrNull { it.accountKey == draft.selectedAccountKey }
            ?: writableRaws.minByOrNull { accountDisplayPriority(it.rawType) }
            ?: writableRaws.first()

        val editableMimes = setOf(
            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
        )

        val keptPhonesNorm = draft.phones
            .map { T9Matcher.normalizePhone(it.number) }
            .filter { it.isNotBlank() }
            .toSet()
        val keptEmailsLower = draft.emails
            .map { it.address.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()

        val ops = ArrayList<ContentProviderOperation>()
        val writableRawIds = writableRaws.map { it.rawId }.toSet()

        // Query exact Data._ID rows across ALL writable raw contacts of this contact
        // so deleting a phone/email removes it from every synced writable account aggregated here.
        val placeholders = writableRawIds.joinToString(",") { "?" }
        val selectionArgs = writableRawIds.map { it.toString() }.toTypedArray()

        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data._ID,
                ContactsContract.Data.RAW_CONTACT_ID,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1
            ),
            "${ContactsContract.Data.RAW_CONTACT_ID} IN ($placeholders)",
            selectionArgs,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.Data._ID)
            val rawIdx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
            val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
            val d1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)

            while (cursor.moveToNext()) {
                val dataId = cursor.getLong(idIdx)
                val rawId = cursor.getLong(rawIdx)
                val mime = cursor.getString(mimeIdx) ?: continue
                val d1 = cursor.getString(d1Idx).orEmpty().trim()
                val dataUri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, dataId)

                if (rawId == primaryRaw.rawId) {
                    if (mime in editableMimes) {
                        ops.add(ContentProviderOperation.newDelete(dataUri).build())
                    }
                } else {
                    // Secondary writable raw contact aggregated into the same contact:
                    // purge any phone/email the user deleted so it does not resurface!
                    when (mime) {
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val norm = T9Matcher.normalizePhone(d1)
                            if (norm.isBlank() || norm !in keptPhonesNorm) {
                                ops.add(ContentProviderOperation.newDelete(dataUri).build())
                            }
                        }
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            val lower = d1.lowercase()
                            if (lower.isBlank() || lower !in keptEmailsLower) {
                                ops.add(ContentProviderOperation.newDelete(dataUri).build())
                            }
                        }
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            if (d1 != name) {
                                ops.add(
                                    ContentProviderOperation.newUpdate(dataUri)
                                        .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                                        .build()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Re-insert authoritative fields onto primaryRaw
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                .build()
        )
        draft.phones.filter { it.number.isNotBlank() }.forEach { phone ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone.number.trim())
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phone.type)
                    .build()
            )
        }
        draft.emails.filter { it.address.isNotBlank() }.forEach { email ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email.address.trim())
                    .withValue(ContactsContract.CommonDataKinds.Email.TYPE, email.type)
                    .build()
            )
        }
        if (draft.address.isNotBlank()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, draft.address.trim())
                    .withValue(ContactsContract.CommonDataKinds.StructuredPostal.TYPE, ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME)
                    .build()
            )
        }
        if (draft.organization.isNotBlank() || draft.jobTitle.isNotBlank()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, draft.organization.trim())
                    .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, draft.jobTitle.trim())
                    .build()
            )
        }
        if (draft.website.isNotBlank()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Website.URL, draft.website.trim())
                    .build()
            )
        }
        if (draft.birthday.isNotBlank()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Event.START_DATE, draft.birthday.trim())
                    .withValue(ContactsContract.CommonDataKinds.Event.TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY)
                    .build()
            )
        }
        if (draft.notes.isNotBlank()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Note.NOTE, draft.notes.trim())
                    .build()
            )
        }
        if (draft.photoUri != null && !draft.photoUri.startsWith("content://com.android.contacts")) {
            readPhotoBytes(draft.photoUri)?.let { photoBytes ->
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                            arrayOf(primaryRaw.rawId.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        )
                        .build()
                )
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRaw.rawId)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }
        }

        val batchResult = runCatching {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        }.onFailure { e ->
            Log.e(TAG, "updateExistingContact applyBatch failed for contactId=$contactId, rawId=${primaryRaw.rawId}", e)
        }.getOrDefault(false)

        if (!batchResult) {
            return SaveContactResult(
                success = false,
                message = "No se pudieron guardar los cambios en la cuenta del contacto"
            )
        }

        // Update STARRED outside the Data batch so OEM provider constraints never abort field edits
        val newContactIds = lookupContactIdsForRawContact(primaryRaw.rawId)
        val finalContactId = newContactIds?.first ?: contactId
        val finalLookupKey = newContactIds?.second ?: draft.editingLookupKey
        runCatching {
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (draft.isStarred) 1 else 0)
            }
            context.contentResolver.update(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, finalContactId),
                values,
                null,
                null
            )
        }

        return SaveContactResult(
            success = true,
            updatedContactId = finalContactId,
            updatedLookupKey = finalLookupKey
        )
    }

    suspend fun deleteContacts(contacts: List<ContactItem>): Int = withContext(Dispatchers.IO) {
        if (!hasWriteContactsPermission()) return@withContext 0
        var deleted = 0
        for (contact in contacts) {
            runCatching {
                val count = context.contentResolver.delete(
                    ContactsContract.RawContacts.CONTENT_URI,
                    "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                    arrayOf(contact.contactId.toString())
                )
                if (count > 0) {
                    deleted++
                    dao.clearCategoriesForContact(contact.lookupKey)
                    dao.deleteContactOverride(contact.lookupKey)
                }
            }
        }
        deleted
    }

    /**
     * Moves one or more contacts to another account.
     * - For virtual/custom local accounts, updates the local account assignment cleanly in Room.
     * - For real Android sync accounts (e.g. kSync <-> Outlook), creates a complete copy in the
     *   target account first and only deletes the source RawContact if insertion succeeds.
     */
    suspend fun moveContactsToAccount(contacts: List<ContactItem>, targetAccount: AccountProfile): Int =
        withContext(Dispatchers.IO) {
            if (!hasWriteContactsPermission()) return@withContext 0
            var moved = 0
            for (contact in contacts) {
                if (targetAccount.isCustomLocal) {
                    val existing = dao.getContactOverride(contact.lookupKey)
                    dao.upsertContactOverride(
                        ContactOverrideEntity(
                            contactLookupKey = contact.lookupKey,
                            individualRingtoneUri = existing?.individualRingtoneUri,
                            individualRingtoneTitle = existing?.individualRingtoneTitle,
                            customAccountKey = targetAccount.accountKey
                        )
                    )
                    moved++
                } else {
                    val draft = ContactDraft(
                        displayName = contact.displayName,
                        phones = contact.phones.ifEmpty { listOf(PhoneEntry("")) },
                        emails = contact.emails.ifEmpty { listOf(EmailEntry("")) },
                        address = contact.address,
                        organization = contact.organization,
                        jobTitle = contact.jobTitle,
                        website = contact.website,
                        birthday = contact.birthday,
                        notes = contact.notes,
                        isStarred = contact.isStarred,
                        selectedAccountKey = targetAccount.accountKey,
                        selectedCategoryIds = contact.categoryIds.toSet()
                    )
                    val newLookup = insertNewContact(
                        draft = draft,
                        name = contact.displayName,
                        accountType = targetAccount.rawType.takeIf { it.isNotBlank() },
                        accountName = targetAccount.rawName.takeIf { it.isNotBlank() }
                    )
                    if (newLookup != null) {
                        val existingOverride = dao.getContactOverride(contact.lookupKey)
                        contact.categoryIds.forEach { catId ->
                            dao.insertContactCategory(ContactCategoryEntity(newLookup, catId))
                        }
                        if (existingOverride != null) {
                            dao.upsertContactOverride(
                                existingOverride.copy(
                                    contactLookupKey = newLookup,
                                    customAccountKey = null
                                )
                            )
                        }
                        // Delete old raw contacts after safe insertion
                        context.contentResolver.delete(
                            ContactsContract.RawContacts.CONTENT_URI,
                            "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                            arrayOf(contact.contactId.toString())
                        )
                        dao.clearCategoriesForContact(contact.lookupKey)
                        dao.deleteContactOverride(contact.lookupKey)
                        moved++
                    }
                }
            }
            moved
        }

    suspend fun assignCategoriesToContacts(contacts: List<ContactItem>, categoryIds: Set<Long>) =
        withContext(Dispatchers.IO) {
            contacts.forEach { contact ->
                dao.clearCategoriesForContact(contact.lookupKey)
                categoryIds.forEach { catId ->
                    dao.insertContactCategory(ContactCategoryEntity(contact.lookupKey, catId))
                }
            }
            syncAllContactRingtones()
        }

    suspend fun setIndividualRingtoneForContacts(
        contacts: List<ContactItem>,
        ringtoneUri: String?,
        ringtoneTitle: String?
    ) = withContext(Dispatchers.IO) {
        contacts.forEach { contact ->
            val existing = dao.getContactOverride(contact.lookupKey)
            dao.upsertContactOverride(
                ContactOverrideEntity(
                    contactLookupKey = contact.lookupKey,
                    individualRingtoneUri = ringtoneUri,
                    individualRingtoneTitle = ringtoneTitle,
                    customAccountKey = existing?.customAccountKey
                )
            )
            applySystemRingtone(contact.contactId, ringtoneUri)
        }
    }

    suspend fun syncAllContactRingtones() = withContext(Dispatchers.IO) {
        if (!hasWriteContactsPermission()) return@withContext
        val (contacts, _) = loadContactsAndAccounts()
        contacts.forEach { contact ->
            if (contact.resolvedRingtoneUri != contact.systemRingtoneUri) {
                applySystemRingtone(contact.contactId, contact.resolvedRingtoneUri)
            }
        }
    }

    fun applySystemRingtone(contactId: Long, ringtoneUri: String?) {
        if (!hasWriteContactsPermission()) return
        runCatching {
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtoneUri)
            }
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            context.contentResolver.update(uri, values, null, null)
        }
    }

    fun getRingtoneTitle(uriString: String?): String {
        if (uriString.isNullOrBlank()) return "Predeterminado del sistema"
        return runCatching {
            val ringtone = RingtoneManager.getRingtone(context, Uri.parse(uriString))
            ringtone?.getTitle(context)?.takeIf { it.isNotBlank() } ?: "Tono personalizado"
        }.getOrDefault("Tono personalizado")
    }

    private fun resolveRingtone(
        override: ContactOverrideEntity?,
        systemRingtoneUri: String?,
        categories: List<CategoryEntity>,
        accounts: List<AccountConfigEntity>
    ): Triple<String?, String, RingtoneSource> {
        if (!override?.individualRingtoneUri.isNullOrBlank()) {
            val uri = override!!.individualRingtoneUri
            return Triple(uri, override.individualRingtoneTitle ?: getRingtoneTitle(uri), RingtoneSource.INDIVIDUAL)
        }
        val catWithTone = categories.firstOrNull { !it.ringtoneUri.isNullOrBlank() }
        if (catWithTone != null) {
            return Triple(
                catWithTone.ringtoneUri,
                catWithTone.ringtoneTitle ?: getRingtoneTitle(catWithTone.ringtoneUri),
                RingtoneSource.CATEGORY
            )
        }
        val accWithTone = accounts.firstOrNull { !it.ringtoneUri.isNullOrBlank() }
        if (accWithTone != null) {
            return Triple(
                accWithTone.ringtoneUri,
                accWithTone.ringtoneTitle ?: getRingtoneTitle(accWithTone.ringtoneUri),
                RingtoneSource.ACCOUNT
            )
        }
        if (!systemRingtoneUri.isNullOrBlank()) {
            return Triple(systemRingtoneUri, getRingtoneTitle(systemRingtoneUri), RingtoneSource.INDIVIDUAL)
        }
        return Triple(null, "Predeterminado del sistema", RingtoneSource.DEFAULT)
    }

    private fun lookupContactIdsForRawContact(rawContactId: Long): Pair<Long, String>? {
        val rawUri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawContactId)
        val contactUri = ContactsContract.RawContacts.getContactLookupUri(context.contentResolver, rawUri)
            ?: return null
        context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                val lookup = cursor.getString(1) ?: id.toString()
                return id to lookup
            }
        }
        return null
    }

    private fun lookupKeyForRawContact(rawContactId: Long): String? =
        lookupContactIdsForRawContact(rawContactId)?.second

    private fun lookupContactIdByKey(lookupKey: String): Long? {
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID),
            "${ContactsContract.Contacts.LOOKUP_KEY} = ?",
            arrayOf(lookupKey),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return null
    }

    private fun readPhotoBytes(uriString: String?): ByteArray? {
        if (uriString.isNullOrBlank()) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
        }.getOrNull()
    }

    private fun AccountConfigEntity.toProfile(count: Int) = AccountProfile(
        accountKey = accountKey,
        rawType = rawType,
        rawName = rawName,
        displayAlias = displayAlias,
        isCustomLocal = isCustomLocal,
        isEnabled = isEnabled,
        ringtoneUri = ringtoneUri,
        ringtoneTitle = ringtoneTitle,
        contactCount = count
    )

    companion object {
        private const val TAG = "ContactsRepository"
        private val seedMutex = Mutex()

        private fun isMessengerAccountType(rawType: String): Boolean {
            val lower = rawType.lowercase()
            return lower.contains("whatsapp") ||
                lower.contains("telegram") ||
                lower.contains("signal") ||
                lower.contains("viber") ||
                lower.contains("thoughtcrime.securesms") ||
                lower.contains("orca") ||
                lower.contains("skype")
        }

        private fun accountDisplayPriority(rawType: String): Int {
            val lower = rawType.lowercase()
            return when {
                isMessengerAccountType(lower) -> 3
                lower.isBlank() -> 2
                else -> 1
            }
        }

        fun makeAccountKey(rawType: String, rawName: String): String =
            if (rawType.isBlank() && rawName.isBlank()) ContactDraft.LOCAL_ACCOUNT_KEY
            else "${rawType.trim()}|${rawName.trim()}"

        fun inferDefaultAlias(rawType: String, rawName: String): String {
            val combined = "$rawType $rawName".lowercase()
            return when {
                combined.contains("ksync") || combined.contains("davx") || combined.contains("bitfire") || combined.contains("carddav") -> "Personal"
                combined.contains("outlook") || combined.contains("exchange") || combined.contains("office") || combined.contains("microsoft") -> "Trabajo"
                combined.contains("google") -> "Google"
                combined.contains("whatsapp") -> "WhatsApp"
                combined.contains("telegram") -> "Telegram"
                rawName.isNotBlank() -> rawName.substringBefore("@").replaceFirstChar { it.uppercase() }
                else -> "Dispositivo"
            }
        }

        fun phoneTypeLabel(type: Int, customLabel: String?): String = when (type) {
            ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Casa"
            ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "Trabajo"
            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Móvil"
            ContactsContract.CommonDataKinds.Phone.TYPE_MAIN -> "Principal"
            ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM -> customLabel?.takeIf { it.isNotBlank() } ?: "Otro"
            else -> "Móvil"
        }

        fun emailTypeLabel(type: Int, customLabel: String?): String = when (type) {
            ContactsContract.CommonDataKinds.Email.TYPE_WORK -> "Trabajo"
            ContactsContract.CommonDataKinds.Email.TYPE_HOME -> "Personal"
            ContactsContract.CommonDataKinds.Email.TYPE_CUSTOM -> customLabel?.takeIf { it.isNotBlank() } ?: "Otro"
            else -> "Personal"
        }
    }
}
