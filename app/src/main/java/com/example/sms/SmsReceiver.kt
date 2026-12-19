package com.example.sms

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.data.local.InkPhoneDatabase
import com.example.data.repository.ContactsRepository
import com.example.data.util.T9Matcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles Telephony.Sms.Intents.SMS_DELIVER_ACTION when DOCPhone is set as the Default SMS App.
 * Concatenates multipart SMS PDUs, stores them in the Android SMS Provider, respects blocked numbers,
 * posts a notification, and emits a live refresh event.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val subId = intent.getIntExtra("subscription", -1)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Group multipart PDUs by originating address
                val grouped = linkedMapOf<String, MutableList<android.telephony.SmsMessage>>()
                for (msg in messages) {
                    val addr = msg.displayOriginatingAddress?.trim().orEmpty().ifBlank { "Desconocido" }
                    grouped.getOrPut(addr) { mutableListOf() }.add(msg)
                }

                val db = InkPhoneDatabase.getInstance(appContext)
                val blockedList = db.dao().getAllBlockedNumbers()
                val contactsRepo = ContactsRepository(appContext, db.dao())
                val contacts = runCatching { contactsRepo.loadContactsAndAccounts().first }.getOrDefault(emptyList())

                for ((address, parts) in grouped) {
                    val fullBody = parts.joinToString("") { it.displayMessageBody.orEmpty() }
                    val timestamp = parts.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
                    val isBlocked = blockedList.any { T9Matcher.phonesMatch(it.normalizedNumber, address) }

                    // Insert into Android Telephony SMS Inbox (only allowed when Default SMS App)
                    runCatching {
                        val values = ContentValues().apply {
                            put(Telephony.Sms.ADDRESS, address)
                            put(Telephony.Sms.BODY, fullBody)
                            put(Telephony.Sms.DATE, timestamp)
                            put(Telephony.Sms.DATE_SENT, timestamp)
                            put(Telephony.Sms.READ, if (isBlocked) 1 else 0)
                            put(Telephony.Sms.SEEN, if (isBlocked) 1 else 0)
                            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                            if (subId >= 0) {
                                put(Telephony.Sms.SUBSCRIPTION_ID, subId)
                            }
                        }
                        appContext.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
                    }.onFailure { e ->
                        Log.e("SmsReceiver", "Failed inserting incoming SMS", e)
                    }

                    if (!isBlocked) {
                        val matchedName = contacts.firstOrNull { c ->
                            c.phones.any { T9Matcher.phonesMatch(it.number, address) }
                        }?.displayName ?: address
                        SmsNotificationHelper.showIncomingSmsNotification(
                            context = appContext,
                            senderAddress = address,
                            senderTitle = matchedName,
                            body = fullBody
                        )
                    }
                }
                SmsEventBus.notifySmsChanged()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
