package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CallDirection
import com.example.data.model.CallRecord
import com.example.data.model.ContactItem
import com.example.data.model.ShareFormat
import com.example.data.repository.CallLogRepository
import com.example.data.util.VCardCodec
import com.example.designsystem.InkBadge
import com.example.designsystem.InkBottomSheetFrame
import com.example.designsystem.InkCard
import com.example.designsystem.InkDialog
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkOutlinedButton
import com.example.designsystem.InkPageHeader
import com.example.designsystem.InkPrimaryButton
import com.example.designsystem.InkScreenScaffold
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkTheme
import com.example.telecom.TelecomHelper

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailScreen(
    contact: ContactItem?,
    unknownNumber: String?,
    callHistory: List<CallRecord>,
    isBlocked: Boolean,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onToggleFavorite: (ContactItem) -> Unit,
    onEditContact: (ContactItem) -> Unit,
    onCreateFromUnknown: (String) -> Unit,
    onDeleteContact: (ContactItem) -> Unit,
    onPickIndividualRingtone: (ContactItem) -> Unit,
    onBlockToggle: (String, Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = InkTheme.colors

    var showShareSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val displayTitle = contact?.displayName ?: unknownNumber.orEmpty().ifBlank { "Desconocido" }
    val primaryPhone = contact?.primaryPhone ?: unknownNumber.orEmpty()

    InkScreenScaffold(
        topBar = {
            InkPageHeader(
                title = "Información",
                onBackClick = onBack,
                trailing = {
                    if (contact != null) {
                        InkIconButton(
                            icon = Icons.Rounded.Delete,
                            contentDescription = "Eliminar contacto",
                            bordered = false,
                            tintOverride = colors.error,
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        )
                    }
                }
            )
        }
    ) { contentModifier ->
        LazyColumn(
            modifier = contentModifier
                .fillMaxSize()
                .testTag("contact_detail_list"),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // HEADER: Contact Name on top + Favorite, Edit, Share actions directly underneath
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val avatarShape = InkTheme.shapes.iconFrame(roundedRadius = 14.dp)
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(avatarShape)
                            .border(InkTheme.spacing.strokeStrong, colors.borderStrong, avatarShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!contact?.photoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = contact!!.photoUri,
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = contact?.initials ?: "#",
                                style = InkTheme.typography.display.copy(fontSize = 26.sp),
                                color = colors.ink
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = displayTitle,
                        style = InkTheme.typography.display.copy(fontSize = 28.sp, lineHeight = 34.sp),
                        color = colors.ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("detail_contact_name")
                    )

                    if (contact != null && (contact.organization.isNotBlank() || contact.jobTitle.isNotBlank())) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = listOf(contact.jobTitle, contact.organization).filter { it.isNotBlank() }.joinToString(" · "),
                            style = InkTheme.typography.subtitle,
                            color = colors.inkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (contact != null && contact.categoryNames.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            contact.categoryNames.forEach { cat ->
                                InkBadge(text = cat, inverted = false)
                            }
                        }
                    }

                    if (isBlocked) {
                        Spacer(modifier = Modifier.height(8.dp))
                        InkBadge(text = "NÚMERO BLOQUEADO", inverted = true, isError = true)
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Primary requested action buttons: Favorito / Quitar favorito, Editar, Compartir
                    if (contact != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailActionTile(
                                icon = if (contact.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                label = if (contact.isStarred) "Quitar fav." else "Favorito",
                                active = contact.isStarred,
                                onClick = { onToggleFavorite(contact) },
                                modifier = Modifier.weight(1f).testTag("detail_favorite_button")
                            )
                            DetailActionTile(
                                icon = Icons.Rounded.Edit,
                                label = "Editar",
                                active = false,
                                onClick = { onEditContact(contact) },
                                modifier = Modifier.weight(1f).testTag("detail_edit_button")
                            )
                            DetailActionTile(
                                icon = Icons.Rounded.Share,
                                label = "Compartir",
                                active = false,
                                onClick = { showShareSheet = true },
                                modifier = Modifier.weight(1f).testTag("detail_share_button")
                            )
                        }
                    } else if (primaryPhone.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            InkPrimaryButton(
                                text = "Guardar contacto",
                                icon = Icons.Rounded.PersonAdd,
                                onClick = { onCreateFromUnknown(primaryPhone) },
                                modifier = Modifier.weight(1f).testTag("detail_save_unknown_button")
                            )
                            InkOutlinedButton(
                                text = "Compartir",
                                icon = Icons.Rounded.Share,
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, primaryPhone)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Compartir número"))
                                }
                            )
                        }
                    }

                    // Quick Message (SMS / WhatsApp) & Block row
                    if (primaryPhone.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InkOutlinedButton(
                                text = "SMS",
                                icon = Icons.Rounded.ChatBubbleOutline,
                                onClick = { TelecomHelper.openSms(context, primaryPhone) },
                                modifier = Modifier.weight(1f).testTag("detail_sms_button")
                            )
                            InkOutlinedButton(
                                text = "WhatsApp",
                                icon = Icons.Rounded.Forum,
                                onClick = { TelecomHelper.openWhatsApp(context, primaryPhone) },
                                modifier = Modifier.weight(1f).testTag("detail_whatsapp_button")
                            )
                            InkIconButton(
                                icon = Icons.Rounded.Block,
                                contentDescription = if (isBlocked) "Desbloquear número" else "Bloquear número",
                                bordered = true,
                                inverted = isBlocked,
                                tintOverride = if (isBlocked) null else colors.error,
                                onClick = { onBlockToggle(primaryPhone, !isBlocked) },
                                modifier = Modifier.testTag("detail_block_button")
                            )
                        }
                    }
                }
            }

            // DETAILS SECTION: Phones (with direct call icon on right), Emails, Address, etc.
            item {
                InkSectionHeader(title = "Detalles del contacto")
            }

            if (contact != null) {
                items(contact.phones) { phone ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp)
                            .padding(
                                start = InkTheme.spacing.screenHorizontal,
                                end = InkTheme.spacing.screenHorizontal - 6.dp,
                                top = 6.dp,
                                bottom = 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onCall(phone.number) }
                        ) {
                            Text(
                                text = phone.number,
                                style = InkTheme.typography.title.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink
                            )
                            Text(
                                text = phone.label,
                                style = InkTheme.typography.caption,
                                color = colors.inkMuted
                            )
                        }
                        InkIconButton(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = "SMS a ${phone.number}",
                            bordered = false,
                            onClick = { TelecomHelper.openSms(context, phone.number) }
                        )
                        InkIconButton(
                            icon = Icons.Rounded.Call,
                            contentDescription = "Llamar a ${phone.number}",
                            bordered = true,
                            inverted = true,
                            onClick = { onCall(phone.number) },
                            modifier = Modifier.testTag("detail_call_phone_${phone.number}")
                        )
                    }
                    InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                }

                items(contact.emails) { email ->
                    InkListRow(
                        title = email.address,
                        subtitle = "Correo · ${email.label}",
                        leadingIcon = Icons.Rounded.Email,
                        onClick = { TelecomHelper.openEmail(context, email.address) }
                    )
                    InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                }

                if (contact.address.isNotBlank()) {
                    item {
                        InkListRow(
                            title = contact.address,
                            subtitle = "Dirección",
                            leadingIcon = Icons.Rounded.LocationOn,
                            onClick = { TelecomHelper.openMaps(context, contact.address) }
                        )
                        InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                    }
                }

                if (contact.organization.isNotBlank() || contact.jobTitle.isNotBlank()) {
                    item {
                        InkListRow(
                            title = contact.organization.ifBlank { contact.jobTitle },
                            subtitle = contact.jobTitle.ifBlank { "Organización" },
                            leadingIcon = Icons.Rounded.WorkOutline
                        )
                        InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                    }
                }

                if (contact.website.isNotBlank()) {
                    item {
                        InkListRow(
                            title = contact.website,
                            subtitle = "Sitio web",
                            leadingIcon = Icons.Rounded.Language
                        )
                        InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                    }
                }

                if (contact.birthday.isNotBlank()) {
                    item {
                        InkListRow(
                            title = contact.birthday,
                            subtitle = "Cumpleaños",
                            leadingIcon = Icons.Rounded.Cake
                        )
                        InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                    }
                }

                if (contact.notes.isNotBlank()) {
                    item {
                        InkListRow(
                            title = contact.notes,
                            subtitle = "Notas",
                            leadingIcon = Icons.Rounded.Notes
                        )
                        InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                    }
                }

                item {
                    InkListRow(
                        title = contact.resolvedRingtoneTitle,
                        subtitle = "Tono de llamada · ${contact.ringtoneSource.label} (toca para cambiar)",
                        leadingIcon = Icons.Rounded.MusicNote,
                        onClick = { onPickIndividualRingtone(contact) },
                        modifier = Modifier.testTag("detail_ringtone_row")
                    )
                    InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                }
            } else if (primaryPhone.isNotBlank()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp)
                            .padding(
                                start = InkTheme.spacing.screenHorizontal,
                                end = InkTheme.spacing.screenHorizontal - 6.dp,
                                top = 6.dp,
                                bottom = 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = primaryPhone,
                                style = InkTheme.typography.title.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink
                            )
                            Text(
                                text = "Número no guardado",
                                style = InkTheme.typography.caption,
                                color = colors.inkMuted
                            )
                        }
                        InkIconButton(
                            icon = Icons.Rounded.Call,
                            contentDescription = "Llamar a $primaryPhone",
                            bordered = true,
                            inverted = true,
                            onClick = { onCall(primaryPhone) }
                        )
                    }
                }
            }

            // CALL HISTORY SECTION: All incoming & outgoing calls with this contact
            item {
                InkSectionHeader(title = "Histórico de llamadas (${callHistory.size})")
            }

            if (callHistory.isEmpty()) {
                item {
                    Text(
                        text = "No hay llamadas registradas con este contacto.",
                        style = InkTheme.typography.subtitle,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 10.dp)
                    )
                }
            } else {
                items(callHistory, key = { it.id }) { call ->
                    val isMissed = call.direction == CallDirection.MISSED || call.direction == CallDirection.REJECTED
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = call.direction.symbol,
                            style = InkTheme.typography.title.copy(fontWeight = FontWeight.Bold),
                            color = if (isMissed) colors.error else colors.ink,
                            modifier = Modifier.width(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = CallLogRepository.formatFullDateTime(call.timestamp),
                                style = InkTheme.typography.body.copy(fontWeight = FontWeight.Medium),
                                color = if (isMissed) colors.error else colors.ink
                            )
                            Text(
                                text = "${call.direction.label} · ${CallLogRepository.formatDuration(call.durationSeconds)}",
                                style = InkTheme.typography.caption,
                                color = colors.inkMuted
                            )
                        }
                    }
                    InkHairlineDivider(modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal))
                }
            }

            // ACCOUNTS SECTION AT BOTTOM (exact user spec: "Por último, debajo, las cuentas en las que está (ksync, outlook)")
            if (contact != null && contact.accounts.isNotEmpty()) {
                item {
                    InkSectionHeader(title = "Cuentas vinculadas")
                }
                items(contact.accounts) { acc ->
                    InkCard(
                        modifier = Modifier.padding(
                            horizontal = InkTheme.spacing.screenHorizontal,
                            vertical = 4.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.displayAlias,
                                    style = InkTheme.typography.title.copy(fontWeight = FontWeight.Bold),
                                    color = colors.ink
                                )
                                val techInfo = listOf(acc.rawName, acc.rawType)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                    .ifBlank { "Agenda local del dispositivo" }
                                Text(
                                    text = techInfo,
                                    style = InkTheme.typography.caption,
                                    color = colors.inkMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            InkBadge(text = acc.displayAlias, inverted = true)
                        }
                    }
                }
            }
        }
    }

    // Multi-format Share Bottom Sheet
    if (showShareSheet && contact != null) {
        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            containerColor = Color.Transparent,
            dragHandle = null
        ) {
            InkBottomSheetFrame(title = "Compartir contacto") {
                ShareFormat.entries.forEach { format ->
                    InkListRow(
                        title = format.title,
                        subtitle = format.subtitle,
                        horizontalPadding = 4.dp,
                        onClick = {
                            showShareSheet = false
                            when (format) {
                                ShareFormat.VCARD -> {
                                    val intent = VCardCodec.createShareVCardIntent(
                                        context,
                                        listOf(contact),
                                        contact.displayName
                                    )
                                    if (intent != null) {
                                        context.startActivity(Intent.createChooser(intent, "Compartir vCard"))
                                    } else {
                                        onNotify("No se pudo generar el archivo vCard")
                                    }
                                }
                                ShareFormat.FULL_TEXT -> {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, VCardCodec.toFullText(contact))
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Compartir texto completo"))
                                }
                                ShareFormat.COMPACT_TEXT -> {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, VCardCodec.toCompactText(contact))
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Compartir contacto"))
                                }
                                ShareFormat.COPY_CLIPBOARD -> {
                                    clipboard.setText(AnnotatedString(VCardCodec.toFullText(contact)))
                                    onNotify("Contacto copiado al portapapeles")
                                }
                            }
                        }
                    )
                    InkHairlineDivider()
                }
            }
        }
    }

    if (showDeleteConfirm && contact != null) {
        InkDialog(
            title = "Eliminar contacto",
            onDismissRequest = { showDeleteConfirm = false },
            dismissText = "Cancelar",
            confirmText = "Eliminar",
            onConfirm = {
                showDeleteConfirm = false
                onDeleteContact(contact)
            }
        ) {
            Text(
                text = "¿Seguro que quieres eliminar a ${contact.displayName} de tu agenda?",
                style = InkTheme.typography.body,
                color = colors.ink
            )
        }
    }
}

@Composable
private fun DetailActionTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control()
    val bg = if (active) colors.ink else colors.paper
    val fg = if (active) colors.paper else colors.ink

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .clip(shape)
            .background(bg, shape)
            .border(InkTheme.spacing.strokeStrong, colors.borderStrong, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = InkTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
