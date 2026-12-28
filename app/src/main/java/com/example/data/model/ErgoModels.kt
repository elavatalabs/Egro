package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class ActiveRole(val wireValue: String) {
    CUSTOMER("customer"),
    PROVIDER("provider")
}

enum class ServiceCity(
    val code: String,
    val nameEn: String,
    val nameEl: String,
    val neighborhoods: List<Pair<String, String>> // (wire/EN name, EL display label)
) {
    ATHENS(
        code = "athens",
        nameEn = "Athens",
        nameEl = "Αθήνα",
        neighborhoods = listOf(
            "Kolonaki" to "Κολωνάκι",
            "Pangrati" to "Παγκράτι",
            "Marousi" to "Μαρούσι",
            "Kifisia" to "Κηφισιά",
            "Glyfada" to "Γλυφάδα",
            "Piraeus" to "Πειραιάς",
            "Peristeri" to "Περιστέρι",
            "Nea Smyrni" to "Νέα Σμύρνη"
        )
    ),
    THESSALONIKI(
        code = "thessaloniki",
        nameEn = "Thessaloniki",
        nameEl = "Θεσσαλονίκη",
        neighborhoods = listOf(
            "Center" to "Κέντρο",
            "Kalamaria" to "Καλαμαριά",
            "Toumba" to "Τούμπα",
            "Panorama" to "Πανόραμα",
            "Evosmos" to "Εύοσμος",
            "Stavroupoli" to "Σταυρούπολη"
        )
    );

    fun neighborhoodLabel(wireName: String, isGreek: Boolean): String {
        val pair = neighborhoods.firstOrNull { it.first.equals(wireName, ignoreCase = true) }
        return if (pair == null) wireName else if (isGreek) pair.second else pair.first
    }

    companion object {
        fun fromCode(code: String): ServiceCity =
            entries.firstOrNull { it.code == code } ?: ATHENS

        fun neighborhoodLabelFor(cityCode: String, wireName: String, isGreek: Boolean): String =
            fromCode(cityCode).neighborhoodLabel(wireName, isGreek)
    }
}

enum class ServiceCategory(val code: String) {
    CLEANING("cleaning"),
    PLUMBING("plumbing"),
    ELECTRICAL("electrical"),
    MOVING("moving"),
    PAINTING("painting"),
    REPAIRS("repairs");

    companion object {
        fun fromCode(code: String): ServiceCategory =
            entries.firstOrNull { it.code == code } ?: REPAIRS
    }
}

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
    val userId: String,
    val email: String
) {
    fun isExpiredOrExpiring(nowEpochSeconds: Long = System.currentTimeMillis() / 1000): Boolean =
        expiresAtEpochSeconds <= nowEpochSeconds + 60
}

@JsonClass(generateAdapter = true)
data class UserProfile(
    @Json(name = "id") val id: String,
    @Json(name = "full_name") val fullName: String,
    @Json(name = "roles") val roles: List<String>,
    @Json(name = "preferred_locale") val preferredLocale: String
) {
    val canUseCustomer: Boolean get() = roles.contains(ActiveRole.CUSTOMER.wireValue)
    val canUseProvider: Boolean get() = roles.contains(ActiveRole.PROVIDER.wireValue)
}

@JsonClass(generateAdapter = true)
data class ProviderProfile(
    @Json(name = "id") val id: String,
    @Json(name = "business_name") val businessName: String,
    @Json(name = "bio") val bio: String = "",
    @Json(name = "city_code") val cityCode: String,
    @Json(name = "neighborhoods") val neighborhoods: List<String>,
    @Json(name = "categories") val categories: List<String>,
    @Json(name = "callout_fee_eur_cents") val calloutFeeEurCents: Int,
    @Json(name = "is_available") val isAvailable: Boolean = true,
    @Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ServiceRequest(
    @Json(name = "id") val id: String,
    @Json(name = "customer_id") val customerId: String,
    @Json(name = "category_code") val categoryCode: String,
    @Json(name = "city_code") val cityCode: String,
    @Json(name = "neighborhood") val neighborhood: String,
    @Json(name = "title") val title: String,
    @Json(name = "scope_summary") val scopeSummary: String,
    @Json(name = "private_address_note") val privateAddressNote: String = "",
    @Json(name = "preferred_date") val preferredDate: String,
    @Json(name = "budget_min_cents") val budgetMinCents: Int,
    @Json(name = "budget_max_cents") val budgetMaxCents: Int,
    @Json(name = "status") val status: String,
    @Json(name = "accepted_quote_id") val acceptedQuoteId: String? = null,
    @Json(name = "created_at") val createdAt: String = ""
)

/**
 * Privacy-safe coarse listing returned to eligible providers.
 * Intentionally omits customer_id and private_address_note.
 */
@JsonClass(generateAdapter = true)
data class EligibleRequest(
    @Json(name = "request_id") val requestId: String,
    @Json(name = "category_code") val categoryCode: String,
    @Json(name = "city_code") val cityCode: String,
    @Json(name = "neighborhood") val neighborhood: String,
    @Json(name = "title") val title: String,
    @Json(name = "scope_summary") val scopeSummary: String,
    @Json(name = "preferred_date") val preferredDate: String,
    @Json(name = "budget_min_cents") val budgetMinCents: Int,
    @Json(name = "budget_max_cents") val budgetMaxCents: Int,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "already_quoted") val alreadyQuoted: Boolean = false
)

@JsonClass(generateAdapter = true)
data class Quote(
    @Json(name = "id") val id: String,
    @Json(name = "request_id") val requestId: String,
    @Json(name = "provider_id") val providerId: String,
    @Json(name = "amount_cents") val amountCents: Int,
    @Json(name = "estimated_hours") val estimatedHours: Double? = null,
    @Json(name = "message") val message: String,
    @Json(name = "status") val status: String,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class BookingStatusEvent(
    @Json(name = "status") val status: String,
    @Json(name = "actor_role") val actorRole: String,
    @Json(name = "at") val at: String
)

@JsonClass(generateAdapter = true)
data class Booking(
    @Json(name = "id") val id: String,
    @Json(name = "reference_code") val referenceCode: String,
    @Json(name = "request_id") val requestId: String,
    @Json(name = "quote_id") val quoteId: String,
    @Json(name = "customer_id") val customerId: String,
    @Json(name = "provider_id") val providerId: String,
    @Json(name = "agreed_amount_cents") val agreedAmountCents: Int,
    @Json(name = "status") val status: String,
    @Json(name = "status_history") val statusHistory: List<BookingStatusEvent> = emptyList(),
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "updated_at") val updatedAt: String = ""
)

data class UpsertProviderProfileInput(
    val businessName: String,
    val bio: String,
    val cityCode: String,
    val neighborhoods: List<String>,
    val categories: List<String>,
    val calloutFeeEurCents: Int,
    val isAvailable: Boolean
)

data class CreateServiceRequestInput(
    val categoryCode: String,
    val cityCode: String,
    val neighborhood: String,
    val title: String,
    val scopeSummary: String,
    val privateAddressNote: String,
    val preferredDateIso: String,
    val budgetMinCents: Int,
    val budgetMaxCents: Int
)

data class SubmitQuoteInput(
    val requestId: String,
    val amountCents: Int,
    val estimatedHours: Double?,
    val message: String
)

sealed interface SignUpResult {
    data class Authenticated(val session: AuthSession) : SignUpResult
    data object NeedsEmailConfirmation : SignUpResult
}

enum class ErgoErrorKind {
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    VALIDATION,
    NETWORK_OUTAGE,
    SERVER_ERROR
}

class ErgoApiException(
    val kind: ErgoErrorKind,
    val serverCode: String = "",
    override val message: String
) : Exception(message)
