package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.format.AppLocale
import com.example.data.model.ServiceCategory
import com.example.data.model.ServiceCity
import com.example.ui.theme.OliveSage
import com.example.ui.theme.OliveSageTint
import com.example.ui.theme.SandAmber
import com.example.ui.theme.SandAmberTint
import com.example.ui.theme.SeaGlassTint
import com.example.ui.theme.Terracotta
import com.example.ui.theme.TerracottaTint

@Composable
fun ErgoTopBar(
    title: String,
    locale: AppLocale,
    onToggleLocale: () -> Unit,
    onBack: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    showStagingBadge: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("topbar_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.common_back_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_ergo_mark),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showStagingBadge) {
                    Text(
                        text = stringResource(R.string.brand_staging_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            LocaleToggleChip(
                locale = locale,
                onToggle = onToggleLocale
            )

            if (onRefresh != null) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("topbar_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.common_refresh),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (onSignOut != null) {
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("topbar_signout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = stringResource(R.string.auth_sign_out_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun LocaleToggleChip(
    locale: AppLocale,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val toggleCd = stringResource(R.string.locale_toggle_cd)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("locale_toggle_button")
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { contentDescription = toggleCd }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.locale_en),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (locale == AppLocale.ENGLISH) FontWeight.Bold else FontWeight.Normal,
                color = if (locale == AppLocale.ENGLISH) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "/",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                text = stringResource(R.string.locale_el),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (locale == AppLocale.GREEK) FontWeight.Bold else FontWeight.Normal,
                color = if (locale == AppLocale.GREEK) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ErgoHairlineCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun ErgoSectionHeader(
    title: String,
    count: Int? = null,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (count != null) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (trailingActionLabel != null && onTrailingAction != null) {
            OutlinedButton(
                onClick = onTrailingAction,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = trailingActionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

enum class BadgeTone {
    TEAL,
    SAGE,
    AMBER,
    TERRACOTTA,
    NEUTRAL
}

@Composable
fun StatusBadge(
    label: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (tone) {
        BadgeTone.TEAL -> SeaGlassTint to MaterialTheme.colorScheme.onPrimaryContainer
        BadgeTone.SAGE -> OliveSageTint to OliveSage
        BadgeTone.AMBER -> SandAmberTint to SandAmber
        BadgeTone.TERRACOTTA -> TerracottaTint to Terracotta
        BadgeTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun categoryLabel(category: ServiceCategory): String = when (category) {
    ServiceCategory.CLEANING -> stringResource(R.string.category_cleaning)
    ServiceCategory.PLUMBING -> stringResource(R.string.category_plumbing)
    ServiceCategory.ELECTRICAL -> stringResource(R.string.category_electrical)
    ServiceCategory.MOVING -> stringResource(R.string.category_moving)
    ServiceCategory.PAINTING -> stringResource(R.string.category_painting)
    ServiceCategory.REPAIRS -> stringResource(R.string.category_repairs)
}

@Composable
fun categoryIconRes(category: ServiceCategory): Int = when (category) {
    ServiceCategory.CLEANING -> R.drawable.ic_service_cleaning
    ServiceCategory.PLUMBING -> R.drawable.ic_service_plumbing
    ServiceCategory.ELECTRICAL -> R.drawable.ic_service_electrical
    ServiceCategory.MOVING -> R.drawable.ic_service_moving
    ServiceCategory.PAINTING -> R.drawable.ic_service_painting
    ServiceCategory.REPAIRS -> R.drawable.ic_service_repairs
}

@Composable
fun cityLabel(city: ServiceCity): String = when (city) {
    ServiceCity.ATHENS -> stringResource(R.string.city_athens)
    ServiceCity.THESSALONIKI -> stringResource(R.string.city_thessaloniki)
}

@Composable
fun requestStatusMeta(status: String): Pair<String, BadgeTone> = when (status) {
    "open" -> stringResource(R.string.status_open) to BadgeTone.TEAL
    "booked" -> stringResource(R.string.status_booked) to BadgeTone.SAGE
    "cancelled" -> stringResource(R.string.status_cancelled) to BadgeTone.TERRACOTTA
    else -> status to BadgeTone.NEUTRAL
}

@Composable
fun quoteStatusMeta(status: String): Pair<String, BadgeTone> = when (status) {
    "pending" -> stringResource(R.string.quote_status_pending) to BadgeTone.AMBER
    "accepted" -> stringResource(R.string.quote_status_accepted) to BadgeTone.SAGE
    "rejected" -> stringResource(R.string.quote_status_rejected) to BadgeTone.NEUTRAL
    "withdrawn" -> stringResource(R.string.quote_status_withdrawn) to BadgeTone.TERRACOTTA
    else -> status to BadgeTone.NEUTRAL
}

@Composable
fun bookingStatusMeta(status: String): Pair<String, BadgeTone> = when (status) {
    "confirmed" -> stringResource(R.string.booking_status_confirmed) to BadgeTone.TEAL
    "scheduled" -> stringResource(R.string.booking_status_scheduled) to BadgeTone.AMBER
    "in_progress" -> stringResource(R.string.booking_status_in_progress) to BadgeTone.TEAL
    "completed" -> stringResource(R.string.booking_status_completed) to BadgeTone.SAGE
    "cancelled" -> stringResource(R.string.booking_status_cancelled) to BadgeTone.TERRACOTTA
    else -> status to BadgeTone.NEUTRAL
}

@Composable
fun ErgoLoadingPanel(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.common_loading)
) {
    ErgoHairlineCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ErgoEmptyPanel(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    ErgoHairlineCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = actionLabel, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun ErgoErrorPanel(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ErgoHairlineCard(
        modifier = modifier.testTag("error_panel"),
        containerColor = TerracottaTint,
        borderColor = Terracotta.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = Terracotta,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Terracotta
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("retry_button")
                ) {
                    Text(text = stringResource(R.string.common_retry))
                }
            }
        }
    }
}

@Composable
fun InlineNoticeBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isError) TerracottaTint else OliveSageTint
    val fg = if (isError) Terracotta else OliveSage
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isError) "notice_banner_error" else "notice_banner_ok"),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.common_dismiss),
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}
