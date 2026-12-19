package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Required BroadcastReceiver for Android Default SMS App (RoleManager.ROLE_SMS) eligibility.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SmsEventBus.notifySmsChanged()
    }
}
