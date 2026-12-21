# AGENTS.md

Guidance for AI coding agents (Claude Code, OpenAI Codex, Cursor, etc.) and human contributors working in this repository.

## What this project is

SwayWay is a **backendless BYOK** (Bring Your Own Key) Android commute watcher. The user supplies their own Google Routes API key and Telegram bot token; everything runs on-device. There is no SwayWay server, no server identity store, no Cloud Run function, no OpenAPI generation, no Hilt, no Firebase, no generated client.

The Android app owns location, schedules, forecast target decisions, route checks, alert decisions, local notifications, Telegram delivery, and all runtime configuration. BYOK removes backend cost and identity state but accepts that user-provided keys exist on the device.

## Build, test, run

Normal verification runs locally without an emulator. Both modes compile the device tests.

```sh
./lint_and_test.sh                # detekt, buildHealth, JVM + Robolectric, common Kover check, app lint and debug APK
./lint_and_test.sh coverage       # clean local verification plus Kover HTML reports
```

The script assumes `detekt` is on `PATH` (`brew install detekt`) and exits non-zero if it isn't — better than skipping silently while reporting "all stages passed."

Useful targeted commands:

- `./gradlew :common:test` — JVM tests on JUnit Jupiter, including the integration tests described below
- `./gradlew :common:test --tests "com.swayway.domain.AdaptiveSamplerTest"` — single test class
- `./gradlew :app:testDebugUnitTest` — app JVM and Robolectric tests. The first run downloads the Android framework jar.
- `./gradlew :app:emulatorSmokeTest` — opt in to `SecretRepository` tests with real Android Keystore on the Gradle-managed `pixelDevice` emulator. The first run may download a system image. The emulator uses the host GPU. On a GPU-less host add `-Pandroid.testoptions.manageddevices.emulator.gpu=swiftshader`. Never run these tests on a personal phone.
- `./gradlew -PenableAndroidTestCoverage=true :app:createManagedDeviceDebugAndroidTestCoverageReport` — opt in to device coverage separately from local Kover reports.
- `./gradlew :app:lintDebug` — Android lint
- `./gradlew buildHealth` — dependency-analysis report (unused/misdeclared deps); fatal for both modules
- `./gradlew coverage` → runs `:common:koverHtmlReport` and `:common:koverVerify` (80% line minimum, see [common/build.gradle.kts](common/build.gradle.kts)). Kover is also applied to `:app` via the root `subprojects {}` block.
- `./gradlew :app:assembleDebug` — debug APK
- `./gradlew :app:signingReport` — fingerprints for Google key setup

Pre-commit hooks live in [.pre-commit-config.yaml](.pre-commit-config.yaml): `pretty-format-kotlin` (ktlint), `detekt`, `:app:lintDebug`, plus the standard hygiene set (`detect-private-key`, `end-of-file-fixer`, `mixed-line-ending`, `check-merge-conflict`). Install with `pre-commit install`. Detekt itself is `brew install detekt` (or whatever your platform's equivalent is).

Two complementary configs ride alongside the hook list — both are needed because ktlint and Detekt have separate rule engines:

- [.editorconfig](.editorconfig) — ktlint reads this. Notably: `ktlint_function_naming_ignore_when_annotated_with = Composable` so `@Composable fun DashboardScreen()` doesn't trip the camelCase rule.
- [detekt.yaml](detekt.yaml) — Detekt reads this. Mirrors the same exception (`naming.FunctionNaming.ignoreAnnotated: [Composable]`) plus `config.validation: true`.

## Module boundary (the load-bearing rule)

| Module | Contents | Hard rule |
| --- | --- | --- |
| [common/](common/) | `domain/` (pure logic), `api/google` + `api/telegram` (Retrofit interfaces + serializable models), `api/factory/ApiClientFactory` | **No Android imports.** Plain Kotlin/JVM only. Tests run on the JVM. |
| [app/](app/) | Compose UI, `ConfigRepository` (DataStore), `SecretRepository` (Keystore), Room (`data/history`), `CommuteWorker`, `GeofenceManager`, `MainActivity` | Owns all Android platform work. Depends on `:common`, never the reverse. |

Shared API adapters in `common/` may use JVM/Kotlin HTTP and JSON libraries (Retrofit, OkHttp, kotlinx.serialization) but must not import Android APIs. If you find yourself wanting to add `android.*` to `common/`, the design is wrong — push the platform call up into `app/` and keep `common/` testable.

There is no `backend/`, `cli/`, `client/gen/`, `openapi.json`, or `generate-openapi-client.sh`.

## Current architecture flow

1. **`SwayWayApplication`** owns one `SwayWayGraph` that constructs shared repositories, platform adapters, and API clients with explicit constructors; heavyweight resources are created on first use. Activities, workers, and receivers access the graph only at their Android entry points. `MainActivity` obtains `AppViewModel` through the graph's standard ViewModel factory so configuration changes retain it and final destruction clears its scope. See [SwayWayApplication.kt](app/src/main/java/com/swayway/SwayWayApplication.kt).
2. **State-driven nav 3**: `rememberNavBackStack(Route.Dashboard)` drives a `NavDisplay` inside a `NavigationSuiteScaffold`. Routes are a sealed interface in [Routes.kt](app/src/main/java/com/swayway/ui/navigation/Routes.kt); navigation is `backStack.clear(); backStack.add(...)` (see [NavHost.kt](app/src/main/java/com/swayway/ui/navigation/NavHost.kt)).
3. **`CommuteWorker`** ([CommuteWorker.kt](app/src/main/java/com/swayway/worker/CommuteWorker.kt)) is the engine: reads config + secrets, calls Google Routes, writes live/forecast `RouteSample`s to Room, optionally sends a Telegram alert/log, and **re-enqueues itself** as a fresh `OneTimeWorkRequest` whose delay comes from the forecast policy plus `AdaptiveSampler.calculateNextDelay`. There is no `PeriodicWorkRequest` — adaptive cadence is incompatible with periodic work.
4. **Forecast target policy** (see [RouteForecastPolicy.kt](common/src/main/kotlin/com/swayway/domain/RouteForecastPolicy.kt) and [AdaptiveSampler.kt](common/src/main/kotlin/com/swayway/domain/AdaptiveSampler.kt)):
   ```
   samples = live now (no departureTime), midpoint, window end, refinement
   dry = live sample's staticDuration (free-flow time; shared baseline for all samples)
   delay(s) = max(s.duration - dry, 0)
   estimatedMinimum = dry + harmonicMean(two smallest delays)   // or min(durations) when dry is unavailable
   tolerance = min(10m, -0.00045·m² + 0.15·m + 1 minutes)   // m = estimatedMinimum in minutes (computed in seconds)
   dynamicTarget = estimatedMinimum + tolerance
   delay = liveDuration <= dynamicTarget || scanIncomplete ? maxCheckDelay : clamp(liveDuration - dynamicTarget, minCheckDelay, maxCheckDelay)
   ```
   The minimum estimate decomposes each sample into a near-constant free-flow ("dry") time plus a variable traffic delay, harmonic-means the two smallest delays (which leans toward the smaller, suiting a "best you could do" floor), and re-adds the dry time. Delays floor at zero, so a sample at or under free-flow contributes a zero delay; if either of the two smallest does, the estimate collapses to the dry time (no traffic to forecast away). The harmonic mean of two values is computed as the exact integer form `2ab/(a+b)`. When the live sample carries no `staticDuration`, the estimate falls back to the plain minimum of the sampled durations.

   The refinement sample is chosen after the first three calls: compare the live duration with the window-end duration; if live is lower or equal, sample halfway between now and the midpoint, otherwise sample halfway between the midpoint and the window end. Failed future calls are skipped from estimation; if the scan is incomplete, the next delay backs off to the upper check interval. The live no-`departureTime` call is reused as both current duration and the "now" sample (carrying the dry baseline) for minimum estimation.
5. **Legacy fixed-target adaptive formula** (still implemented by [AdaptiveSampler.kt](common/src/main/kotlin/com/swayway/domain/AdaptiveSampler.kt) as the pure delay primitive):
   ```
   delay = routeDuration <= threshold ? maxCheckDelay : clamp(routeDuration - threshold, minCheckDelay, maxCheckDelay)
   ```
   Defaults: `minCheckDelay = 1 minute`, `maxCheckDelay = 10 minutes`. Fractional minutes allowed. If duration is unknown, return `maxDelay`. If duration is at or below threshold, return `maxDelay` because the route is already good enough. Otherwise use time-to-threshold — if travel time is far above threshold, a useful state change is unlikely before roughly the difference has had time to disappear.
6. **Persistence split**:
   - DataStore Preferences holds `AppConfig` as a JSON blob — non-secret config only ([ConfigRepository.kt](app/src/main/java/com/swayway/data/ConfigRepository.kt)).
   - SharedPreferences + `CryptoManager` (Android Keystore AES) holds encrypted Google key + Telegram bot token ([SecretRepository.kt](app/src/main/java/com/swayway/security/SecretRepository.kt)).
   - Room (`SwayWayDatabase`) stores `RouteSampleEntity`; `RouteHistoryRepository` exposes a `Flow<History>` and a JSONL exporter consumed by the History screen.
7. **JSONL export** is rendered via `History.toJsonl()` in `common/`, written to `cacheDir/exports/`, then shared through a `FileProvider` declared in [AndroidManifest.xml](app/src/main/AndroidManifest.xml). Records are written into Room synchronously; export is user-triggered via Sharesheet.
8. **Setup readiness** ([SetupReadiness.kt](common/src/main/kotlin/com/swayway/domain/SetupReadiness.kt)) computes `missingSetupRequirements(secrets)` from an `AppConfig` — used by the Dashboard to nudge into Settings/Config.

## BYOK secrets in tests

Real Google/Telegram tests live in [common/src/test/.../ExternalApiIntegrationTest.kt](common/src/test/kotlin/com/swayway/api/ExternalApiIntegrationTest.kt). The wiring:

- `secrets.properties` at the repo root is **gitignored** and holds `SWAYWAY_RUN_NETWORK_TESTS`, `SWAYWAY_GOOGLE_ROUTES_API_KEY`, `SWAYWAY_TELEGRAM_BOT_TOKEN`, `SWAYWAY_TELEGRAM_CHAT_ID`.
- [common/build.gradle.kts](common/build.gradle.kts) reads that file and injects each value as an env var into every `Test` task.
- **Per-test gating, not blanket gating.** Only tests that hit a paid / quota'd endpoint require `SWAYWAY_RUN_NETWORK_TESTS=true` (today: `googleRoutesReturnsTrafficAwareDuration`). Free endpoints (Telegram `getMe`, Google Maps short-link expansion) skip when their config is absent but otherwise run unconditionally — `freeEndpointEnv` returns null and the test early-exits if no token is configured. Same posture for `GoogleMapsShareLinkIntegrationTest` which doesn't need *any* config.
- Credential-gated integration tests never persist secrets. They accept them through environment variables only.

Never check secrets, `local.properties`, or generated JSONL exports into git.

## Sources of truth

1. **App DataStore** — Home/work coordinates, geofence radius, per-direction commute rule slots (`home_to_work`, `work_to_home`: weekdays, start/end time), minimum and upper check intervals, selected Telegram chat ID, bot display metadata, raw-research-capture toggle, silent-Telegram-log toggle, non-secret setup state. *Today this is a single flat `AppConfig` with global adaptive bounds, per-direction weekdays, time windows, and compatibility-only duration target fields for old JSON blobs; runtime alerting derives its target from forecast samples. Per-direction adaptive bounds, cooldowns, and alert channels are design intent, not yet shipped.*
2. **Android Keystore-backed encrypted storage** — Google Routes API key, Telegram bot token, any other user-provided secret.
3. **Android geofence state** — Gates whether the app checks a rule. Local fact only; never sent to a SwayWay backend (none exists).
4. **Google Routes response** — A live route fact for one request. Not workflow state.
5. **Telegram Bot API response** — A delivery/setup fact for one request. Not workflow state.
6. **App-private route history** — Append-only sample data. Source for in-app history summaries and JSONL export. **Not** a source for commute decisions. *Today implemented in Room (`RouteSampleEntity`); brief specifies app-private append-only JSONL files. Either is acceptable as long as bulk research doesn't end up in DataStore.*

## Glossary

- **Adaptive sampling** — Worker scheduling policy where the next check delay is a function of how far current route duration is from the forecast-derived dynamic target. Formula above.
- **Alert decision** — App-owned result: notify, suppress duplicate, or no-op.
- **BYOK** — Bring your own key. User provides their own Google Routes API key and Telegram bot token.
- **Commute rule** — Runtime-configured policy for one direction: weekdays, time window, origin gate, adaptive bounds, cooldown, alert channels. The go-out target is derived per tick from forecast samples, not configured directly. A rule with no weekdays is effectively disabled.
- **Direction** — `home_to_work` or `work_to_home`.
- **Origin geofence** — Android-tracked geofence around the configured origin place (`home` or `work`) for the active commute rule.
- **Place** — Configured user place: `home` or `work`.
- **Route research record** — Local-only record of one Google Routes call; includes request metadata, optional raw response/error body, parsed duration, alert decision, sampling decision. **Never** includes API keys or bot tokens.
- **Route research export** — User-triggered export of locally captured records (`.jsonl`).
- **Silent Telegram route log** — Compact `sendMessage(disable_notification = true)` after a route sample. Includes record ID, direction, duration, forecast-derived target, distance, next delay, alert decision, error summary. Excludes raw Routes JSON, full coordinates, API keys, bot tokens, chat IDs.
- **Watch window** — Local day/time interval where a rule's weekday and time-of-day match. No weekdays → no watch window.

## External API contracts

There is no SwayWay public API.

### Google Routes

- Call Compute Routes directly from `common/`/`app/` with the user's key and a minimal field mask for duration and distance.
- Driving mode, traffic-aware routing. Live/current route checks omit `departureTime`; forecast checks set a future RFC3339 `departureTime`.
- Validate latitude in `[-90, 90]` and longitude in `[-180, 180]` before the request.
- Redact coordinates and API keys from ordinary logs. Never log the key or include it in crash reports.
- Treat Google errors as route-check failures. The next adaptive sample may try again; v1 has no internal retry loop.
- Capture a route research record after every route call so in-app history has complete sample data.
- Store raw Routes response/error body **only** when raw research capture is enabled.
- Research capture never stores the Google API key or request authorization headers.

### Telegram Bot API

- `getMe` — validate the user-provided bot token (also: bot username for the start link).
- `getUpdates` — only during setup, to discover the private chat ID after the user sends `/start`.
- `sendMessage` — commute alerts (non-silent) and silent route logs (`disable_notification = true`).
- Format alert text inside SwayWay. User config controls channels and watch windows, not arbitrary message templates or fixed duration targets.
- Redact bot tokens from logs and errors.
- v1 supports private Telegram chat only. Groups, channels, topics, and business connection messages are out of scope.
- Failure handling:
  - Telegram delivery fails → disable Telegram alerts locally, keep native notifications working.
  - Silent route logs fail → keep route checks and real notifications working.

## External app handoffs

SwayWay launches and accepts text from external Android apps without using any additional Google API key — pure intent-based UX, BYOK posture preserved.

- **Pick on Google Maps** (location setup): `LocationSection` in `ConfigScreen` launches `Intent.ACTION_VIEW` with a `geo:` URI through `Intent.createChooser`, so Maps / Waze / OsmAnd are all valid targets. The user long-presses to drop a pin and taps Share.
- **Receive shared locations**: `MainActivity` declares `ACTION_SEND` text/plain in its intent-filter and uses `launchMode="singleTop"` + `onNewIntent` so a share into an already-running SwayWay reuses the activity. Shared text is forwarded to `AppViewModel.receiveSharedText`.
- **Pure parsing** lives in `:common` ([GoogleMapsLink.kt](common/src/main/kotlin/com/swayway/domain/GoogleMapsLink.kt)). Recognizes the four shapes Maps emits: bare `lat, lon`, long URL with `@lat,lon`, query-param URL (`?q=`/`?ll=`/`?query=`), and `geo:` URI. Range-validated.
- **Short-link expansion** (`maps.app.goo.gl`, `goo.gl/maps`) needs an HTTP follow. The seam is a `fun interface ShortLinkExpander` in `:common`; the OkHttp-backed implementation [OkHttpShortLinkExpander](common/src/main/kotlin/com/swayway/domain/OkHttpShortLinkExpander.kt) does a HEAD with redirects enabled and reads `response.request.url`. No new API key.
- **Manifest queries**: `<queries>` declares `com.google.android.apps.maps` + `geo:` so package visibility works on Android 11+.
- **Fallback** for users who already know coordinates: the lat/lon `OutlinedTextField`s in `LocationSection` are still there — manual paste handles the cases share-back can't.

Future external handoffs (the brief mentions Maps/Waze for the alert-firing path, route-research export already uses `ACTION_SEND` for JSONL) follow the same pattern: chooser intents out, parseable text in, no API key.

## Background worker lifecycle (target behavior)

`CommuteWorker.doWork()` should:

1. Load configuration from DataStore and encrypted secret storage.
2. No-op outside active watch windows.
3. No-op unless the phone is believed to be inside the rule's origin geofence.
4. If the Google Routes key is missing, show a native setup-required notification instead of silently stopping.
5. Call Google Routes for the current rule: one live call without `departureTime`, midpoint and window-end forecast calls, and one refinement forecast call when live/end forecast data is available.
6. Capture a route research record for every successful sample. Store live rows as `TriggerSource.Interval`; store forecast rows as `TriggerSource.Forecast` with `timestamp = requested departure time`. Include raw response/error body only if raw capture is enabled.
7. Send a silent Telegram route log if enabled and Telegram setup is complete.
8. Estimate the window minimum from successful samples (dry-decomposed harmonic mean of the two smallest traffic delays, re-added to the live free-flow time) and decide locally whether the live duration is `<=` the forecast-derived dynamic target.
9. Fire native notification and/or Telegram based on configured channels.
10. Send real Telegram alerts as non-silent.
11. Suppress repeats until the next watch window unless the user resets the rule.
12. Schedule the next check using adaptive sampling.

*Today's worker covers steps 1–3, 5–8, 10–12 for Telegram. Setup-required native notification and native route-ready notification behavior remain design intent.*

## Defaults and runtime configuration

Everything commute-related is runtime-configurable in the app. Changing commute rules must not require recompilation.

Defaults are first-run seed data only:
- Home → work: Sunday-Thursday, 08:00–11:00.
- Work → home: Sunday-Thursday, 16:00–20:00.

The two directions are independent. Configuring weekdays on one direction only, the other only, both, or neither is supported. Clearing all weekdays for a direction disables it.

Configurable fields: home/work coordinates, geofence radius, per-direction enabled weekdays, per-direction start/end time, minimum and upper check intervals, raw research capture toggle, silent route logs toggle, Google Routes API key, Telegram bot token, Telegram chat ID. Compatibility-only duration target fields remain in `AppConfig` for old JSON reads/writes but are not exposed in Settings or used for alert decisions.

## Route research capture and export

- Store route research records in app-private storage as append-only JSONL. Do not use DataStore for bulk research records.
- The user can clear captured records and export them through Android's Sharesheet.
- Export format: one `.jsonl` file. Every line is one route-call JSON object.
- The export contains only captured route-call data, not separate export metadata.
- No automatic retention in v1; data stays until the user clears it.
- Each record includes: record ID, capture timestamp, direction, watch-window match state, request field mask, route options, origin/destination place labels, origin/destination coordinates, HTTP status or transport error kind, latency, raw Routes response/error body when raw capture is enabled, parsed duration and distance when present, alert decision, next adaptive delay.
- Each record excludes: Google Routes API key, Telegram bot token, Telegram chat ID, Android device identifiers, notification contents unrelated to the sample.
- Ordinary app logs still redact coordinates and secrets. The export is intentionally richer and must be user-triggered.

## In-app route history

History is for user inspection only; it must not drive alert decisions.

- Group by local day, then by route history interval (= one local date + direction + matching watch window).
- Each interval shows every sampled route time during that interval and clearly shows the fastest and slowest.
- Forecast samples appear as `FORECAST` rows but do not participate in fastest/slowest/current-interval summaries or charts.
- Highlight the fastest live sample in bold green; the slowest live sample in bold red.
- If multiple samples tie for fastest or slowest, highlight every tied sample.
- If a single sample is both fastest and slowest, show both labels rather than an ambiguous single color.
- Show timestamp, parsed duration, distance when present, alert decision, next adaptive delay.
- Failed route samples may appear as error rows but do not participate in fastest/slowest calculation.
- The history screen reads app-private captured records; it does not create a second bulk storage format.

## Telegram message classes

- **Silent route logs** — sent after each route sample when enabled, with `disable_notification = true`. Failure is non-fatal and must not disable native notifications.
- **Real commute alerts** — sent only when the app decides the live duration crossed the forecast-derived dynamic target, with `disable_notification = false` (or omitted). Native Android route-ready notifications remain non-silent.

## Notifications and navigation

Notification actions: open SwayWay, open Google Maps, open Waze. Google Maps and Waze are navigation handoffs only — they are **not** the source of forecast target decisions because they don't return route duration to SwayWay.

## Safety and cost

- User-owned keys live on-device. This is an intentional BYOK tradeoff, not a hidden security guarantee. The setup UI must say so.
- The Google Routes key should be restricted to Routes API and protected with Google Maps Platform quotas and billing alerts. Mobile IP restriction is not practical without a proxy; do not claim Android app restrictions fully protect direct Routes REST calls.
- The Telegram bot token can't be meaningfully restricted by application. Use a dedicated bot; revoke/regenerate the token if needed.
- Native notifications continue working if Telegram setup is incomplete or delivery fails.
- The app initiates every route check and every alert. Adaptive sampling reduces Google Routes API calls.
- Coordinates, API keys, bot tokens, and chat IDs are sensitive. Ordinary logs redact them. Exports contain richer data and require explicit user action.
- Stateless multi-user support is not a v1 goal. Each installation is personal BYOK.

Accepted v1 residual risks: a compromised device can expose user-provided keys; no central kill switch or server-side revocation; no durable per-user route quotas inside SwayWay; mobile REST calls are less containable than backend-proxied calls.

## Testing strategy

Keep pure logic on the JVM. Use `@RobolectricTest` in `app/src/test/` for Android framework behavior. This uses the test-only [Robolectric JUnit Platform extension](https://repo.maven.apache.org/maven2/org/robolectric/junit-platform/4.19-beta-1/) with Jupiter. Reserve `app/src/androidTest/` for behavior that needs a device.

Behaviors that belong in `common/` tests:

- Weekday matching, local time windows, direction selection.
- No-op when a direction's weekdays are empty; direction independence in all four combinations.
- Geofence-origin gating, dynamic target crossing, cooldown reset, alert-channel decisions.
- Adaptive next-check delay clamping and fractional-minute delays.
- Route forecast policy: sample departure selection, live sample reuse, dry-decomposed harmonic-mean minimum estimate (including the zero-delay collapse and the no-`staticDuration` fallback to plain min), dynamic target formula, incomplete-scan delay behavior, alert boundary.
- Google Routes request validation, `departureTime` serialization, and response parsing.
- Route research record creation; JSONL line shape.
- Route history grouping by local day, direction, and watch window.
- Route history fastest/slowest derivation, tie handling, exclusion of failed samples.
- Telegram setup response parsing; silent log and non-silent alert formatting.
- Secret redaction helpers; export validation.

App test boundaries:

- Keep scheduling decisions and config changes with a recording scheduler in plain JVM tests.
- Use Robolectric for DataStore, Room DAO queries, Activity recreation and UI assertions. `MainActivityTest` checks ViewModel identity and scope lifetime across recreation and finish. It does not verify background execution.
- For future local coverage, use fakes for worker inputs, silent logs and delivery failures. Use Robolectric for notification creation, research files and export intents, config editing, history highlights and Telegram chat selection.
- Use the managed emulator for Keystore-backed secret storage. Future tests of actual background dispatch, OS permission dialogs or Sharesheet interactions also belong here.

Credential-gated integration tests in `common/` (run only with explicit env opt-in):

- Google Routes key validation with a route duration request.
- Telegram bot token validation with `getMe`.
- Telegram private chat discovery with `getUpdates`.
- Telegram test alert send with `sendMessage`.

Network and credential tests must stay guarded behind explicit environment variables. They must never run by accident.

## Verification on real devices

`adb install` to the user's actual phone is fine for handing them a build to try. **Do not** run anything on that phone that exercises real production state for verification:

- Don't trigger `CommuteWorker` against the user's real Google Routes API key — every check burns billable quota; a verification loop can drain it fast.
- Don't drive the Telegram setup flow end-to-end on the user's real bot token — every test alert sends a real Telegram message to the user's real chat.
- Don't exercise Geofencing or background-location flows on the user's phone for verification — those mutate Android system state that's hard to roll back, and the worker chain can run unobserved after the verification loop ends.
- Don't run instrumented tests against the user's phone — they share the real DataStore + SharedPreferences + Keystore + Room database. A test wipe will erase the user's saved settings and bot config.

Production-state verification belongs on the **managed-device emulator** with a sandboxed DataStore/Keystore/Room and a Telegram test bot. Foreground manual smoke (open app, browse screens, look at Dashboard) on the user's phone without toggling monitoring or saving secrets is fine.

## Project rules

These are project rules — they apply to every contributor and live here in AGENTS.md, not in agent-private memory. Memory is reserved for genuine agent calibration ("how I as an agent talk to this user"), not durable rules about how the project is built.

### When initializing or auditing AGENTS.md, preserve curated grounding references

Don't drop the "Context7 library IDs" or "Source links" sections as "URLs rot" or "future Claude can find these." They directly serve the **Grounded** value. The IDs save a `resolve-library-id` round trip every session — they're project-specific cache, not generic workflow. The source links are the curated "where to RTFM first" list for this app's surface area (Telegram Bot API, Google Routes, Geofencing) with explicit warnings like "do not use `/tdlib/telegram-bot-api`." Stale-URL risk is handled by the protocol: re-resolve and update in the same change.

### YAML lists with leading-`:` values must use block form

Pre-commit's YAML parser sees `:` at the start of a flow-sequence element as starting a mapping and refuses to load the file. `pretty-format-yaml` strips redundant quotes, so `args: [--quiet, ":app:lintDebug"]` flips back to broken on every save. Resolutions, in order:

1. **Avoid the leading `:` entirely.** For Gradle in pre-commit, prefer the unqualified task name (`lintDebug`) over the qualified path (`:app:lintDebug`). Gradle scopes by subproject when invoked from there. Identical behavior in single-Android-module repos, cleaner config.
2. **If a leading `:` is unavoidable**, use **block** sequence form so `-` disambiguates the value as a string:
   ```yaml
   args:
   - --quiet
   - ":app:lintDebug"
   ```
3. Same trap applies to GitHub Actions `with:` blocks.

## Conventions

- Package namespace is `com.swayway` everywhere. `app/` is `applicationId = "com.swayway"`, `namespace = "com.swayway"`.
- Compile SDK 37.2, min/target SDK 37, **JDK 27 and Kotlin 2.5.0**. The Gradle daemon uses JDK 27 via [gradle/gradle-daemon-jvm.properties](gradle/gradle-daemon-jvm.properties), with Foojay provisioning if needed. Both modules target JVM 25 bytecode.
- Shared library and plugin aliases live in [gradle/libs.versions.toml](gradle/libs.versions.toml). Libraries and plugins used only by `:app` stay inline in [app/build.gradle.kts](app/build.gradle.kts) or the root plugin declaration, unless their version intentionally matches a cataloged `:common` version. Catalog aliases use the library family name used in code, not Maven group prefixes (`coroutines-*`, `serialization-*`).
- Domain data classes are `@Serializable` (kotlinx.serialization). DataStore stores them as JSON strings; Room stores via an entity adapter (`RouteSampleEntity.fromDomain`/`toDomain`).
- Both modules use **JUnit 6.1.3** (Jupiter) with `kotlin.test` assertions and `@ParameterizedTest` for table-driven cases. The version is BOM-managed: `testImplementation(platform(libs.junit.bom))` in each module, then individual artifacts without versions. `:common` runs on the JUnit Platform via Gradle's built-in support; `:app` instrumented tests run via `de.mannodermaus.android-junit` 2.0.2 with `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`. The plugin detects the JUnit 6 BOM and supplies the matching `-junit6` instrumentation bridge; its upstream Maven group retains the legacy `de.mannodermaus.junit5` namespace. Use the narrowest parameter source that fits, in this order: `@EnumSource` for enum cases, `@ValueSource` for **any single-valued case** (one scalar parameter — including a single string that the test parses internally), then `@CsvSource` for multiple scalar columns. Don't use `@MethodSource`; build richer objects inside the test from scalar inputs instead. Don't add new JUnit 4 infrastructure.
- Prefer `common/` JVM tests over instrumented tests when the logic can move into `common/` — that's the whole reason the module split exists.
- Use Kotlin idioms: concrete classes, data classes, sealed interfaces, enums. Add interfaces only at real substitution boundaries. Keep visibility narrow with `private`/`internal`.
- **Don't use `@Suppress` or `@SuppressLint`.** Lint and ktlint warnings exist to flag real risks; suppressing one papers over the symptom and trains future readers to ignore the warning class. If the rule is wrong for the file, fix the source instead — drop the unused parameter, restructure the `when`, surface the lint precondition as a runtime check (e.g. `GeofenceManager` returns a sealed `AddResult` so lint sees the permission gate without a suppression). If the rule is wrong for the project, change the project rule (in `detekt.yaml` / `.editorconfig`), not the call site.
- Use explicit result/error values for expected failures; keep API keys and bot tokens out of `toString`, equality-sensitive logs, and crash details.
- Keep ViewModels thin and repositories focused; pass their dependencies explicitly through constructors. `SwayWayGraph` owns shared application instances, including the Room database through its history repository; do not add a DI framework, service-locator access in business code, or repository-owned global singletons.
- Use standard ViewModel factories and the Android owner's ViewModel store; never construct an activity ViewModel directly in `onCreate`.
- Expose immutable UI state. Use `StateFlow` for screen state. One-off channels only when the event is truly one-off.
- Android permissions, notifications, DataStore, Keystore, geofencing, WorkManager, and Compose flows belong in `app/`.

## Hard constraints (project brief)

These cannot change without revisiting the project's identity:

- Kotlin, Jetpack Compose, Material 3, Gradle Kotlin DSL.
- Use official Android documentation for current APIs. Do not use deprecated APIs or old sample patterns when current guidance exists.
- Exactly two Gradle modules: `app` and `common`. Package namespace `com.swayway`.
- No backend, server auth, Cloud Run, OpenAPI, generated client, Hilt, Firebase, or sample/demo feature modules.
- Room only for route history; DataStore for configuration; Keystore-backed storage for secrets.
- Do not check in API keys, Telegram bot tokens, chat IDs, local properties, or generated route research exports.
- Prefer the simplest code that compiles over a broad architecture. Prefer fakeable boundaries and real tests over placeholder screens that only describe future behavior.

## Engineering values

Use these values as tie-breakers when generating or changing SwayWay code, in priority order. When values conflict, the earlier one wins. If two approaches satisfy the same value, choose the one easier to explain, with fewer moving parts and less hidden state.

**Simple > Minimal > Modular > Testable > Conventional > Modern > Declarative > Strict > Functional > Immutable > Stateless > Grounded**

1. **Simple** — straightforward control flow, explicit dependencies, code understood in one pass.
2. **Minimal** — smallest complete solution; delete rather than layer; avoid frameworks that don't clearly remove complexity.
3. **Modular** — one responsibility per module, small public APIs, high cohesion, low coupling, dependencies pointing inward.
4. **Testable** — if behavior is hard to test, simplify the design; pure tests first, fakes at boundaries, instrumentation only for platform behavior.
5. **Conventional** — follow Android, Kotlin, Gradle, and ecosystem defaults so the project reads like it belongs.
6. **Modern** — current stable Android and Kotlin APIs; avoid deprecated patterns and legacy samples.
7. **Declarative** — intent in typed data, configuration, and schemas; derive behavior from one source of truth.
8. **Strict** — parse inputs into valid domain types, make invalid states unrepresentable, fail fast at boundaries, surface errors explicitly.
9. **Functional** — pure decision logic in `common/`; side effects at Android, filesystem, and network edges.
10. **Immutable** — immutable values, atomic replacement, append-only records, single writer for mutable state.
11. **Stateless** — no hidden global state; durable facts live in DataStore, encrypted local storage, or app-private files.
12. **Grounded** — official documentation and current source links before adding APIs, dependencies, permissions, or background behavior.

## Future architecture moves

These are recorded as design intent so future work doesn't reinvent them. Don't speculatively implement; pick them up when the trigger lands.

- **Sealed `ConfigChange` events routed through `ConfigRepository.apply(change)`.** When the brief's fuller per-direction commute rules land (adaptive bounds, cooldowns, alert channels, and any richer rule fields on top of today's per-direction weekdays and time windows), replace scattered `viewModel.updateConfig(config.copy(...))` with a sealed `ConfigChange` (e.g. `ConfigureWeekdays(direction, days)`, `SetWatchWindow(direction, window)`, `SetAdaptiveBounds(direction, min, max)`) routed through one applier. Mirrors the `PipelineTransition` + `apply()` pattern from yehudav1: each variant declares its required fields non-nullable, dispatch is a single `when`, and the rule-evaluation logic in `:common` becomes JVM-testable without DataStore. Premature today (flat `AppConfig` and few call sites); load-bearing once full per-direction rules exist.
- **`fun interface` seams for Android-final types.** Wrap `SecretRepository` and `ConfigRepository`'s platform calls (Keystore, SharedPreferences, DataStore) behind small `fun interface SecretStore` / `fun interface ConfigStore` so `:common` can hold pure `RuleEvaluator` / `AlertDecider` services that are JVM-unit-testable. Bundle with the per-direction rules work above.

## References

### Context7 library IDs

Use these IDs before resolving libraries again. If an ID stops matching the current docs, resolve it again and update this section in the same change.

Android:
- Jetpack Compose: `/websites/developer_android_develop_ui_compose`
- Android Jetpack / AndroidX: `/git_android_googlesource_com/platform_frameworks_support`

Tooling:
- Kotlin formatter / ktfmt: `/facebook/ktfmt`
- Pre-commit hooks: `/pre-commit/pre-commit-hooks`

Testing:
- Robolectric: `/robolectric/robolectric`
- JUnit (current docs, presently 5.13.x — Context7's `current` channel doesn't track 6.x yet): `/websites/junit_current`
- JUnit 6 release notes + upgrade guide (use this for 6.x specifics — release notes live on the GitHub wiki): `/junit-team/junit-framework`

Not tracked yet; use Source Links below first, then resolve and add the ID here:
- Google Routes API.
- Telegram Bot API hosted contract. **Do not** use `/tdlib/telegram-bot-api` unless researching the self-hosted Bot API server implementation.
- Detekt.
- Retrofit.
- kotlinx.serialization.
- OkHttp.

### Source links

Bootstrap and templates:
- Create a new project with AI: https://developer.android.com/studio/gemini/create-a-new-project-with-ai
- Gemini in Android Studio: https://developer.android.com/studio/gemini
- Android Architecture Starter Templates: https://github.com/android/architecture-templates
- Android Studio templates: https://developer.android.com/studio/projects/templates
- Jetpack Compose quick start: https://developer.android.com/develop/ui/compose/setup
- Now in Android: https://github.com/android/nowinandroid
- Android Architecture Samples: https://github.com/android/architecture-samples

External APIs:
- Google Routes Compute Routes: https://developers.google.com/maps/documentation/routes/compute_route_directions
- Google Routes Compute Routes REST reference: https://developers.google.com/maps/documentation/routes/reference/rest/v2/TopLevel/computeRoutes
- Google Routes traffic model and future departure guidance: https://developers.google.com/maps/documentation/routes/traffic-model
- Google Maps Platform API key security: https://developers.google.com/maps/api-security-best-practices
- Google Maps Platform pricing: https://developers.google.com/maps/billing-and-pricing/pricing
- Telegram Bot API: https://core.telegram.org/bots/api

Android platform:
- Android Keystore: https://developer.android.com/privacy-and-security/keystore
- Background location: https://developer.android.com/develop/sensors-and-location/location/permissions/background
- Geofencing: https://developer.android.com/training/location/geofencing
- WorkManager: https://developer.android.com/guide/background/persistent/getting-started/define-work
- DataStore: https://developer.android.com/topic/libraries/architecture/datastore

Libraries and tooling:
- Retrofit: https://square.github.io/retrofit/
- kotlinx.serialization: https://github.com/Kotlin/kotlinx.serialization
- OkHttp: https://square.github.io/okhttp/
- pre-commit hooks: https://github.com/pre-commit/pre-commit-hooks
- Kotlin formatter pre-commit hooks: https://github.com/macisamuele/language-formatters-pre-commit-hooks
- Detekt: https://detekt.dev/

Testing:
- Local Android tests with Robolectric: https://developer.android.com/training/testing/local-tests/robolectric
- JUnit 6.1.2 release notes: https://docs.junit.org/6.1.2/release-notes.html#v6.1.2
- JUnit 6.0 upgrade guide: https://github.com/junit-team/junit-framework/wiki/Upgrading-to-JUnit-6.0
- Android JUnit plugin: https://github.com/mannodermaus/android-junit-framework
