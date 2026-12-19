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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MarkChatUnread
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactItem
import com.example.data.model.SmsConversation
import com.example.data.model.SmsTimeSection
import com.example.data.repository.SmsRepository
import com.example.data.util.T9Matcher
import com.example.designsystem.InkBadge
import com.example.designsystem.InkDialog
import com.example.designsystem.InkEmptyState
import com.example.designsystem.InkFilterChip
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkSearchBar
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkTextField
import com.example.designsystem.InkTheme

@Composable
fun MessagesScreen(
    sections: List<SmsTimeSection>,
    contacts: List<ContactItem>,
    searchQuery: String,
    unreadOnly: Boolean,
    unreadConversationsCount: Int,
    hasSmsPermission: Boolean,
    isDefaultSmsApp: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onFilterUnreadChange: (Boolean) -> Unit,
    onConversationClick: (SmsConversation) -> Unit,
    onStartNewConversation: (address: String) -> Unit,
    onDirectCallClick: (String) -> Unit,
    onDeleteConversation: (SmsConversation) -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showNewMessageDialog by remember { mutableStateOf(false) }
    var deletingConversation by remember { mutableStateOf<SmsConversation?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        // Search across all messages, contacts & numbers + New SMS button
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
                placeholder = "Buscar mensajes, contactos o números…",
                modifier = Modifier
                    .weight(1f)
                    .testTag("messages_search_input")
            )
            InkIconButton(
                icon = Icons.Rounded.Edit,
                contentDescription = "Nuevo mensaje SMS",
                bordered = true,
                inverted = true,
                onClick = { showNewMessageDialog = true },
                modifier = Modifier.testTag("messages_new_button")
            )
        }

        // Filter strip: Todos vs No leídos (matches Recents visual cadence)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InkFilterChip(
                label = "Todos",
                selected = !unreadOnly,
                onClick = { onFilterUnreadChange(false) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("messages_filter_all")
            )
            InkFilterChip(
                label = if (unreadConversationsCount > 0) "No leídos ($unreadConversationsCount)" else "No leídos",
                selected = unreadOnly,
                onClick = { onFilterUnreadChange(true) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("messages_filter_unread")
            )
        }

        if (!hasSmsPermission) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InkEmptyState(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    title = "Permiso de SMS requerido",
                    subtitle = "Concede acceso a tus mensajes para leer, buscar y enviar SMS desde DOCPhone.",
                    actionLabel = "Conceder permisos",
                    onActionClick = onRequestPermissions
                )
            }
            return
        }

        if (sections.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InkEmptyState(
                    icon = if (unreadOnly) Icons.Rounded.MarkChatUnread else Icons.Rounded.ChatBubbleOutline,
                    title = when {
                        searchQuery.isNotBlank() -> "Sin mensajes coincidentes"
                        unreadOnly -> "Sin mensajes sin leer"
                        else -> "Sin mensajes SMS"
                    },
                    subtitle = when {
                        searchQuery.isNotBlank() -> "Prueba con otro contacto, número o palabra del mensaje."
                        unreadOnly -> "Estás al día con todos tus mensajes."
                        else -> "Aquí aparecerán tus conversaciones SMS agrupadas por fecha igual que en Recientes."
                    },
                    actionLabel = if (searchQuery.isBlank() && !unreadOnly) "Nuevo mensaje" else null,
                    onActionClick = if (searchQuery.isBlank() && !unreadOnly) ({ showNewMessageDialog = true }) else null
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("messages_list"),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (!isDefaultSmsApp) {
                item(key = "default_sms_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp)
                            .clip(InkTheme.shapes.control())
                            .border(InkTheme.spacing.strokeDefault, InkTheme.colors.borderStrong, InkTheme.shapes.control())
                            .clickable(onClick = onRequestDefaultSms)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Activar DOCPhone como app de SMS",
                                style = InkTheme.typography.button,
                                color = InkTheme.colors.ink
                            )
                            Text(
                                text = "Necesario para recibir notificaciones, marcar como leídos y borrar hilos",
                                style = InkTheme.typography.caption,
                                color = InkTheme.colors.inkMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        InkBadge(text = "ACTIVAR", inverted = true)
                    }
                }
            }

            sections.forEach { section ->
                item(key = "sms_sec_${section.sectionId}") {
                    InkSectionHeader(
                        title = section.title,
                        badge = section.badge
                    )
                }

                items(section.conversations, key = { it.conversationKey }) { conv ->
                    SmsConversationRow(
                        conversation = conv,
                        onClick = { onConversationClick(conv) },
                        onLongClick = { deletingConversation = conv },
                        onCallClick = { onDirectCallClick(conv.address) },
                        onCopyOtp = { code ->
                            clipboard.setText(AnnotatedString(code))
                            onNotify("Código $code copiado")
                        }
                    )
                    InkHairlineDivider(
                        modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal)
                    )
                }
            }
        }
    }

    // Dialog: Compose new SMS (pick contact or type phone number)
    if (showNewMessageDialog) {
        var recipientInput by remember { mutableStateOf("") }
        val matchingContacts = remember(contacts, recipientInput) {
            val q = recipientInput.trim()
            val withPhones = contacts.filter { !it.primaryPhone.isNullOrBlank() }
            if (q.isBlank()) withPhones.take(6)
            else withPhones.filter { T9Matcher.matchesTextQuery(it, q) }.take(6)
        }
        val canStartDirect = recipientInput.any { it.isDigit() }

        InkDialog(
            title = "Nuevo mensaje SMS",
            onDismissRequest = { showNewMessageDialog = false },
            dismissText = "Cancelar",
            confirmText = if (canStartDirect) "Escribir" else null,
            confirmEnabled = canStartDirect,
            onConfirm = {
                val target = recipientInput.trim()
                showNewMessageDialog = false
                if (target.isNotBlank()) onStartNewConversation(target)
            }
        ) {
            InkTextField(
                value = recipientInput,
                onValueChange = { recipientInput = it },
                label = "Número o contacto",
                placeholder = "Ej. +34 600 000 000 o nombre",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.testTag("new_sms_recipient_input")
            )
            if (matchingContacts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "CONTACTOS",
                    style = InkTheme.typography.badge,
                    color = InkTheme.colors.inkMuted
                )
                Spacer(modifier = Modifier.height(4.dp))
                matchingContacts.forEach { contact ->
                    val phone = contact.primaryPhone ?: return@forEach
                    InkListRow(
                        title = contact.displayName,
                        subtitle = "${contact.primaryAccountAlias} · $phone",
                        horizontalPadding = 2.dp,
                        onClick = {
                            showNewMessageDialog = false
                            onStartNewConversation(phone)
                        }
                    )
                    InkHairlineDivider()
                }
            }
        }
    }

    // Dialog: Delete conversation confirmation (long-press)
    deletingConversation?.let { conv ->
        InkDialog(
            title = "Eliminar conversación",
            onDismissRequest = { deletingConversation = null },
            dismissText = "Cancelar",
            confirmText = "Eliminar",
            onConfirm = {
                deletingConversation = null
                onDeleteConversation(conv)
            }
        ) {
            Text(
                text = "¿Seguro que deseas eliminar los ${conv.messageCount} mensaje(s) de ${conv.displayName}?",
                style = InkTheme.typography.body,
                color = InkTheme.colors.ink
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmsConversationRow(
    conversation: SmsConversation,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCallClick: () -> Unit,
    onCopyOtp: (String) -> Unit
) {
    val colors = InkTheme.colors
    val hasUnread = conversation.unreadCount > 0
    val timeLabel = remember(conversation.latestTimestamp) {
        SmsRepository.formatTime(conversation.latestTimestamp)
    }
    val otpCode = remember(conversation.latestBody, conversation.isLastIncoming) {
        if (conversation.isLastIncoming) SmsRepository.extractOtpCode(conversation.latestBody) else null
    }
    val canCall = conversation.address.any { it.isDigit() } && !conversation.address.any { it.isLetter() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 72.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = InkTheme.spacing.screenHorizontal,
                end = InkTheme.spacing.screenHorizontal - 6.dp
            )
            .testTag("sms_conversation_${conversation.conversationKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        ) {
            // Line 1: Contact Name + Unread badge + Time & count
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = conversation.displayName,
                    style = InkTheme.typography.title.copy(
                        fontWeight = if (hasUnread) FontWeight.ExtraBold else FontWeight.SemiBold
                    ),
                    color = if (conversation.isBlocked) colors.error else colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasUnread) {
                    InkBadge(
                        text = "${conversation.unreadCount}",
                        inverted = true
                    )
                }
                Text(
                    text = "${conversation.dateShortLabel} · $timeLabel (${conversation.messageCount})",
                    style = InkTheme.typography.caption.copy(
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (hasUnread) colors.ink else colors.inkMuted,
                    maxLines = 1
                )
            }

            // Line 2: Origin account badge (same as Recents!)
            if (!conversation.accountAlias.isNullOrBlank() || conversation.isBlocked) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!conversation.accountAlias.isNullOrBlank()) {
                        InkBadge(text = conversation.accountAlias, inverted = false)
                    }
                    if (conversation.isBlocked) {
                        InkBadge(text = "BLOQUEADO", inverted = true, isError = true)
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            // Line 3: Latest message preview
            val preview = if (conversation.isLastIncoming) {
                conversation.latestBody
            } else {
                "Tú: ${conversation.latestBody}"
            }
            Text(
                text = preview.replace("\n", " "),
                style = InkTheme.typography.subtitle.copy(
                    fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (hasUnread) colors.ink else colors.inkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Bonus: 1-tap OTP verification code copy chip
            if (otpCode != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val chipShape = InkTheme.shapes.control(roundedRadius = 6.dp, pillRadius = 50.dp)
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(chipShape)
                        .background(colors.paper, chipShape)
                        .border(InkTheme.spacing.strokeStrong, colors.borderStrong, chipShape)
                        .clickable { onCopyOtp(otpCode) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copiar código",
                        tint = colors.ink,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Copiar código $otpCode",
                        style = InkTheme.typography.badge,
                        color = colors.ink
                    )
                }
            }
        }

        if (canCall) {
            Spacer(modifier = Modifier.width(6.dp))
            InkIconButton(
                icon = Icons.Rounded.Call,
                contentDescription = "Llamar a ${conversation.displayName}",
                bordered = true,
                onClick = onCallClick,
                modifier = Modifier.testTag("sms_call_${conversation.conversationKey}")
            )
        }
    }
}
