package com.example.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

enum class CallPhase {
    RINGING,
    DIALING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED
}

data class ActiveCallUiState(
    val phoneNumber: String = "",
    val contactName: String = "Desconocido",
    val accountName: String = "SIN CUENTA",
    val categoryLabel: String = "",
    val photoUri: String? = null,
    val organization: String = "",
    val jobTitle: String = "",
    val notes: String = "",
    val email: String = "",
    val address: String = "",
    val simLabel: String? = null,
    val phase: CallPhase = CallPhase.RINGING,
    val connectedAtMillis: Long? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isSpamFlagged: Boolean = false
)

object ActiveCallManager {

    private var serviceRef: WeakReference<InCallService>? = null
    private var currentCall: Call? = null

    private val _callState = MutableStateFlow<ActiveCallUiState?>(null)
    val callState: StateFlow<ActiveCallUiState?> = _callState.asStateFlow()

    fun attachService(service: InCallService) {
        serviceRef = WeakReference(service)
    }

    fun detachService() {
        serviceRef = null
    }

    fun setCall(
        call: Call,
        number: String,
        contactName: String,
        accountName: String,
        categoryLabel: String,
        simLabel: String?,
        isSpam: Boolean
    ) {
        currentCall = call
        val phase = mapTelecomState(call.state)
        _callState.value = ActiveCallUiState(
            phoneNumber = number,
            contactName = contactName,
            accountName = accountName,
            categoryLabel = categoryLabel,
            simLabel = simLabel,
            phase = phase,
            connectedAtMillis = if (phase == CallPhase.ACTIVE) System.currentTimeMillis() else null,
            isSpamFlagged = isSpam
        )
    }

    fun updateCallerIdentity(
        contactName: String,
        accountName: String,
        categoryLabel: String,
        isSpam: Boolean,
        photoUri: String? = null,
        organization: String = "",
        jobTitle: String = "",
        notes: String = "",
        email: String = "",
        address: String = ""
    ) {
        _callState.update { current ->
            current?.copy(
                contactName = contactName,
                accountName = accountName,
                categoryLabel = categoryLabel,
                photoUri = photoUri,
                organization = organization,
                jobTitle = jobTitle,
                notes = notes,
                email = email,
                address = address,
                isSpamFlagged = isSpam
            )
        }
    }

    fun updateCallState(call: Call, state: Int) {
        if (currentCall != call) return
        val phase = mapTelecomState(state)
        _callState.update { current ->
            current?.copy(
                phase = phase,
                connectedAtMillis = when {
                    phase == CallPhase.ACTIVE && current.connectedAtMillis == null -> System.currentTimeMillis()
                    else -> current.connectedAtMillis
                }
            )
        }
    }

    fun updateAudioState(audioState: CallAudioState) {
        _callState.update { current ->
            current?.copy(
                isMuted = audioState.isMuted,
                isSpeakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER
            )
        }
    }

    fun clearCall(call: Call) {
        if (currentCall == call) {
            currentCall = null
            _callState.value = null
        }
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun hangup() {
        val call = currentCall ?: return
        if (call.state == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }

    fun toggleMute() {
        val service = serviceRef?.get() ?: return
        val next = !(_callState.value?.isMuted ?: false)
        service.setMuted(next)
        _callState.update { it?.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val service = serviceRef?.get() ?: return
        val nextSpeaker = !(_callState.value?.isSpeakerOn ?: false)
        @Suppress("DEPRECATION")
        service.setAudioRoute(
            if (nextSpeaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE
        )
        _callState.update { it?.copy(isSpeakerOn = nextSpeaker) }
    }

    fun playDtmf(digit: Char) {
        val call = currentCall ?: return
        call.playDtmfTone(digit)
        call.stopDtmfTone()
    }

    private fun mapTelecomState(state: Int): CallPhase = when (state) {
        Call.STATE_RINGING -> CallPhase.RINGING
        Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_NEW -> CallPhase.DIALING
        Call.STATE_ACTIVE -> CallPhase.ACTIVE
        Call.STATE_HOLDING -> CallPhase.HOLDING
        Call.STATE_DISCONNECTING -> CallPhase.DISCONNECTING
        Call.STATE_DISCONNECTED -> CallPhase.DISCONNECTED
        else -> CallPhase.DIALING
    }
}
