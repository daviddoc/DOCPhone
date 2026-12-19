package com.example.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun Modifier.inkPillHighlight(
    isHighlighted: Boolean,
    color: Color = InkTheme.colors.ink,
    inset: Dp = 6.dp,
    outerHorizontal: Dp = 12.dp,
    outerVertical: Dp = 8.dp
): Modifier {
    val density = LocalDensity.current
    val shapes = InkTheme.shapes
    val insetPx = with(density) { inset.toPx() }
    val outerPxH = with(density) { outerHorizontal.toPx() }
    val outerPxV = with(density) { outerVertical.toPx() }

    return this
        .graphicsLayer(clip = false)
        .drawBehind {
            if (isHighlighted) {
                val drawW = (size.width + outerPxH * 2 - insetPx * 2).coerceAtLeast(0f)
                val drawH = (size.height + outerPxV * 2 - insetPx * 2).coerceAtLeast(0f)
                val topLeft = Offset(-outerPxH + insetPx, -outerPxV + insetPx)
                val cornerRadius = shapes.highlightCornerRadius(drawH, density)
                drawRoundRect(
                    color = color,
                    topLeft = topLeft,
                    size = Size(drawW, drawH),
                    cornerRadius = cornerRadius
                )
            }
        }
}

@Composable
fun InkScreenScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    maxContentWidth: Dp = 640.dp,
    content: @Composable (Modifier) -> Unit
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = InkTheme.colors.paper,
        contentColor = InkTheme.colors.ink,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(InkTheme.colors.paper)
            ) {
                topBar()
            }
        },
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        snackbarHost = snackbarHost
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            content(
                Modifier
                    .fillMaxSize()
                    .widthIn(max = maxContentWidth)
            )
        }
    }
}

@Composable
fun InkPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    backContentDescription: String = "Volver",
    applyStatusBarPadding: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = InkTheme.colors
    val spacing = InkTheme.spacing
    val scale = InkTheme.screenScale

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .padding(
                start = if (onBackClick != null) (spacing.screenHorizontal - 12.dp).coerceAtLeast(8.dp) else spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = 8.dp.inkScaled(scale),
                bottom = 8.dp.inkScaled(scale)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBackClick != null) {
            InkIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = backContentDescription,
                bordered = false,
                onClick = onBackClick,
                modifier = Modifier.testTag("ink_header_back_button")
            )
            Spacer(modifier = Modifier.width(4.dp.inkScaled(scale)))
        }

        Text(
            text = title.uppercase(Locale.getDefault()),
            style = InkTheme.typography.pageTitle,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp.inkScaled(scale)))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = trailing
            )
        }
    }
}

@Composable
fun InkDashedDivider(
    modifier: Modifier = Modifier,
    color: Color = InkTheme.colors.ink,
    alpha: Float = 0.85f,
    thickness: Dp = 1.dp
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .alpha(alpha)
    ) {
        val dashWidth = 4.dp.toPx()
        val gapWidth = 4.dp.toPx()
        var x = 0f
        val y = size.height / 2f
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, y),
                end = Offset((x + dashWidth).coerceAtMost(size.width), y),
                strokeWidth = size.height
            )
            x += dashWidth + gapWidth
        }
    }
}

@Composable
fun InkHairlineDivider(
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    val colors = InkTheme.colors
    val spacing = InkTheme.spacing
    HorizontalDivider(
        modifier = modifier,
        thickness = if (emphasized) spacing.strokeStrong else spacing.strokeHairline,
        color = if (emphasized) colors.borderStrong else colors.hairline
    )
}

@Composable
fun InkSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = InkTheme.spacing.screenHorizontal,
    badge: String? = null
) {
    val scale = InkTheme.screenScale
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 14.dp.inkScaled(scale),
                bottom = 6.dp.inkScaled(scale)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!badge.isNullOrBlank()) {
            InkBadge(text = badge)
            Spacer(modifier = Modifier.width(8.dp.inkScaled(scale)))
        }
        Text(
            text = if (badge.isNullOrBlank()) "• ${title.uppercase(Locale.getDefault())}" else title.uppercase(Locale.getDefault()),
            style = InkTheme.typography.sectionHeader,
            color = InkTheme.colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(10.dp.inkScaled(scale)))
        InkDashedDivider(
            modifier = Modifier.weight(1f),
            color = InkTheme.colors.ink
        )
    }
}

@Composable
fun InkCard(
    modifier: Modifier = Modifier,
    inverted: Boolean = false,
    emphasized: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = InkTheme.colors
    val spacing = InkTheme.spacing
    val shape = InkTheme.shapes.container()

    val backgroundColor = if (inverted) colors.ink else colors.paper
    val borderColor = when {
        inverted -> colors.ink
        emphasized -> colors.borderStrong
        else -> colors.border
    }
    val borderWidth = if (emphasized) spacing.strokeStrong else spacing.strokeDefault

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor, shape)
            .border(borderWidth, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun InkToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = InkTheme.colors.ink
) {
    val scale = InkTheme.screenScale
    val circleDiameter = 12.dp.inkScaled(scale)
    val circleBorder = 2.5.dp.inkScaled(scale)
    val lineWidth = 12.dp.inkScaled(scale)
    val lineHeight = 2.5.dp.inkScaled(scale)
    val effectiveTint = if (enabled) tint else tint.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(InkTheme.shapes.control())
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!checked) {
                Box(
                    modifier = Modifier
                        .size(circleDiameter)
                        .border(circleBorder, effectiveTint, CircleShape)
                )
                Box(
                    modifier = Modifier
                        .width(lineWidth)
                        .height(lineHeight)
                        .background(effectiveTint)
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(lineWidth)
                        .height(lineHeight)
                        .background(effectiveTint)
                )
                Box(
                    modifier = Modifier
                        .size(circleDiameter)
                        .background(effectiveTint, CircleShape)
                )
            }
        }
    }
}

@Composable
fun InkListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    accentBar: Boolean = false,
    horizontalPadding: Dp = InkTheme.spacing.screenHorizontal,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val colors = InkTheme.colors
    val scale = InkTheme.screenScale

    val titleColor = when {
        !enabled -> colors.inkDisabled
        isFocused -> colors.paper
        else -> colors.ink
    }
    val subtitleColor = when {
        !enabled -> colors.inkDisabled
        isFocused -> colors.paper.copy(alpha = 0.85f)
        else -> colors.inkSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .then(
                if (accentBar) {
                    Modifier.drawBehind {
                        val barW = 2.dp.toPx()
                        drawLine(
                            color = colors.ink,
                            start = Offset(horizontalPadding.toPx() - 8.dp.toPx(), 8.dp.toPx()),
                            end = Offset(horizontalPadding.toPx() - 8.dp.toPx(), size.height - 8.dp.toPx()),
                            strokeWidth = barW
                        )
                    }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = horizontalPadding, vertical = 8.dp.inkScaled(scale))
            .inkPillHighlight(isHighlighted = isFocused, color = colors.ink)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = titleColor,
                modifier = Modifier.size(22.dp.inkScaled(scale))
            )
            Spacer(modifier = Modifier.width(14.dp.inkScaled(scale)))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = InkTheme.typography.title,
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = InkTheme.typography.subtitle,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp.inkScaled(scale)))
            trailing()
        }
    }
}

@Composable
fun InkSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    InkListRow(
        title = title,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        trailing = {
            InkToggleSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    )
}

@Composable
fun InkSelectRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    InkListRow(
        title = title,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        trailing = {
            Text(
                text = value,
                style = InkTheme.typography.body,
                color = if (enabled) InkTheme.colors.inkSecondary else InkTheme.colors.inkDisabled,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

@Composable
fun InkPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control()
    val bg = if (enabled) colors.ink else colors.inkDisabled
    val fg = colors.paper

    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(bg, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = InkTheme.typography.button,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InkOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isError: Boolean = false
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control()
    val fg = when {
        !enabled -> colors.inkDisabled
        isError -> colors.error
        else -> colors.ink
    }
    val borderColor = when {
        !enabled -> colors.hairline
        isError -> colors.error
        else -> colors.borderStrong
    }

    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(colors.paper, shape)
            .border(InkTheme.spacing.strokeStrong, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = if (enabled) InkTheme.typography.button else InkTheme.typography.buttonDisabled,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InkIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bordered: Boolean = true,
    inverted: Boolean = false,
    enabled: Boolean = true,
    tintOverride: Color? = null
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.iconFrame()
    val fg = when {
        !enabled -> colors.inkDisabled
        tintOverride != null -> tintOverride
        inverted -> colors.paper
        else -> colors.ink
    }
    val bg = if (inverted) colors.ink else colors.paper

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .then(
                    if (bordered || inverted) {
                        Modifier
                            .background(bg, shape)
                            .border(
                                width = InkTheme.spacing.strokeStrong,
                                color = if (enabled) (tintOverride ?: colors.borderStrong) else colors.hairline,
                                shape = shape
                            )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun InkBadge(
    text: String,
    modifier: Modifier = Modifier,
    inverted: Boolean = true,
    isError: Boolean = false
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.badge()
    val bg = when {
        isError && inverted -> colors.error
        inverted -> colors.ink
        else -> colors.paper
    }
    val fg = when {
        isError && !inverted -> colors.error
        inverted -> colors.paper
        else -> colors.ink
    }
    val borderColor = if (isError) colors.error else colors.borderStrong

    Box(
        modifier = modifier
            .background(bg, shape)
            .then(
                if (!inverted) Modifier.border(InkTheme.spacing.strokeDefault, borderColor, shape)
                else Modifier
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(Locale.getDefault()),
            style = InkTheme.typography.badge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InkFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control(roundedRadius = 8.dp, pillRadius = 50.dp)
    val bg = if (selected) colors.ink else colors.paper
    val fg = if (selected) colors.paper else colors.ink

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .background(bg, shape)
            .border(
                width = if (selected) InkTheme.spacing.strokeStrong else InkTheme.spacing.strokeDefault,
                color = if (selected) colors.ink else colors.border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = InkTheme.typography.button,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InkSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    clearContentDescription: String = "Limpiar",
    onSearch: (() -> Unit)? = null
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control(roundedRadius = 10.dp, pillRadius = 50.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(colors.paper, shape)
            .border(InkTheme.spacing.strokeStrong, colors.borderStrong, shape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.inkSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = InkTheme.typography.body,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = InkTheme.typography.body.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ink_search_input")
            )
        }
        if (query.isNotEmpty()) {
            InkIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = clearContentDescription,
                bordered = false,
                onClick = { onQueryChange("") },
                modifier = Modifier.testTag("ink_search_clear_button")
            )
        }
    }
}

@Composable
fun InkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(Locale.getDefault()),
            style = InkTheme.typography.badge,
            color = colors.inkSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .background(colors.paper, shape)
                .border(InkTheme.spacing.strokeDefault, colors.borderStrong, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = InkTheme.typography.body,
                        color = colors.inkMuted
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    textStyle = InkTheme.typography.body.copy(color = colors.ink),
                    cursorBrush = SolidColor(colors.ink),
                    keyboardOptions = keyboardOptions,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(6.dp))
                trailing()
            }
        }
    }
}

@Composable
fun InkEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = InkTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = InkTheme.spacing.lg, vertical = InkTheme.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text(
            text = title,
            style = InkTheme.typography.title.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = InkTheme.typography.subtitle,
            color = colors.inkMuted,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Spacer(modifier = Modifier.height(16.dp))
            InkOutlinedButton(
                text = actionLabel,
                onClick = onActionClick
            )
        }
    }
}

@Composable
fun InkBottomActionBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(InkTheme.colors.paper)
            .navigationBarsPadding()
    ) {
        InkHairlineDivider(emphasized = true)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
