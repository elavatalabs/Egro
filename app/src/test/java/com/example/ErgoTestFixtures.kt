package com.example

import com.example.core.format.AppLocale
import com.example.core.storage.PreferencesStorage
import com.example.core.storage.SessionStorage
import com.example.data.model.ActiveRole
import com.example.data.model.AuthSession
import com.example.data.model.Booking
import com.example.data.model.BookingStatusEvent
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * TEST-ONLY FIXTURE (src/test only — NEVER compiled into app/main).
 * Simulates Ergó's Supabase RLS, participants-only isolation, and atomic quote acceptance
 * contracts for deterministic local JVM & Robolectric verification.
 */
class FakeSessionStorage : SessionStorage {
    var stored: AuthSession? = null
    override fun loadSession(): AuthSession? = stored
    override fun saveSession(session: AuthSession) { stored = session }
    override fun clearSession() { stored = null }
}

class FakePreferencesStorage(initialLocale: AppLocale = AppLocale.ENGLISH) : PreferencesStorage {
    private val _locale = MutableStateFlow(initialLocale)
    private val _lastRole = MutableStateFlow<ActiveRole?>(null)
    override val localeFlow: Flow<AppLocale> = _locale
    override val lastRoleFlow: Flow<ActiveRole?> = _lastRole
    override suspend fun setLocale(locale: AppLocale) { _locale.value = locale }
    override suspend fun setLastRole(role: ActiveRole?) { _lastRole.value = role }
    override suspend fun getLocale(): AppLocale = _locale.value
    override suspend fun getLastRole(): ActiveRole? = _lastRole.value
}

class ContractStagingBackend : ErgoBackendClient {
    private val txMutex = Mutex()
    var simulateOutage: Boolean = false
    var acceptDelayMillis: Long = 0L

    private val tokenToUserId = mutableMapOf<String, String>()
    private val profiles = mutableMapOf<String, UserProfile>()
    private val providers = mutableMapOf<String, ProviderProfile>()
    private val requests = mutableMapOf<String, ServiceRequest>()
    private val quotes = mutableMapOf<String, Quote>()
    private val bookings = mutableMapOf<String, Booking>()

    fun seedTestAccount(userId: String, email: String, name: String, token: String): AuthSession {
        tokenToUserId[token] = userId
        profiles[userId] = UserProfile(
            id = userId,
            fullName = name,
            roles = listOf("customer"),
            preferredLocale = "en"
        )
        return AuthSession(
            accessToken = token,
            refreshToken = "refresh-$token",
            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600,
            userId = userId,
            email = email
        )
    }

    private fun checkOutage() {
        if (simulateOutage) {
            throw ErgoApiException(
                kind = ErgoErrorKind.NETWORK_OUTAGE,
                serverCode = "NETWORK_OUTAGE",
                message = "Simulated staging backend outage (503)."
            )
        }
    }

    private fun requireUid(accessToken: String): String {
        checkOutage()
        return tokenToUserId[accessToken]
            ?: throw ErgoApiException(
                kind = ErgoErrorKind.UNAUTHORIZED,
                serverCode = "UNAUTHORIZED",
                message = "Authentication required."
            )
    }

    override suspend fun signIn(email: String, password: String): AuthSession {
        checkOutage()
        throw ErgoApiException(ErgoErrorKind.UNAUTHORIZED, "INVALID_CREDENTIALS", "Use seedTestAccount in fixture.")
    }

    override suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        localeTag: String
    ): SignUpResult {
        checkOutage()
        val id = UUID.randomUUID().toString()
        val token = "tok-$id"
        return SignUpResult.Authenticated(seedTestAccount(id, email, fullName, token))
    }

    override suspend fun refreshSession(refreshToken: String): AuthSession {
        checkOutage()
        val token = refreshToken.removePrefix("refresh-")
        val uid = tokenToUserId[token]
            ?: throw ErgoApiException(ErgoErrorKind.UNAUTHORIZED, "UNAUTHORIZED", "Invalid refresh token")
        return AuthSession(
            accessToken = token,
            refreshToken = refreshToken,
            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600,
            userId = uid,
            email = "$uid@example.invalid"
        )
    }

    override suspend fun signOut(accessToken: String) {
        tokenToUserId.remove(accessToken)
    }

    override suspend fun getMyProfile(accessToken: String, userId: String): UserProfile? {
        val uid = requireUid(accessToken)
        if (uid != userId) throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "FORBIDDEN", "Cross-account read denied.")
        return profiles[uid]
    }

    override suspend fun updateMyLocale(accessToken: String, userId: String, localeTag: String) {
        val uid = requireUid(accessToken)
        profiles[uid] = profiles[uid]!!.copy(preferredLocale = localeTag)
    }

    override suspend fun getMyProviderProfile(accessToken: String, userId: String): ProviderProfile? {
        val uid = requireUid(accessToken)
        return providers[uid]
    }

    override suspend fun getProvidersByIds(
        accessToken: String,
        ids: List<String>
    ): Map<String, ProviderProfile> {
        requireUid(accessToken)
        return ids.mapNotNull { id -> providers[id]?.let { id to it } }.toMap()
    }

    override suspend fun upsertProviderProfile(
        accessToken: String,
        input: UpsertProviderProfileInput
    ): ProviderProfile {
        val uid = requireUid(accessToken)
        val saved = ProviderProfile(
            id = uid,
            businessName = input.businessName,
            bio = input.bio,
            cityCode = input.cityCode,
            neighborhoods = input.neighborhoods,
            categories = input.categories,
            calloutFeeEurCents = input.calloutFeeEurCents,
            isAvailable = input.isAvailable
        )
        providers[uid] = saved
        val current = profiles[uid]!!
        if ("provider" !in current.roles) {
            profiles[uid] = current.copy(roles = current.roles + "provider")
        }
        return saved
    }

    override suspend fun matchProviders(
        accessToken: String,
        cityCode: String?,
        categoryCode: String?
    ): List<ProviderProfile> {
        requireUid(accessToken)
        return providers.values.filter { pro ->
            pro.isAvailable &&
                (cityCode == null || pro.cityCode == cityCode) &&
                (categoryCode == null || categoryCode in pro.categories)
        }
    }

    override suspend fun createServiceRequest(
        accessToken: String,
        input: CreateServiceRequestInput
    ): ServiceRequest {
        val uid = requireUid(accessToken)
        val id = UUID.randomUUID().toString()
        val req = ServiceRequest(
            id = id,
            customerId = uid,
            categoryCode = input.categoryCode,
            cityCode = input.cityCode,
            neighborhood = input.neighborhood,
            title = input.title,
            scopeSummary = input.scopeSummary,
            privateAddressNote = input.privateAddressNote,
            preferredDate = input.preferredDateIso,
            budgetMinCents = input.budgetMinCents,
            budgetMaxCents = input.budgetMaxCents,
            status = "open"
        )
        requests[id] = req
        return req
    }

    override suspend fun listMyRequests(accessToken: String, userId: String): List<ServiceRequest> {
        val uid = requireUid(accessToken)
        return requests.values.filter { it.customerId == uid }
    }

    override suspend fun listQuotesForRequest(accessToken: String, requestId: String): List<Quote> {
        val uid = requireUid(accessToken)
        val req = requests[requestId] ?: return emptyList()
        return quotes.values.filter { q ->
            q.requestId == requestId && (req.customerId == uid || q.providerId == uid)
        }
    }

    override suspend fun listMyQuotes(accessToken: String, providerId: String): List<Quote> {
        val uid = requireUid(accessToken)
        return quotes.values.filter { it.providerId == uid }
    }

    override suspend fun listEligibleRequests(
        accessToken: String,
        cityCode: String?,
        categoryCode: String?
    ): List<EligibleRequest> {
        val uid = requireUid(accessToken)
        val pro = providers[uid]
            ?: throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "PROVIDER_PROFILE_REQUIRED", "Create provider profile.")
        return requests.values
            .filter { r ->
                r.status == "open" &&
                    r.customerId != uid &&
                    r.cityCode == pro.cityCode &&
                    r.categoryCode in pro.categories
            }
            .map { r ->
                EligibleRequest(
                    requestId = r.id,
                    categoryCode = r.categoryCode,
                    cityCode = r.cityCode,
                    neighborhood = r.neighborhood,
                    title = r.title,
                    scopeSummary = r.scopeSummary,
                    preferredDate = r.preferredDate,
                    budgetMinCents = r.budgetMinCents,
                    budgetMaxCents = r.budgetMaxCents,
                    alreadyQuoted = quotes.values.any { it.requestId == r.id && it.providerId == uid }
                )
            }
    }

    override suspend fun submitQuote(accessToken: String, input: SubmitQuoteInput): Quote {
        val uid = requireUid(accessToken)
        val pro = providers[uid]
            ?: throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "PROVIDER_PROFILE_REQUIRED", "No provider profile.")
        val req = requests[input.requestId]
            ?: throw ErgoApiException(ErgoErrorKind.NOT_FOUND, "REQUEST_NOT_FOUND", "Not found.")
        if (req.customerId == uid) {
            throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "CANNOT_QUOTE_OWN_REQUEST", "Cannot quote own request.")
        }
        if (req.cityCode != pro.cityCode || req.categoryCode !in pro.categories) {
            throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "NOT_ELIGIBLE_FOR_REQUEST", "Not eligible.")
        }
        val quote = Quote(
            id = UUID.randomUUID().toString(),
            requestId = req.id,
            providerId = uid,
            amountCents = input.amountCents,
            estimatedHours = input.estimatedHours,
            message = input.message,
            status = "pending"
        )
        quotes[quote.id] = quote
        return quote
    }

    override suspend fun acceptQuote(
        accessToken: String,
        requestId: String,
        quoteId: String
    ): Booking {
        val uid = requireUid(accessToken)
        if (acceptDelayMillis > 0) delay(acceptDelayMillis)
        return txMutex.withLock {
            val req = requests[requestId]
                ?: throw ErgoApiException(ErgoErrorKind.NOT_FOUND, "REQUEST_NOT_FOUND", "Not found.")
            if (req.customerId != uid) {
                throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "FORBIDDEN", "Only owner may accept quote.")
            }
            if (req.status != "open" || req.acceptedQuoteId != null) {
                throw ErgoApiException(ErgoErrorKind.CONFLICT, "QUOTE_ALREADY_ACCEPTED", "Already booked.")
            }
            val selected = quotes[quoteId]
                ?: throw ErgoApiException(ErgoErrorKind.NOT_FOUND, "QUOTE_NOT_FOUND", "Not found.")
            if (selected.requestId != requestId || selected.status != "pending") {
                throw ErgoApiException(ErgoErrorKind.CONFLICT, "QUOTE_NOT_PENDING", "Quote not pending.")
            }

            quotes.values.filter { it.requestId == requestId }.forEach { q ->
                quotes[q.id] = q.copy(status = if (q.id == quoteId) "accepted" else "rejected")
            }
            requests[requestId] = req.copy(status = "booked", acceptedQuoteId = quoteId)

            val booking = Booking(
                id = UUID.randomUUID().toString(),
                referenceCode = "ERG-${UUID.randomUUID().toString().take(8).uppercase()}",
                requestId = requestId,
                quoteId = quoteId,
                customerId = req.customerId,
                providerId = selected.providerId,
                agreedAmountCents = selected.amountCents,
                status = "confirmed",
                statusHistory = listOf(BookingStatusEvent("confirmed", "customer", "2026-12-27T14:00:00Z"))
            )
            bookings[booking.id] = booking
            booking
        }
    }

    override suspend fun listMyBookings(accessToken: String): List<Booking> {
        val uid = requireUid(accessToken)
        return bookings.values.filter { it.customerId == uid || it.providerId == uid }
    }

    override suspend fun getRequestById(accessToken: String, requestId: String): ServiceRequest? {
        val uid = requireUid(accessToken)
        val req = requests[requestId] ?: return null
        val isAssignedProvider = bookings.values.any { it.requestId == requestId && it.providerId == uid }
        return if (req.customerId == uid || isAssignedProvider) req else null
    }

    override suspend fun transitionBookingStatus(
        accessToken: String,
        bookingId: String,
        nextStatus: String
    ): Booking {
        val uid = requireUid(accessToken)
        val booking = bookings[bookingId]
            ?: throw ErgoApiException(ErgoErrorKind.NOT_FOUND, "BOOKING_NOT_FOUND", "Not found.")
        val actorRole = when (uid) {
            booking.providerId -> "provider"
            booking.customerId -> "customer"
            else -> throw ErgoApiException(ErgoErrorKind.FORBIDDEN, "FORBIDDEN", "Not a participant.")
        }
        val allowed = when {
            booking.status == "confirmed" && nextStatus == "scheduled" && actorRole == "provider" -> true
            booking.status == "scheduled" && nextStatus == "in_progress" && actorRole == "provider" -> true
            booking.status == "in_progress" && nextStatus == "completed" -> true
            booking.status in setOf("confirmed", "scheduled", "in_progress") && nextStatus == "cancelled" -> true
            else -> false
        }
        if (!allowed) {
            throw ErgoApiException(ErgoErrorKind.VALIDATION, "INVALID_STATUS_TRANSITION", "Invalid transition.")
        }
        val updated = booking.copy(
            status = nextStatus,
            statusHistory = booking.statusHistory + BookingStatusEvent(nextStatus, actorRole, "2026-12-27T15:00:00Z")
        )
        bookings[bookingId] = updated
        return updated
    }
}
