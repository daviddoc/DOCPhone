package com.example.sms

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object SmsEventBus {
    private val _smsChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val smsChanged: SharedFlow<Unit> = _smsChanged.asSharedFlow()

    fun notifySmsChanged() {
        _smsChanged.tryEmit(Unit)
    }
}
