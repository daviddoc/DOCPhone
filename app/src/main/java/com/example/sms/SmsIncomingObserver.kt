package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Lightweight observer for SMS_RECEIVED when DOCPhone is not yet the default SMS app,
 * so the Messages tab refreshes automatically when a new SMS arrives.
 */
class SmsIncomingObserver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            SmsEventBus.notifySmsChanged()
        }
    }
}
