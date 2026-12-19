package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneMissed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CallTimeSection
import com.example.data.model.DailyCallGroup
import com.example.data.repository.CallLogRepository
import com.example.designsystem.InkBadge
import com.example.designsystem.InkEmptyState
import com.example.designsystem.InkFilterChip
import com.example.designsystem.InkHairlineDivider
import com.example.designsystem.InkIconButton
import com.example.designsystem.InkSectionHeader
import com.example.designsystem.InkTheme

@Composable
fun RecentsScreen(
    sections: List<CallTimeSection>,
    missedOnly: Boolean,
    missedCount: Int,
    hasCallLogPermission: Boolean,
    onFilterChange: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onGroupInfoClick: (DailyCallGroup) -> Unit,
    onDirectCallClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Filter strip: Todas vs Perdidas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InkFilterChip(
                label = "Todas",
                selected = !missedOnly,
                onClick = { onFilterChange(false) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("recents_filter_all")
            )
            InkFilterChip(
                label = if (missedCount > 0) "Perdidas ($missedCount)" else "Perdidas",
                selected = missedOnly,
                onClick = { onFilterChange(true) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("recents_filter_missed")
            )
        }

        if (!hasCallLogPermission) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InkEmptyState(
                    icon = Icons.Rounded.History,
                    title = "Permiso de historial requerido",
                    subtitle = "Concede acceso al registro de llamadas para agrupar tus llamadas recientes y perdidas por días.",
                    actionLabel = "Conceder permisos",
                    onActionClick = onRequestPermissions
                )
            }
            return
        }

        if (sections.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InkEmptyState(
                    icon = if (missedOnly) Icons.Rounded.PhoneMissed else Icons.Rounded.History,
                    title = if (missedOnly) "Sin llamadas perdidas" else "Sin llamadas recientes",
                    subtitle = if (missedOnly) {
                        "No tienes llamadas perdidas ni rechazadas registradas."
                    } else {
                        "Aquí aparecerán tus llamadas agrupadas por hoy, ayer, semana pasada y mes pasado."
                    }
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("recents_list"),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            sections.forEach { section ->
                item(key = "sec_${section.sectionId}") {
                    InkSectionHeader(
                        title = section.title,
                        badge = section.badge
                    )
                }

                items(section.groups, key = { it.groupId }) { group ->
                    RecentCallGroupRow(
                        group = group,
                        onInfoClick = { onGroupInfoClick(group) },
                        onDirectCallClick = { onDirectCallClick(group.number) }
                    )
                    InkHairlineDivider(
                        modifier = Modifier.padding(horizontal = InkTheme.spacing.screenHorizontal)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentCallGroupRow(
    group: DailyCallGroup,
    onInfoClick: () -> Unit,
    onDirectCallClick: () -> Unit
) {
    val colors = InkTheme.colors
    val summaryLine = CallLogRepository.formatCallSummaryLine(group)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .padding(start = InkTheme.spacing.screenHorizontal, end = InkTheme.spacing.screenHorizontal - 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: 1) Contact name -> 2) Origin/Account -> 3) Date, times & count -> Opens info
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onInfoClick)
                .padding(vertical = 12.dp)
                .testTag("recent_info_${group.groupId}")
        ) {
            Text(
                text = group.displayName,
                style = InkTheme.typography.title.copy(
                    fontWeight = if (group.hasMissed) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (group.hasMissed) colors.error else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!group.accountAlias.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                InkBadge(
                    text = group.accountAlias,
                    inverted = false
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = summaryLine,
                style = InkTheme.typography.subtitle,
                color = if (group.hasMissed) colors.error.copy(alpha = 0.85f) else colors.inkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right: Phone icon -> Direct call!
        InkIconButton(
            icon = Icons.Rounded.Call,
            contentDescription = "Llamar directamente a ${group.displayName}",
            bordered = true,
            inverted = false,
            onClick = onDirectCallClick,
            modifier = Modifier.testTag("recent_call_${group.groupId}")
        )
    }
}
