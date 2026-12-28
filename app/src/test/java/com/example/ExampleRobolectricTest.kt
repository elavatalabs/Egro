package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.config.ConfigIssue
import com.example.core.config.ConfigState
import com.example.core.config.SupabaseConfig
import com.example.core.format.AppLocale
import com.example.data.repository.ErgoRepository
import com.example.ui.viewmodel.ErgoViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Keep pinned to 36; Robolectric 4.16.1 does not support API 37
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `native English and Greek string resources resolve properly`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val enCtx = base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag("en")) }
        )
        val elCtx = base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag("el")) }
        )

        assertEquals("Ergó", enCtx.getString(R.string.app_name))
        assertEquals("Athens", enCtx.getString(R.string.city_athens))
        assertEquals("Αθήνα", elCtx.getString(R.string.city_athens))
        assertEquals("Θεσσαλονίκη", elCtx.getString(R.string.city_thessaloniki))
        assertEquals("Υδραυλικά", elCtx.getString(R.string.category_plumbing))
        assertTrue(elCtx.getString(R.string.quote_accept_confirm_body, "€85", "Kostas").contains("€85"))
    }

    @Test
    fun `setup required screen renders when unconfigured and switches live to Greek`() {
        val vm = ErgoViewModel(
            initialConfigState = ConfigState.SetupRequired(
                urlIssue = ConfigIssue.PLACEHOLDER,
                anonKeyIssue = ConfigIssue.PLACEHOLDER
            ),
            initialRepository = null,
            configProvider = {
                ConfigState.SetupRequired(ConfigIssue.PLACEHOLDER, ConfigIssue.PLACEHOLDER)
            }
        )

        composeRule.setContent { ErgoAppRoot(viewModel = vm) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("setup_required_title").assertIsDisplayed()
        composeRule.onNodeWithText("Staging setup required").assertIsDisplayed()

        composeRule.onNodeWithTag("locale_toggle_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Απαιτείται ρύθμιση").assertIsDisplayed()
    }

    @Test
    fun `signed-out user with valid config sees auth screen and backend outage shows retry panel`() {
        val backend = ContractStagingBackend()
        val sessionStore = FakeSessionStorage()
        val prefs = FakePreferencesStorage(AppLocale.ENGLISH)
        val ready = ConfigState.Ready(
            SupabaseConfig("https://staging-fixture.supabase.co", "fixture_publishable_anon_key_123456")
        )
        val repo = ErgoRepository(backend, sessionStore, prefs)

        val vm = ErgoViewModel(
            initialConfigState = ready,
            initialRepository = repo,
            configProvider = { ready },
            repositoryFactory = { repo }
        )

        composeRule.setContent { ErgoAppRoot(viewModel = vm) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_submit_button")
            .assertExists()
            .let { node ->
                node.fetchSemanticsNode()
            }
        composeRule.onNodeWithTag("auth_email_input").assertIsDisplayed()

        // Simulate persisted session + backend outage -> explicit error panel with Retry button
        val session = backend.seedTestAccount("u-outage", "o@example.invalid", "Outage User", "tok-outage")
        sessionStore.saveSession(session)
        backend.simulateOutage = true
        vm.recheckConfiguration()
        composeRule.waitUntil(timeoutMillis = 5000) {
            vm.uiState.value.workspaceError != null
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("error_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("retry_button").assertIsDisplayed()

        // Recover backend and click Retry
        backend.simulateOutage = false
        composeRule.onNodeWithTag("retry_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            vm.uiState.value.workspace != null
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("post_request_cta").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
    fun `narrow screen Greek locale renders key auth labels without crashing`() {
        val backend = ContractStagingBackend()
        val ready = ConfigState.Ready(
            SupabaseConfig("https://staging-fixture.supabase.co", "fixture_publishable_anon_key_123456")
        )
        val repo = ErgoRepository(backend, FakeSessionStorage(), FakePreferencesStorage(AppLocale.GREEK))
        val vm = ErgoViewModel(
            initialConfigState = ready,
            initialRepository = repo,
            configProvider = { ready },
            repositoryFactory = { repo }
        )

        composeRule.setContent { ErgoAppRoot(viewModel = vm) }
        composeRule.waitUntil(timeoutMillis = 5000) { vm.uiState.value.locale == AppLocale.GREEK }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Σύνδεση στον λογαριασμό").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_tab_signin").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_tab_signup").assertIsDisplayed()
    }
}
