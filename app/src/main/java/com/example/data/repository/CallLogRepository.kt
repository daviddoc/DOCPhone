package com.example.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.example.data.model.CallDirection
import com.example.data.model.CallRecord
import com.example.data.model.CallTimeSection
import com.example.data.model.ContactItem
import com.example.data.model.DailyCallGroup
import com.example.data.util.T9Matcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class CallLogRepository(private val context: Context) {

    private val spanishLocale = Locale.forLanguageTag("es-ES")

    fun hasReadCallLogPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    fun hasWriteCallLogPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun loadCallRecords(contacts: List<ContactItem>): List<CallRecord> =
        withContext(Dispatchers.IO) {
            if (!hasReadCallLogPermission()) return@withContext emptyList()

            val records = mutableListOf<CallRecord>()
            val resolver = context.contentResolver
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.TYPE
            )

            runCatching {
                resolver.query(
                    CallLog.Calls.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                    val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                    val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                    val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                    val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
                    val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)

                    var count = 0
                    while (cursor.moveToNext() && count < 600) {
                        val id = cursor.getLong(idIdx)
                        val number = cursor.getString(numIdx).orEmpty().ifBlank { "Número oculto" }
                        val normalized = T9Matcher.normalizePhone(number)
                        val cachedName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }
                        val timestamp = cursor.getLong(dateIdx)
                        val duration = cursor.getLong(durIdx)
                        val rawType = cursor.getInt(typeIdx)

                        val direction = when (rawType) {
                            CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                            CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                            CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                            CallLog.Calls.REJECTED_TYPE -> CallDirection.REJECTED
                            CallLog.Calls.BLOCKED_TYPE -> CallDirection.BLOCKED
                            else -> CallDirection.INCOMING
                        }

                        val matchedContact = contacts.firstOrNull { contact ->
                            contact.phones.any { T9Matcher.phonesMatch(it.number, number) }
                        }

                        records.add(
                            CallRecord(
                                id = id,
                                number = number,
                                normalizedNumber = normalized,
                                cachedName = cachedName,
                                contactId = matchedContact?.contactId,
                                lookupKey = matchedContact?.lookupKey,
                                displayName = matchedContact?.displayName ?: cachedName ?: number,
                                accountAlias = matchedContact?.primaryAccountAlias,
                                timestamp = timestamp,
                                durationSeconds = duration,
                                direction = direction
                            )
                        )
                        count++
                    }
                }
            }
            records
        }

    suspend fun deleteCallRecord(callId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasWriteCallLogPermission()) return@withContext false
        runCatching {
            context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} = ?",
                arrayOf(callId.toString())
            ) > 0
        }.getOrDefault(false)
    }

    /**
     * Groups call records into logical Spanish editorial sections:
     * - HOY · lunes 15 diciembre
     * - AYER · domingo 14 diciembre
     * - Individual days earlier this week (e.g., sábado 13 diciembre)
     * - La semana pasada
     * - Este mes
     * - El mes pasado
     * - Earlier months (e.g., octubre 2026)
     *
     * Within each calendar day, calls with the same contact/number are collapsed into one DailyCallGroup.
     */
    fun buildGroupedSections(
        records: List<CallRecord>,
        missedOnly: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CallTimeSection> {
        val filtered = if (missedOnly) {
            records.filter { it.direction == CallDirection.MISSED || it.direction == CallDirection.REJECTED }
        } else {
            records
        }
        if (filtered.isEmpty()) return emptyList()

        val todayStart = startOfDay(nowMillis)
        val yesterdayStart = addDays(todayStart, -1)
        val thisWeekStart = startOfWeek(nowMillis)
        val lastWeekStart = addDays(thisWeekStart, -7)
        val thisMonthStart = startOfMonth(nowMillis)
        val lastMonthStart = addMonths(thisMonthStart, -1)

        val dayTitleFmt = SimpleDateFormat("EEEE d MMMM", spanishLocale)
        val shortDateFmt = SimpleDateFormat("d MMM", spanishLocale)
        val monthYearFmt = SimpleDateFormat("MMMM yyyy", spanishLocale)

        data class SectionKey(
            val id: String,
            val badge: String?,
            val title: String,
            val sortOrder: Long
        )

        val buckets = linkedMapOf<SectionKey, MutableList<CallRecord>>()

        for (call in filtered) {
            val callDayStart = startOfDay(call.timestamp)
            val key = when {
                callDayStart >= todayStart -> SectionKey(
                    id = "today",
                    badge = "HOY",
                    title = dayTitleFmt.format(Date(callDayStart)),
                    sortOrder = Long.MAX_VALUE
                )
                callDayStart >= yesterdayStart -> SectionKey(
                    id = "yesterday",
                    badge = "AYER",
                    title = dayTitleFmt.format(Date(callDayStart)),
                    sortOrder = Long.MAX_VALUE - 1
                )
                callDayStart >= thisWeekStart -> SectionKey(
                    id = "week_day_$callDayStart",
                    badge = null,
                    title = dayTitleFmt.format(Date(callDayStart)),
                    sortOrder = callDayStart
                )
                callDayStart >= lastWeekStart -> SectionKey(
                    id = "last_week",
                    badge = null,
                    title = "La semana pasada",
                    sortOrder = lastWeekStart
                )
                callDayStart >= thisMonthStart -> SectionKey(
                    id = "this_month",
                    badge = null,
                    title = "Este mes",
                    sortOrder = thisMonthStart
                )
                callDayStart >= lastMonthStart -> SectionKey(
                    id = "last_month",
                    badge = null,
                    title = "El mes pasado",
                    sortOrder = lastMonthStart
                )
                else -> {
                    val mStart = startOfMonth(callDayStart)
                    SectionKey(
                        id = "month_$mStart",
                        badge = null,
                        title = monthYearFmt.format(Date(mStart)),
                        sortOrder = mStart
                    )
                }
            }
            buckets.getOrPut(key) { mutableListOf() }.add(call)
        }

        return buckets.entries
            .sortedByDescending { it.key.sortOrder }
            .map { (secKey, secCalls) ->
                // Group calls by (calendarDay, identity) so each row summarizes one day for one contact
                val groupedByDayAndContact = linkedMapOf<String, MutableList<CallRecord>>()
                for (call in secCalls) {
                    val dayStart = startOfDay(call.timestamp)
                    val identity = call.lookupKey ?: call.normalizedNumber.takeLast(9).ifBlank { call.number }
                    val gKey = "${dayStart}_$identity"
                    groupedByDayAndContact.getOrPut(gKey) { mutableListOf() }.add(call)
                }

                val groups = groupedByDayAndContact.map { (gKey, dayCalls) ->
                    val sortedCalls = dayCalls.sortedByDescending { it.timestamp }
                    val latest = sortedCalls.first()
                    val dayStart = startOfDay(latest.timestamp)
                    val dateLabel = when {
                        dayStart >= todayStart -> "Hoy"
                        dayStart >= yesterdayStart -> "Ayer"
                        else -> shortDateFmt.format(Date(dayStart))
                    }
                    DailyCallGroup(
                        groupId = gKey,
                        contactId = latest.contactId,
                        lookupKey = latest.lookupKey,
                        displayName = latest.displayName,
                        number = latest.number,
                        accountAlias = latest.accountAlias,
                        dayStartMillis = dayStart,
                        dateShortLabel = dateLabel,
                        calls = sortedCalls,
                        latestTimestamp = latest.timestamp,
                        hasMissed = sortedCalls.any { it.direction == CallDirection.MISSED }
                    )
                }.sortedByDescending { it.latestTimestamp }

                CallTimeSection(
                    sectionId = secKey.id,
                    badge = secKey.badge,
                    title = secKey.title,
                    groups = groups
                )
            }
    }

    fun getCallsForContact(allCalls: List<CallRecord>, contact: ContactItem): List<CallRecord> {
        return allCalls.filter { record ->
            record.contactId == contact.contactId ||
                contact.phones.any { T9Matcher.phonesMatch(it.number, record.number) }
        }.sortedByDescending { it.timestamp }
    }

    fun getCallsForNumber(allCalls: List<CallRecord>, number: String): List<CallRecord> {
        return allCalls.filter { T9Matcher.phonesMatch(it.number, number) }
            .sortedByDescending { it.timestamp }
    }

    companion object {
        fun formatTime(timestamp: Long): String {
            val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("es-ES"))
            return fmt.format(Date(timestamp))
        }

        fun formatFullDateTime(timestamp: Long): String {
            val fmt = SimpleDateFormat("EEE d MMM · HH:mm", Locale.forLanguageTag("es-ES"))
            return fmt.format(Date(timestamp))
        }

        fun formatDuration(seconds: Long): String {
            if (seconds <= 0L) return "0 s"
            val mins = seconds / 60
            val secs = seconds % 60
            val hours = mins / 60
            val remMins = mins % 60
            return when {
                hours > 0 -> String.format(Locale.US, "%dh %02dm", hours, remMins)
                mins > 0 -> String.format(Locale.US, "%dm %02ds", mins, secs)
                else -> "${secs} s"
            }
        }

        fun formatCallSummaryLine(group: DailyCallGroup): String {
            val times = group.calls
                .take(4)
                .joinToString(", ") { "${it.direction.symbol} ${formatTime(it.timestamp)}" }
            val extra = if (group.calls.size > 4) "…" else ""
            return "${group.dateShortLabel} · $times$extra (${group.callCount})"
        }

        private fun startOfDay(millis: Long): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = millis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        private fun startOfWeek(millis: Long): Long {
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                timeInMillis = startOfDay(millis)
                set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                if (timeInMillis > millis) add(Calendar.WEEK_OF_YEAR, -1)
            }
            return cal.timeInMillis
        }

        private fun startOfMonth(millis: Long): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = startOfDay(millis)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            return cal.timeInMillis
        }

        private fun addDays(millis: Long, days: Int): Long {
            return Calendar.getInstance().apply {
                timeInMillis = millis
                add(Calendar.DAY_OF_YEAR, days)
            }.timeInMillis
        }

        private fun addMonths(millis: Long, months: Int): Long {
            return Calendar.getInstance().apply {
                timeInMillis = millis
                add(Calendar.MONTH, months)
            }.timeInMillis
        }
    }
}
