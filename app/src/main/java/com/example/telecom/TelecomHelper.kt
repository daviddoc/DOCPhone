package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.provider.Telephony
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.data.model.SimSlotInfo
import com.example.data.util.T9Matcher

object TelecomHelper {

    fun isDefaultDialer(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                rm?.isRoleHeld(RoleManager.ROLE_DIALER) == true
            } else {
                val tm = context.getSystemService(TelecomManager::class.java)
                tm?.defaultDialerPackage == context.packageName
            }
        }.getOrDefault(false)
    }

    fun createDefaultDialerIntent(context: Context): Intent? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    rm.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                } else null
            } else {
                @Suppress("DEPRECATION")
                Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                    putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
                }
            }
        }.getOrNull()
    }

    fun isCallScreeningActive(context: Context): Boolean {
        if (isDefaultDialer(context)) return true
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun createCallScreeningIntent(context: Context): Intent? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                    rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                } else null
            } else {
                createDefaultDialerIntent(context)
            }
        }.getOrNull()
    }

    fun isDefaultSmsApp(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                rm?.isRoleHeld(RoleManager.ROLE_SMS) == true
            } else {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }
        }.getOrDefault(false)
    }

    fun createDefaultSmsIntent(context: Context): Intent? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    rm.createRequestRoleIntent(RoleManager.ROLE_SMS)
                } else null
            } else {
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
            }
        }.getOrNull()
    }

    fun hasCallPhonePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasReadPhoneStatePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun getActiveSims(context: Context): List<SimSlotInfo> {
        if (!hasReadPhoneStatePermission(context)) return emptyList()
        return runCatching {
            val tm = context.getSystemService(TelecomManager::class.java)
            val handles: List<PhoneAccountHandle> = tm?.callCapablePhoneAccounts.orEmpty()
            val sm = context.getSystemService(SubscriptionManager::class.java)
            val subs = sm?.activeSubscriptionInfoList.orEmpty()

            if (handles.isNotEmpty()) {
                handles.mapIndexed { idx, handle ->
                    val account = tm?.getPhoneAccount(handle)
                    val matchingSub = subs.getOrNull(idx)
                    val displayName = account?.label?.toString()?.takeIf { it.isNotBlank() }
                        ?: matchingSub?.displayName?.toString()?.takeIf { it.isNotBlank() }
                        ?: "SIM ${idx + 1}"
                    val carrier = matchingSub?.carrierName?.toString().orEmpty()
                    SimSlotInfo(
                        id = handle.id,
                        slotIndex = matchingSub?.simSlotIndex ?: idx,
                        displayName = displayName,
                        carrierName = carrier,
                        number = matchingSub?.number.orEmpty(),
                        phoneAccountHandle = handle,
                        subscriptionId = matchingSub?.subscriptionId ?: -1
                    )
                }
            } else {
                subs.mapIndexed { idx, sub ->
                    SimSlotInfo(
                        id = sub.subscriptionId.toString(),
                        slotIndex = sub.simSlotIndex,
                        displayName = sub.displayName?.toString()?.ifBlank { "SIM ${idx + 1}" } ?: "SIM ${idx + 1}",
                        carrierName = sub.carrierName?.toString().orEmpty(),
                        number = sub.number.orEmpty(),
                        phoneAccountHandle = null,
                        subscriptionId = sub.subscriptionId
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun placeCall(
        context: Context,
        phoneNumber: String,
        simSlot: SimSlotInfo? = null
    ): Boolean {
        val cleaned = phoneNumber.trim()
        if (cleaned.isEmpty()) return false
        val uri = Uri.fromParts("tel", cleaned, null)

        return runCatching {
            if (hasCallPhonePermission(context)) {
                val tm = context.getSystemService(TelecomManager::class.java)
                val extras = Bundle().apply {
                    if (simSlot?.phoneAccountHandle != null) {
                        putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, simSlot.phoneAccountHandle)
                    }
                }
                if (tm != null) {
                    tm.placeCall(uri, extras)
                    true
                } else {
                    val intent = Intent(Intent.ACTION_CALL, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }
            } else {
                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(dialIntent)
                true
            }
        }.getOrDefault(false)
    }

    fun openSms(context: Context, phoneNumber: String) {
        val cleaned = phoneNumber.trim()
        if (cleaned.isEmpty()) return
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleaned)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openWhatsApp(context: Context, phoneNumber: String) {
        val digits = T9Matcher.normalizePhone(phoneNumber).removePrefix("+")
        if (digits.isEmpty()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openEmail(context: Context, email: String) {
        if (email.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email.trim())}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openMaps(context: Context, address: String) {
        if (address.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address.trim())}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun syncBlockToSystem(context: Context, phoneNumber: String, block: Boolean) {
        runCatching {
            if (!BlockedNumberContract.canCurrentUserBlockNumbers(context)) return
            if (block) {
                val values = android.content.ContentValues().apply {
                    put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, phoneNumber)
                }
                context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
            } else {
                BlockedNumberContract.unblock(context, phoneNumber)
            }
        }
    }
}
