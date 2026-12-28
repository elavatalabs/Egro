package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.format.AppLocale
import com.example.core.format.ErgoFormatters
import com.example.data.model.Booking
import com.example.data.model.EligibleRequest
import com.example.data.model.ServiceCategory
import com.example.data.model.ServiceCity
import com.example.data.repository.WorkspaceSnapshot
import com.example.ui.components.BadgeTone
import com.example.ui.components.ErgoEmptyPanel
import com.example.ui.components.ErgoHairlineCard
import com.example.ui.components.ErgoSectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.categoryIconRes
import com.example.ui.components.categoryLabel
import com.example.ui.components.cityLabel
import com.example.ui.components.quoteStatusMeta

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderHomeSection(
    locale: AppLocale,
    workspace: WorkspaceSnapshot,
    onEditProfile: () -> Unit,
    onSendQuote: (EligibleRequest) -> Unit,
    onOpenBookingDetail: (Booking) -> Unit
) {
    val isGreek = locale == AppLocale.GREEK
    val profile = workspace.myProviderProfile

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.provider_greeting),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.provider_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (profile == null) {
        ErgoHairlineCard(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            borderColor = MaterialTheme.colorScheme.primary
        ) {
            Text(
                text = stringResource(R.string.provider_profile_setup_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.provider_profile_setup_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onEditProfile,
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("create_provider_profile_button")
            ) {
                Text(stringResource(R.string.provider_profile_cta))
            }
        }
        return
    }

    // Active Provider Profile Summary
    val city = ServiceCity.fromCode(profile.cityCode)
    ErgoHairlineCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = profile.businessName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${cityLabel(city)} · ${ErgoFormatters.formatEurCents(profile.calloutFeeEurCents, locale)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusBadge(
                label = if (profile.isAvailable) {
                    stringResource(R.string.provider_available)
                } else {
                    stringResource(R.string.provider_paused)
                },
                tone = if (profile.isAvailable) BadgeTone.SAGE else BadgeTone.NEUTRAL
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            profile.categories.forEach { code ->
                Text(
                    text = categoryLabel(ServiceCategory.fromCode(code)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onEditProfile,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("edit_provider_profile_button")
        ) {
            Text(stringResource(R.string.provider_profile_edit))
        }
    }

    // Privacy-Safe Eligible Requests
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(
            title = stringResource(R.string.section_eligible_requests),
            count = workspace.eligibleRequests.size
        )
        if (workspace.eligibleRequests.isEmpty()) {
            ErgoEmptyPanel(
                title = stringResource(R.string.empty_eligible_title),
                body = stringResource(R.string.empty_eligible_body)
            )
        } else {
            workspace.eligibleRequests.forEach { eligible ->
                val cat = ServiceCategory.fromCode(eligible.categoryCode)
                val reqCity = ServiceCity.fromCode(eligible.cityCode)
                ErgoHairlineCard(
                    modifier = Modifier.testTag("eligible_request_card_${eligible.requestId}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(categoryIconRes(cat)),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = eligible.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StatusBadge(
                            label = stringResource(R.string.privacy_safe_badge),
                            tone = BadgeTone.TEAL
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${categoryLabel(cat)} · ${cityLabel(reqCity)}, ${reqCity.neighborhoodLabel(eligible.neighborhood, isGreek)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = eligible.scopeSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = ErgoFormatters.formatBudgetBand(
                                    eligible.budgetMinCents,
                                    eligible.budgetMaxCents,
                                    locale
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = ErgoFormatters.formatDisplayDate(eligible.preferredDate, locale),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (eligible.alreadyQuoted) {
                            StatusBadge(
                                label = stringResource(R.string.already_quoted_label),
                                tone = BadgeTone.SAGE
                            )
                        } else {
                            Button(
                                onClick = { onSendQuote(eligible) },
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("send_quote_button_${eligible.requestId}")
                            ) {
                                Text(stringResource(R.string.action_send_quote))
                            }
                        }
                    }
                }
            }
        }
    }

    // My Submitted Quotes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(
            title = stringResource(R.string.section_my_quotes),
            count = workspace.myQuotes.size
        )
        if (workspace.myQuotes.isEmpty()) {
            ErgoEmptyPanel(
                title = stringResource(R.string.empty_my_quotes_title),
                body = stringResource(R.string.empty_my_quotes_body)
            )
        } else {
            workspace.myQuotes.forEach { quote ->
                val (label, tone) = quoteStatusMeta(quote.status)
                ErgoHairlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = ErgoFormatters.formatEurCents(quote.amountCents, locale),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatusBadge(label = label, tone = tone)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = quote.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // Assigned Bookings
    val providerBookings = workspace.bookings.filter { it.providerId == workspace.session.userId }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(
            title = stringResource(R.string.section_my_bookings),
            count = providerBookings.size
        )
        if (providerBookings.isEmpty()) {
            ErgoEmptyPanel(
                title = stringResource(R.string.empty_bookings_title),
                body = stringResource(R.string.empty_bookings_body)
            )
        } else {
            providerBookings.forEach { booking ->
                BookingSummaryCard(
                    booking = booking,
                    counterpartyName = stringResource(R.string.role_customer),
                    locale = locale,
                    onClick = { onOpenBookingDetail(booking) }
                )
            }
        }
    }
}
