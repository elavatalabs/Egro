package com.example.data.remote

import com.example.core.config.SupabaseConfig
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
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

interface ErgoBackendClient {
    suspend fun signIn(email: String, password: String): AuthSession
    suspend fun signUp(email: String, password: String, fullName: String, localeTag: String): SignUpResult
    suspend fun refreshSession(refreshToken: String): AuthSession
    suspend fun signOut(accessToken: String)

    suspend fun getMyProfile(accessToken: String, userId: String): UserProfile?
    suspend fun updateMyLocale(accessToken: String, userId: String, localeTag: String)
    suspend fun getMyProviderProfile(accessToken: String, userId: String): ProviderProfile?
    suspend fun getProvidersByIds(accessToken: String, ids: List<String>): Map<String, ProviderProfile>

    suspend fun upsertProviderProfile(accessToken: String, input: UpsertProviderProfileInput): ProviderProfile
    suspend fun matchProviders(accessToken: String, cityCode: String?, categoryCode: String?): List<ProviderProfile>
    suspend fun createServiceRequest(accessToken: String, input: CreateServiceRequestInput): ServiceRequest
    suspend fun listMyRequests(accessToken: String, userId: String): List<ServiceRequest>
    suspend fun listQuotesForRequest(accessToken: String, requestId: String): List<Quote>
    suspend fun listMyQuotes(accessToken: String, providerId: String): List<Quote>
    suspend fun listEligibleRequests(accessToken: String, cityCode: String?, categoryCode: String?): List<EligibleRequest>
    suspend fun submitQuote(accessToken: String, input: SubmitQuoteInput): Quote
    suspend fun acceptQuote(accessToken: String, requestId: String, quoteId: String): Booking
    suspend fun listMyBookings(accessToken: String): List<Booking>
    suspend fun getRequestById(accessToken: String, requestId: String): ServiceRequest?
    suspend fun transitionBookingStatus(accessToken: String, bookingId: String, nextStatus: String): Booking
}

/**
 * Real Supabase HTTP client backed by OkHttp + Moshi.
 * - Uses only the client-safe publishable anon key + caller's verified JWT bearer token.
 * - Never sends client-supplied user_id/customer_id/provider_id/roles in Edge Function payloads.
 * - Never logs access tokens, refresh tokens, or passwords.
 */
class SupabaseErgoClient(
    private val config: SupabaseConfig,
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val moshi: Moshi = defaultMoshi()
) : ErgoBackendClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val userProfileAdapter = moshi.adapter(UserProfile::class.java)
    private val providerAdapter = moshi.adapter(ProviderProfile::class.java)
    private val providerListAdapter = moshi.adapter<List<ProviderProfile>>(
        Types.newParameterizedType(List::class.java, ProviderProfile::class.java)
    )
    private val requestAdapter = moshi.adapter(ServiceRequest::class.java)
    private val requestListAdapter = moshi.adapter<List<ServiceRequest>>(
        Types.newParameterizedType(List::class.java, ServiceRequest::class.java)
    )
    private val eligibleListAdapter = moshi.adapter<List<EligibleRequest>>(
        Types.newParameterizedType(List::class.java, EligibleRequest::class.java)
    )
    private val quoteAdapter = moshi.adapter(Quote::class.java)
    private val quoteListAdapter = moshi.adapter<List<Quote>>(
        Types.newParameterizedType(List::class.java, Quote::class.java)
    )
    private val bookingAdapter = moshi.adapter(Booking::class.java)
    private val bookingListAdapter = moshi.adapter<List<Booking>>(
        Types.newParameterizedType(List::class.java, Booking::class.java)
    )

    override suspend fun signIn(email: String, password: String): AuthSession {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .toString()
        val raw = executePost(
            url = "${config.url}/auth/v1/token?grant_type=password",
            accessToken = null,
            jsonBody = body
        )
        return parseAuthSession(raw)
    }

    override suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        localeTag: String
    ): SignUpResult {
        val metadata = JSONObject()
            .put("full_name", fullName.trim())
            .put("preferred_locale", localeTag)
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("data", metadata)
            .toString()
        val raw = executePost(
            url = "${config.url}/auth/v1/signup",
            accessToken = null,
            jsonBody = body
        )
        val json = JSONObject(raw)
        val accessToken = json.optString("access_token", "")
        return if (accessToken.isNotBlank()) {
            SignUpResult.Authenticated(parseAuthSession(raw))
        } else {
            SignUpResult.NeedsEmailConfirmation
        }
    }

    override suspend fun refreshSession(refreshToken: String): AuthSession {
        val body = JSONObject()
            .put("refresh_token", refreshToken)
            .toString()
        val raw = executePost(
            url = "${config.url}/auth/v1/token?grant_type=refresh_token",
            accessToken = null,
            jsonBody = body
        )
        return parseAuthSession(raw)
    }

    override suspend fun signOut(accessToken: String) {
        try {
            executePost(
                url = "${config.url}/auth/v1/logout",
                accessToken = accessToken,
                jsonBody = "{}"
            )
        } catch (_: ErgoApiException) {
            // Local session is always cleared even if backend logout fails.
        }
    }

    override suspend fun getMyProfile(accessToken: String, userId: String): UserProfile? {
        requireAuthToken(accessToken)
        val encoded = encode(userId)
        val raw = executeGet(
            url = "${config.url}/rest/v1/profiles?id=eq.$encoded&select=id,full_name,roles,preferred_locale",
            accessToken = accessToken
        )
        val listAdapter = moshi.adapter<List<UserProfile>>(
            Types.newParameterizedType(List::class.java, UserProfile::class.java)
        )
        return listAdapter.fromJson(raw)?.firstOrNull()
    }

    override suspend fun updateMyLocale(accessToken: String, userId: String, localeTag: String) {
        requireAuthToken(accessToken)
        val encoded = encode(userId)
        val body = JSONObject().put("preferred_locale", localeTag).toString()
        executePatch(
            url = "${config.url}/rest/v1/profiles?id=eq.$encoded",
            accessToken = accessToken,
            jsonBody = body
        )
    }

    override suspend fun getMyProviderProfile(accessToken: String, userId: String): ProviderProfile? {
        requireAuthToken(accessToken)
        val encoded = encode(userId)
        val raw = executeGet(
            url = "${config.url}/rest/v1/provider_profiles?id=eq.$encoded&select=id,business_name,bio,city_code,neighborhoods,categories,callout_fee_eur_cents,is_available,updated_at",
            accessToken = accessToken
        )
        return providerListAdapter.fromJson(raw)?.firstOrNull()
    }

    override suspend fun getProvidersByIds(
        accessToken: String,
        ids: List<String>
    ): Map<String, ProviderProfile> {
        requireAuthToken(accessToken)
        if (ids.isEmpty()) return emptyMap()
        val filter = ids.distinct().joinToString(",") { encode(it) }
        val raw = executeGet(
            url = "${config.url}/rest/v1/provider_profiles?id=in.($filter)&select=id,business_name,bio,city_code,neighborhoods,categories,callout_fee_eur_cents,is_available,updated_at",
            accessToken = accessToken
        )
        return providerListAdapter.fromJson(raw).orEmpty().associateBy { it.id }
    }

    override suspend fun upsertProviderProfile(
        accessToken: String,
        input: UpsertProviderProfileInput
    ): ProviderProfile {
        requireAuthToken(accessToken)
        val payload = JSONObject()
            .put("business_name", input.businessName.trim())
            .put("bio", input.bio.trim())
            .put("city_code", input.cityCode)
            .put("neighborhoods", JSONArray(input.neighborhoods))
            .put("categories", JSONArray(input.categories))
            .put("callout_fee_eur_cents", input.calloutFeeEurCents)
            .put("is_available", input.isAvailable)
            .toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/upsert-provider-profile",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).getJSONObject("provider_profile").toString()
        return providerAdapter.fromJson(inner)
            ?: throw ErgoApiException(ErgoErrorKind.SERVER_ERROR, message = "Malformed provider profile response.")
    }

    override suspend fun matchProviders(
        accessToken: String,
        cityCode: String?,
        categoryCode: String?
    ): List<ProviderProfile> {
        requireAuthToken(accessToken)
        val payload = JSONObject().apply {
            if (!cityCode.isNullOrBlank()) put("city_code", cityCode)
            if (!categoryCode.isNullOrBlank()) put("category_code", categoryCode)
        }.toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/match-providers",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).optJSONArray("providers")?.toString() ?: "[]"
        return providerListAdapter.fromJson(inner).orEmpty()
    }

    override suspend fun createServiceRequest(
        accessToken: String,
        input: CreateServiceRequestInput
    ): ServiceRequest {
        requireAuthToken(accessToken)
        val payload = JSONObject()
            .put("category_code", input.categoryCode)
            .put("city_code", input.cityCode)
            .put("neighborhood", input.neighborhood)
            .put("title", input.title.trim())
            .put("scope_summary", input.scopeSummary.trim())
            .put("private_address_note", input.privateAddressNote.trim())
            .put("preferred_date", input.preferredDateIso)
            .put("budget_min_cents", input.budgetMinCents)
            .put("budget_max_cents", input.budgetMaxCents)
            .toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/create-service-request",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).getJSONObject("request").toString()
        return requestAdapter.fromJson(inner)
            ?: throw ErgoApiException(ErgoErrorKind.SERVER_ERROR, message = "Malformed request response.")
    }

    override suspend fun listMyRequests(accessToken: String, userId: String): List<ServiceRequest> {
        requireAuthToken(accessToken)
        val encoded = encode(userId)
        val raw = executeGet(
            url = "${config.url}/rest/v1/service_requests?customer_id=eq.$encoded&order=created_at.desc",
            accessToken = accessToken
        )
        return requestListAdapter.fromJson(raw).orEmpty()
    }

    override suspend fun listQuotesForRequest(accessToken: String, requestId: String): List<Quote> {
        requireAuthToken(accessToken)
        val encoded = encode(requestId)
        val raw = executeGet(
            url = "${config.url}/rest/v1/quotes?request_id=eq.$encoded&order=created_at.desc",
            accessToken = accessToken
        )
        return quoteListAdapter.fromJson(raw).orEmpty()
    }

    override suspend fun listMyQuotes(accessToken: String, providerId: String): List<Quote> {
        requireAuthToken(accessToken)
        val encoded = encode(providerId)
        val raw = executeGet(
            url = "${config.url}/rest/v1/quotes?provider_id=eq.$encoded&order=created_at.desc",
            accessToken = accessToken
        )
        return quoteListAdapter.fromJson(raw).orEmpty()
    }

    override suspend fun listEligibleRequests(
        accessToken: String,
        cityCode: String?,
        categoryCode: String?
    ): List<EligibleRequest> {
        requireAuthToken(accessToken)
        val payload = JSONObject().apply {
            if (!cityCode.isNullOrBlank()) put("city_code", cityCode)
            if (!categoryCode.isNullOrBlank()) put("category_code", categoryCode)
        }.toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/list-eligible-requests",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).optJSONArray("eligible_requests")?.toString() ?: "[]"
        return eligibleListAdapter.fromJson(inner).orEmpty()
    }

    override suspend fun submitQuote(accessToken: String, input: SubmitQuoteInput): Quote {
        requireAuthToken(accessToken)
        val payload = JSONObject().apply {
            put("request_id", input.requestId)
            put("amount_cents", input.amountCents)
            if (input.estimatedHours != null) put("estimated_hours", input.estimatedHours)
            put("message", input.message.trim())
        }.toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/submit-quote",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).getJSONObject("quote").toString()
        return quoteAdapter.fromJson(inner)
            ?: throw ErgoApiException(ErgoErrorKind.SERVER_ERROR, message = "Malformed quote response.")
    }

    override suspend fun acceptQuote(
        accessToken: String,
        requestId: String,
        quoteId: String
    ): Booking {
        requireAuthToken(accessToken)
        val payload = JSONObject()
            .put("request_id", requestId)
            .put("quote_id", quoteId)
            .toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/accept-quote",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).getJSONObject("booking").toString()
        return bookingAdapter.fromJson(inner)
            ?: throw ErgoApiException(ErgoErrorKind.SERVER_ERROR, message = "Malformed booking response.")
    }

    override suspend fun listMyBookings(accessToken: String): List<Booking> {
        requireAuthToken(accessToken)
        val raw = executeGet(
            url = "${config.url}/rest/v1/bookings?order=created_at.desc",
            accessToken = accessToken
        )
        return bookingListAdapter.fromJson(raw).orEmpty()
    }

    override suspend fun getRequestById(accessToken: String, requestId: String): ServiceRequest? {
        requireAuthToken(accessToken)
        val encoded = encode(requestId)
        val raw = executeGet(
            url = "${config.url}/rest/v1/service_requests?id=eq.$encoded",
            accessToken = accessToken
        )
        return requestListAdapter.fromJson(raw)?.firstOrNull()
    }

    override suspend fun transitionBookingStatus(
        accessToken: String,
        bookingId: String,
        nextStatus: String
    ): Booking {
        requireAuthToken(accessToken)
        val payload = JSONObject()
            .put("booking_id", bookingId)
            .put("next_status", nextStatus)
            .toString()
        val raw = executePost(
            url = "${config.url}/functions/v1/transition-booking-status",
            accessToken = accessToken,
            jsonBody = payload
        )
        val inner = JSONObject(raw).getJSONObject("booking").toString()
        return bookingAdapter.fromJson(inner)
            ?: throw ErgoApiException(ErgoErrorKind.SERVER_ERROR, message = "Malformed booking response.")
    }

    private fun requireAuthToken(accessToken: String) {
        if (accessToken.isBlank()) {
            throw ErgoApiException(
                kind = ErgoErrorKind.UNAUTHORIZED,
                serverCode = "UNAUTHORIZED",
                message = "Authentication required."
            )
        }
    }

    private fun parseAuthSession(raw: String): AuthSession {
        val json = JSONObject(raw)
        val accessToken = json.getString("access_token")
        val refreshToken = json.getString("refresh_token")
        val expiresIn = json.optLong("expires_in", 3600L)
        val expiresAt = json.optLong("expires_at", (System.currentTimeMillis() / 1000L) + expiresIn)
        val userObj = json.getJSONObject("user")
        return AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSeconds = expiresAt,
            userId = userObj.getString("id"),
            email = userObj.optString("email", "")
        )
    }

    private suspend fun executeGet(url: String, accessToken: String): String =
        executeRequest(
            Request.Builder()
                .url(url)
                .get()
                .header("apikey", config.anonKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .build()
        )

    private suspend fun executePost(url: String, accessToken: String?, jsonBody: String): String =
        executeRequest(
            Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody(jsonMediaType))
                .header("apikey", config.anonKey)
                .apply {
                    if (!accessToken.isNullOrBlank()) {
                        header("Authorization", "Bearer $accessToken")
                    }
                }
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .build()
        )

    private suspend fun executePatch(url: String, accessToken: String, jsonBody: String): String =
        executeRequest(
            Request.Builder()
                .url(url)
                .patch(jsonBody.toRequestBody(jsonMediaType))
                .header("apikey", config.anonKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .build()
        )

    private suspend fun executeRequest(request: Request): String = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, body)
                }
                body
            }
        } catch (e: ErgoApiException) {
            throw e
        } catch (e: IOException) {
            throw ErgoApiException(
                kind = ErgoErrorKind.NETWORK_OUTAGE,
                serverCode = "NETWORK_OUTAGE",
                message = e.message ?: "Network unreachable."
            )
        }
    }

    private fun mapHttpError(statusCode: Int, rawBody: String): ErgoApiException {
        val (serverCode, serverMessage) = extractErrorFields(rawBody)
        val kind = when (statusCode) {
            401 -> ErgoErrorKind.UNAUTHORIZED
            403 -> ErgoErrorKind.FORBIDDEN
            404 -> ErgoErrorKind.NOT_FOUND
            409 -> ErgoErrorKind.CONFLICT
            400, 422 -> ErgoErrorKind.VALIDATION
            502, 503, 504 -> ErgoErrorKind.NETWORK_OUTAGE
            else -> ErgoErrorKind.SERVER_ERROR
        }
        return ErgoApiException(
            kind = kind,
            serverCode = serverCode,
            message = serverMessage.ifBlank { "HTTP $statusCode" }
        )
    }

    private fun extractErrorFields(rawBody: String): Pair<String, String> {
        return try {
            val json = JSONObject(rawBody)
            val code = json.optString("error", json.optString("error_code", ""))
            val msg = json.optString(
                "message",
                json.optString("error_description", json.optString("msg", ""))
            )
            code to msg
        } catch (_: Exception) {
            "" to ""
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        fun defaultMoshi(): Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
