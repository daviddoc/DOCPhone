package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccountConfigEntity
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.InkPhoneDatabase
import com.example.data.model.AccountProfile
import com.example.data.model.CallDirection
import com.example.data.model.CallRecord
import com.example.data.model.CallTimeSection
import com.example.data.model.CategoryInfo
import com.example.data.model.ContactDraft
import com.example.data.model.ContactItem
import com.example.data.model.SimSlotInfo
import com.example.data.model.SmsConversation
import com.example.data.model.SmsTimeSection
import com.example.data.prefs.InCallExtraField
import com.example.data.prefs.PreferencesRepository
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserPreferences
import com.example.data.repository.CallLogRepository
import com.example.data.repository.ContactsRepository
import com.example.data.repository.SaveContactResult
import com.example.data.repository.SmsRepository
import com.example.data.util.T9Matcher
import com.example.data.util.VCardCodec
import com.example.designsystem.InkFontOption
import com.example.designsystem.InkShapeStyle
import com.example.sms.SmsEventBus
import com.example.telecom.TelecomHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class PhoneUiState(
    val contacts: List<ContactItem> = emptyList(),
    val accounts: List<AccountProfile> = emptyList(),
    val categories: List<CategoryInfo> = emptyList(),
    val allCallRecords: List<CallRecord> = emptyList(),
    val recentSections: List<CallTimeSection> = emptyList(),
    val smsConversations: List<SmsConversation> = emptyList(),
    val smsSections: List<SmsTimeSection> = emptyList(),
    val blockedNumbers: List<BlockedNumberEntity> = emptyList(),
    val activeSims: List<SimSlotInfo> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val isDefaultDialer: Boolean = false,
    val isDefaultSmsApp: Boolean = false,
    val isCallScreeningActive: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasCallLogPermission: Boolean = false,
    val hasCallPhonePermission: Boolean = false,
    val hasSmsPermission: Boolean = false,
    val isLoading: Boolean = false,
    val recentsMissedOnly: Boolean = false,
    val smsSearchQuery: String = "",
    val smsUnreadOnly: Boolean = false,
    val contactSearchQuery: String = "",
    val selectedAccountKey: String? = null,
    val selectedCategoryId: Long? = null,
    val selectedContactIds: Set<Long> = emptySet(),
    val dialerInput: String = "",
    val pendingSimChoiceNumber: String? = null,
    val snackbarMessage: String? = null
) {
    val favoriteContacts: List<ContactItem>
        get() = contacts.filter { it.isStarred }

    val enabledAccounts: List<AccountProfile>
        get() = accounts.filter { it.isEnabled }

    val missedCallsCount: Int
        get() = allCallRecords.count { it.direction == CallDirection.MISSED || it.direction == CallDirection.REJECTED }

    val unreadSmsConversationsCount: Int
        get() = smsConversations.count { !it.isBlocked && it.unreadCount > 0 }

    val filteredContacts: List<ContactItem>
        get() = contacts.filter { contact ->
            val matchesSearch = T9Matcher.matchesTextQuery(contact, contactSearchQuery)
            val matchesAccount = selectedAccountKey == null ||
                contact.accounts.any { it.accountKey == selectedAccountKey }
            val matchesCategory = selectedCategoryId == null ||
                selectedCategoryId in contact.categoryIds
            matchesSearch && matchesAccount && matchesCategory
        }

    val t9DialerMatches: List<ContactItem>
        get() = if (dialerInput.isBlank()) {
            emptyList()
        } else {
            contacts.filter { T9Matcher.matchesDialQuery(it, dialerInput) }.take(8)
        }

    val isSelectionMode: Boolean get() = selectedContactIds.isNotEmpty()
}

class PhoneViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = InkPhoneDatabase.getInstance(appContext)
    private val dao = db.dao()
    val contactsRepo = ContactsRepository(appContext, dao)
    val callLogRepo = CallLogRepository(appContext)
    val smsRepo = SmsRepository(appContext)
    private val prefsRepo = PreferencesRepository(appContext)

    private val _uiState = MutableStateFlow(PhoneUiState())
    val uiState: StateFlow<PhoneUiState> = _uiState.asStateFlow()

    init {
        observeLocalStores()
        observeSmsEvents()
        refreshAll()
    }

    private fun observeSmsEvents() {
        viewModelScope.launch {
            SmsEventBus.smsChanged.collect {
                refreshAllInternal()
            }
        }
    }

    private fun observeLocalStores() {
        viewModelScope.launch {
            combine(
                prefsRepo.preferencesFlow,
                dao.observeCategories(),
                dao.observeBlockedNumbers()
            ) { prefs, cats, blocked ->
                Triple(prefs, cats, blocked)
            }.collect { (prefs, cats, blocked) ->
                _uiState.update { state ->
                    state.copy(
                        preferences = prefs,
                        categories = cats.map { CategoryInfo(it.id, it.name, it.ringtoneUri, it.ringtoneTitle) },
                        blockedNumbers = blocked
                    )
                }
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            refreshAllInternal()
        }
    }

    private suspend fun refreshAllInternal() {
        _uiState.update { it.copy(isLoading = true) }
        runCatching {
            val hasContacts = contactsRepo.hasReadContactsPermission()
            val hasCallLog = callLogRepo.hasReadCallLogPermission()
            val hasCallPhone = TelecomHelper.hasCallPhonePermission(appContext)
            val hasSms = smsRepo.hasReadSmsPermission()
            val isDefault = TelecomHelper.isDefaultDialer(appContext)
            val isDefaultSms = TelecomHelper.isDefaultSmsApp(appContext)
            val isCallScreening = TelecomHelper.isCallScreeningActive(appContext)
            val sims = TelecomHelper.getActiveSims(appContext)

            val (contacts, accounts) = contactsRepo.loadContactsAndAccounts()
            val calls = callLogRepo.loadCallRecords(contacts)
            val missedOnly = _uiState.value.recentsMissedOnly
            val sections = callLogRepo.buildGroupedSections(calls, missedOnly)

            val blocked = dao.getAllBlockedNumbers()
            val smsConversations = smsRepo.loadConversations(contacts, blocked)
            val smsSections = smsRepo.buildGroupedSections(
                conversations = smsConversations,
                unreadOnly = _uiState.value.smsUnreadOnly,
                searchQuery = _uiState.value.smsSearchQuery
            )

            _uiState.update { state ->
                state.copy(
                    contacts = contacts,
                    accounts = accounts,
                    allCallRecords = calls,
                    recentSections = sections,
                    smsConversations = smsConversations,
                    smsSections = smsSections,
                    activeSims = sims,
                    isDefaultDialer = isDefault,
                    isDefaultSmsApp = isDefaultSms,
                    isCallScreeningActive = isCallScreening,
                    hasContactsPermission = hasContacts,
                    hasCallLogPermission = hasCallLog,
                    hasCallPhonePermission = hasCallPhone,
                    hasSmsPermission = hasSms,
                    isLoading = false
                )
            }
        }.onFailure { e ->
            android.util.Log.e("PhoneViewModel", "refreshAllInternal failed", e)
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // --- Recents ---
    fun setRecentsMissedOnly(missedOnly: Boolean) {
        _uiState.update { state ->
            state.copy(
                recentsMissedOnly = missedOnly,
                recentSections = callLogRepo.buildGroupedSections(state.allCallRecords, missedOnly)
            )
        }
    }

    fun deleteCallRecord(callId: Long) {
        viewModelScope.launch {
            if (callLogRepo.deleteCallRecord(callId)) {
                refreshAll()
                postMessage("Registro eliminado")
            } else {
                postMessage("Sin permiso para modificar el registro de llamadas")
            }
        }
    }

    // --- SMS Messages ---
    fun setSmsSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                smsSearchQuery = query,
                smsSections = smsRepo.buildGroupedSections(
                    conversations = state.smsConversations,
                    unreadOnly = state.smsUnreadOnly,
                    searchQuery = query
                )
            )
        }
    }

    fun setSmsUnreadOnly(unreadOnly: Boolean) {
        _uiState.update { state ->
            state.copy(
                smsUnreadOnly = unreadOnly,
                smsSections = smsRepo.buildGroupedSections(
                    conversations = state.smsConversations,
                    unreadOnly = unreadOnly,
                    searchQuery = state.smsSearchQuery
                )
            )
        }
    }

    fun sendSms(address: String, body: String, subscriptionId: Int = -1) {
        viewModelScope.launch {
            if (!smsRepo.hasSendSmsPermission()) {
                postMessage("Concede permiso de SMS para enviar mensajes")
                return@launch
            }
            val ok = smsRepo.sendSms(address, body, subscriptionId)
            if (ok) {
                refreshAllInternal()
                postMessage("SMS enviado")
            } else {
                postMessage("No se pudo enviar el SMS. Revisa el número y permisos.")
            }
        }
    }

    fun markSmsConversationRead(conversation: SmsConversation) {
        viewModelScope.launch {
            if (smsRepo.markConversationRead(conversation)) {
                refreshAllInternal()
            }
        }
    }

    fun deleteSmsMessage(messageId: Long) {
        viewModelScope.launch {
            if (!TelecomHelper.isDefaultSmsApp(appContext)) {
                postMessage("Activa DOCPhone como app de SMS predeterminada para eliminar mensajes")
                return@launch
            }
            if (smsRepo.deleteMessage(messageId)) {
                refreshAllInternal()
                postMessage("Mensaje eliminado")
            } else {
                postMessage("No se pudo eliminar el mensaje")
            }
        }
    }

    fun deleteSmsConversation(conversation: SmsConversation, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            if (!TelecomHelper.isDefaultSmsApp(appContext)) {
                postMessage("Activa DOCPhone como app de SMS predeterminada para eliminar hilos")
                return@launch
            }
            if (smsRepo.deleteConversation(conversation)) {
                refreshAllInternal()
                postMessage("Conversación eliminada")
                onDone()
            } else {
                postMessage("No se pudo eliminar la conversación")
            }
        }
    }

    // --- Contacts filtering & batch selection ---
    fun setContactSearchQuery(query: String) {
        _uiState.update { it.copy(contactSearchQuery = query) }
    }

    fun setSelectedAccountFilter(accountKey: String?) {
        _uiState.update { it.copy(selectedAccountKey = accountKey) }
    }

    fun setSelectedCategoryFilter(categoryId: Long?) {
        _uiState.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun toggleContactSelection(contactId: Long) {
        _uiState.update { state ->
            val next = state.selectedContactIds.toMutableSet()
            if (!next.add(contactId)) next.remove(contactId)
            state.copy(selectedContactIds = next)
        }
    }

    fun selectAllFilteredContacts() {
        _uiState.update { state ->
            state.copy(selectedContactIds = state.filteredContacts.map { it.contactId }.toSet())
        }
    }

    fun clearContactSelection() {
        _uiState.update { it.copy(selectedContactIds = emptySet()) }
    }

    // --- Contact CRUD & Batch Ops ---
    fun toggleFavorite(contact: ContactItem) {
        viewModelScope.launch {
            val next = !contact.isStarred
            if (contactsRepo.toggleStarred(contact.contactId, next)) {
                refreshAll()
                postMessage(if (next) "Añadido a favoritos" else "Quitado de favoritos")
            } else {
                postMessage("Concede permiso de escritura de contactos")
            }
        }
    }

    fun saveContact(draft: ContactDraft, onComplete: (SaveContactResult) -> Unit = {}) {
        viewModelScope.launch {
            val result = contactsRepo.saveContact(draft)
            if (result.success) {
                refreshAllInternal()
                postMessage(if (draft.editingContactId == null) "Contacto creado" else "Contacto actualizado")
            } else {
                postMessage(result.message ?: "No se pudo guardar el contacto. Revisa los permisos.")
            }
            onComplete(result)
        }
    }

    fun deleteContacts(contacts: List<ContactItem>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val count = contactsRepo.deleteContacts(contacts)
            clearContactSelection()
            refreshAll()
            postMessage(if (count == 1) "Contacto eliminado" else "$count contactos eliminados")
            onDone()
        }
    }

    fun moveContactsToAccount(contacts: List<ContactItem>, targetAccount: AccountProfile) {
        viewModelScope.launch {
            val count = contactsRepo.moveContactsToAccount(contacts, targetAccount)
            clearContactSelection()
            refreshAll()
            postMessage("$count contacto(s) movido(s) a ${targetAccount.displayAlias}")
        }
    }

    fun assignCategoriesToContacts(contacts: List<ContactItem>, categoryIds: Set<Long>) {
        viewModelScope.launch {
            contactsRepo.assignCategoriesToContacts(contacts, categoryIds)
            clearContactSelection()
            refreshAll()
            postMessage("Categorías actualizadas")
        }
    }

    fun applyIndividualRingtoneToContacts(contacts: List<ContactItem>, ringtoneUri: String?) {
        viewModelScope.launch {
            val title = ringtoneUri?.let { contactsRepo.getRingtoneTitle(it) }
            contactsRepo.setIndividualRingtoneForContacts(contacts, ringtoneUri, title)
            clearContactSelection()
            refreshAll()
            postMessage(if (ringtoneUri == null) "Tono individual restablecido" else "Tono aplicado: $title")
        }
    }

    // --- Dialer & Calling ---
    fun setDialerInput(value: String) {
        _uiState.update { it.copy(dialerInput = value) }
    }

    fun appendDialerChar(ch: String) {
        _uiState.update { it.copy(dialerInput = it.dialerInput + ch) }
    }

    fun backspaceDialer() {
        _uiState.update { state ->
            if (state.dialerInput.isEmpty()) state
            else state.copy(dialerInput = state.dialerInput.dropLast(1))
        }
    }

    fun clearDialer() {
        _uiState.update { it.copy(dialerInput = "") }
    }

    fun initiateCall(number: String, explicitSim: SimSlotInfo? = null) {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return

        val state = _uiState.value
        val sims = state.activeSims
        if (explicitSim == null && sims.size > 1) {
            when (state.preferences.preferredSimId) {
                UserPreferences.SIM_ASK_ALWAYS -> {
                    _uiState.update { it.copy(pendingSimChoiceNumber = cleaned) }
                    return
                }
                else -> {
                    val preferred = sims.firstOrNull { it.id == state.preferences.preferredSimId }
                    TelecomHelper.placeCall(appContext, cleaned, preferred)
                    return
                }
            }
        }
        TelecomHelper.placeCall(appContext, cleaned, explicitSim)
    }

    fun confirmSimChoice(sim: SimSlotInfo) {
        val number = _uiState.value.pendingSimChoiceNumber ?: return
        _uiState.update { it.copy(pendingSimChoiceNumber = null) }
        TelecomHelper.placeCall(appContext, number, sim)
    }

    fun dismissSimChoice() {
        _uiState.update { it.copy(pendingSimChoiceNumber = null) }
    }

    // --- Account Management ---
    fun updateAccount(accountKey: String, newAlias: String, ringtoneUri: String?) {
        viewModelScope.launch {
            val existing = dao.getAllAccountConfigs().firstOrNull { it.accountKey == accountKey } ?: return@launch
            val title = ringtoneUri?.let { contactsRepo.getRingtoneTitle(it) }
            dao.upsertAccountConfig(
                existing.copy(
                    displayAlias = newAlias.trim().ifBlank { existing.displayAlias },
                    ringtoneUri = ringtoneUri,
                    ringtoneTitle = title
                )
            )
            contactsRepo.syncAllContactRingtones()
            refreshAll()
            postMessage("Cuenta actualizada")
        }
    }

    fun createCustomAccount(alias: String, ringtoneUri: String? = null) {
        val cleanAlias = alias.trim()
        if (cleanAlias.isBlank()) return
        viewModelScope.launch {
            val key = "custom|${UUID.randomUUID().toString().take(8)}"
            val title = ringtoneUri?.let { contactsRepo.getRingtoneTitle(it) }
            dao.upsertAccountConfig(
                AccountConfigEntity(
                    accountKey = key,
                    rawType = "com.docphone.custom",
                    rawName = cleanAlias,
                    displayAlias = cleanAlias,
                    isCustomLocal = true,
                    ringtoneUri = ringtoneUri,
                    ringtoneTitle = title
                )
            )
            refreshAll()
            postMessage("Cuenta «$cleanAlias» creada")
        }
    }

    fun toggleAccountEnabled(accountKey: String, enabled: Boolean) {
        viewModelScope.launch {
            dao.setAccountEnabled(accountKey, enabled)
            if (!enabled && _uiState.value.selectedAccountKey == accountKey) {
                _uiState.update { it.copy(selectedAccountKey = null) }
            }
            refreshAll()
            val alias = _uiState.value.accounts.firstOrNull { it.accountKey == accountKey }?.displayAlias ?: "Origen"
            postMessage(if (enabled) "Origen «$alias» activado" else "Origen «$alias» desactivado")
        }
    }

    fun deleteCustomAccount(accountKey: String) {
        viewModelScope.launch {
            dao.deleteAccountConfig(accountKey)
            if (_uiState.value.selectedAccountKey == accountKey) {
                _uiState.update { it.copy(selectedAccountKey = null) }
            }
            refreshAll()
            postMessage("Cuenta eliminada")
        }
    }

    // --- Category Management ---
    fun saveCategory(id: Long?, name: String, ringtoneUri: String?) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val title = ringtoneUri?.let { contactsRepo.getRingtoneTitle(it) }
            dao.upsertCategory(
                CategoryEntity(
                    id = id ?: 0L,
                    name = clean,
                    ringtoneUri = ringtoneUri,
                    ringtoneTitle = title
                )
            )
            contactsRepo.syncAllContactRingtones()
            refreshAll()
            postMessage("Categoría «$clean» guardada")
        }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch {
            dao.deleteContactLinksForCategory(id)
            dao.deleteCategory(id)
            if (_uiState.value.selectedCategoryId == id) {
                _uiState.update { it.copy(selectedCategoryId = null) }
            }
            contactsRepo.syncAllContactRingtones()
            refreshAll()
            postMessage("Categoría eliminada")
        }
    }

    // --- Blocked / Spam Numbers ---
    fun blockNumber(number: String, reason: String = "Bloqueado") {
        val norm = T9Matcher.normalizePhone(number)
        if (norm.isBlank()) return
        viewModelScope.launch {
            dao.upsertBlockedNumber(
                BlockedNumberEntity(
                    normalizedNumber = norm,
                    displayNumber = number.trim(),
                    reason = reason.ifBlank { "Bloqueado" }
                )
            )
            TelecomHelper.syncBlockToSystem(appContext, number.trim(), block = true)
            refreshAll()
            postMessage("Número bloqueado: ${number.trim()}")
        }
    }

    fun unblockNumber(normalizedNumber: String) {
        viewModelScope.launch {
            dao.deleteBlockedNumber(normalizedNumber)
            TelecomHelper.syncBlockToSystem(appContext, normalizedNumber, block = false)
            refreshAll()
            postMessage("Número desbloqueado")
        }
    }

    fun isNumberBlocked(number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        return _uiState.value.blockedNumbers.any { T9Matcher.phonesMatch(it.normalizedNumber, number) }
    }

    // --- vCard Import / Export (Zero-permission SAF) ---
    fun importVCardFromUri(uri: Uri, targetAccountKey: String) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                val text = runCatching {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull() ?: return@withContext 0

                val drafts = VCardCodec.parseVCardBundle(text, targetAccountKey)
                var count = 0
                for (draft in drafts) {
                    if (contactsRepo.saveContact(draft).success) count++
                }
                count
            }
            refreshAll()
            postMessage(
                if (imported > 0) "$imported contacto(s) importado(s) desde vCard"
                else "No se encontraron contactos válidos en el archivo .vcf"
            )
        }
    }

    fun exportVCardToUri(uri: Uri, contactsToExport: List<ContactItem>) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val vcf = VCardCodec.toVCardBundle(contactsToExport)
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(vcf.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            }
            postMessage(
                if (ok) "${contactsToExport.size} contacto(s) exportado(s) en vCard"
                else "Error al exportar el archivo vCard"
            )
        }
    }

    // --- Preferences ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setFontOption(font: InkFontOption) = viewModelScope.launch { prefsRepo.setFontOption(font) }
    fun setShapeStyle(style: InkShapeStyle) = viewModelScope.launch { prefsRepo.setShapeStyle(style) }
    fun setBaseFontSize(sizeSp: Float) = viewModelScope.launch { prefsRepo.setBaseFontSize(sizeSp) }
    fun setPreferredSimId(simId: String) = viewModelScope.launch { prefsRepo.setPreferredSimId(simId) }
    fun setAutoRejectBlocked(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoRejectBlocked(enabled) }
    fun setShowInCallPhoto(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowInCallPhoto(enabled) }

    fun toggleInCallExtraField(field: InCallExtraField) {
        val current = _uiState.value.preferences.inCallExtraFields
        val next = if (field in current) {
            current.filterNot { it == field }
        } else if (current.size >= UserPreferences.MAX_INCALL_EXTRA_FIELDS) {
            postMessage("Máximo 3 campos adicionales en pantalla de llamada. Desmarca uno primero.")
            return
        } else {
            current + field
        }
        viewModelScope.launch {
            prefsRepo.setInCallExtraFields(next)
        }
    }

    fun getContactCalls(contact: ContactItem): List<CallRecord> =
        callLogRepo.getCallsForContact(_uiState.value.allCallRecords, contact)

    fun getNumberCalls(number: String): List<CallRecord> =
        callLogRepo.getCallsForNumber(_uiState.value.allCallRecords, number)

    fun postMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
