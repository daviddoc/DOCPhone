package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountProfile
import com.example.data.model.CategoryInfo
import com.example.data.model.ContactItem
import com.example.designsystem.InkBadge
import com.example.designsystem.InkBottomActionBar
import com.example.designsystem.InkDialog
import com.example.designsystem.InkEmptyState
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkOutlinedButton
import com.example.designsystem.InkSearchBar
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkTextField
import com.example.designsystem.InkTheme

@Composable
fun ContactsScreen(
    contacts: List<ContactItem>,
    accounts: List<AccountProfile>,
    categories: List<CategoryInfo>,
    searchQuery: String,
    selectedAccountKey: String?,
    selectedCategoryId: Long?,
    selectedContactIds: Set<Long>,
    hasContactsPermission: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelectAccount: (String?) -> Unit,
    onSelectCategory: (Long?) -> Unit,
    onToggleContactSelection: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onContactClick: (ContactItem) -> Unit,
    onCallClick: (String) -> Unit,
    onAddContactClick: () -> Unit,
    onBatchMoveAccount: (List<ContactItem>, AccountProfile) -> Unit,
    onBatchAssignCategories: (List<ContactItem>, Set<Long>) -> Unit,
    onBatchPickRingtone: (List<ContactItem>) -> Unit,
    onBatchDelete: (List<ContactItem>) -> Unit,
    onSaveCategory: (id: Long?, name: String, ringtoneUri: String?) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onPickRingtone: (currentUri: String?, onPicked: (String?, String?) -> Unit) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSelectionMode = selectedContactIds.isNotEmpty()
    val selectedContacts = remember(contacts, selectedContactIds) {
        contacts.filter { it.contactId in selectedContactIds }
    }

    var showAccountPickerDialog by remember { mutableStateOf(false) }
    var showCategoryPickerDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryInfo?>(null) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var deletingCategory by remember { mutableStateOf<CategoryInfo?>(null) }
    var showMoveAccountDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val activeAccountLabel = remember(accounts, selectedAccountKey) {
        accounts.firstOrNull { it.accountKey == selectedAccountKey }?.displayAlias ?: "Todas"
    }
    val activeCategoryLabel = remember(categories, selectedCategoryId) {
        categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Todas"
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Search across ALL contacts by default + Add button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InkSearchBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = "Buscar en todos los contactos…",
                modifier = Modifier.weight(1f)
            )
            InkIconButton(
                icon = Icons.Rounded.PersonAdd,
                contentDescription = "Añadir contacto",
                bordered = true,
                inverted = true,
                onClick = onAddContactClick,
                modifier = Modifier.testTag("contacts_add_button")
            )
        }

        // Batch selection contextual bar
        if (isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(InkTheme.colors.ink)
                    .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${selectedContactIds.size} SELECCIONADO(S)",
                    style = InkTheme.typography.sectionHeader,
                    color = InkTheme.colors.paper
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "TODOS",
                        style = InkTheme.typography.badge,
                        color = InkTheme.colors.paper,
                        modifier = Modifier
                            .clickable(onClick = onSelectAll)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    )
                    Text(
                        text = "CANCELAR",
                        style = InkTheme.typography.badge,
                        color = InkTheme.colors.paper,
                        modifier = Modifier
                            .clickable(onClick = onClearSelection)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    )
                }
            }
        }

        // Zero-overflow two-column Account & Category filter selectors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InkFilterSelectorBox(
                label = "CUENTA",
                value = activeAccountLabel,
                active = selectedAccountKey != null,
                onClick = { showAccountPickerDialog = true },
                onClear = if (selectedAccountKey != null) ({ onSelectAccount(null) }) else null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("filter_account_selector")
            )
            InkFilterSelectorBox(
                label = "CATEGORÍA",
                value = activeCategoryLabel,
                active = selectedCategoryId != null,
                onClick = { showCategoryPickerDialog = true },
                onClear = if (selectedCategoryId != null) ({ onSelectCategory(null) }) else null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("filter_category_selector")
            )
        }

        if (!hasContactsPermission) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                InkEmptyState(
                    icon = Icons.Rounded.PeopleOutline,
                    title = "Acceso a contactos necesario",
                    subtitle = "Concede permisos para listar, filtrar por cuentas (kSync, Outlook) y editar tus contactos.",
                    actionLabel = "Conceder permisos",
                    onActionClick = onRequestPermissions
                )
            }
        } else if (contacts.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                InkEmptyState(
                    icon = Icons.Rounded.PeopleOutline,
                    title = "Sin contactos coincidentes",
                    subtitle = if (searchQuery.isNotBlank() || selectedAccountKey != null || selectedCategoryId != null) {
                        "Prueba limpiando la búsqueda o los filtros de cuenta y categoría."
                    } else {
                        "Crea tu primer contacto o importa un archivo vCard (.vcf) desde Ajustes."
                    },
                    actionLabel = "Añadir contacto",
                    onActionClick = onAddContactClick
                )
            }
        } else {
            // Group contacts by account when showing all accounts; flat list when one account is selected
            val groupedByAccount = remember(contacts, accounts, selectedAccountKey) {
                if (selectedAccountKey != null) {
                    val accName = accounts.firstOrNull { it.accountKey == selectedAccountKey }?.displayAlias ?: "Contactos"
                    listOf(accName to contacts)
                } else {
                    val map = linkedMapOf<String, MutableList<ContactItem>>()
                    contacts.forEach { c ->
                        val label = c.primaryAccountAlias
                        map.getOrPut(label) { mutableListOf() }.add(c)
                    }
                    map.entries.map { it.key to it.value.toList() }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("contacts_list"),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                groupedByAccount.forEach { (accountTitle, groupContacts) ->
                    item(key = "acc_hdr_$accountTitle") {
                        InkSectionHeader(title = "$accountTitle (${groupContacts.size})")
                    }
                    items(groupContacts, key = { "${accountTitle}_${it.contactId}" }) { contact ->
                        val isSelected = contact.contactId in selectedContactIds
                        ContactRowItem(
                            contact = contact,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (isSelectionMode) onToggleContactSelection(contact.contactId)
                                else onContactClick(contact)
                            },
                            onLongClick = { onToggleContactSelection(contact.contactId) },
                            onCallClick = { contact.primaryPhone?.let(onCallClick) }
                        )
                        InkHairlineDivider(
                            modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal)
                        )
                    }
                }
            }
        }

        // Batch Edit bottom bar
        if (isSelectionMode) {
            InkBottomActionBar {
                InkIconButton(
                    icon = Icons.Rounded.DriveFileMove,
                    contentDescription = "Mover a otra cuenta",
                    onClick = { showMoveAccountDialog = true },
                    modifier = Modifier.weight(1f).testTag("batch_move_account")
                )
                InkIconButton(
                    icon = Icons.Rounded.Label,
                    contentDescription = "Asignar categoría",
                    onClick = { showCategoryDialog = true },
                    modifier = Modifier.weight(1f).testTag("batch_assign_category")
                )
                InkIconButton(
                    icon = Icons.Rounded.MusicNote,
                    contentDescription = "Asignar tono",
                    onClick = { onBatchPickRingtone(selectedContacts) },
                    modifier = Modifier.weight(1f).testTag("batch_ringtone")
                )
                InkIconButton(
                    icon = Icons.Rounded.Delete,
                    contentDescription = "Eliminar seleccionados",
                    tintOverride = InkTheme.colors.error,
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.weight(1f).testTag("batch_delete")
                )
            }
        }
    }

    // Filter Dialog: Select Account (clean vertical list, zero clipping)
    if (showAccountPickerDialog) {
        InkDialog(
            title = "Filtrar por cuenta",
            onDismissRequest = { showAccountPickerDialog = false },
            dismissText = "Cerrar"
        ) {
            InkListRow(
                title = "Todas las cuentas",
                subtitle = "Buscar y mostrar en todas las agendas",
                horizontalPadding = 4.dp,
                onClick = {
                    onSelectAccount(null)
                    showAccountPickerDialog = false
                },
                trailing = if (selectedAccountKey == null) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = InkTheme.colors.ink) }
                } else null
            )
            InkHairlineDivider()
            accounts.forEach { acc ->
                InkListRow(
                    title = "${acc.displayAlias} (${acc.contactCount})",
                    subtitle = acc.rawName.ifBlank { if (acc.isCustomLocal) "Cuenta local" else acc.rawType },
                    horizontalPadding = 4.dp,
                    onClick = {
                        onSelectAccount(acc.accountKey)
                        showAccountPickerDialog = false
                    },
                    trailing = if (selectedAccountKey == acc.accountKey) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = InkTheme.colors.ink) }
                    } else null
                )
                InkHairlineDivider()
            }
        }
    }

    // Filter & Manage Dialog: Select, Create, Edit, or Delete Category
    if (showCategoryPickerDialog) {
        InkDialog(
            title = "Categorías",
            onDismissRequest = { showCategoryPickerDialog = false },
            dismissText = "Cerrar"
        ) {
            InkListRow(
                title = "Todas las categorías",
                horizontalPadding = 4.dp,
                onClick = {
                    onSelectCategory(null)
                    showCategoryPickerDialog = false
                },
                trailing = if (selectedCategoryId == null) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = InkTheme.colors.ink) }
                } else null
            )
            InkHairlineDivider()
            categories.forEach { cat ->
                InkListRow(
                    title = cat.name,
                    subtitle = cat.ringtoneTitle,
                    horizontalPadding = 4.dp,
                    onClick = {
                        onSelectCategory(cat.id)
                        showCategoryPickerDialog = false
                    },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selectedCategoryId == cat.id) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Seleccionada",
                                    tint = InkTheme.colors.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            InkIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = "Editar categoría ${cat.name}",
                                bordered = false,
                                onClick = {
                                    showCategoryPickerDialog = false
                                    editingCategory = cat
                                }
                            )
                            InkIconButton(
                                icon = Icons.Rounded.Delete,
                                contentDescription = "Eliminar categoría ${cat.name}",
                                bordered = false,
                                tintOverride = InkTheme.colors.error,
                                onClick = {
                                    showCategoryPickerDialog = false
                                    deletingCategory = cat
                                }
                            )
                        }
                    }
                )
                InkHairlineDivider()
            }
            Spacer(modifier = Modifier.height(10.dp))
            InkOutlinedButton(
                text = "Nueva categoría",
                icon = Icons.Rounded.Add,
                onClick = {
                    showCategoryPickerDialog = false
                    showCreateCategoryDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contacts_new_category_button")
            )
        }
    }

    // Dialog: Create or Edit Category right from Contacts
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

    // Dialog: Confirm Category deletion
    deletingCategory?.let { cat ->
        InkDialog(
            title = "Eliminar categoría",
            onDismissRequest = { deletingCategory = null },
            dismissText = "Cancelar",
            confirmText = "Eliminar",
            onConfirm = {
                onDeleteCategory(cat.id)
                deletingCategory = null
            }
        ) {
            Text(
                text = "¿Seguro que deseas eliminar la categoría «${cat.name}»? Los contactos no se borrarán, solo se les quitará esta etiqueta.",
                style = InkTheme.typography.body,
                color = InkTheme.colors.ink
            )
        }
    }

    // Batch Dialog: Move to another account
    if (showMoveAccountDialog) {
        InkDialog(
            title = "Mover ${selectedContacts.size} contacto(s) a cuenta",
            onDismissRequest = { showMoveAccountDialog = false },
            dismissText = "Cancelar"
        ) {
            accounts.forEach { acc ->
                InkListRow(
                    title = acc.displayAlias,
                    subtitle = acc.rawName.ifBlank { if (acc.isCustomLocal) "Cuenta local personalizada" else acc.rawType },
                    horizontalPadding = 4.dp,
                    onClick = {
                        showMoveAccountDialog = false
                        onBatchMoveAccount(selectedContacts, acc)
                    }
                )
                InkHairlineDivider()
            }
        }
    }

    // Batch Dialog: Assign categories
    if (showCategoryDialog) {
        var pickedIds by remember { mutableStateOf(emptySet<Long>()) }
        InkDialog(
            title = "Categorías (${selectedContacts.size} contactos)",
            onDismissRequest = { showCategoryDialog = false },
            dismissText = "Cancelar",
            confirmText = "Aplicar",
            onConfirm = {
                showCategoryDialog = false
                onBatchAssignCategories(selectedContacts, pickedIds)
            }
        ) {
            if (categories.isEmpty()) {
                Text(
                    text = "Crea categorías desde Ajustes para organizar tus contactos.",
                    style = InkTheme.typography.subtitle
                )
            } else {
                categories.forEach { cat ->
                    val checked = cat.id in pickedIds
                    InkListRow(
                        title = cat.name,
                        horizontalPadding = 4.dp,
                        onClick = {
                            pickedIds = if (checked) pickedIds - cat.id else pickedIds + cat.id
                        },
                        trailing = {
                            Icon(
                                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = InkTheme.colors.ink
                            )
                        }
                    )
                }
            }
        }
    }

    // Batch Dialog: Confirm deletion
    if (showDeleteConfirm) {
        InkDialog(
            title = "Eliminar contactos",
            onDismissRequest = { showDeleteConfirm = false },
            dismissText = "Cancelar",
            confirmText = "Eliminar",
            onConfirm = {
                showDeleteConfirm = false
                onBatchDelete(selectedContacts)
            }
        ) {
            Text(
                text = "¿Seguro que deseas eliminar ${selectedContacts.size} contacto(s) seleccionados? Esta acción los borrará de la agenda.",
                style = InkTheme.typography.body,
                color = InkTheme.colors.ink
            )
        }
    }
}

@Composable
private fun InkFilterSelectorBox(
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control(roundedRadius = 8.dp, pillRadius = 50.dp)
    val bg = if (active) colors.ink else colors.paper
    val fg = if (active) colors.paper else colors.ink
    val labelFg = if (active) colors.paper.copy(alpha = 0.72f) else colors.inkMuted

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(bg, shape)
            .border(
                width = if (active) InkTheme.spacing.strokeStrong else InkTheme.spacing.strokeDefault,
                color = if (active) colors.ink else colors.borderStrong,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = InkTheme.typography.badge,
                color = labelFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = InkTheme.typography.button,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onClear != null) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Quitar filtro de $label",
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = "Seleccionar $label",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactRowItem(
    contact: ContactItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCallClick: () -> Unit
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 62.dp)
            .background(if (isSelected) colors.ink.copy(alpha = 0.08f) else colors.paper)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = InkTheme.spacing.screenHorizontal,
                end = InkTheme.spacing.screenHorizontal - 6.dp,
                top = 8.dp,
                bottom = 8.dp
            )
            .testTag("contact_row_${contact.contactId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(shape)
                    .background(if (isSelected) colors.ink else colors.paper, shape)
                    .border(InkTheme.spacing.strokeStrong, colors.borderStrong, shape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Seleccionado",
                        tint = colors.paper,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = contact.displayName,
                    style = InkTheme.typography.title.copy(fontWeight = FontWeight.Medium),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (contact.categoryNames.isNotEmpty()) {
                    InkBadge(text = contact.categoryNames.first(), inverted = false)
                }
            }

            val sub = buildString {
                contact.primaryPhone?.let { append(it) }
                if (contact.organization.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(contact.organization)
                }
            }
            if (sub.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = InkTheme.typography.subtitle,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!isSelectionMode && !contact.primaryPhone.isNullOrBlank()) {
            InkIconButton(
                icon = Icons.Rounded.Call,
                contentDescription = "Llamar a ${contact.displayName}",
                bordered = false,
                onClick = onCallClick,
                modifier = Modifier.testTag("contact_call_${contact.contactId}")
            )
        }
    }
}
