package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ContactItem
import com.example.data.model.SimSlotInfo
import com.example.designsystem.InkBadge
import com.example.designsystem.InkDashedDivider
import com.example.designsystem.InkFilterChip
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkPrimaryButton
import com.example.designsystem.InkTheme

private data class DialKeySpec(
    val digit: String,
    val letters: String,
    val longPressValue: String? = null
)

private val DIAL_PAD_ROWS = listOf(
    listOf(
        DialKeySpec("1", "∞"),
        DialKeySpec("2", "ABC"),
        DialKeySpec("3", "DEF")
    ),
    listOf(
        DialKeySpec("4", "GHI"),
        DialKeySpec("5", "JKL"),
        DialKeySpec("6", "MNO")
    ),
    listOf(
        DialKeySpec("7", "PQRS"),
        DialKeySpec("8", "TUV"),
        DialKeySpec("9", "WXYZ")
    ),
    listOf(
        DialKeySpec("*", ""),
        DialKeySpec("0", "+", longPressValue = "+"),
        DialKeySpec("#", "")
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(
    dialedNumber: String,
    t9Matches: List<ContactItem>,
    activeSims: List<SimSlotInfo>,
    onNumberChange: (String) -> Unit,
    onAppendDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCallClick: (String, SimSlotInfo?) -> Unit,
    onContactClick: (ContactItem) -> Unit,
    onCreateContactWithNumber: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = InkTheme.colors
    val clipboard = LocalClipboardManager.current
    var selectedQuickSim by remember(activeSims) { mutableStateOf<SimSlotInfo?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = InkTheme.spacing.screenHorizontal)
    ) {
        // Predictive T9 matches list above keypad
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (dialedNumber.isNotBlank() && t9Matches.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("dialer_t9_matches")
                ) {
                    items(t9Matches, key = { it.contactId }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 54.dp)
                                .clickable { onContactClick(contact) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    style = InkTheme.typography.title.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                InkBadge(text = contact.primaryAccountAlias, inverted = false)
                                contact.primaryPhone?.let { phone ->
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = phone,
                                        style = InkTheme.typography.subtitle,
                                        color = colors.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            contact.primaryPhone?.let { phone ->
                                InkIconButton(
                                    icon = Icons.Rounded.Call,
                                    contentDescription = "Llamar a ${contact.displayName}",
                                    bordered = true,
                                    onClick = { onCallClick(phone, selectedQuickSim) }
                                )
                            }
                        }
                        InkHairlineDivider()
                    }
                }
            } else if (dialedNumber.isNotBlank()) {
                // Unsaved number prompt -> Create new contact
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    InkFilterChip(
                        label = "+ Guardar como nuevo contacto",
                        selected = false,
                        onClick = { onCreateContactWithNumber(dialedNumber) },
                        modifier = Modifier.testTag("dialer_save_contact_chip")
                    )
                }
            }
        }

        InkDashedDivider()
        Spacer(modifier = Modifier.height(10.dp))

        // Editable & Paste-friendly large number display
        val isPrivatePrefix = dialedNumber.startsWith("#31#")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InkIconButton(
                icon = Icons.Rounded.VisibilityOff,
                contentDescription = if (isPrivatePrefix) {
                    "Quitar llamada privada (#31#)"
                } else {
                    "Llamada privada (#31#)"
                },
                bordered = isPrivatePrefix,
                inverted = isPrivatePrefix,
                onClick = {
                    val updated = if (isPrivatePrefix) {
                        dialedNumber.removePrefix("#31#")
                    } else {
                        "#31#$dialedNumber"
                    }
                    onNumberChange(updated)
                },
                modifier = Modifier.testTag("dialer_private_button")
            )

            InkIconButton(
                icon = Icons.Rounded.ContentPaste,
                contentDescription = "Pegar número",
                bordered = false,
                onClick = {
                    val pasted = clipboard.getText()?.text.orEmpty()
                        .filter { it.isDigit() || it in "+*# -()" }
                    if (pasted.isNotBlank()) onNumberChange(dialedNumber + pasted)
                },
                modifier = Modifier.testTag("dialer_paste_button")
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (dialedNumber.isEmpty()) {
                    Text(
                        text = "Marca o busca T9",
                        style = InkTheme.typography.title,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = dialedNumber,
                    onValueChange = { next ->
                        onNumberChange(next.filter { it.isDigit() || it in "+*# -()" })
                    },
                    singleLine = true,
                    textStyle = InkTheme.typography.display.copy(
                        fontSize = if (dialedNumber.length > 10) 22.sp else 28.sp,
                        textAlign = TextAlign.Center,
                        letterSpacing = 0.8.sp,
                        color = colors.ink
                    ),
                    cursorBrush = SolidColor(colors.ink),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialer_number_input")
                )
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(InkTheme.shapes.iconFrame())
                    .combinedClickable(
                        enabled = dialedNumber.isNotEmpty(),
                        onClick = onBackspace,
                        onLongClick = onClear
                    )
                    .testTag("dialer_backspace_button"),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "Borrar (pulsación larga borra todo)",
                    tint = if (dialedNumber.isNotEmpty()) colors.ink else colors.inkDisabled
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Large high-contrast monochrome numeric keypad
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DIAL_PAD_ROWS.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { key ->
                        val shape = InkTheme.shapes.container(roundedRadius = 12.dp, pillRadius = 28.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 60.dp)
                                .clip(shape)
                                .background(colors.paper, shape)
                                .border(InkTheme.spacing.strokeStrong, colors.borderStrong, shape)
                                .combinedClickable(
                                    onClick = { onAppendDigit(key.digit) },
                                    onLongClick = {
                                        if (key.longPressValue != null) {
                                            onAppendDigit(key.longPressValue)
                                        }
                                    }
                                )
                                .padding(vertical = 8.dp)
                                .testTag("dial_key_${key.digit}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = key.digit,
                                style = InkTheme.typography.display.copy(
                                    fontSize = 26.sp,
                                    lineHeight = 28.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.ink
                            )
                            if (key.letters.isNotEmpty()) {
                                Text(
                                    text = key.letters,
                                    style = InkTheme.typography.badge.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 1.2.sp
                                    ),
                                    color = colors.inkMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // Optional Dual SIM selector when 2+ active SIMs exist
        if (activeSims.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activeSims.forEach { sim ->
                    InkFilterChip(
                        label = "SIM ${sim.slotIndex + 1}: ${sim.displayName}",
                        selected = selectedQuickSim?.id == sim.id,
                        onClick = {
                            selectedQuickSim = if (selectedQuickSim?.id == sim.id) null else sim
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Large high-contrast Call Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dialedNumber.isNotBlank() && t9Matches.isNotEmpty()) {
                InkIconButton(
                    icon = Icons.Rounded.PersonAdd,
                    contentDescription = "Guardar número",
                    bordered = true,
                    onClick = { onCreateContactWithNumber(dialedNumber) },
                    modifier = Modifier.height(58.dp)
                )
            }
            InkPrimaryButton(
                text = "Llamar",
                icon = Icons.Rounded.Call,
                enabled = dialedNumber.isNotBlank(),
                onClick = { onCallClick(dialedNumber, selectedQuickSim) },
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp)
                    .testTag("dialer_call_button")
            )
        }
    }
}
