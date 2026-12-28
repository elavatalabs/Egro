package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.config.ConfigState
import com.example.core.format.AppLocale
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookingDetailScreen
import com.example.ui.screens.CreateRequestScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProviderProfileScreen
import com.example.ui.screens.RequestDetailScreen
import com.example.ui.screens.SetupRequiredScreen
import com.example.ui.screens.SubmitQuoteScreen
import com.example.ui.theme.ErgoTheme
import com.example.ui.viewmodel.ErgoDestination
import com.example.ui.viewmodel.ErgoViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = AppContainer(applicationContext)

        setContent {
            val vm: ErgoViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        val config = container.resolveConfig()
                        val repo = container.createRepository(config)
                        return ErgoViewModel(
                            initialConfigState = config,
                            initialRepository = repo,
                            configProvider = { container.resolveConfig() },
                            repositoryFactory = { container.createRepository(it) },
                            initialLocaleLoader = { container.prefsStorage.getLocale() },
                            localePersister = { container.prefsStorage.setLocale(it) }
                        ) as T
                    }
                }
            )
            ErgoAppRoot(viewModel = vm)
        }
    }
}

@Composable
fun ErgoAppRoot(viewModel: ErgoViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, state.locale) {
        baseContext.withLocale(state.locale)
    }
    val localizedConfig = remember(localizedContext) {
        localizedContext.resources.configuration
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig
    ) {
        ErgoTheme {
            when (val dest = state.destination) {
                ErgoDestination.SetupRequired -> {
                    val setupConfig = state.configState as? ConfigState.SetupRequired
                        ?: ConfigState.SetupRequired(
                            com.example.core.config.ConfigIssue.MISSING,
                            com.example.core.config.ConfigIssue.MISSING
                        )
                    SetupRequiredScreen(
                        configState = setupConfig,
                        locale = state.locale,
                        notice = state.notice,
                        onToggleLocale = viewModel::toggleLocale,
                        onRetryConfig = viewModel::recheckConfiguration,
                        onDismissNotice = viewModel::dismissNotice
                    )
                }

                ErgoDestination.Auth -> AuthScreen(
                    locale = state.locale,
                    isBusy = state.isBusy,
                    errorRes = state.authErrorRes,
                    errorDetail = state.authErrorDetail,
                    infoRes = state.authInfoRes,
                    onToggleLocale = viewModel::toggleLocale,
                    onSignIn = viewModel::signIn,
                    onSignUp = viewModel::signUp,
                    onDismissFeedback = viewModel::clearAuthFeedback
                )

                ErgoDestination.Home -> HomeScreen(
                    state = state,
                    onToggleLocale = viewModel::toggleLocale,
                    onRefresh = { viewModel.refreshWorkspace() },
                    onSignOut = viewModel::signOut,
                    onSwitchRole = viewModel::switchRole,
                    onSelectCity = viewModel::selectCityFilter,
                    onSelectCategory = viewModel::selectCategoryFilter,
                    onOpenCreateRequest = viewModel::openCreateRequest,
                    onOpenRequestDetail = viewModel::openRequestDetail,
                    onOpenProviderProfile = viewModel::openProviderProfileForm,
                    onOpenSubmitQuote = viewModel::openSubmitQuote,
                    onOpenBookingDetail = viewModel::openBookingDetail,
                    onDismissNotice = viewModel::dismissNotice
                )

                ErgoDestination.CreateRequest -> CreateRequestScreen(
                    locale = state.locale,
                    defaultCityCode = state.selectedCityCode,
                    isBusy = state.isBusy,
                    notice = state.notice,
                    onToggleLocale = viewModel::toggleLocale,
                    onBack = viewModel::navigateHome,
                    onSubmit = viewModel::createServiceRequest,
                    onDismissNotice = viewModel::dismissNotice
                )

                is ErgoDestination.RequestDetail -> RequestDetailScreen(
                    requestId = dest.requestId,
                    state = state,
                    onToggleLocale = viewModel::toggleLocale,
                    onBack = viewModel::navigateHome,
                    onRetry = { viewModel.openRequestDetail(dest.requestId) },
                    onAcceptQuote = viewModel::acceptQuote,
                    onDismissNotice = viewModel::dismissNotice
                )

                ErgoDestination.ProviderProfileForm -> ProviderProfileScreen(
                    locale = state.locale,
                    existing = state.workspace?.myProviderProfile,
                    isBusy = state.isBusy,
                    notice = state.notice,
                    onToggleLocale = viewModel::toggleLocale,
                    onBack = viewModel::navigateHome,
                    onSave = viewModel::saveProviderProfile,
                    onDismissNotice = viewModel::dismissNotice
                )

                is ErgoDestination.SubmitQuote -> SubmitQuoteScreen(
                    locale = state.locale,
                    eligibleRequest = dest.eligibleRequest,
                    isBusy = state.isBusy,
                    notice = state.notice,
                    onToggleLocale = viewModel::toggleLocale,
                    onBack = viewModel::navigateHome,
                    onSubmit = viewModel::submitQuote,
                    onDismissNotice = viewModel::dismissNotice
                )

                is ErgoDestination.BookingDetail -> BookingDetailScreen(
                    bookingId = dest.bookingId,
                    state = state,
                    onToggleLocale = viewModel::toggleLocale,
                    onBack = viewModel::navigateHome,
                    onRefresh = { viewModel.refreshWorkspace() },
                    onTransitionStatus = viewModel::transitionBookingStatus,
                    onDismissNotice = viewModel::dismissNotice
                )
            }
        }
    }
}

private fun Context.withLocale(appLocale: AppLocale): Context {
    val targetLocale = Locale.forLanguageTag(appLocale.languageTag)
    val config = Configuration(resources.configuration)
    config.setLocale(targetLocale)
    return createConfigurationContext(config)
}
