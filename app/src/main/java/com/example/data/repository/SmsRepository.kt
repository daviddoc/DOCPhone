package com.example.data.repository

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.BlockedNumberEntity
import com.example.data.model.ContactItem
import com.example.data.model.SmsConversation
import com.example.data.model.SmsMessageItem
import com.example.data.model.SmsTimeSection
import com.example.data.util.T9Matcher
import com.example.sms.SmsEventBus
import com.example.telecom.TelecomHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SmsRepository(private val context: Context) {

    private val spanishLocale = Locale.forLanguageTag("es-ES")

    fun hasReadSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasSendSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun loadConversations(
        contacts: List<ContactItem>,
        blockedNumbers: List<BlockedNumberEntity>
    ): List<SmsConversation> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()

        val allMessages = mutableListOf<SmsMessageItem>()
        runCatching {
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.READ
            )
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)

                var count = 0
                while (cursor.moveToNext() && count < 2000) {
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else 0L
                    val address = (if (addrIdx >= 0) cursor.getString(addrIdx) else null)
                        .orEmpty()
                        .trim()
                        .ifBlank { "Desconocido" }
                    val body = (if (bodyIdx >= 0) cursor.getString(bodyIdx) else null).orEmpty()
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val isRead = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true

                    // Include inbox, sent, outbox, queued, failed (skip drafts without body)
                    if (type == Telephony.Sms.MESSAGE_TYPE_DRAFT) continue

                    val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX
                    allMessages.add(
                        SmsMessageItem(
                            id = id,
                            threadId = threadId,
                            address = address,
                            normalizedAddress = canonicalSenderKey(address),
                            body = body,
                            timestamp = date,
                            isIncoming = isIncoming,
                            isRead = isRead || !isIncoming
                        )
                    )
                    count++
                }
            }
        }.onFailure { e ->
            Log.e(TAG, "Error loading SMS messages", e)
        }

        if (allMessages.isEmpty()) return@withContext emptyList()

        // Group ALL messages from the same phone number / sender together
        val grouped = linkedMapOf<String, MutableList<SmsMessageItem>>()
        for (msg in allMessages) {
            grouped.getOrPut(msg.normalizedAddress) { mutableListOf() }.add(msg)
        }

        val now = System.currentTimeMillis()
        val todayStart = startOfDay(now)
        val yesterdayStart = addDays(todayStart, -1)
        val shortDateFmt = SimpleDateFormat("d MMM", spanishLocale)

        grouped.entries.map { (key, msgsDesc) ->
            // Keep chronological ascending order inside conversation, latest is last
            val sortedAsc = msgsDesc.sortedBy { it.timestamp }
            val latest = sortedAsc.last()
            val primaryAddress = msgsDesc.first().address

            val matchedContact = contacts.firstOrNull { contact ->
                contact.phones.any { T9Matcher.phonesMatch(it.number, primaryAddress) }
            }
            val isBlocked = blockedNumbers.any { T9Matcher.phonesMatch(it.normalizedNumber, primaryAddress) }
            val unreadCount = sortedAsc.count { it.isIncoming && !it.isRead }
            val msgDayStart = startOfDay(latest.timestamp)
            val dateLabel = when (msgDayStart) {
                todayStart -> "Hoy"
                yesterdayStart -> "Ayer"
                else -> shortDateFmt.format(Date(latest.timestamp))
            }

            SmsConversation(
                conversationKey = key,
                threadIds = sortedAsc.map { it.threadId }.filter { it > 0L }.toSet(),
                address = primaryAddress,
                normalizedAddress = key,
                contactId = matchedContact?.contactId,
                lookupKey = matchedContact?.lookupKey,
                displayName = matchedContact?.displayName ?: primaryAddress,
                accountAlias = matchedContact?.primaryAccountAlias,
                photoUri = matchedContact?.photoUri,
                latestBody = latest.body,
                latestTimestamp = latest.timestamp,
                dateShortLabel = dateLabel,
                unreadCount = unreadCount,
                isLastIncoming = latest.isIncoming,
                isBlocked = isBlocked,
                messages = sortedAsc
            )
        }.sortedByDescending { it.latestTimestamp }
    }

    /**
     * Groups SMS conversations into the exact same logical Spanish temporal sections as Recents:
     * HOY · lunes 15 diciembre | AYER · domingo 14 diciembre | días de esta semana |
     * La semana pasada | Este mes | El mes pasado | meses anteriores.
     */
    fun buildGroupedSections(
        conversations: List<SmsConversation>,
        unreadOnly: Boolean,
        searchQuery: String,
        includeBlocked: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): List<SmsTimeSection> {
        val q = searchQuery.trim()
        val filtered = conversations.filter { conv ->
            val passBlocked = includeBlocked || !conv.isBlocked || q.isNotBlank()
            val passUnread = !unreadOnly || conv.unreadCount > 0
            val passSearch = if (q.isBlank()) {
                true
            } else {
                conv.displayName.contains(q, ignoreCase = true) ||
                    conv.address.contains(q, ignoreCase = true) ||
                    conv.accountAlias?.contains(q, ignoreCase = true) == true ||
                    conv.messages.any { it.body.contains(q, ignoreCase = true) }
            }
            passBlocked && passUnread && passSearch
        }

        if (filtered.isEmpty()) return emptyList()

        val todayStart = startOfDay(nowMillis)
        val yesterdayStart = addDays(todayStart, -1)
        val thisWeekStart = startOfWeek(nowMillis)
        val lastWeekStart = addDays(thisWeekStart, -7)
        val thisMonthStart = startOfMonth(nowMillis)
        val lastMonthStart = addMonths(thisMonthStart, -1)

        val dayTitleFmt = SimpleDateFormat("EEEE d MMMM", spanishLocale)
        val monthYearFmt = SimpleDateFormat("MMMM yyyy", spanishLocale)

        data class SectionKey(
            val id: String,
            val badge: String?,
            val title: String,
            val sortOrder: Long
        )

        val buckets = linkedMapOf<SectionKey, MutableList<SmsConversation>>()

        for (conv in filtered.sortedByDescending { it.latestTimestamp }) {
            val dayStart = startOfDay(conv.latestTimestamp)
            val key = when {
                dayStart == todayStart -> SectionKey(
                    id = "today",
                    badge = "HOY",
                    title = dayTitleFmt.format(Date(dayStart)),
                    sortOrder = Long.MAX_VALUE
                )
                dayStart == yesterdayStart -> SectionKey(
                    id = "yesterday",
                    badge = "AYER",
                    title = dayTitleFmt.format(Date(dayStart)),
                    sortOrder = Long.MAX_VALUE - 1
                )
                dayStart >= thisWeekStart -> SectionKey(
                    id = "day_$dayStart",
                    badge = null,
                    title = dayTitleFmt.format(Date(dayStart)).replaceFirstChar { it.uppercase() },
                    sortOrder = dayStart
                )
                dayStart >= lastWeekStart -> SectionKey(
                    id = "last_week",
                    badge = null,
                    title = "La semana pasada",
                    sortOrder = lastWeekStart
                )
                dayStart >= thisMonthStart -> SectionKey(
                    id = "this_month",
                    badge = null,
                    title = "Este mes",
                    sortOrder = thisMonthStart
                )
                dayStart >= lastMonthStart -> SectionKey(
                    id = "last_month",
                    badge = null,
                    title = "El mes pasado",
                    sortOrder = lastMonthStart
                )
                else -> {
                    val mStart = startOfMonth(dayStart)
                    SectionKey(
                        id = "month_$mStart",
                        badge = null,
                        title = monthYearFmt.format(Date(mStart)).replaceFirstChar { it.uppercase() },
                        sortOrder = mStart
                    )
                }
            }
            buckets.getOrPut(key) { mutableListOf() }.add(conv)
        }

        return buckets.entries
            .sortedByDescending { it.key.sortOrder }
            .map { (key, list) ->
                SmsTimeSection(
                    sectionId = key.id,
                    badge = key.badge,
                    title = key.title,
                    conversations = list
                )
            }
    }

    suspend fun sendSms(
        address: String,
        body: String,
        subscriptionId: Int = -1
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanAddr = address.trim()
        val cleanBody = body.trim()
        if (cleanAddr.isBlank() || cleanBody.isBlank()) return@withContext false
        if (!hasSendSmsPermission()) return@withContext false

        runCatching {
            val smsManager: SmsManager = when {
                subscriptionId > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    context.getSystemService(SmsManager::class.java)
                        ?.createForSubscriptionId(subscriptionId)
                        ?: context.getSystemService(SmsManager::class.java)!!
                }
                subscriptionId > 0 -> {
                    @Suppress("DEPRECATION")
                    SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    context.getSystemService(SmsManager::class.java)!!
                }
                else -> {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
            }

            val parts = smsManager.divideMessage(cleanBody)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(cleanAddr, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(cleanAddr, null, cleanBody, null, null)
            }

            // When DOCPhone is the Default SMS App, Android expects us to persist the sent message ourselves
            if (TelecomHelper.isDefaultSmsApp(context)) {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, cleanAddr)
                    put(Telephony.Sms.BODY, cleanBody)
                    put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.SEEN, 1)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                    if (subscriptionId > 0) {
                        put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                    }
                }
                context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
            }

            SmsEventBus.notifySmsChanged()
            true
        }.onFailure { e ->
            Log.e(TAG, "sendSms failed to $cleanAddr", e)
        }.getOrDefault(false)
    }

    suspend fun markConversationRead(conversation: SmsConversation): Boolean = withContext(Dispatchers.IO) {
        if (conversation.unreadCount == 0) return@withContext true
        if (!TelecomHelper.isDefaultSmsApp(context)) return@withContext false
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            var updated = 0
            conversation.messages.filter { it.isIncoming && !it.isRead }.forEach { msg ->
                updated += context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms._ID} = ?",
                    arrayOf(msg.id.toString())
                )
            }
            if (updated > 0) SmsEventBus.notifySmsChanged()
            updated > 0
        }.getOrDefault(false)
    }

    suspend fun deleteMessage(messageId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!TelecomHelper.isDefaultSmsApp(context)) return@withContext false
        runCatching {
            val count = context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms._ID} = ?",
                arrayOf(messageId.toString())
            )
            if (count > 0) SmsEventBus.notifySmsChanged()
            count > 0
        }.getOrDefault(false)
    }

    suspend fun deleteConversation(conversation: SmsConversation): Boolean = withContext(Dispatchers.IO) {
        if (!TelecomHelper.isDefaultSmsApp(context)) return@withContext false
        runCatching {
            var deleted = 0
            conversation.messages.forEach { msg ->
                deleted += context.contentResolver.delete(
                    Telephony.Sms.CONTENT_URI,
                    "${Telephony.Sms._ID} = ?",
                    arrayOf(msg.id.toString())
                )
            }
            if (deleted > 0) SmsEventBus.notifySmsChanged()
            deleted > 0
        }.getOrDefault(false)
    }

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun addDays(dayStart: Long, delta: Int): Long = Calendar.getInstance().apply {
        timeInMillis = dayStart
        add(Calendar.DAY_OF_YEAR, delta)
    }.timeInMillis

    private fun startOfWeek(millis: Long): Long = Calendar.getInstance(spanishLocale).apply {
        timeInMillis = startOfDay(millis)
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        if (timeInMillis > millis) add(Calendar.DAY_OF_YEAR, -7)
    }.timeInMillis

    private fun startOfMonth(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = startOfDay(millis)
        set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

    private fun addMonths(monthStart: Long, delta: Int): Long = Calendar.getInstance().apply {
        timeInMillis = monthStart
        add(Calendar.MONTH, delta)
    }.timeInMillis

    companion object {
        private const val TAG = "SmsRepository"
        private val timeFmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("es-ES"))
        private val dayDividerFmt = SimpleDateFormat("EEEE, d 'de' MMMM yyyy", Locale.forLanguageTag("es-ES"))
        private val otpRegex = Regex("""(?i)(?:c[oó]digo|code|clave|pin|otp|verificaci[oó]n|token|seguridad)[^\d]{0,20}(\d{4,8})\b""")
        private val standaloneOtpRegex = Regex("""\b(\d{6})\b""")

        fun formatTime(timestamp: Long): String = timeFmt.format(Date(timestamp))

        fun formatDayDivider(timestamp: Long): String =
            dayDividerFmt.format(Date(timestamp)).replaceFirstChar { it.uppercase() }

        /**
         * Canonical key that groups numbers like "+34 600 123 456" and "600123456" into one thread,
         * while preserving alphanumeric SMS senders (e.g. "Correos", "BBVA", "DGT").
         */
        fun canonicalSenderKey(address: String): String {
            val trimmed = address.trim()
            if (trimmed.any { it.isLetter() }) return trimmed.lowercase(Locale.ROOT)
            val digits = T9Matcher.normalizePhone(trimmed).filter { it.isDigit() }
            return if (digits.length >= 9) digits.takeLast(9) else digits.ifBlank { trimmed.lowercase(Locale.ROOT) }
        }

        /**
         * Detects a 4-8 digit OTP / 2FA verification code inside an incoming SMS for 1-tap copy.
         */
        fun extractOtpCode(body: String): String? {
            otpRegex.find(body)?.groupValues?.getOrNull(1)?.let { return it }
            val lower = body.lowercase(Locale.ROOT)
            if (lower.contains("verific") || lower.contains("acceso") || lower.contains("código") ||
                lower.contains("codigo") || lower.contains("clave") || lower.contains("confirm")
            ) {
                standaloneOtpRegex.find(body)?.groupValues?.getOrNull(1)?.let { return it }
            }
            return null
        }
    }
}
