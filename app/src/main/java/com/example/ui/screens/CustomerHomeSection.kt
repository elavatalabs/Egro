package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.example.data.model.ProviderProfile
import com.example.data.model.ServiceCategory
import com.example.data.model.ServiceCity
import com.example.data.model.ServiceRequest
import com.example.data.repository.WorkspaceSnapshot
import com.example.ui.components.BadgeTone
import com.example.ui.components.ErgoEmptyPanel
import com.example.ui.components.ErgoHairlineCard
import com.example.ui.components.ErgoSectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.bookingStatusMeta
import com.example.ui.components.categoryIconRes
import com.example.ui.components.categoryLabel
import com.example.ui.components.cityLabel
import com.example.ui.components.requestStatusMeta

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerHomeSection(
    locale: AppLocale,
    selectedCityCode: String,
    selectedCategoryCode: String?,
    workspace: WorkspaceSnapshot,
    onSelectCity: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onPostRequest: () -> Unit,
    onOpenRequestDetail: (String) -> Unit,
    onOpenBookingDetail: (Booking) -> Unit
) {
    val isGreek = locale == AppLocale.GREEK

    // Editorial intro + primary CTA
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.customer_greeting),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.customer_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onPostRequest,
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("post_request_cta")
        ) {
            Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.customer_cta_post),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    // City filter row (Athens / Thessaloniki)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        ServiceCity.entries.forEach { city ->
            FilterChip(
                selected = selectedCityCode == city.code,
                onClick = { onSelectCity(city.code) },
                label = {
                    Text(
                        text = cityLabel(city),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("city_filter_${city.code}")
            )
        }
    }

    // Editorial Services strip
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(title = stringResource(R.string.section_services))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CategoryTile(
                label = stringResource(R.string.category_all),
                iconRes = null,
                selected = selectedCategoryCode == null,
                onClick = { onSelectCategory(null) },
                modifier = Modifier.testTag("category_chip_all")
            )
            ServiceCategory.entries.forEach { category ->
                CategoryTile(
                    label = categoryLabel(category),
                    iconRes = categoryIconRes(category),
                    selected = selectedCategoryCode == category.code,
                    onClick = { onSelectCategory(category.code) },
                    modifier = Modifier.testTag("category_chip_${category.code}")
                )
            }
        }
    }

    // Matching Providers (strictly live data from Supabase; zero invented stars/pros)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(
            title = stringResource(R.string.section_matching_pros),
            count = workspace.matchingProviders.size
        )
        if (workspace.matchingProviders.isEmpty()) {
            ErgoEmptyPanel(
                title = stringResource(R.string.empty_pros_title),
                body = stringResource(R.string.empty_pros_body)
            )
        } else {
            workspace.matchingProviders.forEach { pro ->
                ProviderDirectoryCard(pro = pro, locale = locale, isGreek = isGreek)
            }
        }
    }

    // My Requests
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(
            title = stringResource(R.string.section_my_requests),
            count = workspace.myRequests.size
        )
        if (workspace.myRequests.isEmpty()) {
            ErgoEmptyPanel(
                title = stringResource(R.string.empty_requests_title),
                body = stringResource(R.string.empty_requests_body),
                actionLabel = stringResource(R.string.customer_cta_post),
                onAction = onPostRequest
            )
        } else {
            workspace.myRequests.forEach { req ->
                CustomerRequestCard(
                    request = req,
                    locale = locale,
                    isGreek = isGreek,
                    onClick = { onOpenRequestDetail(req.id) }
                )
            }
        }
    }

    // Bookings
    val customerBookings = workspace.bookings.filter { it.customerId == workspace.session.userId }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErgoSectionHeader(
            title = stringResource(R.string.section_my_bookings),
            count = customerBookings.size
        )
        if (customerBookings.isEmpty()) {
            ErgoEmptyPanel(
                title = stringResource(R.string.empty_bookings_title),
                body = stringResource(R.string.empty_bookings_body)
            )
        } else {
            customerBookings.forEach { booking ->
                BookingSummaryCard(
                    booking = booking,
                    counterpartyName = workspace.providerDirectory[booking.providerId]?.businessName
                        ?: stringResource(R.string.role_provider),
                    locale = locale,
                    onClick = { onOpenBookingDetail(booking) }
                )
            }
        }
    }
}

@Composable
private fun CategoryTile(
    label: String,
    iconRes: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderDirectoryCard(
    pro: ProviderProfile,
    locale: AppLocale,
    isGreek: Boolean
) {
    val city = ServiceCity.fromCode(pro.cityCode)
    val fee = ErgoFormatters.formatEurCents(pro.calloutFeeEurCents, locale)

    ErgoHairlineCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = pro.businessName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${cityLabel(city)} · ${pro.neighborhoods.joinToString(", ") { city.neighborhoodLabel(it, isGreek) }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadge(
                label = stringResource(R.string.provider_callout_from, fee),
                tone = BadgeTone.TEAL
            )
        }
        if (pro.bio.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = pro.bio,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            pro.categories.forEach { code ->
                val cat = ServiceCategory.fromCode(code)
                Text(
                    text = categoryLabel(cat),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomerRequestCard(
    request: ServiceRequest,
    locale: AppLocale,
    isGreek: Boolean,
    onClick: () -> Unit
) {
    val cat = ServiceCategory.fromCode(request.categoryCode)
    val city = ServiceCity.fromCode(request.cityCode)
    val (statusLabel, tone) = requestStatusMeta(request.status)
    val nextLabel = when (request.status) {
        "booked" -> stringResource(R.string.request_next_booked)
        "open" -> stringResource(R.string.request_next_review)
        else -> statusLabel
    }

    ErgoHairlineCard(
        onClick = onClick,
        modifier = Modifier.testTag("customer_request_card_${request.id}")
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
                    text = request.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadge(label = statusLabel, tone = tone)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${categoryLabel(cat)} · ${cityLabel(city)}, ${city.neighborhoodLabel(request.neighborhood, isGreek)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = ErgoFormatters.formatBudgetBand(request.budgetMinCents, request.budgetMaxCents, locale),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${ErgoFormatters.formatDisplayDate(request.preferredDate, locale)} · $nextLabel",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BookingSummaryCard(
    booking: Booking,
    counterpartyName: String,
    locale: AppLocale,
    onClick: () -> Unit
) {
    val (statusLabel, tone) = bookingStatusMeta(booking.status)
    ErgoHairlineCard(
        onClick = onClick,
        modifier = Modifier.testTag("booking_card_${booking.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = booking.referenceCode,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = counterpartyName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadge(label = statusLabel, tone = tone)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = ErgoFormatters.formatEurCents(booking.agreedAmountCents, locale),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.request_next_booked),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
