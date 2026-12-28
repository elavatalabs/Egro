# Ergó — Private Staging MVP (Greece Local Services Marketplace)

Ergó connects customers in **Athens** (`Αθήνα`) and **Thessaloniki** (`Θεσσαλονίκη`) with independent local service providers across six categories: Cleaning, Plumbing, Electrical, Moving, Painting, and Repairs.

This repository contains:
- Native Android app (**Kotlin + Jetpack Compose + Material 3**, English default + full Greek locale `el` with in-app switch, EUR formatting, and `DD/MM/YYYY` Greek dates)
- Versioned **Supabase Postgres SQL migrations** (schema, strict zero-trust RLS/grants, transactional atomic quote acceptance)
- Authenticated **Supabase Edge Functions** (business actions with JWT verification, zero `service_role` usage, strict input validation)
- Staging configuration templates (placeholders only — no secrets or personal records)
- Local JVM & Robolectric contract tests

---

## Architecture & Safeguards

- **Client-safe config only**: Android reads `SUPABASE_URL` and `SUPABASE_ANON_KEY` (publishable key) via `BuildConfig` from `.env` / AI Studio Secrets. If missing or left as placeholders, the app displays a **Setup Required** screen rather than simulating auth or showing fake listings.
- **No `service_role` key in Android or Edge Functions**: All Edge Functions forward the caller's verified JWT (`Authorization: Bearer ...`) so Postgres RLS and `auth.uid()` enforce every rule at the database layer.
- **Participants-only privacy**:
  - `service_requests`, `quotes`, and `bookings` have `FORCE ROW LEVEL SECURITY` enabled and `anon` privileges revoked.
  - Competing providers cannot read each other's quotes or private customer request rows.
  - Eligible requests are returned only via `list_eligible_requests_for_provider()`, omitting `customer_id` and `private_address_note`.
- **Atomic single-quote acceptance**: `accept_quote_atomic()` locks the `service_requests` row `FOR UPDATE`, marks the winning quote `accepted`, rejects other open quotes, and inserts a booking constrained by `UNIQUE(request_id)`. Competing requests receive HTTP `409 Conflict`.
- **Role switching**: Accounts start as `customer`. Switching to `provider` is authorized only after creating a real `provider_profiles` row via `upsert-provider-profile`.
- **Encrypted session persistence**: Supabase Auth tokens are stored in Android Keystore-backed AES/GCM `SharedPreferences` (`allowBackup="false"`, `usesCleartextTraffic="false"`).
- **No payments, messaging, or public release** in this MVP.

---

## Repository Structure

```text
app/src/main/java/com/example/
  AppContainer.kt
  MainActivity.kt
  core/config/AppConfig.kt
  core/format/ErgoFormatters.kt
  core/storage/SessionStore.kt
  data/model/ErgoModels.kt
  data/remote/ErgoBackendClient.kt
  data/repository/ErgoRepository.kt
  ui/components/ErgoComponents.kt
  ui/screens/SetupRequiredScreen.kt
  ui/screens/AuthScreen.kt
  ui/screens/HomeScreen.kt
  ui/screens/CustomerHomeSection.kt
  ui/screens/ProviderHomeSection.kt
  ui/screens/FormScreens.kt
  ui/screens/DetailScreens.kt
  ui/theme/{Color,Theme,Type}.kt
  ui/viewmodel/ErgoViewModel.kt

supabase/
  config.toml
  .env.example
  migrations/
    202612270001_initial_schema.sql
    202612270002_rls_and_grants.sql
    202612270003_atomic_acceptance.sql
  functions/
    _shared/http.ts
    upsert-provider-profile/index.ts
    match-providers/index.ts
    create-service-request/index.ts
    list-eligible-requests/index.ts
    submit-quote/index.ts
    accept-quote/index.ts
    transition-booking-status/index.ts
  seeds/staging_seed.sql          # Test-only, guarded; NEVER run in production
  tests/rls_and_acceptance.sql    # Manual SQL verification script for staging DB
```

---

## Staging Supabase Setup & Deploy Commands (Placeholders Only)

> Do **not** connect a production project. Create a dedicated private **staging** Supabase project.

1. **Disable email confirmation for staging** (optional, avoids sending test mail):
   - Supabase Dashboard → Authentication → Sign In / Providers → Email → disable **Confirm email**.

2. **Link project & push SQL migrations**:
   ```bash
   supabase login
   supabase link --project-ref <YOUR_STAGING_PROJECT_REF>
   supabase db push
   ```

3. **Deploy authenticated Edge Functions**:
   ```bash
   supabase functions deploy upsert-provider-profile
   supabase functions deploy match-providers
   supabase functions deploy create-service-request
   supabase functions deploy list-eligible-requests
   supabase functions deploy submit-quote
   supabase functions deploy accept-quote
   supabase functions deploy transition-booking-status
   ```

4. **Configure Android staging keys** (via **AI Studio Secrets** or local untracked `.env`):
   ```properties
   SUPABASE_URL=https://<YOUR_STAGING_PROJECT_REF>.supabase.co
   SUPABASE_ANON_KEY=<YOUR_STAGING_PUBLISHABLE_ANON_KEY>
   ```
   Rebuild the Android app after setting values.

5. **Run manual SQL verification on staging**:
   ```bash
   psql "<YOUR_STAGING_DB_URL>" -f supabase/tests/rls_and_acceptance.sql
   ```

6. **Run local Android JVM & Robolectric tests**:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

7. **Two-account staging end-to-end checklist**:
   - Create `customer-staging@example.invalid` and `provider-staging@example.invalid` via Sign Up or Supabase Auth Dashboard.
   - Sign in as Provider → create skill profile in Athens (`Plumbing`).
   - Sign in as Customer → browse matching providers → post Plumbing request in Kolonaki (with private address note).
   - Sign in as Provider → verify eligible request shows coarse location (`Kolonaki`) and omits private address → submit EUR quote.
   - Sign in as Customer → accept quote → confirm booking (`confirmed`).
   - Relaunch app for both accounts → confirm persisted booking and status transitions (`scheduled` → `in_progress` → `completed`).

---

## Verification Receipts vs. Proposed / Fixture Tests

**Important**: Keep actual executed results strictly separated from proposed or fixture-only tests.

### Executed Locally (Actual Receipts)
- `./gradlew :app:assembleDebug :app:testDebugUnitTest --console=plain`: **BUILD SUCCESSFUL in 26s** (49 actionable tasks: 15 executed, 34 up-to-date).
- `BuildConfig.java` verified empty: `SUPABASE_URL = ""`, `SUPABASE_ANON_KEY = ""`, `ERGO_ENVIRONMENT = "staging"`. See [`AUDIT_EVIDENCE.md`](AUDIT_EVIDENCE.md) for APK SHA-256 and scan results.
- Unit & Robolectric test XML totals: **13/13 passed, 0 skipped, 0 failures, 0 errors**
  - `com.example.ErgoUnitContractTest`: 8 passed
  - `com.example.ExampleRobolectricTest`: 4 passed
  - `com.example.ExampleUnitTest`: 1 passed
- Note: `ErgoUnitContractTest` & `ExampleRobolectricTest` run against labeled **test-only fixtures** (`src/test/java/com/example/ErgoTestFixtures.kt`), which are never packaged in the main APK.

### Proposed — NOT Yet Executed Against Live Staging Supabase
- Applying `supabase/migrations/*.sql` to a live Postgres database
- Deploying & invoking `supabase/functions/*` with real Supabase JWTs
- Running `supabase/tests/rls_and_acceptance.sql` in two concurrent `psql` sessions
- End-to-end streaming emulator / physical device walkthrough with two live staging Auth accounts
