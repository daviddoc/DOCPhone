package com.example.telecom

import android.telecom.Call
import android.telecom.CallScreeningService
import com.example.data.local.InkPhoneDatabase
import com.example.data.prefs.PreferencesRepository
import com.example.data.util.T9Matcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class InkCallScreeningService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        scope.launch {
            val prefs = PreferencesRepository(applicationContext).preferencesFlow.first()
            val blockedList = InkPhoneDatabase.getInstance(applicationContext).dao().getAllBlockedNumbers()
            val isBlocked = blockedList.any { T9Matcher.phonesMatch(it.normalizedNumber, number) }

            val response = if (isBlocked && prefs.autoRejectBlocked) {
                CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipCallLog(false)
                    .setSkipNotification(true)
                    .build()
            } else {
                CallResponse.Builder()
                    .setDisallowCall(false)
                    .build()
            }
            respondToCall(callDetails, response)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
