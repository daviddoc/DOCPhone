package com.example.ui.screens

import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AccountProfile
import com.example.data.model.CategoryInfo
import com.example.data.model.ContactDraft
import com.example.data.model.EmailEntry
import com.example.data.model.PhoneEntry
import com.example.designsystem.InkBottomActionBar
import com.example.designsystem.InkDialog
import com.example.designsystem.InkFilterChip
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkOutlinedButton
import com.example.designsystem.InkPageHeader
import com.example.designsystem.InkPrimaryButton
import com.example.designsystem.InkScreenScaffold
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkSwitchRow
import com.example.designsystem.InkTextField
import com.example.designsystem.InkTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactEditorScreen(
    initialDraft: ContactDraft,
    accounts: List<AccountProfile>,
    categories: List<CategoryInfo>,
    onPickRingtone: (currentUri: String?, onSelected: (String?, String?) -> Unit) -> Unit,
    onCreateCategory: (name: String, ringtoneUri: String?) -> Unit = { _, _ -> },
    onSave: (ContactDraft) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler(onBack = onCancel)

    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var showAllFields by remember {
        mutableStateOf(
            initialDraft.address.isNotBlank() ||
                initialDraft.organization.isNotBlank() ||
                initialDraft.jobTitle.isNotBlank() ||
                initialDraft.website.isNotBlank() ||
                initialDraft.birthday.isNotBlank() ||
                initialDraft.notes.isNotBlank()
        )
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            draft = draft.copy(photoUri = uri.toString())
        }
    }

    val isEditing = draft.editingContactId != null
    val canSave = draft.displayName.isNotBlank() || draft.phones.any { it.number.isNotBlank() }

    InkScreenScaffold(
        topBar = {
            InkPageHeader(
                title = if (isEditing) "Editar contacto" else "Nuevo contacto",
                onBackClick = onCancel
            )
        },
        bottomBar = {
            InkBottomActionBar {
                InkOutlinedButton(
                    text = "Cancelar",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                )
                InkPrimaryButton(
                    text = "Guardar",
                    enabled = canSave,
                    onClick = { onSave(draft) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_save_button")
                )
            }
        }
    ) { contentModifier ->
        LazyColumn(
            modifier = contentModifier
                .fillMaxSize()
                .testTag("contact_editor_form"),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Simplified core fields
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InkTextField(
                        value = draft.displayName,
                        onValueChange = { draft = draft.copy(displayName = it) },
                        label = "Nombre completo",
                        placeholder = "Ej. María García",
                        modifier = Modifier.testTag("editor_name_input")
                    )

                    // Phone numbers list
                    draft.phones.forEachIndexed { idx, phone ->
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InkTextField(
                                value = phone.number,
                                onValueChange = { next ->
                                    val updated = draft.phones.toMutableList()
                                    updated[idx] = phone.copy(number = next)
                                    draft = draft.copy(phones = updated)
                                },
                                label = if (idx == 0) "Teléfono (${phone.label})" else "Teléfono ${idx + 1} (${phone.label})",
                                placeholder = "+34 600 000 000",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("editor_phone_input_$idx")
                            )
                            if (draft.phones.size > 1 || phone.number.isNotBlank()) {
                                InkIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Quitar teléfono",
                                    bordered = false,
                                    onClick = {
                                        val updated = draft.phones.toMutableList()
                                        if (updated.size > 1) {
                                            updated.removeAt(idx)
                                        } else {
                                            updated[0] = phone.copy(number = "")
                                        }
                                        draft = draft.copy(phones = updated)
                                    },
                                    modifier = Modifier.testTag("editor_remove_phone_$idx")
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InkFilterChip(
                            label = "+ Añadir teléfono",
                            selected = false,
                            onClick = {
                                val nextType = when (draft.phones.size) {
                                    1 -> ContactsContract.CommonDataKinds.Phone.TYPE_WORK to "Trabajo"
                                    2 -> ContactsContract.CommonDataKinds.Phone.TYPE_HOME to "Casa"
                                    else -> ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE to "Móvil"
                                }
                                draft = draft.copy(
                                    phones = draft.phones + PhoneEntry("", nextType.second, nextType.first)
                                )
                            }
                        )
                    }

                    // Emails list
                    draft.emails.forEachIndexed { idx, email ->
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InkTextField(
                                value = email.address,
                                onValueChange = { next ->
                                    val updated = draft.emails.toMutableList()
                                    updated[idx] = email.copy(address = next)
                                    draft = draft.copy(emails = updated)
                                },
                                label = if (idx == 0) "Correo electrónico" else "Correo ${idx + 1}",
                                placeholder = "nombre@ejemplo.com",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.weight(1f)
                            )
                            if (draft.emails.size > 1 || email.address.isNotBlank()) {
                                InkIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Quitar correo",
                                    bordered = false,
                                    onClick = {
                                        val updated = draft.emails.toMutableList()
                                        if (updated.size > 1) {
                                            updated.removeAt(idx)
                                        } else {
                                            updated[0] = email.copy(address = "")
                                        }
                                        draft = draft.copy(emails = updated)
                                    }
                                )
                            }
                        }
                    }

                    InkFilterChip(
                        label = "+ Añadir correo",
                        selected = false,
                        onClick = {
                            draft = draft.copy(
                                emails = draft.emails + EmailEntry(
                                    "",
                                    "Trabajo",
                                    ContactsContract.CommonDataKinds.Email.TYPE_WORK
                                )
                            )
                        }
                    )
                }
            }

            // Account selector
            item {
                InkSectionHeader(title = "Cuenta")
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        InkFilterChip(
                            label = acc.displayAlias,
                            selected = draft.selectedAccountKey == acc.accountKey,
                            onClick = { draft = draft.copy(selectedAccountKey = acc.accountKey) }
                        )
                    }
                }
            }

            // Categories selector (with quick '+ Nueva categoría')
            item {
                InkSectionHeader(title = "Categorías")
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val selected = cat.id in draft.selectedCategoryIds
                        InkFilterChip(
                            label = cat.name,
                            selected = selected,
                            onClick = {
                                val next = if (selected) draft.selectedCategoryIds - cat.id
                                else draft.selectedCategoryIds + cat.id
                                draft = draft.copy(selectedCategoryIds = next)
                            }
                        )
                    }
                    InkFilterChip(
                        label = "+ Nueva",
                        selected = false,
                        onClick = { showCreateCategoryDialog = true }
                    )
                }
            }

            // Favorite & Individual Ringtone
            item {
                InkSectionHeader(title = "Preferencias del contacto")
                InkSwitchRow(
                    title = "Contacto favorito",
                    subtitle = "Mostrar en la pestaña Favoritos",
                    checked = draft.isStarred,
                    onCheckedChange = { draft = draft.copy(isStarred = it) }
                )
                InkListRow(
                    title = "Tono individual",
                    subtitle = draft.individualRingtoneTitle ?: "Heredar de categoría o cuenta",
                    leadingIcon = Icons.Rounded.MusicNote,
                    onClick = {
                        onPickRingtone(draft.individualRingtoneUri) { uri, title ->
                            draft = draft.copy(
                                individualRingtoneUri = uri,
                                individualRingtoneTitle = title
                            )
                        }
                    },
                    trailing = if (draft.individualRingtoneUri != null) {
                        {
                            InkIconButton(
                                icon = Icons.Rounded.Close,
                                contentDescription = "Quitar tono individual",
                                bordered = false,
                                onClick = {
                                    draft = draft.copy(
                                        individualRingtoneUri = null,
                                        individualRingtoneTitle = null
                                    )
                                }
                            )
                        }
                    } else null
                )
            }

            // Expandable toggle for ALL remaining fields
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal)
                ) {
                    InkOutlinedButton(
                        text = if (showAllFields) "Ocultar campos adicionales" else "Mostrar todos los campos",
                        icon = if (showAllFields) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        onClick = { showAllFields = !showAllFields },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_toggle_all_fields")
                    )

                    AnimatedVisibility(visible = showAllFields) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Photo picker row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val photoShape = InkTheme.shapes.iconFrame(10.dp)
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(photoShape)
                                        .border(InkTheme.spacing.strokeStrong, InkTheme.colors.borderStrong, photoShape)
                                        .clickable {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!draft.photoUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = draft.photoUri,
                                            contentDescription = "Foto del contacto",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.AddAPhoto,
                                            contentDescription = "Elegir foto",
                                            tint = InkTheme.colors.ink
                                        )
                                    }
                                }
                                InkOutlinedButton(
                                    text = if (draft.photoUri.isNullOrBlank()) "Elegir foto" else "Cambiar foto",
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                            }

                            InkTextField(
                                value = draft.organization,
                                onValueChange = { draft = draft.copy(organization = it) },
                                label = "Empresa / Organización",
                                placeholder = "Ej. Hospital Universitario"
                            )
                            InkTextField(
                                value = draft.jobTitle,
                                onValueChange = { draft = draft.copy(jobTitle = it) },
                                label = "Puesto / Cargo",
                                placeholder = "Ej. Especialista"
                            )
                            InkTextField(
                                value = draft.address,
                                onValueChange = { draft = draft.copy(address = it) },
                                label = "Dirección postal",
                                placeholder = "Calle, número, ciudad",
                                singleLine = false
                            )
                            InkTextField(
                                value = draft.website,
                                onValueChange = { draft = draft.copy(website = it) },
                                label = "Sitio web",
                                placeholder = "https://..."
                            )
                            InkTextField(
                                value = draft.birthday,
                                onValueChange = { draft = draft.copy(birthday = it) },
                                label = "Cumpleaños",
                                placeholder = "YYYY-MM-DD"
                            )
                            InkTextField(
                                value = draft.notes,
                                onValueChange = { draft = draft.copy(notes = it) },
                                label = "Notas",
                                placeholder = "Información adicional…",
                                singleLine = false
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateCategoryDialog) {
        var newCatName by remember { mutableStateOf("") }
        var newCatRingtoneUri by remember { mutableStateOf<String?>(null) }
        var newCatRingtoneTitle by remember { mutableStateOf("Heredar de cuenta") }

        InkDialog(
            title = "Nueva categoría",
            onDismissRequest = { showCreateCategoryDialog = false },
            dismissText = "Cancelar",
            confirmText = "Crear",
            confirmEnabled = newCatName.isNotBlank(),
            onConfirm = {
                onCreateCategory(newCatName, newCatRingtoneUri)
                showCreateCategoryDialog = false
            }
        ) {
            InkTextField(
                value = newCatName,
                onValueChange = { newCatName = it },
                label = "Nombre de categoría",
                placeholder = "Ej. Médicos, Familia, Urgencias"
            )
            Spacer(modifier = Modifier.height(10.dp))
            InkListRow(
                title = "Tono de categoría",
                subtitle = newCatRingtoneTitle,
                leadingIcon = Icons.Rounded.MusicNote,
                horizontalPadding = 0.dp,
                onClick = {
                    onPickRingtone(newCatRingtoneUri) { uri, title ->
                        newCatRingtoneUri = uri
                        newCatRingtoneTitle = title ?: "Heredar de cuenta"
                    }
                }
            )
        }
    }
}
