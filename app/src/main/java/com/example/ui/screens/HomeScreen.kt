package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActiveRole
import com.example.data.model.Booking
import com.example.data.model.EligibleRequest
import com.example.ui.components.ErgoErrorPanel
import com.example.ui.components.ErgoLoadingPanel
import com.example.ui.components.ErgoTopBar
import com.example.ui.components.InlineNoticeBanner
import com.example.ui.viewmodel.ErgoUiState

@Composable
fun HomeScreen(
    state: ErgoUiState,
    onToggleLocale: () -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onSwitchRole: (ActiveRole) -> Unit,
    onSelectCity: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onOpenCreateRequest: () -> Unit,
    onOpenRequestDetail: (String) -> Unit,
    onOpenProviderProfile: () -> Unit,
    onOpenSubmitQuote: (EligibleRequest) -> Unit,
    onOpenBookingDetail: (Booking) -> Unit,
    onDismissNotice: () -> Unit
) {
    val workspace = state.workspace

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ErgoTopBar(
                title = stringResource(R.string.app_name),
                locale = state.locale,
                onToggleLocale = onToggleLocale,
                onRefresh = onRefresh,
                onSignOut = onSignOut,
                showStagingBadge = true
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
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.notice != null) {
                    val noticeText = state.notice.messageRes?.let { stringResource(it) }
                        ?: state.notice.rawMessage.orEmpty()
                    InlineNoticeBanner(
                        message = noticeText,
                        isError = state.notice.isError,
                        onDismiss = onDismissNotice
                    )
                }

                if (workspace != null) {
                    RoleSwitchRow(
                        activeRole = workspace.activeRole,
                        canUseProvider = ActiveRole.PROVIDER in workspace.authorizedRoles,
                        onSwitchRole = onSwitchRole
                    )
                }

                when {
                    state.isWorkspaceLoading && workspace == null -> {
                        ErgoLoadingPanel(modifier = Modifier.testTag("workspace_loading_panel"))
                    }
                    state.workspaceError != null && workspace == null -> {
                        val err = state.workspaceError
                        val baseMsg = err.messageRes?.let { stringResource(it) }.orEmpty()
                        val fullMsg = if (!err.rawDetail.isNullOrBlank()) "$baseMsg\n${err.rawDetail}" else baseMsg
                        ErgoErrorPanel(
                            title = stringResource(err.titleRes),
                            message = fullMsg,
                            onRetry = onRefresh
                        )
                    }
                    workspace != null -> {
                        if (state.workspaceError != null) {
                            val err = state.workspaceError
                            ErgoErrorPanel(
                                title = stringResource(err.titleRes),
                                message = err.messageRes?.let { stringResource(it) } ?: err.rawDetail.orEmpty(),
                                onRetry = onRefresh
                            )
                        } else if (state.isWorkspaceLoading) {
                            ErgoLoadingPanel()
                        }

                        if (workspace.activeRole == ActiveRole.CUSTOMER) {
                            CustomerHomeSection(
                                locale = state.locale,
                                selectedCityCode = state.selectedCityCode,
                                selectedCategoryCode = state.selectedCategoryCode,
                                workspace = workspace,
                                onSelectCity = onSelectCity,
                                onSelectCategory = onSelectCategory,
                                onPostRequest = onOpenCreateRequest,
                                onOpenRequestDetail = onOpenRequestDetail,
                                onOpenBookingDetail = onOpenBookingDetail
                            )
                        } else {
                            ProviderHomeSection(
                                locale = state.locale,
                                workspace = workspace,
                                onEditProfile = onOpenProviderProfile,
                                onSendQuote = onOpenSubmitQuote,
                                onOpenBookingDetail = onOpenBookingDetail
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun RoleSwitchRow(
    activeRole: ActiveRole,
    canUseProvider: Boolean,
    onSwitchRole: (ActiveRole) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RolePill(
            label = stringResource(R.string.role_customer),
            selected = activeRole == ActiveRole.CUSTOMER,
            onClick = { onSwitchRole(ActiveRole.CUSTOMER) },
            modifier = Modifier.weight(1f).testTag("role_switch_customer")
        )
        RolePill(
            label = if (canUseProvider) {
                stringResource(R.string.role_provider)
            } else {
                stringResource(R.string.role_unlock_provider)
            },
            selected = activeRole == ActiveRole.PROVIDER,
            onClick = { onSwitchRole(ActiveRole.PROVIDER) },
            modifier = Modifier.weight(1f).testTag("role_switch_provider")
        )
    }
}

@Composable
private fun RolePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
