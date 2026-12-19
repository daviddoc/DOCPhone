package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ContactDraft
import com.example.data.model.ContactItem
import com.example.data.model.EmailEntry
import com.example.data.model.PhoneEntry
import com.example.data.prefs.ThemeMode
import com.example.data.repository.SmsRepository
import com.example.data.util.T9Matcher
import com.example.designsystem.InkBadge
import com.example.designsystem.InkBottomSheetFrame
import com.example.designsystem.InkDesignTheme
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkPageHeader
import com.example.designsystem.InkTheme
import com.example.telecom.TelecomHelper
import com.example.ui.screens.ContactDetailScreen
import com.example.ui.screens.ContactEditorScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.MessageThreadScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.RecentsScreen
import com.example.ui.screens.SettingsScreen

enum class MainTab(val title: String, val icon: ImageVector) {
    FAVORITES("Favoritos", Icons.Rounded.Star),
    RECENTS("Recientes", Icons.Rounded.History),
    MESSAGES("Mensajes", Icons.Rounded.ChatBubbleOutline),
    CONTACTS("Contactos", Icons.Rounded.People),
    DIALER("Teclado", Icons.Rounded.Dialpad)
}

sealed interface AppOverlayRoute {
    data class ContactDetail(
        val contactId: Long?,
        val unknownNumber: String?,
        val lookupKey: String? = null
    ) : AppOverlayRoute
    data class ContactEditor(val draft: ContactDraft) : AppOverlayRoute
    data class MessageThread(val address: String) : AppOverlayRoute
    data object Settings : AppOverlayRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InkPhoneApp(
    viewModel: PhoneViewModel,
    initialDialNumber: String? = null,
    initialSmsAddress: String? = null,
    onConsumeInitialSms: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var currentTab by remember {
        mutableStateOf(
            when {
                !initialSmsAddress.isNullOrBlank() -> MainTab.MESSAGES
                !initialDialNumber.isNullOrBlank() -> MainTab.DIALER
                else -> MainTab.RECENTS
            }
        )
    }
    var overlayStack by remember { mutableStateOf<List<AppOverlayRoute>>(emptyList()) }
    var pendingRingtoneCallback by remember { mutableStateOf<((String?, String?) -> Unit)?>(null) }
    var pendingImportAccountKey by remember { mutableStateOf(ContactDraft.LOCAL_ACCOUNT_KEY) }

    LaunchedEffect(initialDialNumber) {
        if (!initialDialNumber.isNullOrBlank()) {
            viewModel.setDialerInput(initialDialNumber)
            currentTab = MainTab.DIALER
        }
    }

    LaunchedEffect(initialSmsAddress) {
        if (!initialSmsAddress.isNullOrBlank()) {
            currentTab = MainTab.MESSAGES
            overlayStack = listOf(AppOverlayRoute.MessageThread(initialSmsAddress))
            onConsumeInitialSms()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    // Runtime permissions launcher
    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.WRITE_CONTACTS)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.WRITE_CALL_LOG)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.ANSWER_PHONE_CALLS)
                add(Manifest.permission.READ_PHONE_NUMBERS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshAll()
    }

    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshAll()
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val uriStr = pickedUri?.toString()
            val title = uriStr?.let { viewModel.contactsRepo.getRingtoneTitle(it) }
            pendingRingtoneCallback?.invoke(uriStr, title)
        }
        pendingRingtoneCallback = null
    }

    val importVCardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importVCardFromUri(uri, pendingImportAccountKey)
        }
    }

    val exportVCardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/vcard")
    ) { uri ->
        if (uri != null) {
            viewModel.exportVCardToUri(uri, state.contacts)
        }
    }

    fun launchRingtonePicker(currentUri: String?, onPicked: (String?, String?) -> Unit) {
        pendingRingtoneCallback = onPicked
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Seleccionar tono de llamada")
            if (!currentUri.isNullOrBlank()) {
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentUri))
            }
        }
        ringtonePickerLauncher.launch(intent)
    }

    fun launchDefaultDialerRequest() {
        val intent = TelecomHelper.createDefaultDialerIntent(context)
        if (intent != null) {
            defaultDialerLauncher.launch(intent)
        } else {
            viewModel.postMessage("Cambia la app de teléfono predeterminada en los ajustes del sistema")
        }
    }

    fun launchDefaultSmsRequest() {
        val intent = TelecomHelper.createDefaultSmsIntent(context)
        if (intent != null) {
            defaultDialerLauncher.launch(intent)
        } else {
            viewModel.postMessage("Cambia la app de SMS predeterminada en los ajustes del sistema")
        }
    }

    fun launchCallScreeningRequest() {
        val intent = TelecomHelper.createCallScreeningIntent(context)
        if (intent != null) {
            defaultDialerLauncher.launch(intent)
        } else {
            viewModel.postMessage("Activa DOCPhone como identificador de llamadas y spam en Ajustes de Android")
        }
    }

    fun pushOverlay(route: AppOverlayRoute) {
        overlayStack = overlayStack + route
    }

    fun popOverlay() {
        if (overlayStack.isNotEmpty()) {
            overlayStack = overlayStack.dropLast(1)
        }
    }

    fun openEditorForContact(contact: ContactItem) {
        val draft = ContactDraft(
            editingContactId = contact.contactId,
            editingLookupKey = contact.lookupKey,
            displayName = contact.displayName,
            phones = contact.phones.ifEmpty { listOf(PhoneEntry("")) },
            emails = contact.emails.ifEmpty { listOf(EmailEntry("")) },
            address = contact.address,
            organization = contact.organization,
            jobTitle = contact.jobTitle,
            website = contact.website,
            birthday = contact.birthday,
            notes = contact.notes,
            photoUri = contact.photoUri,
            isStarred = contact.isStarred,
            selectedAccountKey = contact.accounts.firstOrNull()?.accountKey ?: ContactDraft.LOCAL_ACCOUNT_KEY,
            selectedCategoryIds = contact.categoryIds.toSet(),
            individualRingtoneUri = if (contact.ringtoneSource.name == "INDIVIDUAL") contact.resolvedRingtoneUri else null,
            individualRingtoneTitle = if (contact.ringtoneSource.name == "INDIVIDUAL") contact.resolvedRingtoneTitle else null
        )
        pushOverlay(AppOverlayRoute.ContactEditor(draft))
    }

    fun openNewContact(prefillPhone: String = "") {
        val defaultAccount = state.selectedAccountKey
            ?: state.enabledAccounts.firstOrNull()?.accountKey
            ?: state.accounts.firstOrNull()?.accountKey
            ?: ContactDraft.LOCAL_ACCOUNT_KEY
        pushOverlay(
            AppOverlayRoute.ContactEditor(
                ContactDraft(
                    phones = listOf(PhoneEntry(prefillPhone)),
                    selectedAccountKey = defaultAccount
                )
            )
        )
    }

    val darkTheme = when (state.preferences.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    InkDesignTheme(
        darkTheme = darkTheme,
        fontFamily = state.preferences.fontOption.toFontFamily(),
        baseFontSizeSp = state.preferences.baseFontSizeSp,
        shapeStyle = state.preferences.shapeStyle
    ) {
        val activeOverlay = overlayStack.lastOrNull()

        Box(modifier = Modifier.fillMaxSize()) {
            when (activeOverlay) {
                is AppOverlayRoute.ContactDetail -> {
                    val contact = activeOverlay.contactId?.let { id ->
                        state.contacts.firstOrNull { it.contactId == id }
                    } ?: activeOverlay.lookupKey?.let { key ->
                        state.contacts.firstOrNull { it.lookupKey == key }
                    }
                    val calls = when {
                        contact != null -> viewModel.getContactCalls(contact)
                        !activeOverlay.unknownNumber.isNullOrBlank() -> viewModel.getNumberCalls(activeOverlay.unknownNumber)
                        else -> emptyList()
                    }
                    val targetNumber = contact?.primaryPhone ?: activeOverlay.unknownNumber
                    ContactDetailScreen(
                        contact = contact,
                        unknownNumber = activeOverlay.unknownNumber,
                        callHistory = calls,
                        isBlocked = viewModel.isNumberBlocked(targetNumber),
                        onBack = { popOverlay() },
                        onCall = { viewModel.initiateCall(it) },
                        onOpenSms = { number -> pushOverlay(AppOverlayRoute.MessageThread(number)) },
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        onEditContact = { openEditorForContact(it) },
                        onCreateFromUnknown = { num -> openNewContact(num) },
                        onDeleteContact = { c ->
                            viewModel.deleteContacts(listOf(c)) { popOverlay() }
                        },
                        onPickIndividualRingtone = { c ->
                            launchRingtonePicker(c.resolvedRingtoneUri) { uri, _ ->
                                viewModel.applyIndividualRingtoneToContacts(listOf(c), uri)
                            }
                        },
                        onBlockToggle = { num, shouldBlock ->
                            if (shouldBlock) viewModel.blockNumber(num)
                            else {
                                state.blockedNumbers
                                    .firstOrNull { T9Matcher.phonesMatch(it.normalizedNumber, num) }
                                    ?.let { viewModel.unblockNumber(it.normalizedNumber) }
                            }
                        },
                        onNotify = { viewModel.postMessage(it) }
                    )
                }

                is AppOverlayRoute.MessageThread -> {
                    val targetKey = SmsRepository.canonicalSenderKey(activeOverlay.address)
                    val conversation = state.smsConversations.firstOrNull {
                        it.conversationKey == targetKey
                    }
                    val matchedContact = conversation?.contactId?.let { id ->
                        state.contacts.firstOrNull { it.contactId == id }
                    } ?: state.contacts.firstOrNull { c ->
                        c.phones.any { T9Matcher.phonesMatch(it.number, activeOverlay.address) }
                    }
                    MessageThreadScreen(
                        address = conversation?.address ?: activeOverlay.address,
                        conversation = conversation,
                        contact = matchedContact,
                        activeSims = state.activeSims,
                        isBlocked = viewModel.isNumberBlocked(conversation?.address ?: activeOverlay.address),
                        isDefaultSmsApp = state.isDefaultSmsApp,
                        onBack = { popOverlay() },
                        onSendSms = { addr, body, subId ->
                            viewModel.sendSms(addr, body, subId)
                        },
                        onCallClick = { viewModel.initiateCall(it) },
                        onOpenContactInfo = {
                            pushOverlay(
                                AppOverlayRoute.ContactDetail(
                                    contactId = matchedContact?.contactId,
                                    unknownNumber = conversation?.address ?: activeOverlay.address,
                                    lookupKey = matchedContact?.lookupKey
                                )
                            )
                        },
                        onToggleBlock = { num, shouldBlock ->
                            if (shouldBlock) viewModel.blockNumber(num)
                            else {
                                state.blockedNumbers
                                    .firstOrNull { T9Matcher.phonesMatch(it.normalizedNumber, num) }
                                    ?.let { viewModel.unblockNumber(it.normalizedNumber) }
                            }
                        },
                        onDeleteMessage = { msgId -> viewModel.deleteSmsMessage(msgId) },
                        onDeleteConversation = { conv ->
                            viewModel.deleteSmsConversation(conv) { popOverlay() }
                        },
                        onMarkRead = { conv -> viewModel.markSmsConversationRead(conv) },
                        onNotify = { viewModel.postMessage(it) }
                    )
                }

                is AppOverlayRoute.ContactEditor -> {
                    ContactEditorScreen(
                        initialDraft = activeOverlay.draft,
                        accounts = state.enabledAccounts.ifEmpty { state.accounts },
                        categories = state.categories,
                        onPickRingtone = { currentUri, onSelected ->
                            launchRingtonePicker(currentUri, onSelected)
                        },
                        onCreateCategory = { name, ringtoneUri ->
                            viewModel.saveCategory(null, name, ringtoneUri)
                        },
                        onSave = { draft ->
                            viewModel.saveContact(draft) { result ->
                                if (result.success) {
                                    // Pop editor and update underlying ContactDetail route if Android changed contactId
                                    val withoutEditor = overlayStack.dropLast(1)
                                    val updatedStack = if (withoutEditor.lastOrNull() is AppOverlayRoute.ContactDetail) {
                                        val prev = withoutEditor.last() as AppOverlayRoute.ContactDetail
                                        withoutEditor.dropLast(1) + prev.copy(
                                            contactId = result.updatedContactId ?: prev.contactId,
                                            lookupKey = result.updatedLookupKey ?: prev.lookupKey
                                        )
                                    } else {
                                        withoutEditor
                                    }
                                    overlayStack = updatedStack
                                }
                            }
                        },
                        onCancel = { popOverlay() }
                    )
                }

                is AppOverlayRoute.Settings -> {
                    SettingsScreen(
                        preferences = state.preferences,
                        isDefaultDialer = state.isDefaultDialer,
                        isDefaultSmsApp = state.isDefaultSmsApp,
                        isCallScreeningActive = state.isCallScreeningActive,
                        hasAllPermissions = state.hasContactsPermission &&
                            state.hasCallLogPermission &&
                            state.hasCallPhonePermission &&
                            state.hasSmsPermission,
                        accounts = state.accounts,
                        categories = state.categories,
                        activeSims = state.activeSims,
                        blockedNumbers = state.blockedNumbers,
                        onBack = { popOverlay() },
                        onRequestDefaultDialer = { launchDefaultDialerRequest() },
                        onRequestDefaultSms = { launchDefaultSmsRequest() },
                        onRequestCallScreeningRole = { launchCallScreeningRequest() },
                        onRequestPermissions = { permissionsLauncher.launch(requiredPermissions) },
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetFontOption = viewModel::setFontOption,
                        onSetShapeStyle = viewModel::setShapeStyle,
                        onSetBaseFontSize = viewModel::setBaseFontSize,
                        onSetPreferredSimId = viewModel::setPreferredSimId,
                        onSetAutoRejectBlocked = viewModel::setAutoRejectBlocked,
                        onSetShowInCallPhoto = viewModel::setShowInCallPhoto,
                        onToggleInCallExtraField = viewModel::toggleInCallExtraField,
                        onUpdateAccount = viewModel::updateAccount,
                        onToggleAccountEnabled = viewModel::toggleAccountEnabled,
                        onCreateAccount = viewModel::createCustomAccount,
                        onDeleteCustomAccount = viewModel::deleteCustomAccount,
                        onSaveCategory = viewModel::saveCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onBlockNumber = viewModel::blockNumber,
                        onUnblockNumber = viewModel::unblockNumber,
                        onPickRingtone = { currentUri, onPicked ->
                            launchRingtonePicker(currentUri, onPicked)
                        },
                        onImportVCard = { accountKey ->
                            pendingImportAccountKey = accountKey
                            importVCardLauncher.launch(arrayOf("text/vcard", "text/x-vcard", "*/*"))
                        },
                        onExportVCard = {
                            exportVCardLauncher.launch("docphone_contactos.vcf")
                        }
                    )
                }

                null -> {
                    // Main tabbed shell (Adaptive: Bottom bar on Compact, Side Rail on Expanded/Tablet)
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isExpanded = maxWidth >= 720.dp

                        Scaffold(
                            containerColor = InkTheme.colors.paper,
                            contentColor = InkTheme.colors.ink,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            topBar = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(InkTheme.colors.paper)
                                ) {
                                    InkPageHeader(
                                        title = currentTab.title,
                                        applyStatusBarPadding = true,
                                        trailing = {
                                            if (!state.isDefaultDialer) {
                                                InkBadge(
                                                    text = "ACTIVAR TEL.",
                                                    inverted = false,
                                                    modifier = Modifier
                                                        .clickable { launchDefaultDialerRequest() }
                                                        .padding(vertical = 4.dp)
                                                        .testTag("top_activate_dialer_badge")
                                                )
                                            }
                                            InkIconButton(
                                                icon = Icons.Rounded.Refresh,
                                                contentDescription = "Actualizar agenda",
                                                bordered = false,
                                                onClick = { viewModel.refreshAll() },
                                                modifier = Modifier.testTag("top_refresh_button")
                                            )
                                            InkIconButton(
                                                icon = Icons.Rounded.Settings,
                                                contentDescription = "Ajustes",
                                                bordered = false,
                                                onClick = { pushOverlay(AppOverlayRoute.Settings) },
                                                modifier = Modifier.testTag("top_settings_button")
                                            )
                                        }
                                    )
                                    InkHairlineDivider()
                                }
                            },
                            bottomBar = {
                                if (!isExpanded) {
                                    InkBottomNavigationBar(
                                        currentTab = currentTab,
                                        missedCount = state.missedCallsCount,
                                        unreadSmsCount = state.unreadSmsConversationsCount,
                                        onSelectTab = { currentTab = it }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (isExpanded) {
                                    InkSideNavigationRail(
                                        currentTab = currentTab,
                                        missedCount = state.missedCallsCount,
                                        unreadSmsCount = state.unreadSmsConversationsCount,
                                        onSelectTab = { currentTab = it }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    val contentMod = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 640.dp)

                                    when (currentTab) {
                                        MainTab.FAVORITES -> FavoritesScreen(
                                            favorites = state.favoriteContacts,
                                            hasContactsPermission = state.hasContactsPermission,
                                            onRequestPermissions = { permissionsLauncher.launch(requiredPermissions) },
                                            onContactClick = { contact ->
                                                pushOverlay(AppOverlayRoute.ContactDetail(contact.contactId, null, contact.lookupKey))
                                            },
                                            onCallClick = { viewModel.initiateCall(it) },
                                            onSmsClick = { number ->
                                                pushOverlay(AppOverlayRoute.MessageThread(number))
                                            },
                                            onGoToContacts = { currentTab = MainTab.CONTACTS },
                                            modifier = contentMod
                                        )

                                        MainTab.RECENTS -> RecentsScreen(
                                            sections = state.recentSections,
                                            missedOnly = state.recentsMissedOnly,
                                            missedCount = state.missedCallsCount,
                                            hasCallLogPermission = state.hasCallLogPermission,
                                            onFilterChange = viewModel::setRecentsMissedOnly,
                                            onRequestPermissions = { permissionsLauncher.launch(requiredPermissions) },
                                            onGroupInfoClick = { group ->
                                                pushOverlay(AppOverlayRoute.ContactDetail(group.contactId, group.number))
                                            },
                                            onDirectCallClick = { viewModel.initiateCall(it) },
                                            modifier = contentMod
                                        )

                                        MainTab.MESSAGES -> MessagesScreen(
                                            sections = state.smsSections,
                                            contacts = state.contacts,
                                            searchQuery = state.smsSearchQuery,
                                            unreadOnly = state.smsUnreadOnly,
                                            unreadConversationsCount = state.unreadSmsConversationsCount,
                                            hasSmsPermission = state.hasSmsPermission,
                                            isDefaultSmsApp = state.isDefaultSmsApp,
                                            onSearchQueryChange = viewModel::setSmsSearchQuery,
                                            onFilterUnreadChange = viewModel::setSmsUnreadOnly,
                                            onConversationClick = { conv ->
                                                pushOverlay(AppOverlayRoute.MessageThread(conv.address))
                                            },
                                            onStartNewConversation = { address ->
                                                pushOverlay(AppOverlayRoute.MessageThread(address))
                                            },
                                            onDirectCallClick = { viewModel.initiateCall(it) },
                                            onDeleteConversation = { conv -> viewModel.deleteSmsConversation(conv) },
                                            onRequestPermissions = { permissionsLauncher.launch(requiredPermissions) },
                                            onRequestDefaultSms = { launchDefaultSmsRequest() },
                                            onNotify = { viewModel.postMessage(it) },
                                            modifier = contentMod
                                        )

                                        MainTab.CONTACTS -> ContactsScreen(
                                            contacts = state.filteredContacts,
                                            accounts = state.enabledAccounts,
                                            categories = state.categories,
                                            searchQuery = state.contactSearchQuery,
                                            selectedAccountKey = state.selectedAccountKey,
                                            selectedCategoryId = state.selectedCategoryId,
                                            selectedContactIds = state.selectedContactIds,
                                            hasContactsPermission = state.hasContactsPermission,
                                            onSearchQueryChange = viewModel::setContactSearchQuery,
                                            onSelectAccount = viewModel::setSelectedAccountFilter,
                                            onSelectCategory = viewModel::setSelectedCategoryFilter,
                                            onToggleContactSelection = viewModel::toggleContactSelection,
                                            onSelectAll = viewModel::selectAllFilteredContacts,
                                            onClearSelection = viewModel::clearContactSelection,
                                            onContactClick = { contact ->
                                                pushOverlay(AppOverlayRoute.ContactDetail(contact.contactId, null, contact.lookupKey))
                                            },
                                            onCallClick = { viewModel.initiateCall(it) },
                                            onAddContactClick = { openNewContact() },
                                            onBatchMoveAccount = viewModel::moveContactsToAccount,
                                            onBatchAssignCategories = viewModel::assignCategoriesToContacts,
                                            onBatchPickRingtone = { selected ->
                                                launchRingtonePicker(null) { uri, _ ->
                                                    viewModel.applyIndividualRingtoneToContacts(selected, uri)
                                                }
                                            },
                                            onBatchDelete = { selected -> viewModel.deleteContacts(selected) },
                                            onSaveCategory = viewModel::saveCategory,
                                            onDeleteCategory = viewModel::deleteCategory,
                                            onPickRingtone = { currentUri, onPicked ->
                                                launchRingtonePicker(currentUri, onPicked)
                                            },
                                            onRequestPermissions = { permissionsLauncher.launch(requiredPermissions) },
                                            modifier = contentMod
                                        )

                                        MainTab.DIALER -> DialerScreen(
                                            dialedNumber = state.dialerInput,
                                            t9Matches = state.t9DialerMatches,
                                            activeSims = state.activeSims,
                                            onNumberChange = viewModel::setDialerInput,
                                            onAppendDigit = viewModel::appendDialerChar,
                                            onBackspace = viewModel::backspaceDialer,
                                            onClear = viewModel::clearDialer,
                                            onCallClick = { num, sim -> viewModel.initiateCall(num, sim) },
                                            onContactClick = { contact ->
                                                pushOverlay(AppOverlayRoute.ContactDetail(contact.contactId, null, contact.lookupKey))
                                            },
                                            onCreateContactWithNumber = { num -> openNewContact(num) },
                                            modifier = contentMod
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dual SIM selector sheet when calling in "Preguntar siempre" mode
            val pendingNumber = state.pendingSimChoiceNumber
            if (pendingNumber != null && state.activeSims.isNotEmpty()) {
                ModalBottomSheet(
                    onDismissRequest = { viewModel.dismissSimChoice() },
                    containerColor = Color.Transparent,
                    dragHandle = null
                ) {
                    InkBottomSheetFrame(title = "Elegir tarjeta SIM") {
                        Text(
                            text = "Llamando a $pendingNumber",
                            style = InkTheme.typography.subtitle,
                            color = InkTheme.colors.inkMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        state.activeSims.forEach { sim ->
                            InkListRow(
                                title = "SIM ${sim.slotIndex + 1} · ${sim.displayName}",
                                subtitle = listOf(sim.carrierName, sim.number).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null },
                                leadingIcon = Icons.Rounded.SimCard,
                                horizontalPadding = 4.dp,
                                onClick = { viewModel.confirmSimChoice(sim) }
                            )
                            InkHairlineDivider()
                        }
                    }
                }
            }

            // Global snackbar visible across main tabs, ContactEditor, ContactDetail, and Settings
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (activeOverlay == null) 76.dp else 16.dp)
            ) { data ->
                Snackbar(
                    containerColor = InkTheme.colors.ink,
                    contentColor = InkTheme.colors.paper,
                    snackbarData = data
                )
            }
        }
    }
}

@Composable
private fun InkBottomNavigationBar(
    currentTab: MainTab,
    missedCount: Int,
    unreadSmsCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = InkTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.paper)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        InkHairlineDivider(emphasized = true)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == currentTab
                val shape = InkTheme.shapes.control()
                val bg = if (selected) colors.ink else colors.paper
                val fg = if (selected) colors.paper else colors.inkSecondary

                val badgeCount = when (tab) {
                    MainTab.RECENTS -> missedCount
                    MainTab.MESSAGES -> unreadSmsCount
                    else -> 0
                }
                val badgeColor = when {
                    selected -> colors.paper
                    tab == MainTab.RECENTS -> colors.error
                    else -> colors.ink
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(horizontal = 2.dp)
                        .clip(shape)
                        .background(bg, shape)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                        .testTag("nav_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            tint = fg,
                            modifier = Modifier.size(20.dp)
                        )
                        if (badgeCount > 0 && !selected) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = badgeCount.coerceAtMost(99).toString(),
                                style = InkTheme.typography.badge.copy(fontSize = 10.sp),
                                color = badgeColor
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.title,
                        style = InkTheme.typography.caption.copy(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun InkSideNavigationRail(
    currentTab: MainTab,
    missedCount: Int,
    unreadSmsCount: Int,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = InkTheme.colors
    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(108.dp)
                .fillMaxHeight()
                .background(colors.paper)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == currentTab
                val shape = InkTheme.shapes.control()
                val bg = if (selected) colors.ink else colors.paper
                val fg = if (selected) colors.paper else colors.ink

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(shape)
                        .background(bg, shape)
                        .border(
                            width = if (selected) InkTheme.spacing.strokeStrong else InkTheme.spacing.strokeDefault,
                            color = if (selected) colors.ink else colors.hairline,
                            shape = shape
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.title,
                        tint = fg,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val label = when {
                        tab == MainTab.RECENTS && missedCount > 0 -> "${tab.title} ($missedCount)"
                        tab == MainTab.MESSAGES && unreadSmsCount > 0 -> "${tab.title} ($unreadSmsCount)"
                        else -> tab.title
                    }
                    Text(
                        text = label,
                        style = InkTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.hairline)
        )
    }
}
