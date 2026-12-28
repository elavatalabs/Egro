package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.format.AppLocale
import com.example.core.format.ErgoFormatters
import com.example.data.model.Booking
import com.example.data.model.Quote
import com.example.data.model.ServiceCategory
import com.example.data.model.ServiceCity
import com.example.ui.components.BadgeTone
import com.example.ui.components.ErgoEmptyPanel
import com.example.ui.components.ErgoErrorPanel
import com.example.ui.components.ErgoHairlineCard
import com.example.ui.components.ErgoLoadingPanel
import com.example.ui.components.ErgoSectionHeader
import com.example.ui.components.ErgoTopBar
import com.example.ui.components.InlineNoticeBanner
import com.example.ui.components.StatusBadge
import com.example.ui.components.bookingStatusMeta
import com.example.ui.components.categoryLabel
import com.example.ui.components.cityLabel
import com.example.ui.components.quoteStatusMeta
import com.example.ui.components.requestStatusMeta
import com.example.ui.viewmodel.ErgoUiState

@Composable
fun RequestDetailScreen(
    requestId: String,
    state: ErgoUiState,
    onToggleLocale: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onAcceptQuote: (requestId: String, quoteId: String) -> Unit,
    onDismissNotice: () -> Unit
) {
    BackHandler(onBack = onBack)
    val isGreek = state.locale == AppLocale.GREEK
    var pendingConfirmQuote by remember { mutableStateOf<Pair<Quote, String>?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ErgoTopBar(
                title = stringResource(R.string.request_detail_title),
                locale = state.locale,
                onToggleLocale = onToggleLocale,
                onBack = onBack,
                onRefresh = onRetry
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.notice != null) {
                    InlineNoticeBanner(
                        message = state.notice.messageRes?.let { stringResource(it) }
                            ?: state.notice.rawMessage.orEmpty(),
                        isError = state.notice.isError,
                        onDismiss = onDismissNotice
                    )
                }

                when {
                    state.isDetailLoading -> ErgoLoadingPanel()
                    state.detailError != null -> ErgoErrorPanel(
                        title = stringResource(state.detailError.titleRes),
                        message = state.detailError.messageRes?.let { stringResource(it) }
                            ?: state.detailError.rawDetail.orEmpty(),
                        onRetry = onRetry
                    )
                    state.requestDetail != null -> {
                        val req = state.requestDetail.request
                        val city = ServiceCity.fromCode(req.cityCode)
                        val cat = ServiceCategory.fromCode(req.categoryCode)
                        val (statusLabel, tone) = requestStatusMeta(req.status)

                        ErgoHairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = req.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                StatusBadge(label = statusLabel, tone = tone)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${categoryLabel(cat)} · ${cityLabel(city)}, ${city.neighborhoodLabel(req.neighborhood, isGreek)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = req.scopeSummary,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.request_budget_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = ErgoFormatters.formatBudgetBand(
                                            req.budgetMinCents,
                                            req.budgetMaxCents,
                                            state.locale
                                        ),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.request_preferred_date_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = ErgoFormatters.formatDisplayDate(req.preferredDate, state.locale),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                            if (req.privateAddressNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                                        .padding(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.request_private_note_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = req.privateAddressNote,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        ErgoSectionHeader(
                            title = stringResource(R.string.section_received_quotes),
                            count = state.requestDetail.quotes.size
                        )

                        if (state.requestDetail.quotes.isEmpty()) {
                            ErgoEmptyPanel(
                                title = stringResource(R.string.empty_quotes_title),
                                body = stringResource(R.string.empty_quotes_body)
                            )
                        } else {
                            val canAccept = req.status == "open"
                            state.requestDetail.quotes.forEach { quote ->
                                val provider = state.requestDetail.providersById[quote.providerId]
                                val providerName = provider?.businessName
                                    ?: stringResource(R.string.role_provider)
                                val (qStatus, qTone) = quoteStatusMeta(quote.status)
                                val formattedAmount = ErgoFormatters.formatEurCents(quote.amountCents, state.locale)

                                ErgoHairlineCard(
                                    modifier = Modifier.testTag("quote_card_${quote.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = providerName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (quote.estimatedHours != null) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.quote_duration_hours,
                                                        quote.estimatedHours.toString().removeSuffix(".0")
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        StatusBadge(label = qStatus, tone = qTone)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = formattedAmount,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = quote.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (canAccept && quote.status == "pending") {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Button(
                                            onClick = { pendingConfirmQuote = quote to providerName },
                                            enabled = !state.isBusy,
                                            shape = MaterialTheme.shapes.small,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("accept_quote_button_${quote.id}")
                                        ) {
                                            Text(stringResource(R.string.quote_accept_action))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val confirm = pendingConfirmQuote
    if (confirm != null) {
        val (quote, providerName) = confirm
        val amountText = ErgoFormatters.formatEurCents(quote.amountCents, state.locale)
        AlertDialog(
            onDismissRequest = { pendingConfirmQuote = null },
            title = { Text(stringResource(R.string.quote_accept_confirm_title)) },
            text = {
                Text(stringResource(R.string.quote_accept_confirm_body, amountText, providerName))
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmQuote = null
                        onAcceptQuote(requestId, quote.id)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_accept_quote_dialog_btn")
                ) {
                    Text(stringResource(R.string.quote_accept_confirm_button))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirmQuote = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
fun BookingDetailScreen(
    bookingId: String,
    state: ErgoUiState,
    onToggleLocale: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTransitionStatus: (bookingId: String, nextStatus: String) -> Unit,
    onDismissNotice: () -> Unit
) {
    BackHandler(onBack = onBack)
    val workspace = state.workspace
    val booking: Booking? = workspace?.bookings?.firstOrNull { it.id == bookingId }
    val isGreek = state.locale == AppLocale.GREEK

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ErgoTopBar(
                title = stringResource(R.string.booking_detail_title),
                locale = state.locale,
                onToggleLocale = onToggleLocale,
                onBack = onBack,
                onRefresh = onRefresh
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.notice != null) {
                    InlineNoticeBanner(
                        message = state.notice.messageRes?.let { stringResource(it) }
                            ?: state.notice.rawMessage.orEmpty(),
                        isError = state.notice.isError,
                        onDismiss = onDismissNotice
                    )
                }

                when {
                    booking == null -> ErgoErrorPanel(
                        title = stringResource(R.string.common_error_title),
                        message = stringResource(R.string.common_error_generic),
                        onRetry = onRefresh
                    )
                    else -> {
                        val isProvider = workspace.session.userId == booking.providerId
                        val (statusLabel, tone) = bookingStatusMeta(booking.status)
                        val req = state.bookingRequestContext
                        val prov = state.bookingProviderContext

                        ErgoHairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = stringResource(R.string.booking_reference_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = booking.referenceCode,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                StatusBadge(label = statusLabel, tone = tone)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.booking_agreed_price),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = ErgoFormatters.formatEurCents(booking.agreedAmountCents, state.locale),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (prov != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${stringResource(R.string.role_provider)}: ${prov.businessName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (req != null) {
                                val city = ServiceCity.fromCode(req.cityCode)
                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = req.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${categoryLabel(ServiceCategory.fromCode(req.categoryCode))} · ${cityLabel(city)}, ${city.neighborhoodLabel(req.neighborhood, isGreek)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${stringResource(R.string.request_preferred_date_label)}: ${ErgoFormatters.formatDisplayDate(req.preferredDate, state.locale)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (req.privateAddressNote.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.Top,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                                            .padding(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column {
                                            Text(
                                                text = stringResource(R.string.request_private_note_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = req.privateAddressNote,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.booking_participants_only),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.booking_no_payments_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Next authorized action
                        val primaryNextAction: Pair<String, Int>? = when {
                            booking.status == "confirmed" && isProvider ->
                                "scheduled" to R.string.booking_action_schedule
                            booking.status == "scheduled" && isProvider ->
                                "in_progress" to R.string.booking_action_start
                            booking.status == "in_progress" ->
                                "completed" to R.string.booking_action_complete
                            else -> null
                        }
                        val canCancel = booking.status in setOf("confirmed", "scheduled", "in_progress")

                        if (primaryNextAction != null || canCancel) {
                            ErgoHairlineCard {
                                Text(
                                    text = stringResource(R.string.booking_next_action),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                if (primaryNextAction != null) {
                                    Button(
                                        onClick = { onTransitionStatus(booking.id, primaryNextAction.first) },
                                        enabled = !state.isBusy,
                                        shape = MaterialTheme.shapes.small,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("booking_next_status_button")
                                    ) {
                                        Text(stringResource(primaryNextAction.second))
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                if (canCancel) {
                                    OutlinedButton(
                                        onClick = { onTransitionStatus(booking.id, "cancelled") },
                                        enabled = !state.isBusy,
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("booking_cancel_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.booking_action_cancel),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        // Status Timeline
                        ErgoSectionHeader(title = stringResource(R.string.booking_timeline_title))
                        ErgoHairlineCard {
                            val events = booking.statusHistory.ifEmpty {
                                listOf(
                                    com.example.data.model.BookingStatusEvent(
                                        status = booking.status,
                                        actorRole = "customer",
                                        at = booking.createdAt
                                    )
                                )
                            }
                            events.forEachIndexed { idx, event ->
                                val (evLabel, evTone) = bookingStatusMeta(event.status)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(
                                                color = if (evTone == BadgeTone.TERRACOTTA) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                shape = CircleShape
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = evLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (event.at.isNotBlank()) {
                                            Text(
                                                text = ErgoFormatters.formatDisplayTimestamp(event.at, state.locale),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (event.actorRole == "provider") {
                                            stringResource(R.string.role_provider)
                                        } else {
                                            stringResource(R.string.role_customer)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (idx < events.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
