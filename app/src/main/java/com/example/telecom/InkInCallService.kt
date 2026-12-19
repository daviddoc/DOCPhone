package com.example.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.example.data.local.InkPhoneDatabase
import com.example.data.repository.ContactsRepository
import com.example.data.util.T9Matcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class InkInCallService : InCallService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            ActiveCallManager.updateCallState(call, state)
            if (state == Call.STATE_DISCONNECTED) {
                call.unregisterCallback(this)
                ActiveCallManager.clearCall(call)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ActiveCallManager.attachService(this)
    }

    override fun onDestroy() {
        ActiveCallManager.detachService()
        scope.cancel()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        call.registerCallback(callCallback)

        val number = call.details?.handle?.schemeSpecificPart.orEmpty().ifBlank { "Número oculto" }
        val simLabel = resolveSimLabel(call)

        ActiveCallManager.setCall(
            call = call,
            number = number,
            contactName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() } ?: number,
            accountName = "SIN CUENTA",
            categoryLabel = "",
            simLabel = simLabel,
            isSpam = false
        )

        // Launch custom monochrome InCallActivity immediately (supports lock screen)
        val intent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)

        // Resolve full contact + Account Alias + extra fields asynchronously
        scope.launch {
            runCatching {
                val db = InkPhoneDatabase.getInstance(applicationContext)
                val contactsRepo = ContactsRepository(applicationContext, db.dao())
                val (contacts, _) = contactsRepo.loadContactsAndAccounts()
                val matched = contacts.firstOrNull { contact ->
                    contact.phones.any { T9Matcher.phonesMatch(it.number, number) }
                }
                val normalized = T9Matcher.normalizePhone(number)
                val isBlocked = db.dao().getAllBlockedNumbers().any {
                    T9Matcher.phonesMatch(it.normalizedNumber, normalized)
                }

                if (matched != null) {
                    ActiveCallManager.updateCallerIdentity(
                        contactName = matched.displayName,
                        accountName = matched.primaryAccountAlias.uppercase(),
                        categoryLabel = matched.categoryNames.joinToString(" · "),
                        isSpam = isBlocked,
                        photoUri = matched.photoUri,
                        organization = matched.organization,
                        jobTitle = matched.jobTitle,
                        notes = matched.notes,
                        email = matched.emails.firstOrNull()?.address.orEmpty(),
                        address = matched.address
                    )
                } else {
                    ActiveCallManager.updateCallerIdentity(
                        contactName = number,
                        accountName = if (isBlocked) "POSIBLE SPAM" else "NO GUARDADO",
                        categoryLabel = "",
                        isSpam = isBlocked
                    )
                }
            }
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        ActiveCallManager.clearCall(call)
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        ActiveCallManager.updateAudioState(audioState)
    }

    private fun resolveSimLabel(call: Call): String? {
        val handle = call.details?.accountHandle ?: return null
        val sims = TelecomHelper.getActiveSims(applicationContext)
        if (sims.size <= 1) return null
        return sims.firstOrNull { it.id == handle.id }?.displayName
    }
}
