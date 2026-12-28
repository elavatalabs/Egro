package com.example.ui.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.config.AppConfig
import com.example.core.config.ConfigState
import com.example.core.format.AppLocale
import com.example.data.model.ActiveRole
import com.example.data.model.Booking
import com.example.data.model.CreateServiceRequestInput
import com.example.data.model.EligibleRequest
import com.example.data.model.ErgoApiException
import com.example.data.model.ErgoErrorKind
import com.example.data.model.ProviderProfile
import com.example.data.model.ServiceCity
import com.example.data.model.ServiceRequest
import com.example.data.model.SignUpResult
import com.example.data.model.SubmitQuoteInput
import com.example.data.model.UpsertProviderProfileInput
import com.example.data.repository.ErgoRepository
import com.example.data.repository.RequestDetailSnapshot
import com.example.data.repository.WorkspaceSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ErgoDestination {
    data object SetupRequired : ErgoDestination
    data object Auth : ErgoDestination
    data object Home : ErgoDestination
    data object CreateRequest : ErgoDestination
    data class RequestDetail(val requestId: String) : ErgoDestination
    data object ProviderProfileForm : ErgoDestination
    data class SubmitQuote(val eligibleRequest: EligibleRequest) : ErgoDestination
    data class BookingDetail(val bookingId: String) : ErgoDestination
}

data class BannerNotice(
    @StringRes val messageRes: Int? = null,
    val rawMessage: String? = null,
    val isError: Boolean = false
)

data class ErrorDisplay(
    @StringRes val titleRes: Int,
    @StringRes val messageRes: Int? = null,
    val rawDetail: String? = null,
    val isNetworkOutage: Boolean = false
)

data class ErgoUiState(
    val locale: AppLocale = AppLocale.ENGLISH,
    val configState: ConfigState = ConfigState.SetupRequired(
        com.example.core.config.ConfigIssue.MISSING,
        com.example.core.config.ConfigIssue.MISSING
    ),
    val destination: ErgoDestination = ErgoDestination.SetupRequired,
    val isBusy: Boolean = false,
    val isWorkspaceLoading: Boolean = false,
    val workspaceError: ErrorDisplay? = null,
    val workspace: WorkspaceSnapshot? = null,
    val selectedCityCode: String = ServiceCity.ATHENS.code,
    val selectedCategoryCode: String? = null,
    val isDetailLoading: Boolean = false,
    val detailError: ErrorDisplay? = null,
    val requestDetail: RequestDetailSnapshot? = null,
    val bookingRequestContext: ServiceRequest? = null,
    val bookingProviderContext: ProviderProfile? = null,
    val authErrorRes: Int? = null,
    val authErrorDetail: String? = null,
    val authInfoRes: Int? = null,
    val notice: BannerNotice? = null
)

class ErgoViewModel(
    private val initialConfigState: ConfigState,
    private val initialRepository: ErgoRepository?,
    private val configProvider: () -> ConfigState = { AppConfig.resolve() },
    private val repositoryFactory: (ConfigState) -> ErgoRepository? = { null },
    private val initialLocaleLoader: suspend () -> AppLocale = { AppLocale.ENGLISH },
    private val localePersister: suspend (AppLocale) -> Unit = {}
) : ViewModel() {

    private var repository: ErgoRepository? = initialRepository

    private val _uiState = MutableStateFlow(
        ErgoUiState(
            configState = initialConfigState,
            destination = resolveInitialDestination(initialConfigState, initialRepository)
        )
    )
    val uiState: StateFlow<ErgoUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedLocale = repository?.getLocale() ?: initialLocaleLoader()
            _uiState.update { it.copy(locale = savedLocale) }
            if (repository != null && repository?.getPersistedSession() != null) {
                refreshWorkspace()
            }
        }
    }

    private fun resolveInitialDestination(
        config: ConfigState,
        repo: ErgoRepository?
    ): ErgoDestination = when {
        config is ConfigState.SetupRequired || repo == null -> ErgoDestination.SetupRequired
        repo.getPersistedSession() != null -> ErgoDestination.Home
        else -> ErgoDestination.Auth
    }

    fun recheckConfiguration() {
        val nextConfig = configProvider()
        val nextRepo = if (nextConfig is ConfigState.Ready) {
            repository ?: repositoryFactory(nextConfig)
        } else {
            null
        }
        repository = nextRepo
        val nextDest = resolveInitialDestination(nextConfig, nextRepo)
        _uiState.update {
            it.copy(
                configState = nextConfig,
                destination = nextDest,
                notice = if (nextConfig is ConfigState.SetupRequired) {
                    BannerNotice(messageRes = R.string.setup_still_missing, isError = true)
                } else {
                    null
                }
            )
        }
        if (nextDest == ErgoDestination.Home) {
            refreshWorkspace()
        }
    }

    fun toggleLocale() {
        val next = if (_uiState.value.locale == AppLocale.ENGLISH) AppLocale.GREEK else AppLocale.ENGLISH
        _uiState.update { it.copy(locale = next) }
        viewModelScope.launch {
            val repo = repository
            if (repo != null) repo.setLocale(next) else localePersister(next)
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun clearAuthFeedback() {
        _uiState.update { it.copy(authErrorRes = null, authErrorDetail = null, authInfoRes = null) }
    }

    fun signIn(email: String, password: String) {
        val repo = repository ?: return
        clearAuthFeedback()
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                repo.signIn(email, password)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        destination = ErgoDestination.Home,
                        workspaceError = null
                    )
                }
                refreshWorkspace()
            } catch (e: ErgoApiException) {
                val (msgRes, detail) = mapAuthError(e)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        authErrorRes = msgRes,
                        authErrorDetail = detail
                    )
                }
            }
        }
    }

    fun signUp(email: String, password: String, fullName: String, initialRole: ActiveRole) {
        val repo = repository ?: return
        clearAuthFeedback()
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                when (repo.signUp(email, password, fullName, initialRole)) {
                    is SignUpResult.Authenticated -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                destination = ErgoDestination.Home,
                                workspaceError = null
                            )
                        }
                        refreshWorkspace()
                    }
                    SignUpResult.NeedsEmailConfirmation -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                authInfoRes = R.string.auth_signup_needs_confirm
                            )
                        }
                    }
                }
            } catch (e: ErgoApiException) {
                val (msgRes, detail) = mapAuthError(e)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        authErrorRes = msgRes,
                        authErrorDetail = detail
                    )
                }
            }
        }
    }

    fun signOut() {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.signOut()
            _uiState.update {
                it.copy(
                    destination = ErgoDestination.Auth,
                    workspace = null,
                    workspaceError = null,
                    requestDetail = null,
                    bookingRequestContext = null,
                    bookingProviderContext = null,
                    notice = null,
                    authErrorRes = null,
                    authErrorDetail = null,
                    authInfoRes = null
                )
            }
        }
    }

    fun selectCityFilter(cityCode: String) {
        if (_uiState.value.selectedCityCode == cityCode) return
        _uiState.update { it.copy(selectedCityCode = cityCode) }
        refreshWorkspace()
    }

    fun selectCategoryFilter(categoryCode: String?) {
        val next = if (_uiState.value.selectedCategoryCode == categoryCode) null else categoryCode
        _uiState.update { it.copy(selectedCategoryCode = next) }
        refreshWorkspace()
    }

    fun switchRole(target: ActiveRole) {
        val repo = repository ?: return
        val ws = _uiState.value.workspace ?: return
        if (target !in ws.authorizedRoles) {
            // Only allow entering Provider workspace once the account creates its provider profile.
            openProviderProfileForm()
            return
        }
        viewModelScope.launch {
            try {
                val resolved = repo.switchRole(target, ws.authorizedRoles)
                _uiState.update { current ->
                    current.copy(workspace = current.workspace?.copy(activeRole = resolved))
                }
            } catch (e: ErgoApiException) {
                handleActionError(e)
            }
        }
    }

    fun refreshWorkspace(requestedRole: ActiveRole? = null) {
        val repo = repository ?: return
        val state = _uiState.value
        val role = requestedRole ?: state.workspace?.activeRole
        _uiState.update { it.copy(isWorkspaceLoading = true, workspaceError = null) }
        viewModelScope.launch {
            try {
                val snapshot = repo.loadWorkspace(
                    requestedRole = role,
                    cityFilter = state.selectedCityCode,
                    categoryFilter = state.selectedCategoryCode
                )
                _uiState.update {
                    it.copy(
                        isWorkspaceLoading = false,
                        workspace = snapshot,
                        workspaceError = null
                    )
                }
            } catch (e: ErgoApiException) {
                if (e.kind == ErgoErrorKind.UNAUTHORIZED) {
                    repo.signOut()
                    _uiState.update {
                        it.copy(
                            isWorkspaceLoading = false,
                            workspace = null,
                            destination = ErgoDestination.Auth,
                            authErrorRes = R.string.auth_error_signed_out
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isWorkspaceLoading = false,
                            workspaceError = mapErrorDisplay(e)
                        )
                    }
                }
            }
        }
    }

    fun openCreateRequest() {
        _uiState.update { it.copy(destination = ErgoDestination.CreateRequest, notice = null) }
    }

    fun openProviderProfileForm() {
        _uiState.update { it.copy(destination = ErgoDestination.ProviderProfileForm, notice = null) }
    }

    fun openSubmitQuote(eligibleRequest: EligibleRequest) {
        _uiState.update { it.copy(destination = ErgoDestination.SubmitQuote(eligibleRequest), notice = null) }
    }

    fun openRequestDetail(requestId: String) {
        val repo = repository ?: return
        _uiState.update {
            it.copy(
                destination = ErgoDestination.RequestDetail(requestId),
                isDetailLoading = true,
                detailError = null,
                requestDetail = null
            )
        }
        viewModelScope.launch {
            try {
                val detail = repo.loadRequestDetail(requestId)
                _uiState.update {
                    it.copy(
                        isDetailLoading = false,
                        requestDetail = detail,
                        detailError = null
                    )
                }
            } catch (e: ErgoApiException) {
                _uiState.update {
                    it.copy(
                        isDetailLoading = false,
                        detailError = mapErrorDisplay(e)
                    )
                }
            }
        }
    }

    fun openBookingDetail(booking: Booking) {
        val repo = repository ?: return
        _uiState.update {
            it.copy(
                destination = ErgoDestination.BookingDetail(booking.id),
                isDetailLoading = true,
                detailError = null,
                bookingRequestContext = null,
                bookingProviderContext = null
            )
        }
        viewModelScope.launch {
            try {
                val (req, prov) = repo.loadBookingContext(booking)
                _uiState.update {
                    it.copy(
                        isDetailLoading = false,
                        bookingRequestContext = req,
                        bookingProviderContext = prov
                    )
                }
            } catch (e: ErgoApiException) {
                _uiState.update {
                    it.copy(
                        isDetailLoading = false,
                        detailError = mapErrorDisplay(e)
                    )
                }
            }
        }
    }

    fun navigateHome() {
        _uiState.update {
            it.copy(
                destination = ErgoDestination.Home,
                detailError = null,
                isDetailLoading = false
            )
        }
    }

    fun saveProviderProfile(input: UpsertProviderProfileInput) {
        val repo = repository ?: return
        _uiState.update { it.copy(isBusy = true, notice = null) }
        viewModelScope.launch {
            try {
                repo.saveProviderProfile(input)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        destination = ErgoDestination.Home,
                        notice = BannerNotice(messageRes = R.string.provider_profile_saved)
                    )
                }
                refreshWorkspace(requestedRole = ActiveRole.PROVIDER)
            } catch (e: ErgoApiException) {
                _uiState.update { it.copy(isBusy = false) }
                handleActionError(e)
            }
        }
    }

    fun createServiceRequest(input: CreateServiceRequestInput) {
        val repo = repository ?: return
        _uiState.update { it.copy(isBusy = true, notice = null) }
        viewModelScope.launch {
            try {
                val created = repo.createServiceRequest(input)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedCityCode = created.cityCode,
                        destination = ErgoDestination.Home,
                        notice = BannerNotice(messageRes = R.string.common_request_created)
                    )
                }
                refreshWorkspace(requestedRole = ActiveRole.CUSTOMER)
            } catch (e: ErgoApiException) {
                _uiState.update { it.copy(isBusy = false) }
                handleActionError(e)
            }
        }
    }

    fun submitQuote(input: SubmitQuoteInput) {
        val repo = repository ?: return
        _uiState.update { it.copy(isBusy = true, notice = null) }
        viewModelScope.launch {
            try {
                repo.submitQuote(input)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        destination = ErgoDestination.Home,
                        notice = BannerNotice(messageRes = R.string.submit_quote_success)
                    )
                }
                refreshWorkspace(requestedRole = ActiveRole.PROVIDER)
            } catch (e: ErgoApiException) {
                _uiState.update { it.copy(isBusy = false) }
                handleActionError(e)
            }
        }
    }

    fun acceptQuote(requestId: String, quoteId: String) {
        val repo = repository ?: return
        _uiState.update { it.copy(isBusy = true, notice = null) }
        viewModelScope.launch {
            try {
                val booking = repo.acceptQuote(requestId, quoteId)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        notice = BannerNotice(messageRes = R.string.common_booking_confirmed)
                    )
                }
                refreshWorkspace(requestedRole = ActiveRole.CUSTOMER)
                openBookingDetail(booking)
            } catch (e: ErgoApiException) {
                _uiState.update { it.copy(isBusy = false) }
                if (e.kind == ErgoErrorKind.CONFLICT) {
                    _uiState.update {
                        it.copy(
                            notice = BannerNotice(
                                messageRes = R.string.quote_conflict_error,
                                isError = true
                            )
                        )
                    }
                    openRequestDetail(requestId)
                } else {
                    handleActionError(e)
                }
            }
        }
    }

    fun transitionBookingStatus(bookingId: String, nextStatus: String) {
        val repo = repository ?: return
        _uiState.update { it.copy(isBusy = true, notice = null) }
        viewModelScope.launch {
            try {
                val updated = repo.transitionBookingStatus(bookingId, nextStatus)
                _uiState.update { current ->
                    val updatedList = current.workspace?.bookings?.map {
                        if (it.id == updated.id) updated else it
                    }.orEmpty()
                    current.copy(
                        isBusy = false,
                        workspace = current.workspace?.copy(bookings = updatedList),
                        notice = BannerNotice(messageRes = R.string.booking_updated)
                    )
                }
                refreshWorkspace()
            } catch (e: ErgoApiException) {
                _uiState.update { it.copy(isBusy = false) }
                handleActionError(e)
            }
        }
    }

    private fun handleActionError(e: ErgoApiException) {
        val notice = when (e.kind) {
            ErgoErrorKind.NETWORK_OUTAGE -> BannerNotice(
                messageRes = R.string.common_error_network,
                isError = true
            )
            ErgoErrorKind.CONFLICT -> BannerNotice(
                messageRes = R.string.quote_conflict_error,
                isError = true
            )
            ErgoErrorKind.UNAUTHORIZED -> BannerNotice(
                messageRes = R.string.auth_error_signed_out,
                isError = true
            )
            else -> BannerNotice(
                messageRes = R.string.common_error_generic,
                rawMessage = e.message.takeIf { it.isNotBlank() },
                isError = true
            )
        }
        _uiState.update { it.copy(notice = notice) }
    }

    private fun mapAuthError(e: ErgoApiException): Pair<Int, String?> = when (e.kind) {
        ErgoErrorKind.NETWORK_OUTAGE -> R.string.common_error_network to null
        ErgoErrorKind.UNAUTHORIZED -> R.string.auth_error_invalid_credentials to null
        ErgoErrorKind.VALIDATION -> R.string.common_error_generic to e.message
        else -> R.string.common_error_generic to e.message
    }

    private fun mapErrorDisplay(e: ErgoApiException): ErrorDisplay = when (e.kind) {
        ErgoErrorKind.NETWORK_OUTAGE -> ErrorDisplay(
            titleRes = R.string.common_error_title,
            messageRes = R.string.common_error_network,
            isNetworkOutage = true
        )
        ErgoErrorKind.UNAUTHORIZED -> ErrorDisplay(
            titleRes = R.string.auth_error_signed_out,
            messageRes = R.string.auth_error_signed_out
        )
        else -> ErrorDisplay(
            titleRes = R.string.common_error_title,
            messageRes = R.string.common_error_generic,
            rawDetail = e.message
        )
    }
}
