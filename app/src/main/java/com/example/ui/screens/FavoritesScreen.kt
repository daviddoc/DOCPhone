package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ContactItem
import com.example.designsystem.InkBadge
import com.example.designsystem.InkEmptyState
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkTheme

@Composable
fun FavoritesScreen(
    favorites: List<ContactItem>,
    hasContactsPermission: Boolean,
    onRequestPermissions: () -> Unit,
    onContactClick: (ContactItem) -> Unit,
    onCallClick: (String) -> Unit,
    onSmsClick: (String) -> Unit,
    onGoToContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasContactsPermission) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            InkEmptyState(
                icon = Icons.Rounded.StarOutline,
                title = "Permiso de contactos necesario",
                subtitle = "Concede acceso a tus contactos para ver y llamar a tus favoritos al instante.",
                actionLabel = "Conceder permisos",
                onActionClick = onRequestPermissions
            )
        }
        return
    }

    if (favorites.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            InkEmptyState(
                icon = Icons.Rounded.StarOutline,
                title = "Sin contactos favoritos",
                subtitle = "Marca contactos con la estrella desde su ficha para tenerlos siempre a un toque.",
                actionLabel = "Explorar contactos",
                onActionClick = onGoToContacts
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("favorites_list"),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            InkSectionHeader(title = "Acceso rápido (${favorites.size})")
        }

        items(favorites, key = { it.contactId }) { contact ->
            FavoriteContactRow(
                contact = contact,
                onClick = { onContactClick(contact) },
                onCallClick = { contact.primaryPhone?.let(onCallClick) },
                onSmsClick = { contact.primaryPhone?.let(onSmsClick) }
            )
            InkHairlineDivider(
                modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal)
            )
        }
    }
}

@Composable
private fun FavoriteContactRow(
    contact: ContactItem,
    onClick: () -> Unit,
    onCallClick: () -> Unit,
    onSmsClick: () -> Unit
) {
    val colors = InkTheme.colors
    val avatarShape = InkTheme.shapes.iconFrame()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 10.dp)
            .testTag("favorite_row_${contact.contactId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Editorial monogram or photo avatar
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(avatarShape)
                .border(InkTheme.spacing.strokeStrong, colors.borderStrong, avatarShape),
            contentAlignment = Alignment.Center
        ) {
            if (!contact.photoUri.isNullOrBlank()) {
                AsyncImage(
                    model = contact.photoUri,
                    contentDescription = contact.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = contact.initials,
                    style = InkTheme.typography.button.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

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

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = contact.primaryPhone ?: "Sin teléfono",
                style = InkTheme.typography.subtitle,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!contact.primaryPhone.isNullOrBlank()) {
            InkIconButton(
                icon = Icons.Rounded.ChatBubbleOutline,
                contentDescription = "Enviar mensaje a ${contact.displayName}",
                bordered = false,
                onClick = onSmsClick,
                modifier = Modifier.testTag("favorite_sms_${contact.contactId}")
            )
            InkIconButton(
                icon = Icons.Rounded.Call,
                contentDescription = "Llamar a ${contact.displayName}",
                bordered = true,
                inverted = true,
                onClick = onCallClick,
                modifier = Modifier.testTag("favorite_call_${contact.contactId}")
            )
        }
    }
}
