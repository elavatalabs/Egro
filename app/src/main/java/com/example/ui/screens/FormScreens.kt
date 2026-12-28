package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.format.AppLocale
import com.example.core.format.ErgoFormatters
import com.example.data.model.CreateServiceRequestInput
import com.example.data.model.EligibleRequest
import com.example.data.model.ProviderProfile
import com.example.data.model.ServiceCategory
import com.example.data.model.ServiceCity
import com.example.data.model.SubmitQuoteInput
import com.example.data.model.UpsertProviderProfileInput
import com.example.ui.components.ErgoHairlineCard
import com.example.ui.components.ErgoTopBar
import com.example.ui.components.InlineNoticeBanner
import com.example.ui.components.categoryLabel
import com.example.ui.components.cityLabel
import com.example.ui.viewmodel.BannerNotice

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateRequestScreen(
    locale: AppLocale,
    defaultCityCode: String,
    isBusy: Boolean,
    notice: BannerNotice?,
    onToggleLocale: () -> Unit,
    onBack: () -> Unit,
    onSubmit: (CreateServiceRequestInput) -> Unit,
    onDismissNotice: () -> Unit
) {
    BackHandler(onBack = onBack)
    val isGreek = locale == AppLocale.GREEK

    var categoryCode by rememberSaveable { mutableStateOf(ServiceCategory.PLUMBING.code) }
    var cityCode by rememberSaveable { mutableStateOf(defaultCityCode) }
    val selectedCity = ServiceCity.fromCode(cityCode)
    var neighborhood by rememberSaveable(cityCode) { mutableStateOf(selectedCity.neighborhoods.first().first) }
    var title by rememberSaveable { mutableStateOf("") }
    var scopeSummary by rememberSaveable { mutableStateOf("") }
    var privateAddress by rememberSaveable { mutableStateOf("") }
    var dateInput by rememberSaveable { mutableStateOf(ErgoFormatters.defaultUpcomingGreekDate()) }
    var budgetMin by rememberSaveable { mutableStateOf("50") }
    var budgetMax by rememberSaveable { mutableStateOf("120") }
    var localErrorRes by rememberSaveable { mutableStateOf<Int?>(null) }

    FormScaffold(
        title = stringResource(R.string.create_request_title),
        locale = locale,
        onToggleLocale = onToggleLocale,
        onBack = onBack,
        notice = notice,
        onDismissNotice = onDismissNotice
    ) {
        if (localErrorRes != null) {
            InlineNoticeBanner(
                message = stringResource(localErrorRes!!),
                isError = true,
                onDismiss = { localErrorRes = null }
            )
        }

        ErgoHairlineCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.create_request_privacy_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        ErgoHairlineCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.create_request_category),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ServiceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = categoryCode == cat.code,
                            onClick = { categoryCode = cat.code },
                            label = { Text(categoryLabel(cat), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.city_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServiceCity.entries.forEach { city ->
                        FilterChip(
                            selected = cityCode == city.code,
                            onClick = {
                                cityCode = city.code
                                neighborhood = city.neighborhoods.first().first
                            },
                            label = { Text(cityLabel(city), maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.neighborhood_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedCity.neighborhoods.forEach { (wireName, elName) ->
                        FilterChip(
                            selected = neighborhood == wireName,
                            onClick = { neighborhood = wireName },
                            label = { Text(if (isGreek) elName else wireName, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.create_request_title_field)) },
                    placeholder = { Text(stringResource(R.string.create_request_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("request_title_input")
                )

                OutlinedTextField(
                    value = scopeSummary,
                    onValueChange = { scopeSummary = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.create_request_description)) },
                    placeholder = { Text(stringResource(R.string.create_request_description_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("request_description_input")
                )

                OutlinedTextField(
                    value = privateAddress,
                    onValueChange = { privateAddress = it },
                    label = { Text(stringResource(R.string.create_request_private_address)) },
                    placeholder = { Text(stringResource(R.string.create_request_private_address_hint)) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("request_private_address_input")
                )

                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.create_request_date)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("request_date_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = budgetMin,
                        onValueChange = { budgetMin = it; localErrorRes = null },
                        label = { Text(stringResource(R.string.create_request_budget_min)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("request_budget_min_input")
                    )
                    OutlinedTextField(
                        value = budgetMax,
                        onValueChange = { budgetMax = it; localErrorRes = null },
                        label = { Text(stringResource(R.string.create_request_budget_max)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("request_budget_max_input")
                    )
                }

                SubmitButton(
                    label = stringResource(R.string.create_request_submit),
                    isBusy = isBusy,
                    testTag = "submit_request_button",
                    onClick = {
                        val isoDate = ErgoFormatters.parseGreekDateToIso(dateInput)
                        val minCents = ErgoFormatters.parseEurToCents(budgetMin)
                        val maxCents = ErgoFormatters.parseEurToCents(budgetMax)
                        when {
                            title.trim().length < 4 -> localErrorRes = R.string.validation_title_short
                            scopeSummary.trim().length < 12 -> localErrorRes = R.string.validation_desc_short
                            isoDate == null -> localErrorRes = R.string.validation_date_format
                            minCents == null || maxCents == null || maxCents < minCents ->
                                localErrorRes = R.string.validation_budget_range
                            else -> onSubmit(
                                CreateServiceRequestInput(
                                    categoryCode = categoryCode,
                                    cityCode = cityCode,
                                    neighborhood = neighborhood,
                                    title = title.trim(),
                                    scopeSummary = scopeSummary.trim(),
                                    privateAddressNote = privateAddress.trim(),
                                    preferredDateIso = isoDate,
                                    budgetMinCents = minCents,
                                    budgetMaxCents = maxCents
                                )
                            )
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderProfileScreen(
    locale: AppLocale,
    existing: ProviderProfile?,
    isBusy: Boolean,
    notice: BannerNotice?,
    onToggleLocale: () -> Unit,
    onBack: () -> Unit,
    onSave: (UpsertProviderProfileInput) -> Unit,
    onDismissNotice: () -> Unit
) {
    BackHandler(onBack = onBack)
    val isGreek = locale == AppLocale.GREEK

    var businessName by rememberSaveable { mutableStateOf(existing?.businessName.orEmpty()) }
    var bio by rememberSaveable { mutableStateOf(existing?.bio.orEmpty()) }
    var cityCode by rememberSaveable { mutableStateOf(existing?.cityCode ?: ServiceCity.ATHENS.code) }
    val selectedCity = ServiceCity.fromCode(cityCode)
    var neighborhoods by rememberSaveable(cityCode) {
        mutableStateOf(
            if (existing?.cityCode == cityCode && existing.neighborhoods.isNotEmpty()) {
                existing.neighborhoods
            } else {
                listOf(selectedCity.neighborhoods.first().first)
            }
        )
    }
    var categories by rememberSaveable {
        mutableStateOf(existing?.categories?.ifEmpty { listOf(ServiceCategory.PLUMBING.code) }
            ?: listOf(ServiceCategory.PLUMBING.code))
    }
    var calloutFee by rememberSaveable {
        mutableStateOf(existing?.let { (it.calloutFeeEurCents / 100).toString() } ?: "35")
    }
    var isAvailable by rememberSaveable { mutableStateOf(existing?.isAvailable ?: true) }
    var localErrorRes by rememberSaveable { mutableStateOf<Int?>(null) }

    FormScaffold(
        title = stringResource(R.string.provider_profile_screen_title),
        locale = locale,
        onToggleLocale = onToggleLocale,
        onBack = onBack,
        notice = notice,
        onDismissNotice = onDismissNotice
    ) {
        if (localErrorRes != null) {
            InlineNoticeBanner(
                message = stringResource(localErrorRes!!),
                isError = true,
                onDismiss = { localErrorRes = null }
            )
        }

        ErgoHairlineCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = businessName,
                    onValueChange = { businessName = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.provider_business_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("provider_business_name_input")
                )

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text(stringResource(R.string.provider_bio)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("provider_bio_input")
                )

                OutlinedTextField(
                    value = calloutFee,
                    onValueChange = { calloutFee = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.provider_callout_fee)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("provider_fee_input")
                )

                Text(text = stringResource(R.string.city_label), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServiceCity.entries.forEach { city ->
                        FilterChip(
                            selected = cityCode == city.code,
                            onClick = { cityCode = city.code },
                            label = { Text(cityLabel(city), maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.provider_neighborhoods_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedCity.neighborhoods.forEach { (wireName, elName) ->
                        val active = wireName in neighborhoods
                        FilterChip(
                            selected = active,
                            onClick = {
                                neighborhoods = if (active) neighborhoods - wireName else neighborhoods + wireName
                                localErrorRes = null
                            },
                            label = { Text(if (isGreek) elName else wireName, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.provider_categories_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ServiceCategory.entries.forEach { cat ->
                        val active = cat.code in categories
                        FilterChip(
                            selected = active,
                            onClick = {
                                categories = if (active) categories - cat.code else categories + cat.code
                                localErrorRes = null
                            },
                            label = { Text(categoryLabel(cat), maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.provider_availability_label),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(checked = isAvailable, onCheckedChange = { isAvailable = it })
                }

                SubmitButton(
                    label = stringResource(R.string.provider_profile_save),
                    isBusy = isBusy,
                    testTag = "save_provider_profile_button",
                    onClick = {
                        val feeCents = ErgoFormatters.parseEurToCents(calloutFee)
                        when {
                            businessName.trim().length < 2 -> localErrorRes = R.string.validation_required
                            categories.isEmpty() -> localErrorRes = R.string.provider_error_no_category
                            neighborhoods.isEmpty() -> localErrorRes = R.string.provider_error_no_neighborhood
                            feeCents == null -> localErrorRes = R.string.validation_amount_positive
                            else -> onSave(
                                UpsertProviderProfileInput(
                                    businessName = businessName.trim(),
                                    bio = bio.trim(),
                                    cityCode = cityCode,
                                    neighborhoods = neighborhoods,
                                    categories = categories,
                                    calloutFeeEurCents = feeCents,
                                    isAvailable = isAvailable
                                )
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun SubmitQuoteScreen(
    locale: AppLocale,
    eligibleRequest: EligibleRequest,
    isBusy: Boolean,
    notice: BannerNotice?,
    onToggleLocale: () -> Unit,
    onBack: () -> Unit,
    onSubmit: (SubmitQuoteInput) -> Unit,
    onDismissNotice: () -> Unit
) {
    BackHandler(onBack = onBack)
    val isGreek = locale == AppLocale.GREEK
    val city = ServiceCity.fromCode(eligibleRequest.cityCode)
    val cat = ServiceCategory.fromCode(eligibleRequest.categoryCode)

    var amountInput by rememberSaveable { mutableStateOf("") }
    var hoursInput by rememberSaveable { mutableStateOf("") }
    var messageInput by rememberSaveable { mutableStateOf("") }
    var localErrorRes by rememberSaveable { mutableStateOf<Int?>(null) }

    FormScaffold(
        title = stringResource(R.string.submit_quote_title),
        locale = locale,
        onToggleLocale = onToggleLocale,
        onBack = onBack,
        notice = notice,
        onDismissNotice = onDismissNotice
    ) {
        ErgoHairlineCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
            Text(
                text = eligibleRequest.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${categoryLabel(cat)} · ${cityLabel(city)}, ${city.neighborhoodLabel(eligibleRequest.neighborhood, isGreek)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = eligibleRequest.scopeSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${stringResource(R.string.request_budget_label)}: ${ErgoFormatters.formatBudgetBand(eligibleRequest.budgetMinCents, eligibleRequest.budgetMaxCents, locale)} · ${ErgoFormatters.formatDisplayDate(eligibleRequest.preferredDate, locale)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (localErrorRes != null) {
            InlineNoticeBanner(
                message = stringResource(localErrorRes!!),
                isError = true,
                onDismiss = { localErrorRes = null }
            )
        }

        ErgoHairlineCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.submit_quote_amount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("quote_amount_input")
                )

                OutlinedTextField(
                    value = hoursInput,
                    onValueChange = { hoursInput = it },
                    label = { Text(stringResource(R.string.submit_quote_hours)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("quote_hours_input")
                )

                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it; localErrorRes = null },
                    label = { Text(stringResource(R.string.submit_quote_message)) },
                    placeholder = { Text(stringResource(R.string.submit_quote_message_hint)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("quote_message_input")
                )

                SubmitButton(
                    label = stringResource(R.string.submit_quote_button),
                    isBusy = isBusy,
                    testTag = "submit_quote_confirm_button",
                    onClick = {
                        val cents = ErgoFormatters.parseEurToCents(amountInput)
                        val hrs = hoursInput.trim().replace(",", ".").toDoubleOrNull()
                        when {
                            cents == null -> localErrorRes = R.string.validation_amount_positive
                            messageInput.trim().length < 4 -> localErrorRes = R.string.validation_title_short
                            else -> onSubmit(
                                SubmitQuoteInput(
                                    requestId = eligibleRequest.requestId,
                                    amountCents = cents,
                                    estimatedHours = hrs?.takeIf { it > 0 && it <= 500 },
                                    message = messageInput.trim()
                                )
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun FormScaffold(
    title: String,
    locale: AppLocale,
    onToggleLocale: () -> Unit,
    onBack: () -> Unit,
    notice: BannerNotice?,
    onDismissNotice: () -> Unit,
    content: @Composable () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ErgoTopBar(
                title = title,
                locale = locale,
                onToggleLocale = onToggleLocale,
                onBack = onBack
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
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (notice != null) {
                    InlineNoticeBanner(
                        message = notice.messageRes?.let { stringResource(it) } ?: notice.rawMessage.orEmpty(),
                        isError = notice.isError,
                        onDismiss = onDismissNotice
                    )
                }
                content()
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SubmitButton(
    label: String,
    isBusy: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = !isBusy,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag(testTag)
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
