# Ergó Credential & Build Audit Evidence

**Date**: 2026-12-27  
**Scope**: Pre-GitHub-sync audit of workspace source files, generated `BuildConfig.java`, and compiled debug APK (`app/build/outputs/apk/debug/app-debug.apk`).  
**Note**: No credentials were provided. No production or cloud resources were connected or modified.

## 1. Environment & Keystore Files

- `.env`: **Not present** on disk (gitignored via `.gitignore`).
- `.env.example`: Contains **only empty keys** (`SUPABASE_URL=`, `SUPABASE_ANON_KEY=`, `ERGO_ENVIRONMENT=staging`). Unused commented `GEMINI_API_KEY` template line was removed.
- `supabase/.env.example`: Contains **only empty keys** (`SUPABASE_URL=`, `SUPABASE_ANON_KEY=`, `ERGO_ALLOWED_ORIGINS=`).
- `debug.keystore` / `debug.keystore.base64`: Platform-managed debug signing assets; **excluded** from the secret-free source ZIP archive (`ergo-source-secret-free.zip`).
- `google-services.json`: **Not present** on disk; no Firebase auto-provisioning or Firebase runtime dependencies are enabled.

## 2. Generated `BuildConfig.java` Evidence

File: `app/build/generated/source/buildConfig/debug/com/example/BuildConfig.java`

```java
public final class BuildConfig {
  public static final boolean DEBUG = Boolean.parseBoolean("true");
  public static final String APPLICATION_ID = "com.aistudio.ergo.grxmpq";
  public static final String BUILD_TYPE = "debug";
  public static final int VERSION_CODE = 1;
  public static final String VERSION_NAME = "1.0";
  // Field from default config.
  public static final String ERGO_ENVIRONMENT = "staging";
  // Field from default config.
  public static final String SUPABASE_ANON_KEY = "";
  // Field from default config.
  public static final String SUPABASE_URL = "";
}
```

`app/build.gradle.kts` now loads `SUPABASE_URL` and `SUPABASE_ANON_KEY` explicitly from `.env` (if present) or environment variables and defaults both to literal empty strings `""`. `secrets` plugin ignores those keys to prevent invalid empty-literal generation.

## 3. Runtime Guardrails (`AppConfig.kt`)

- Empty `SUPABASE_URL` or `SUPABASE_ANON_KEY` → `ConfigState.SetupRequired(MISSING, MISSING)`
- Placeholder strings (`YOUR_PROJECT_REF`, `YOUR_SUPABASE`, `PLACEHOLDER`, `example.com`) → `ConfigState.SetupRequired`
- Non-HTTPS URLs → `ConfigState.SetupRequired(INVALID_URL)`
- Accidental `sb_secret_` prefix or `service_role` substring in `SUPABASE_ANON_KEY` → **rejected** as `ConfigState.SetupRequired`

## 4. Built Debug APK Bytecode & Resource Scan

- APK: `app/build/outputs/apk/debug/app-debug.apk`
- SHA-256: `e2dacd6d3f1cc37d4ecc9ff57b4e5baf4487700a5f555db1723bf69a44b76cdd`
- Scanned entries: 13 (`.dex` bytecode + `resources.arsc`)

| Pattern | Result |
|---|---|
| `GEMINI_API_KEY` | 0 matches |
| `sb_publishable_` | 0 matches |
| `AIza...` | 0 matches |
| `sk-...` | 0 matches |
| JWT (`eyJ...`) | 0 matches |
| `https?://...supabase.co` | 0 matches |
| Personal email (`gmail`/`yahoo`/`hotmail`/`outlook`) | 0 matches |
| Test fixture email (`@example.invalid`) | 0 matches (strictly in `src/test/`) |
| `YOUR_PROJECT_REF`, `YOUR_SUPABASE`, `sb_secret_` | Only rejection blocklist literals in `classes8.dex` (`AppConfig.kt`) |
| `service_role` | Only rejection blocklist literal in `classes8.dex` (`AppConfig.kt`) and warning string in `resources.arsc` (`strings.xml`) |

## 5. Exact Explanation of Previous Warning

The previous assistant turn appended a boilerplate APK-extraction warning prescribed by the template's API-key skill because `.env.example` previously listed uncommented key names. **No actual API keys or credentials were ever embedded in the APK.**

## 6. Executed Gradle Build & Unit Test Receipts

Command:
```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest --console=plain
```

Result: **BUILD SUCCESSFUL** (26s, 49 actionable tasks: 15 executed, 34 up-to-date)

Test XML summaries (`app/build/test-results/testDebugUnitTest/`):
- `com.example.ErgoUnitContractTest`: **8 tests**, 0 skipped, 0 failures, 0 errors
- `com.example.ExampleRobolectricTest`: **4 tests**, 0 skipped, 0 failures, 0 errors
- `com.example.ExampleUnitTest`: **1 test**, 0 skipped, 0 failures, 0 errors
- **Total: 13/13 passed**

> **Coverage Boundary**: All automated tests executed here use local test-only fixtures (`src/test/java/com/example/ErgoTestFixtures.kt`). Live Supabase staging database migrations, Edge Function deployments, RLS enforcement on real Postgres, and two-account device tests have **not** been executed.
