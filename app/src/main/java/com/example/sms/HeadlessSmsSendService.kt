package com.example.sms

import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log
import com.example.telecom.TelecomHelper

/**
 * Required Service for Android Default SMS App (RoleManager.ROLE_SMS) eligibility.
 * Also handles quick "Respond via SMS" actions from Android Telecom incoming calls.
 */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE") {
            val recipient = intent.data?.schemeSpecificPart
                ?.substringBefore("?")
                ?.trim()
                .orEmpty()
            val message = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
            if (recipient.isNotBlank() && message.isNotBlank()) {
                runCatching {
                    val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        getSystemService(SmsManager::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        SmsManager.getDefault()
                    }
                    val parts = smsManager.divideMessage(message)
                    if (parts.size > 1) {
                        smsManager.sendMultipartTextMessage(recipient, null, parts, null, null)
                    } else {
                        smsManager.sendTextMessage(recipient, null, message, null, null)
                    }
                    if (TelecomHelper.isDefaultSmsApp(applicationContext)) {
                        val values = ContentValues().apply {
                            put(Telephony.Sms.ADDRESS, recipient)
                            put(Telephony.Sms.BODY, message)
                            put(Telephony.Sms.DATE, System.currentTimeMillis())
                            put(Telephony.Sms.READ, 1)
                            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                        }
                        contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
                    }
                    SmsEventBus.notifySmsChanged()
                }.onFailure { e ->
                    Log.e("HeadlessSmsSendService", "Failed sending quick SMS", e)
                }
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
