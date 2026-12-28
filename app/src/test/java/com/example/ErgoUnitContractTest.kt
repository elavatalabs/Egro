package com.example

import com.example.core.config.AppConfig
import com.example.core.config.ConfigIssue
import com.example.core.config.ConfigState
import com.example.core.format.AppLocale
import com.example.core.format.ErgoFormatters
import com.example.data.model.ActiveRole
import com.example.data.model.CreateServiceRequestInput
import com.example.data.model.ErgoApiException
import com.example.data.model.ErgoErrorKind
import com.example.data.model.SubmitQuoteInput
import com.example.data.model.UpsertProviderProfileInput
import com.example.data.repository.ErgoRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Local JVM contract tests using labeled test-only fixtures (NOT a live Supabase database).
 * Covers: signed-out access, cross-account isolation, competing acceptance attempts,
 * persisted relaunch, authorized role switching, backend outage, and Greek/EUR formatters.
 */
class ErgoUnitContractTest {

    @Test
    fun `placeholder or empty config resolves to SetupRequired`() {
        val placeholder = AppConfig.resolve(
            rawUrl = "https://YOUR_PROJECT_REF.supabase.co",
            rawAnonKey = "YOUR_SUPABASE_PUBLISHABLE_ANON_KEY"
        )
        assertTrue(placeholder is ConfigState.SetupRequired)
        placeholder as ConfigState.SetupRequired
        assertEquals(ConfigIssue.PLACEHOLDER, placeholder.urlIssue)
        assertEquals(ConfigIssue.PLACEHOLDER, placeholder.anonKeyIssue)

        val empty = AppConfig.resolve(rawUrl = "", rawAnonKey = "")
        assertTrue(empty is ConfigState.SetupRequired)
        empty as ConfigState.SetupRequired
        assertEquals(ConfigIssue.MISSING, empty.urlIssue)
        assertEquals(ConfigIssue.MISSING, empty.anonKeyIssue)

        val secretRejected = AppConfig.resolve(
            rawUrl = "https://staging-example.supabase.co",
            rawAnonKey = "sb_secret_should_never_be_allowed_12345"
        )
        assertTrue(secretRejected is ConfigState.SetupRequired)

        val httpRejected = AppConfig.resolve(
            rawUrl = "http://insecure.supabase.co",
            rawAnonKey = "valid_looking_key_123456789012345"
        )
        assertTrue(httpRejected is ConfigState.SetupRequired)
        assertEquals(ConfigIssue.INVALID_URL, (httpRejected as ConfigState.SetupRequired).urlIssue)
    }

    @Test
    fun `signed-out access is denied on protected reads`() = runTest {
        val backend = ContractStagingBackend()
        val sessionStore = FakeSessionStorage()
        val repo = ErgoRepository(backend, sessionStore, FakePreferencesStorage())

        val error = try {
            repo.loadWorkspace(null, "athens", null)
            null
        } catch (e: ErgoApiException) {
            e
        }
        assertNotNull(error)
        assertEquals(ErgoErrorKind.UNAUTHORIZED, error?.kind)
    }

    @Test
    fun `cross-account isolation protects private requests, notes, and competing quotes`() = runTest {
        val backend = ContractStagingBackend()
        val customerA = backend.seedTestAccount("cust-a", "a@example.invalid", "Eleni A", "tok-a")
        val customerB = backend.seedTestAccount("cust-b", "b@example.invalid", "Nikos B", "tok-b")
        val provider1 = backend.seedTestAccount("pro-1", "p1@example.invalid", "Kostas P1", "tok-p1")
        val provider2 = backend.seedTestAccount("pro-2", "p2@example.invalid", "Maria P2", "tok-p2")

        backend.upsertProviderProfile(
            provider1.accessToken,
            UpsertProviderProfileInput(
                businessName = "Kostas Plumbing",
                bio = "Athens plumbing",
                cityCode = "athens",
                neighborhoods = listOf("Kolonaki"),
                categories = listOf("plumbing"),
                calloutFeeEurCents = 3500,
                isAvailable = true
            )
        )
        backend.upsertProviderProfile(
            provider2.accessToken,
            UpsertProviderProfileInput(
                businessName = "Maria Plumbing",
                bio = "Pangrati plumbing",
                cityCode = "athens",
                neighborhoods = listOf("Pangrati"),
                categories = listOf("plumbing"),
                calloutFeeEurCents = 4000,
                isAvailable = true
            )
        )

        val requestA = backend.createServiceRequest(
            customerA.accessToken,
            CreateServiceRequestInput(
                categoryCode = "plumbing",
                cityCode = "athens",
                neighborhood = "Kolonaki",
                title = "Fix kitchen leak",
                scopeSummary = "Pipe dripping slowly under kitchen sink.",
                privateAddressNote = "Skoufa 99, 4th floor, buzzer A",
                preferredDateIso = "2026-12-29",
                budgetMinCents = 5000,
                budgetMaxCents = 12000
            )
        )

        // Customer B cannot read Customer A's private request
        assertNull(backend.getRequestById(customerB.accessToken, requestA.id))

        // Provider 1 sees eligible listing WITHOUT private address or customerId
        val eligibleForP1 = backend.listEligibleRequests(provider1.accessToken, null, null)
        assertEquals(1, eligibleForP1.size)
        assertEquals("Kolonaki", eligibleForP1.first().neighborhood)
        val fieldNames = eligibleForP1.first().javaClass.declaredFields.map { it.name }
        assertFalse(fieldNames.contains("privateAddressNote"))
        assertFalse(fieldNames.contains("customerId"))

        // Provider 1 cannot directly read Customer A's private request before booking
        assertNull(backend.getRequestById(provider1.accessToken, requestA.id))

        val q1 = backend.submitQuote(
            provider1.accessToken,
            SubmitQuoteInput(requestA.id, 8500, 2.0, "Includes seal replacement")
        )
        val q2 = backend.submitQuote(
            provider2.accessToken,
            SubmitQuoteInput(requestA.id, 9500, 2.5, "Full valve replacement")
        )

        // Provider 2 cannot see Provider 1's quote; only own quote is returned
        val p2Quotes = backend.listQuotesForRequest(provider2.accessToken, requestA.id)
        assertEquals(listOf(q2.id), p2Quotes.map { it.id })

        // Customer B cannot see any quotes on Customer A's request
        assertTrue(backend.listQuotesForRequest(customerB.accessToken, requestA.id).isEmpty())

        // Customer A sees both quotes
        assertEquals(2, backend.listQuotesForRequest(customerA.accessToken, requestA.id).size)
        assertEquals(q1.amountCents, 8500)
    }

    @Test
    fun `two competing acceptance attempts allow exactly one booking`() = runTest {
        val backend = ContractStagingBackend().apply { acceptDelayMillis = 25L }
        val customer = backend.seedTestAccount("cust-1", "c@example.invalid", "Sofia", "tok-c")
        val p1 = backend.seedTestAccount("pro-1", "p1@example.invalid", "Pro 1", "tok-p1")
        val p2 = backend.seedTestAccount("pro-2", "p2@example.invalid", "Pro 2", "tok-p2")

        listOf(p1, p2).forEachIndexed { idx, s ->
            backend.upsertProviderProfile(
                s.accessToken,
                UpsertProviderProfileInput(
                    businessName = "Pro ${idx + 1}",
                    bio = "Reliable work",
                    cityCode = "thessaloniki",
                    neighborhoods = listOf("Kalamaria"),
                    categories = listOf("electrical"),
                    calloutFeeEurCents = 3000,
                    isAvailable = true
                )
            )
        }

        val req = backend.createServiceRequest(
            customer.accessToken,
            CreateServiceRequestInput(
                categoryCode = "electrical",
                cityCode = "thessaloniki",
                neighborhood = "Kalamaria",
                title = "Install ceiling lamp",
                scopeSummary = "Replace old fixture with LED ceiling lamp.",
                privateAddressNote = "Ethnikis Antistaseos 10",
                preferredDateIso = "2026-12-30",
                budgetMinCents = 4000,
                budgetMaxCents = 9000
            )
        )
        val q1 = backend.submitQuote(p1.accessToken, SubmitQuoteInput(req.id, 6000, 1.5, "Standard mount"))
        val q2 = backend.submitQuote(p2.accessToken, SubmitQuoteInput(req.id, 6500, 1.0, "Includes dimmer"))

        val results = listOf(q1.id, q2.id).map { qid ->
            async {
                try {
                    Result.success(backend.acceptQuote(customer.accessToken, req.id, qid))
                } catch (e: ErgoApiException) {
                    Result.failure(e)
                }
            }
        }.awaitAll()

        val successes = results.filter { it.isSuccess }
        val failures = results.filter { it.isFailure }
        assertEquals(1, successes.size)
        assertEquals(1, failures.size)
        val conflict = failures.first().exceptionOrNull() as ErgoApiException
        assertEquals(ErgoErrorKind.CONFLICT, conflict.kind)

        val persistedBookings = backend.listMyBookings(customer.accessToken)
        assertEquals(1, persistedBookings.size)

        val updatedQuotes = backend.listQuotesForRequest(customer.accessToken, req.id)
        assertEquals(1, updatedQuotes.count { it.status == "accepted" })
        assertEquals(1, updatedQuotes.count { it.status == "rejected" })
    }

    @Test
    fun `persisted booking and role state survive relaunch and clear on sign-out`() = runTest {
        val backend = ContractStagingBackend()
        val sessionStore = FakeSessionStorage()
        val prefsStore = FakePreferencesStorage()

        val customer = backend.seedTestAccount("cust-r", "cr@example.invalid", "Anna", "tok-cr")
        val pro = backend.seedTestAccount("pro-r", "pr@example.invalid", "Giorgos", "tok-pr")

        backend.upsertProviderProfile(
            pro.accessToken,
            UpsertProviderProfileInput(
                businessName = "Giorgos Paint",
                bio = "Interior painting",
                cityCode = "athens",
                neighborhoods = listOf("Marousi"),
                categories = listOf("painting"),
                calloutFeeEurCents = 4000,
                isAvailable = true
            )
        )
        val req = backend.createServiceRequest(
            customer.accessToken,
            CreateServiceRequestInput(
                categoryCode = "painting",
                cityCode = "athens",
                neighborhood = "Marousi",
                title = "Paint hallway walls",
                scopeSummary = "Refresh matte white paint in 12m2 hallway.",
                privateAddressNote = "Kifisias 120",
                preferredDateIso = "2027-01-03",
                budgetMinCents = 15000,
                budgetMaxCents = 25000
            )
        )
        val quote = backend.submitQuote(pro.accessToken, SubmitQuoteInput(req.id, 18000, 5.0, "Two coats included"))
        val booking = backend.acceptQuote(customer.accessToken, req.id, quote.id)
        backend.transitionBookingStatus(pro.accessToken, booking.id, "scheduled")

        // First app session persists provider session + Greek locale + provider role
        sessionStore.saveSession(pro)
        prefsStore.setLocale(AppLocale.GREEK)
        prefsStore.setLastRole(ActiveRole.PROVIDER)

        // Simulate full app relaunch with brand-new repository instance
        val relaunchedRepo = ErgoRepository(backend, sessionStore, prefsStore)
        assertEquals(AppLocale.GREEK, relaunchedRepo.getLocale())
        val snapshot = relaunchedRepo.loadWorkspace(null, "athens", null)
        assertEquals(ActiveRole.PROVIDER, snapshot.activeRole)
        assertEquals(1, snapshot.bookings.size)
        assertEquals("scheduled", snapshot.bookings.first().status)

        // Sign out clears session & role
        relaunchedRepo.signOut()
        assertNull(relaunchedRepo.getPersistedSession())
    }

    @Test
    fun `customer-only account cannot switch to unauthorized provider role`() = runTest {
        val backend = ContractStagingBackend()
        val sessionStore = FakeSessionStorage()
        val session = backend.seedTestAccount("cust-only", "co@example.invalid", "Dimitris", "tok-co")
        sessionStore.saveSession(session)

        val repo = ErgoRepository(backend, sessionStore, FakePreferencesStorage())
        val ws = repo.loadWorkspace(ActiveRole.PROVIDER, "athens", null)
        // Server authorization forces fallback to authorized customer role
        assertEquals(ActiveRole.CUSTOMER, ws.activeRole)
        assertFalse(ActiveRole.PROVIDER in ws.authorizedRoles)

        val error = try {
            repo.switchRole(ActiveRole.PROVIDER, ws.authorizedRoles)
            null
        } catch (e: ErgoApiException) {
            e
        }
        assertEquals(ErgoErrorKind.FORBIDDEN, error?.kind)
    }

    @Test
    fun `backend outage surfaces explicit error and recovers on retry`() = runTest {
        val backend = ContractStagingBackend()
        val sessionStore = FakeSessionStorage()
        val session = backend.seedTestAccount("cust-o", "o@example.invalid", "Katerina", "tok-o")
        sessionStore.saveSession(session)

        val repo = ErgoRepository(backend, sessionStore, FakePreferencesStorage())
        backend.simulateOutage = true
        val outageError = try {
            repo.loadWorkspace(null, "athens", null)
            null
        } catch (e: ErgoApiException) {
            e
        }
        assertEquals(ErgoErrorKind.NETWORK_OUTAGE, outageError?.kind)

        backend.simulateOutage = false
        val recovered = repo.loadWorkspace(null, "athens", null)
        assertEquals(session.userId, recovered.session.userId)
    }

    @Test
    fun `EUR and Greece-friendly date formatting`() {
        assertEquals("2026-12-28", ErgoFormatters.parseGreekDateToIso("28/12/2026"))
        assertNull(ErgoFormatters.parseGreekDateToIso("31/02/2026"))
        assertNull(ErgoFormatters.parseGreekDateToIso("2026-12-28"))
        assertEquals("28/12/2026", ErgoFormatters.formatIsoDateNumeric("2026-12-28"))
        assertEquals(4550, ErgoFormatters.parseEurToCents("45,50 €"))
        assertTrue(ErgoFormatters.formatEurCents(8500, AppLocale.ENGLISH).contains("€"))
        assertTrue(ErgoFormatters.formatEurCents(8500, AppLocale.GREEK).contains("€"))
    }
}
