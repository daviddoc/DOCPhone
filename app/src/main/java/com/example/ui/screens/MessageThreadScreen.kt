package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactItem
import com.example.data.model.SimSlotInfo
import com.example.data.model.SmsConversation
import com.example.data.model.SmsMessageItem
import com.example.data.repository.SmsRepository
import com.example.designsystem.InkBadge
import com.example.designsystem.InkDialog
import com.example.designsystem.InkEmptyState
import com.example.designsystem.InkFilterChip
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkListRow
import com.example.designsystem.InkPageHeader
import com.example.designsystem.InkScreenScaffold
import com.example.designsystem.InkSearchBar
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkTheme
import java.util.Calendar

@Composable
fun MessageThreadScreen(
    address: String,
    conversation: SmsConversation?,
    contact: ContactItem?,
    activeSims: List<SimSlotInfo>,
    isBlocked: Boolean,
    isDefaultSmsApp: Boolean,
    onBack: () -> Unit,
    onSendSms: (address: String, body: String, subscriptionId: Int) -> Unit,
    onCallClick: (String) -> Unit,
    onOpenContactInfo: () -> Unit,
    onToggleBlock: (String, Boolean) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onDeleteConversation: (SmsConversation) -> Unit,
    onMarkRead: (SmsConversation) -> Unit,
    onNotify: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = InkTheme.colors

    var draftText by remember(address) { mutableStateOf("") }
    var showInThreadSearch by remember { mutableStateOf(false) }
    var threadSearchQuery by remember { mutableStateOf("") }
    var selectedSim by remember(activeSims) { mutableStateOf(activeSims.firstOrNull()) }
    var activeMessageAction by remember { mutableStateOf<SmsMessageItem?>(null) }
    var showDeleteThreadConfirm by remember { mutableStateOf(false) }

    val displayTitle = contact?.displayName ?: conversation?.displayName ?: address
    val accountAlias = contact?.primaryAccountAlias ?: conversation?.accountAlias
    val allMessages = conversation?.messages.orEmpty()
    val filteredMessages = remember(allMessages, threadSearchQuery) {
        val q = threadSearchQuery.trim()
        if (q.isBlank()) allMessages
        else allMessages.filter { it.body.contains(q, ignoreCase = true) }
    }
    val canCall = address.any { it.isDigit() } && !address.any { it.isLetter() }

    val listState = rememberLazyListState()

    // Mark unread messages as read automatically upon opening
    LaunchedEffect(conversation?.conversationKey, conversation?.unreadCount) {
        if (conversation != null && conversation.unreadCount > 0 && isDefaultSmsApp) {
            onMarkRead(conversation)
        }
    }

    // Scroll to newest message when messages change
    LaunchedEffect(filteredMessages.size) {
        if (filteredMessages.isNotEmpty()) {
            listState.scrollToItem(filteredMessages.lastIndex)
        }
    }

    InkScreenScaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.paper)
            ) {
                val subtitle = buildString {
                    if (!accountAlias.isNullOrBlank()) append(accountAlias)
                    if (displayTitle != address) {
                        if (isNotEmpty()) append(" · ")
                        append(address)
                    }
                    if (allMessages.isNotEmpty()) {
                        if (isNotEmpty()) append(" · ")
                        append("${allMessages.size} msg")
                    }
                }.ifBlank { null }

                InkPageHeader(
                    title = displayTitle,
                    onBackClick = onBack,
                    trailing = {
                        InkIconButton(
                            icon = Icons.Rounded.Search,
                            contentDescription = "Buscar en esta conversación",
                            bordered = false,
                            inverted = showInThreadSearch,
                            onClick = {
                                showInThreadSearch = !showInThreadSearch
                                if (!showInThreadSearch) threadSearchQuery = ""
                            },
                            modifier = Modifier.testTag("thread_search_toggle")
                        )
                        if (canCall) {
                            InkIconButton(
                                icon = Icons.Rounded.Call,
                                contentDescription = "Llamar a $displayTitle",
                                bordered = false,
                                onClick = { onCallClick(address) },
                                modifier = Modifier.testTag("thread_call_button")
                            )
                        }
                        InkIconButton(
                            icon = Icons.Rounded.Person,
                            contentDescription = "Información del contacto",
                            bordered = false,
                            onClick = onOpenContactInfo,
                            modifier = Modifier.testTag("thread_contact_button")
                        )
                        if (conversation != null) {
                            InkIconButton(
                                icon = Icons.Rounded.Delete,
                                contentDescription = "Eliminar conversación",
                                bordered = false,
                                tintOverride = colors.error,
                                onClick = { showDeleteThreadConfirm = true },
                                modifier = Modifier.testTag("thread_delete_button")
                            )
                        }
                    }
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = InkTheme.typography.caption,
                        color = colors.inkMuted,
                        maxLines = 1,
                        modifier = Modifier.padding(
                            start = InkTheme.spacing.screenHorizontal,
                            end = InkTheme.spacing.screenHorizontal,
                            bottom = 6.dp
                        )
                    )
                }
                AnimatedVisibility(visible = showInThreadSearch) {
                    InkSearchBar(
                        query = threadSearchQuery,
                        onQueryChange = { threadSearchQuery = it },
                        placeholder = "Buscar en los mensajes de $displayTitle…",
                        modifier = Modifier.padding(
                            horizontal = InkTheme.spacing.screenHorizontal,
                            vertical = 6.dp
                        )
                    )
                }
                if (isBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        InkBadge(text = "REMITENTE BLOQUEADO", inverted = true, isError = true)
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { onToggleBlock(address, false) }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "DESBLOQUEAR",
                                style = InkTheme.typography.badge,
                                color = colors.ink
                            )
                        }
                    }
                }
                InkHairlineDivider()
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.paper)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            ) {
                InkHairlineDivider(emphasized = true)

                // Optional Dual SIM selector when sending SMS
                if (activeSims.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = InkTheme.spacing.screenHorizontal,
                                vertical = 6.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeSims.forEach { sim ->
                            InkFilterChip(
                                label = "SIM ${sim.slotIndex + 1}: ${sim.displayName}",
                                selected = selectedSim?.id == sim.id,
                                onClick = { selectedSim = sim },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // SMS Composer bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = InkTheme.spacing.screenHorizontal,
                            vertical = 8.dp
                        ),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val inputShape = InkTheme.shapes.control(roundedRadius = 10.dp, pillRadius = 24.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(inputShape)
                            .background(colors.paper, inputShape)
                            .border(InkTheme.spacing.strokeStrong, colors.borderStrong, inputShape)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (draftText.isEmpty()) {
                                Text(
                                    text = "Escribe un SMS…",
                                    style = InkTheme.typography.body,
                                    color = colors.inkMuted
                                )
                            }
                            BasicTextField(
                                value = draftText,
                                onValueChange = { draftText = it },
                                textStyle = InkTheme.typography.body.copy(color = colors.ink),
                                cursorBrush = SolidColor(colors.ink),
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("thread_sms_input")
                            )
                        }
                        if (draftText.length >= 120) {
                            val parts = ((draftText.length - 1) / 153) + 1
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${draftText.length} caract. · $parts SMS",
                                style = InkTheme.typography.caption,
                                color = colors.inkMuted
                            )
                        }
                    }

                    val canSend = draftText.isNotBlank() && canCall
                    InkIconButton(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Enviar SMS",
                        bordered = true,
                        inverted = canSend,
                        enabled = canSend,
                        onClick = {
                            val toSend = draftText.trim()
                            if (toSend.isNotEmpty()) {
                                onSendSms(address, toSend, selectedSim?.subscriptionId ?: -1)
                                draftText = ""
                            }
                        },
                        modifier = Modifier.testTag("thread_send_button")
                    )
                }
            }
        }
    ) { contentModifier ->
        if (filteredMessages.isEmpty()) {
            Box(
                modifier = contentModifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                InkEmptyState(
                    icon = Icons.Rounded.Search,
                    title = if (threadSearchQuery.isNotBlank()) "Sin coincidencias" else "Sin mensajes aún",
                    subtitle = if (threadSearchQuery.isNotBlank()) {
                        "No se encontró «$threadSearchQuery» en esta conversación."
                    } else if (canCall) {
                        "Escribe tu primer SMS a $displayTitle en el cuadro inferior."
                    } else {
                        "Este remitente alfanumérico solo admite recepción de avisos."
                    }
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = contentModifier
                    .fillMaxSize()
                    .testTag("thread_messages_list"),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredMessages, key = { _, msg -> msg.id }) { idx, msg ->
                    val showDayHeader = idx == 0 || !isSameDay(filteredMessages[idx - 1].timestamp, msg.timestamp)
                    if (showDayHeader) {
                        InkSectionHeader(title = SmsRepository.formatDayDivider(msg.timestamp))
                    }
                    SmsMessageBubble(
                        message = msg,
                        onLongClick = { activeMessageAction = msg },
                        onCopyOtp = { code ->
                            clipboard.setText(AnnotatedString(code))
                            onNotify("Código $code copiado")
                        }
                    )
                }
            }
        }
    }

    // Dialog: Message actions (Copy, Share, Block sender, Delete)
    activeMessageAction?.let { msg ->
        val otp = remember(msg.body) { SmsRepository.extractOtpCode(msg.body) }
        InkDialog(
            title = if (msg.isIncoming) "Mensaje recibido" else "Mensaje enviado",
            onDismissRequest = { activeMessageAction = null },
            dismissText = "Cerrar"
        ) {
            if (otp != null) {
                InkListRow(
                    title = "Copiar código $otp",
                    leadingIcon = Icons.Rounded.ContentCopy,
                    horizontalPadding = 2.dp,
                    onClick = {
                        clipboard.setText(AnnotatedString(otp))
                        onNotify("Código $otp copiado")
                        activeMessageAction = null
                    }
                )
                InkHairlineDivider()
            }
            InkListRow(
                title = "Copiar texto completo",
                leadingIcon = Icons.Rounded.ContentCopy,
                horizontalPadding = 2.dp,
                onClick = {
                    clipboard.setText(AnnotatedString(msg.body))
                    onNotify("Texto copiado al portapapeles")
                    activeMessageAction = null
                }
            )
            InkHairlineDivider()
            InkListRow(
                title = "Compartir mensaje",
                leadingIcon = Icons.Rounded.Share,
                horizontalPadding = 2.dp,
                onClick = {
                    activeMessageAction = null
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, msg.body)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Compartir mensaje"))
                }
            )
            InkHairlineDivider()
            InkListRow(
                title = if (isBlocked) "Desbloquear remitente" else "Bloquear remitente",
                leadingIcon = Icons.Rounded.Block,
                horizontalPadding = 2.dp,
                onClick = {
                    activeMessageAction = null
                    onToggleBlock(address, !isBlocked)
                }
            )
            InkHairlineDivider()
            InkListRow(
                title = "Eliminar este mensaje",
                subtitle = if (!isDefaultSmsApp) "Requiere activar DOCPhone como app de SMS" else null,
                leadingIcon = Icons.Rounded.Delete,
                horizontalPadding = 2.dp,
                onClick = {
                    activeMessageAction = null
                    onDeleteMessage(msg.id)
                }
            )
        }
    }

    // Dialog: Delete entire conversation
    if (showDeleteThreadConfirm && conversation != null) {
        InkDialog(
            title = "Eliminar conversación",
            onDismissRequest = { showDeleteThreadConfirm = false },
            dismissText = "Cancelar",
            confirmText = "Eliminar",
            onConfirm = {
                showDeleteThreadConfirm = false
                onDeleteConversation(conversation)
            }
        ) {
            Text(
                text = "¿Seguro que deseas eliminar todos los mensajes (${conversation.messageCount}) de $displayTitle?",
                style = InkTheme.typography.body,
                color = colors.ink
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmsMessageBubble(
    message: SmsMessageItem,
    onLongClick: () -> Unit,
    onCopyOtp: (String) -> Unit
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.container(roundedRadius = 12.dp, pillRadius = 18.dp)
    val bg = if (message.isIncoming) colors.paper else colors.ink
    val fg = if (message.isIncoming) colors.ink else colors.paper
    val metaFg = if (message.isIncoming) colors.inkMuted else colors.paper.copy(alpha = 0.72f)
    val timeText = remember(message.timestamp) { SmsRepository.formatTime(message.timestamp) }
    val otpCode = remember(message.body, message.isIncoming) {
        if (message.isIncoming) SmsRepository.extractOtpCode(message.body) else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = InkTheme.spacing.screenHorizontal),
        horizontalAlignment = if (message.isIncoming) Alignment.Start else Alignment.End
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(shape)
                .background(bg, shape)
                .border(InkTheme.spacing.strokeStrong, colors.borderStrong, shape)
                .combinedClickable(
                    onClick = onLongClick,
                    onLongClick = onLongClick
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = message.body,
                style = InkTheme.typography.body,
                color = fg
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (message.isIncoming) "↙ $timeText" else "↗ $timeText",
                    style = InkTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
                    color = metaFg
                )
            }
        }

        if (otpCode != null) {
            Spacer(modifier = Modifier.height(6.dp))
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
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Copiar código $otpCode",
                    style = InkTheme.typography.badge,
                    color = colors.ink
                )
            }
        }
    }
}

private fun isSameDay(t1: Long, t2: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
    val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}
