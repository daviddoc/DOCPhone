package com.example.data.model

import android.telecom.PhoneAccountHandle

enum class RingtoneSource(val label: String) {
    INDIVIDUAL("Individual"),
    CATEGORY("Por categoría"),
    ACCOUNT("Por cuenta"),
    DEFAULT("Predeterminado del sistema")
}

data class AccountProfile(
    val accountKey: String,
    val rawType: String,
    val rawName: String,
    val displayAlias: String,
    val isCustomLocal: Boolean = false,
    val isEnabled: Boolean = true,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null,
    val contactCount: Int = 0
)

data class CategoryInfo(
    val id: Long,
    val name: String,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null
)

data class PhoneEntry(
    val number: String,
    val label: String = "Móvil",
    val type: Int = 2 // ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
)

data class EmailEntry(
    val address: String,
    val label: String = "Personal",
    val type: Int = 1 // ContactsContract.CommonDataKinds.Email.TYPE_HOME
)

data class ContactAccountLink(
    val rawContactId: Long,
    val accountKey: String,
    val rawType: String,
    val rawName: String,
    val displayAlias: String
)

data class ContactItem(
    val contactId: Long,
    val lookupKey: String,
    val displayName: String,
    val phones: List<PhoneEntry>,
    val emails: List<EmailEntry> = emptyList(),
    val address: String = "",
    val organization: String = "",
    val jobTitle: String = "",
    val website: String = "",
    val birthday: String = "",
    val notes: String = "",
    val photoUri: String? = null,
    val isStarred: Boolean = false,
    val accounts: List<ContactAccountLink> = emptyList(),
    val categoryIds: List<Long> = emptyList(),
    val categoryNames: List<String> = emptyList(),
    val systemRingtoneUri: String? = null,
    val resolvedRingtoneUri: String? = null,
    val resolvedRingtoneTitle: String = "Predeterminado del sistema",
    val ringtoneSource: RingtoneSource = RingtoneSource.DEFAULT
) {
    val primaryPhone: String? get() = phones.firstOrNull()?.number
    val primaryAccountAlias: String get() = accounts.firstOrNull()?.displayAlias ?: "Dispositivo"
    val initials: String
        get() = displayName.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "#" }
}

enum class CallDirection(val symbol: String, val label: String) {
    INCOMING("↙", "Entrante"),
    OUTGOING("↗", "Saliente"),
    MISSED("✕", "Perdida"),
    REJECTED("⊘", "Rechazada"),
    BLOCKED("⊗", "Bloqueada")
}

data class CallRecord(
    val id: Long,
    val number: String,
    val normalizedNumber: String,
    val cachedName: String?,
    val contactId: Long?,
    val lookupKey: String?,
    val displayName: String,
    val accountAlias: String?,
    val timestamp: Long,
    val durationSeconds: Long,
    val direction: CallDirection
)

data class DailyCallGroup(
    val groupId: String,
    val contactId: Long?,
    val lookupKey: String?,
    val displayName: String,
    val number: String,
    val accountAlias: String?,
    val dayStartMillis: Long,
    val dateShortLabel: String,
    val calls: List<CallRecord>,
    val latestTimestamp: Long,
    val hasMissed: Boolean
) {
    val callCount: Int get() = calls.size
}

data class CallTimeSection(
    val sectionId: String,
    val badge: String?,
    val title: String,
    val groups: List<DailyCallGroup>
)

data class SimSlotInfo(
    val id: String,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val number: String,
    val phoneAccountHandle: PhoneAccountHandle?,
    val subscriptionId: Int = -1
)

data class SmsMessageItem(
    val id: Long,
    val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val body: String,
    val timestamp: Long,
    val isIncoming: Boolean,
    val isRead: Boolean,
    val subscriptionId: Int = -1
)

data class SmsConversation(
    val conversationKey: String,
    val threadIds: Set<Long>,
    val address: String,
    val normalizedAddress: String,
    val contactId: Long?,
    val lookupKey: String?,
    val displayName: String,
    val accountAlias: String?,
    val photoUri: String?,
    val latestBody: String,
    val latestTimestamp: Long,
    val dateShortLabel: String,
    val unreadCount: Int,
    val isLastIncoming: Boolean,
    val isBlocked: Boolean,
    val messages: List<SmsMessageItem>
) {
    val messageCount: Int get() = messages.size
}

data class SmsTimeSection(
    val sectionId: String,
    val badge: String?,
    val title: String,
    val conversations: List<SmsConversation>
)

enum class ShareFormat(val title: String, val subtitle: String) {
    VCARD("Archivo vCard (.vcf)", "Estándar compatible con cualquier agenda"),
    FULL_TEXT("Texto completo", "Nombre, teléfonos, correos, dirección y notas"),
    COMPACT_TEXT("Compacto (Nombre y teléfono)", "Ideal para enviar rápido por chat"),
    COPY_CLIPBOARD("Copiar al portapapeles", "Copia los datos principales al instante")
}

data class ContactDraft(
    val editingContactId: Long? = null,
    val editingLookupKey: String? = null,
    val displayName: String = "",
    val phones: List<PhoneEntry> = listOf(PhoneEntry("")),
    val emails: List<EmailEntry> = listOf(EmailEntry("")),
    val address: String = "",
    val organization: String = "",
    val jobTitle: String = "",
    val website: String = "",
    val birthday: String = "",
    val notes: String = "",
    val photoUri: String? = null,
    val isStarred: Boolean = false,
    val selectedAccountKey: String = LOCAL_ACCOUNT_KEY,
    val selectedCategoryIds: Set<Long> = emptySet(),
    val individualRingtoneUri: String? = null,
    val individualRingtoneTitle: String? = null
) {
    companion object {
        const val LOCAL_ACCOUNT_KEY = "local|device"
    }
}
