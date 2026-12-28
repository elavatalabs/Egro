package com.example.data.repository

import com.example.core.format.AppLocale
import com.example.core.storage.PreferencesStorage
import com.example.core.storage.SessionStorage
import com.example.data.model.ActiveRole
import com.example.data.model.AuthSession
import com.example.data.model.Booking
import com.example.data.model.CreateServiceRequestInput
import com.example.data.model.EligibleRequest
import com.example.data.model.ErgoApiException
import com.example.data.model.ErgoErrorKind
import com.example.data.model.ProviderProfile
import com.example.data.model.Quote
import com.example.data.model.ServiceRequest
import com.example.data.model.SignUpResult
import com.example.data.model.SubmitQuoteInput
import com.example.data.model.UpsertProviderProfileInput
import com.example.data.model.UserProfile
import com.example.data.remote.ErgoBackendClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class WorkspaceSnapshot(
    val session: AuthSession,
    val profile: UserProfile,
    val myProviderProfile: ProviderProfile?,
    val authorizedRoles: Set<ActiveRole>,
    val activeRole: ActiveRole,
    val matchingProviders: List<ProviderProfile>,
    val myRequests: List<ServiceRequest>,
    val eligibleRequests: List<EligibleRequest>,
    val myQuotes: List<Quote>,
    val bookings: List<Booking>,
    val providerDirectory: Map<String, ProviderProfile>
)

data class RequestDetailSnapshot(
    val request: ServiceRequest,
    val quotes: List<Quote>,
    val providersById: Map<String, ProviderProfile>
)

class ErgoRepository(
    private val backend: ErgoBackendClient,
    private val sessionStorage: SessionStorage,
    private val prefsStorage: PreferencesStorage
) {
    private val tokenMutex = Mutex()

    val localeFlow: Flow<AppLocale> = prefsStorage.localeFlow

    suspend fun getLocale(): AppLocale = prefsStorage.getLocale()

    suspend fun setLocale(locale: AppLocale) {
        prefsStorage.setLocale(locale)
        val session = sessionStorage.loadSession()
        if (session != null) {
            try {
                val valid = ensureValidSession()
                backend.updateMyLocale(valid.accessToken, valid.userId, locale.languageTag)
            } catch (_: ErgoApiException) {
                // Local locale switch remains immediate even if offline.
            }
        }
    }

    fun getPersistedSession(): AuthSession? = sessionStorage.loadSession()

    suspend fun signIn(email: String, password: String): AuthSession {
        val session = backend.signIn(email, password)
        sessionStorage.saveSession(session)
        return session
    }

    suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        preferredRole: ActiveRole
    ): SignUpResult {
        val locale = prefsStorage.getLocale()
        val result = backend.signUp(email, password, fullName, locale.languageTag)
        if (result is SignUpResult.Authenticated) {
            sessionStorage.saveSession(result.session)
            prefsStorage.setLastRole(preferredRole)
        }
        return result
    }

    suspend fun signOut() {
        val session = sessionStorage.loadSession()
        sessionStorage.clearSession()
        prefsStorage.setLastRole(null)
        if (session != null) {
            backend.signOut(session.accessToken)
        }
    }

    private suspend fun ensureValidSession(): AuthSession = tokenMutex.withLock {
        val current = sessionStorage.loadSession()
            ?: throw ErgoApiException(
                kind = ErgoErrorKind.UNAUTHORIZED,
                serverCode = "UNAUTHORIZED",
                message = "Signed out."
            )
        if (!current.isExpiredOrExpiring()) {
            return current
        }
        return try {
            val refreshed = backend.refreshSession(current.refreshToken)
            sessionStorage.saveSession(refreshed)
            refreshed
        } catch (e: ErgoApiException) {
            if (e.kind == ErgoErrorKind.UNAUTHORIZED || e.kind == ErgoErrorKind.FORBIDDEN) {
                sessionStorage.clearSession()
            }
            throw e
        }
    }

    suspend fun loadWorkspace(
        requestedRole: ActiveRole?,
        cityFilter: String?,
        categoryFilter: String?
    ): WorkspaceSnapshot {
        val session = ensureValidSession()
        val profile = backend.getMyProfile(session.accessToken, session.userId)
            ?: UserProfile(
                id = session.userId,
                fullName = session.email.substringBefore("@"),
                roles = listOf(ActiveRole.CUSTOMER.wireValue),
                preferredLocale = prefsStorage.getLocale().languageTag
            )

        val myProvider = backend.getMyProviderProfile(session.accessToken, session.userId)
        val authorized = buildSet {
            add(ActiveRole.CUSTOMER)
            if (profile.canUseProvider || myProvider != null) {
                add(ActiveRole.PROVIDER)
            }
        }

        val lastRole = requestedRole ?: prefsStorage.getLastRole()
        val resolvedRole = when {
            lastRole == ActiveRole.PROVIDER && ActiveRole.PROVIDER in authorized -> ActiveRole.PROVIDER
            else -> ActiveRole.CUSTOMER
        }
        prefsStorage.setLastRole(resolvedRole)

        val providers = backend.matchProviders(session.accessToken, cityFilter, categoryFilter)
        val myRequests = backend.listMyRequests(session.accessToken, session.userId)
        val bookings = backend.listMyBookings(session.accessToken)

        val eligibleRequests = if (myProvider != null) {
            backend.listEligibleRequests(session.accessToken, null, null)
        } else {
            emptyList()
        }
        val myQuotes = if (myProvider != null) {
            backend.listMyQuotes(session.accessToken, session.userId)
        } else {
            emptyList()
        }

        val extraProviderIds = (bookings.map { it.providerId } + myQuotes.map { it.providerId })
            .distinct()
        val directory = (providers + listOfNotNull(myProvider)).associateBy { it.id }.toMutableMap()
        val missingIds = extraProviderIds.filterNot { it in directory }
        if (missingIds.isNotEmpty()) {
            directory.putAll(backend.getProvidersByIds(session.accessToken, missingIds))
        }

        return WorkspaceSnapshot(
            session = session,
            profile = profile,
            myProviderProfile = myProvider,
            authorizedRoles = authorized,
            activeRole = resolvedRole,
            matchingProviders = providers,
            myRequests = myRequests,
            eligibleRequests = eligibleRequests,
            myQuotes = myQuotes,
            bookings = bookings,
            providerDirectory = directory
        )
    }

    suspend fun switchRole(role: ActiveRole, authorizedRoles: Set<ActiveRole>): ActiveRole {
        if (role !in authorizedRoles) {
            throw ErgoApiException(
                kind = ErgoErrorKind.FORBIDDEN,
                serverCode = "ROLE_NOT_AUTHORIZED",
                message = "Create a provider profile before switching to Provider mode."
            )
        }
        prefsStorage.setLastRole(role)
        return role
    }

    suspend fun saveProviderProfile(input: UpsertProviderProfileInput): ProviderProfile {
        val session = ensureValidSession()
        val saved = backend.upsertProviderProfile(session.accessToken, input)
        prefsStorage.setLastRole(ActiveRole.PROVIDER)
        return saved
    }

    suspend fun createServiceRequest(input: CreateServiceRequestInput): ServiceRequest {
        val session = ensureValidSession()
        return backend.createServiceRequest(session.accessToken, input)
    }

    suspend fun loadRequestDetail(requestId: String): RequestDetailSnapshot {
        val session = ensureValidSession()
        val request = backend.getRequestById(session.accessToken, requestId)
            ?: throw ErgoApiException(
                kind = ErgoErrorKind.NOT_FOUND,
                serverCode = "REQUEST_NOT_FOUND",
                message = "Request not found or not accessible."
            )
        val quotes = backend.listQuotesForRequest(session.accessToken, requestId)
        val providers = backend.getProvidersByIds(
            session.accessToken,
            quotes.map { it.providerId }
        )
        return RequestDetailSnapshot(
            request = request,
            quotes = quotes,
            providersById = providers
        )
    }

    suspend fun loadBookingContext(booking: Booking): Pair<ServiceRequest?, ProviderProfile?> {
        val session = ensureValidSession()
        val req = backend.getRequestById(session.accessToken, booking.requestId)
        val prov = backend.getProvidersByIds(session.accessToken, listOf(booking.providerId))[booking.providerId]
        return req to prov
    }

    suspend fun submitQuote(input: SubmitQuoteInput): Quote {
        val session = ensureValidSession()
        return backend.submitQuote(session.accessToken, input)
    }

    suspend fun acceptQuote(requestId: String, quoteId: String): Booking {
        val session = ensureValidSession()
        return backend.acceptQuote(session.accessToken, requestId, quoteId)
    }

    suspend fun transitionBookingStatus(bookingId: String, nextStatus: String): Booking {
        val session = ensureValidSession()
        return backend.transitionBookingStatus(session.accessToken, bookingId, nextStatus)
    }
}
