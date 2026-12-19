package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.BlockedNumberEntity
import com.example.data.model.AccountProfile
import com.example.data.model.CategoryInfo
import com.example.data.model.SimSlotInfo
import com.example.data.prefs.InCallExtraField
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserPreferences
import com.example.designsystem.InkBadge
import com.example.designsystem.InkCard
import com.example.designsystem.InkDialog
import com.example.designsystem.InkFilterChip
import com.example.designsystem.InkFontOption
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkOutlinedButton
import com.example.designsystem.InkPageHeader
import com.example.designsystem.InkPrimaryButton
import com.example.designsystem.InkScreenScaffold
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkShapeStyle
import com.example.designsystem.InkSwitchRow
import com.example.designsystem.InkTextField
import com.example.designsystem.InkTheme
import com.example.designsystem.InkToggleSwitch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    isDefaultDialer: Boolean,
    isDefaultSmsApp: Boolean,
    isCallScreeningActive: Boolean,
    hasAllPermissions: Boolean,
    accounts: List<AccountProfile>,
    categories: List<CategoryInfo>,
    activeSims: List<SimSlotInfo>,
    blockedNumbers: List<BlockedNumberEntity>,
    onBack: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetFontOption: (InkFontOption) -> Unit,
    onSetShapeStyle: (InkShapeStyle) -> Unit,
    onSetBaseFontSize: (Float) -> Unit,
    onSetPreferredSimId: (String) -> Unit,
    onSetAutoRejectBlocked: (Boolean) -> Unit,
    onSetShowInCallPhoto: (Boolean) -> Unit,
    onToggleInCallExtraField: (InCallExtraField) -> Unit,
    onUpdateAccount: (accountKey: String, alias: String, ringtoneUri: String?) -> Unit,
    onToggleAccountEnabled: (accountKey: String, enabled: Boolean) -> Unit,
    onCreateAccount: (alias: String, ringtoneUri: String?) -> Unit,
    onDeleteCustomAccount: (accountKey: String) -> Unit,
    onSaveCategory: (id: Long?, name: String, ringtoneUri: String?) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onBlockNumber: (String, String) -> Unit,
    onUnblockNumber: (String) -> Unit,
    onPickRingtone: (currentUri: String?, onPicked: (String?, String?) -> Unit) -> Unit,
    onImportVCard: (targetAccountKey: String) -> Unit,
    onExportVCard: () -> Unit
) {
    BackHandler(onBack = onBack)

    var editingAccount by remember { mutableStateOf<AccountProfile?>(null) }
    var showCreateAccountDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryInfo?>(null) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showImportAccountDialog by remember { mutableStateOf(false) }

    InkScreenScaffold(
        topBar = {
            InkPageHeader(
                title = "Ajustes",
                onBackClick = onBack
            )
        }
    ) { contentModifier ->
        LazyColumn(
            modifier = contentModifier
                .fillMaxSize()
                .testTag("settings_list"),
            contentPadding = PaddingValues(bottom = 36.dp)
        ) {
            // 1. Default Dialer, Default SMS & System Permissions
            item {
                InkSectionHeader(title = "Teléfono, SMS y sistema")
                InkCard(
                    modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 4.dp),
                    emphasized = !isDefaultDialer
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App de teléfono predeterminada",
                                style = InkTheme.typography.title.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (isDefaultDialer) {
                                    "Activa: la pantalla de llamada y el filtro de spam están conectados."
                                } else {
                                    "Actívala para mostrar tu pantalla de llamada entrante con la cuenta en grande."
                                },
                                style = InkTheme.typography.subtitle
                            )
                        }
                        InkBadge(
                            text = if (isDefaultDialer) "ACTIVA" else "PENDIENTE",
                            inverted = isDefaultDialer
                        )
                    }
                    if (!isDefaultDialer) {
                        Spacer(modifier = Modifier.height(12.dp))
                        InkPrimaryButton(
                            text = "Establecer como predeterminada",
                            icon = Icons.Rounded.PhoneAndroid,
                            onClick = onRequestDefaultDialer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_default_dialer_button")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                InkCard(
                    modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 4.dp),
                    emphasized = !isDefaultSmsApp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App de SMS predeterminada",
                                style = InkTheme.typography.title.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (isDefaultSmsApp) {
                                    "Activa: DOCPhone recibe, notifica, envía y gestiona tus SMS."
                                } else {
                                    "Actívala para gestionar, marcar como leídos y borrar SMS desde DOCPhone."
                                },
                                style = InkTheme.typography.subtitle
                            )
                        }
                        InkBadge(
                            text = if (isDefaultSmsApp) "ACTIVA" else "PENDIENTE",
                            inverted = isDefaultSmsApp
                        )
                    }
                    if (!isDefaultSmsApp) {
                        Spacer(modifier = Modifier.height(12.dp))
                        InkPrimaryButton(
                            text = "Establecer como app de SMS",
                            icon = Icons.Rounded.ChatBubbleOutline,
                            onClick = onRequestDefaultSms,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_default_sms_button")
                        )
                    }
                }

                if (!hasAllPermissions) {
                    InkListRow(
                        title = "Permisos de teléfono, SMS y contactos",
                        subtitle = "Conceder permisos pendientes para lectura/escritura",
                        leadingIcon = Icons.Rounded.Security,
                        onClick = onRequestPermissions
                    )
                }
            }

            // 1B. In-Call Screen Configuration (Photo + up to 3 extra contact fields)
            item {
                InkSectionHeader(title = "Pantalla de llamada")
                InkSwitchRow(
                    title = "Mostrar foto del contacto",
                    subtitle = "Muestra la foto en llamadas entrantes y activas si el contacto tiene una guardada",
                    leadingIcon = Icons.Rounded.Photo,
                    checked = preferences.showInCallPhoto,
                    onCheckedChange = onSetShowInCallPhoto,
                    modifier = Modifier.testTag("settings_incall_photo_switch")
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "CAMPOS ADICIONALES EN LLAMADA (${preferences.inCallExtraFields.size}/${UserPreferences.MAX_INCALL_EXTRA_FIELDS})",
                        style = InkTheme.typography.badge,
                        color = InkTheme.colors.inkMuted
                    )
                    Text(
                        text = "Elige 0, 1, 2 o hasta 3 datos del contacto (centro, cargo, notas…) para verlos durante una llamada si están rellenos.",
                        style = InkTheme.typography.caption,
                        color = InkTheme.colors.inkMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InCallExtraField.entries.forEach { field ->
                            val selectedIndex = preferences.inCallExtraFields.indexOf(field)
                            val selected = selectedIndex >= 0
                            InkFilterChip(
                                label = if (selected) "${selectedIndex + 1}. ${field.label}" else field.label,
                                selected = selected,
                                onClick = { onToggleInCallExtraField(field) },
                                modifier = Modifier.testTag("settings_incall_field_${field.name.lowercase()}")
                            )
                        }
                    }
                    if (preferences.inCallExtraFields.isNotEmpty()) {
                        Text(
                            text = "Se mostrarán: ${preferences.inCallExtraFields.joinToString(" · ") { it.label }}",
                            style = InkTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
                            color = InkTheme.colors.ink
                        )
                    }
                }
            }

            // 2. Contact Origins (Enable/Disable) & Per-Account Ringtones
            item {
                val activeCount = accounts.count { it.isEnabled }
                InkSectionHeader(title = "Orígenes y cuentas ($activeCount/${accounts.size})")
                Text(
                    text = "Activa o desactiva orígenes (Google, Outlook, kSync…). Toca una cuenta para renombrarla o elegir su tono.",
                    style = InkTheme.typography.caption,
                    color = InkTheme.colors.inkMuted,
                    modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 4.dp)
                )
            }

            items(accounts, key = { it.accountKey }) { acc ->
                val toneDesc = acc.ringtoneTitle ?: "Tono predeterminado"
                val originDetail = listOf(acc.rawName, acc.rawType)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { if (acc.isCustomLocal) "Cuenta personalizada" else "Dispositivo" }
                InkListRow(
                    title = "${acc.displayAlias} (${acc.contactCount})",
                    subtitle = "$originDetail · $toneDesc",
                    leadingIcon = Icons.Rounded.AccountCircle,
                    enabled = true,
                    onClick = { editingAccount = acc },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (acc.isCustomLocal && acc.accountKey != "local|device") {
                                InkIconButton(
                                    icon = Icons.Rounded.Delete,
                                    contentDescription = "Eliminar cuenta",
                                    bordered = false,
                                    tintOverride = InkTheme.colors.error,
                                    onClick = { onDeleteCustomAccount(acc.accountKey) }
                                )
                            }
                            InkToggleSwitch(
                                checked = acc.isEnabled,
                                onCheckedChange = { onToggleAccountEnabled(acc.accountKey, it) },
                                modifier = Modifier.testTag("toggle_account_${acc.accountKey}")
                            )
                        }
                    }
                )
                InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 10.dp)
                ) {
                    InkOutlinedButton(
                        text = "Nueva cuenta",
                        icon = Icons.Rounded.Add,
                        onClick = { showCreateAccountDialog = true },
                        modifier = Modifier.testTag("settings_add_account_button")
                    )
                }
            }

            // 3. Categories & Per-Category Ringtones
            item {
                InkSectionHeader(title = "Categorías y tonos por categoría")
            }

            items(categories, key = { it.id }) { cat ->
                InkListRow(
                    title = cat.name,
                    subtitle = cat.ringtoneTitle ?: "Heredar tono de cuenta",
                    leadingIcon = Icons.Rounded.Label,
                    onClick = { editingCategory = cat },
                    trailing = {
                        InkIconButton(
                            icon = Icons.Rounded.Delete,
                            contentDescription = "Eliminar categoría ${cat.name}",
                            bordered = false,
                            tintOverride = InkTheme.colors.error,
                            onClick = { onDeleteCategory(cat.id) }
                        )
                    }
                )
                InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 10.dp)
                ) {
                    InkOutlinedButton(
                        text = "Nueva categoría",
                        icon = Icons.Rounded.Add,
                        onClick = { showCreateCategoryDialog = true },
                        modifier = Modifier.testTag("settings_add_category_button")
                    )
                }
            }

            // 4. Dual SIM Preferences
            item {
                InkSectionHeader(title = "Soporte Dual SIM")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (activeSims.size > 1) {
                            "Detectadas ${activeSims.size} tarjetas SIM activas. Elige cómo seleccionar línea al llamar:"
                        } else {
                            "Cuando haya dos tarjetas SIM activas, podrás elegir la línea predeterminada o preguntar siempre."
                        },
                        style = InkTheme.typography.subtitle
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InkFilterChip(
                            label = "Automática",
                            selected = preferences.preferredSimId == UserPreferences.SIM_ASK_OR_DEFAULT,
                            onClick = { onSetPreferredSimId(UserPreferences.SIM_ASK_OR_DEFAULT) }
                        )
                        InkFilterChip(
                            label = "Preguntar siempre",
                            selected = preferences.preferredSimId == UserPreferences.SIM_ASK_ALWAYS,
                            onClick = { onSetPreferredSimId(UserPreferences.SIM_ASK_ALWAYS) }
                        )
                        activeSims.forEach { sim ->
                            InkFilterChip(
                                label = "SIM ${sim.slotIndex + 1}: ${sim.displayName}",
                                selected = preferences.preferredSimId == sim.id,
                                onClick = { onSetPreferredSimId(sim.id) }
                            )
                        }
                    }
                }
            }

            // 5. Blocked & Spam Numbers
            item {
                InkSectionHeader(title = "Bloqueo y llamadas spam (${blockedNumbers.size})")
                InkSwitchRow(
                    title = "Rechazar bloqueados automáticamente",
                    subtitle = if (isCallScreeningActive) {
                        "Filtro activo: rechaza y silencia números bloqueados antes de sonar"
                    } else {
                        "Activa el filtro de llamadas o DOCPhone como predeterminada para rechazarlas sin sonar"
                    },
                    leadingIcon = Icons.Rounded.Block,
                    checked = preferences.autoRejectBlocked,
                    onCheckedChange = onSetAutoRejectBlocked
                )
                if (!isCallScreeningActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp)
                    ) {
                        InkPrimaryButton(
                            text = "Activar filtro de llamadas (Spam)",
                            icon = Icons.Rounded.Security,
                            onClick = onRequestCallScreeningRole,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_call_screening_button")
                        )
                    }
                }
            }

            items(blockedNumbers, key = { it.normalizedNumber }) { blocked ->
                InkListRow(
                    title = blocked.displayNumber,
                    subtitle = blocked.reason,
                    trailing = {
                        InkIconButton(
                            icon = Icons.Rounded.Delete,
                            contentDescription = "Desbloquear ${blocked.displayNumber}",
                            bordered = false,
                            onClick = { onUnblockNumber(blocked.normalizedNumber) }
                        )
                    }
                )
                InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 10.dp)
                ) {
                    InkOutlinedButton(
                        text = "Bloquear número",
                        icon = Icons.Rounded.Add,
                        onClick = { showBlockDialog = true },
                        modifier = Modifier.testTag("settings_block_number_button")
                    )
                }
            }

            // 6. vCard Import / Export
            item {
                InkSectionHeader(title = "Importar y exportar vCard (.vcf)")
                InkListRow(
                    title = "Importar contactos (.vcf)",
                    subtitle = "Selecciona un archivo vCard y la cuenta de destino",
                    leadingIcon = Icons.Rounded.Download,
                    onClick = { showImportAccountDialog = true },
                    modifier = Modifier.testTag("settings_import_vcard")
                )
                InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                InkListRow(
                    title = "Exportar todos los contactos (.vcf)",
                    subtitle = "Guarda una copia completa compatible con cualquier agenda",
                    leadingIcon = Icons.Rounded.Upload,
                    onClick = onExportVCard,
                    modifier = Modifier.testTag("settings_export_vcard")
                )
            }

            // 7. Ink Design System Appearance
            item {
                InkSectionHeader(title = "Estilo Ink Design System")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = "TEMA", style = InkTheme.typography.badge, color = InkTheme.colors.inkMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            InkFilterChip(
                                label = mode.label,
                                selected = preferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) }
                            )
                        }
                    }

                    Text(text = "GEOMETRÍA", style = InkTheme.typography.badge, color = InkTheme.colors.inkMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InkShapeStyle.entries.forEach { style ->
                            InkFilterChip(
                                label = style.label,
                                selected = preferences.shapeStyle == style,
                                onClick = { onSetShapeStyle(style) }
                            )
                        }
                    }

                    Text(text = "TAMAÑO DE TEXTO", style = InkTheme.typography.badge, color = InkTheme.colors.inkMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Compacto" to 15f, "Normal" to 17f, "Grande" to 19f).forEach { (label, spVal) ->
                            InkFilterChip(
                                label = label,
                                selected = preferences.baseFontSizeSp == spVal,
                                onClick = { onSetBaseFontSize(spVal) }
                            )
                        }
                    }

                    Text(text = "TIPOGRAFÍA (11 FUENTES INKOS)", style = InkTheme.typography.badge, color = InkTheme.colors.inkMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InkFontOption.entries.forEach { font ->
                            InkFilterChip(
                                label = font.displayName,
                                selected = preferences.fontOption == font,
                                onClick = { onSetFontOption(font) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialog: Edit Account alias + ringtone
    editingAccount?.let { acc ->
        var alias by remember(acc) { mutableStateOf(acc.displayAlias) }
        var ringtoneUri by remember(acc) { mutableStateOf(acc.ringtoneUri) }
        var ringtoneTitle by remember(acc) { mutableStateOf(acc.ringtoneTitle ?: "Predeterminado del sistema") }

        InkDialog(
            title = "Configurar cuenta",
            onDismissRequest = { editingAccount = null },
            dismissText = "Cancelar",
            confirmText = "Guardar",
            confirmEnabled = alias.isNotBlank(),
            onConfirm = {
                onUpdateAccount(acc.accountKey, alias, ringtoneUri)
                editingAccount = null
            }
        ) {
            InkTextField(
                value = alias,
                onValueChange = { alias = it },
                label = "Nombre visible (alias)",
                placeholder = "Ej. Personal, Trabajo"
            )
            Spacer(modifier = Modifier.height(12.dp))
            InkListRow(
                title = "Tono de la cuenta",
                subtitle = ringtoneTitle,
                leadingIcon = Icons.Rounded.MusicNote,
                horizontalPadding = 0.dp,
                onClick = {
                    onPickRingtone(ringtoneUri) { uri, title ->
                        ringtoneUri = uri
                        ringtoneTitle = title ?: "Predeterminado del sistema"
                    }
                }
            )
        }
    }

    // Dialog: Create new custom account
    if (showCreateAccountDialog) {
        var alias by remember { mutableStateOf("") }
        var ringtoneUri by remember { mutableStateOf<String?>(null) }
        var ringtoneTitle by remember { mutableStateOf("Predeterminado del sistema") }

        InkDialog(
            title = "Nueva cuenta",
            onDismissRequest = { showCreateAccountDialog = false },
            dismissText = "Cancelar",
            confirmText = "Crear",
            confirmEnabled = alias.isNotBlank(),
            onConfirm = {
                onCreateAccount(alias, ringtoneUri)
                showCreateAccountDialog = false
            }
        ) {
            InkTextField(
                value = alias,
                onValueChange = { alias = it },
                label = "Nombre de la cuenta",
                placeholder = "Ej. Personal, Trabajo, Clientes"
            )
            Spacer(modifier = Modifier.height(12.dp))
            InkListRow(
                title = "Tono por defecto",
                subtitle = ringtoneTitle,
                leadingIcon = Icons.Rounded.MusicNote,
                horizontalPadding = 0.dp,
                onClick = {
                    onPickRingtone(ringtoneUri) { uri, title ->
                        ringtoneUri = uri
                        ringtoneTitle = title ?: "Predeterminado del sistema"
                    }
                }
            )
        }
    }

    // Dialog: Edit or Create Category + Ringtone
    val activeCategoryEdit = editingCategory
    if (activeCategoryEdit != null || showCreateCategoryDialog) {
        var name by remember(activeCategoryEdit, showCreateCategoryDialog) {
            mutableStateOf(activeCategoryEdit?.name.orEmpty())
        }
        var ringtoneUri by remember(activeCategoryEdit, showCreateCategoryDialog) {
            mutableStateOf(activeCategoryEdit?.ringtoneUri)
        }
        var ringtoneTitle by remember(activeCategoryEdit, showCreateCategoryDialog) {
            mutableStateOf(activeCategoryEdit?.ringtoneTitle ?: "Heredar de cuenta")
        }

        InkDialog(
            title = if (activeCategoryEdit != null) "Editar categoría" else "Nueva categoría",
            onDismissRequest = {
                editingCategory = null
                showCreateCategoryDialog = false
            },
            dismissText = "Cancelar",
            confirmText = "Guardar",
            confirmEnabled = name.isNotBlank(),
            onConfirm = {
                onSaveCategory(activeCategoryEdit?.id, name, ringtoneUri)
                editingCategory = null
                showCreateCategoryDialog = false
            }
        ) {
            InkTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nombre de categoría",
                placeholder = "Ej. Médicos, Familia, Urgencias"
            )
            Spacer(modifier = Modifier.height(12.dp))
            InkListRow(
                title = "Tono de categoría",
                subtitle = ringtoneTitle,
                leadingIcon = Icons.Rounded.MusicNote,
                horizontalPadding = 0.dp,
                onClick = {
                    onPickRingtone(ringtoneUri) { uri, title ->
                        ringtoneUri = uri
                        ringtoneTitle = title ?: "Heredar de cuenta"
                    }
                }
            )
        }
    }

    // Dialog: Block new number
    if (showBlockDialog) {
        var number by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("Spam") }

        InkDialog(
            title = "Bloquear número",
            onDismissRequest = { showBlockDialog = false },
            dismissText = "Cancelar",
            confirmText = "Bloquear",
            confirmEnabled = number.any { it.isDigit() },
            onConfirm = {
                onBlockNumber(number, reason)
                showBlockDialog = false
            }
        ) {
            InkTextField(
                value = number,
                onValueChange = { number = it },
                label = "Número de teléfono",
                placeholder = "+34 900 000 000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
            Spacer(modifier = Modifier.height(10.dp))
            InkTextField(
                value = reason,
                onValueChange = { reason = it },
                label = "Motivo",
                placeholder = "Spam, Comercial, Bloqueado"
            )
        }
    }

    // Dialog: Pick account for vCard import
    if (showImportAccountDialog) {
        InkDialog(
            title = "Cuenta de destino para vCard",
            onDismissRequest = { showImportAccountDialog = false },
            dismissText = "Cancelar"
        ) {
            accounts.forEach { acc ->
                InkListRow(
                    title = acc.displayAlias,
                    subtitle = acc.rawName.ifBlank { "Cuenta local" },
                    horizontalPadding = 4.dp,
                    onClick = {
                        showImportAccountDialog = false
                        onImportVCard(acc.accountKey)
                    }
                )
                InkHairlineDivider()
            }
        }
    }
}
