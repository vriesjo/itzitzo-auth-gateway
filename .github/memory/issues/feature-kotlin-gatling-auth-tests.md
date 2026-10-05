# Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

- Status: In-progress
- Priority: P0

## Description

Create a new performance test module using the Gatling Kotlin DSL to exercise the critical authentication flows:
- POST /gateway/sign-up
- POST /gateway/verify
- POST /gateway/login

Tests must extract and reuse tokens/sessions, support parametrized injection profiles via environment/system properties, produce HTML reports, and integrate into CI so pipelines can fail on SLA violations.

## Background and Motivation

Authentication flows (signup → verify → login) are core to the gateway and must be validated under load. Adding Gatling tests in Kotlin aligns with the Kotlin/Spring stack and makes the scenarios readable and maintainable. CI integration enables performance regression detection and enforces SLA thresholds.

## Functional Requirements (FR)

| ID | Title | Description |
|----|-------|-------------|
| FR-01 | Kotlin Gatling test module | Add a performance/ module with Kotlin Gatling simulations for login, signup and verify flows. |
| FR-02 | Reusable feeders & helpers | Provide BaseSimulation, AuthFeeder, SessionHelper to manage base URL, user data, token extraction and session attributes. |
| FR-03 | Parametrized injection profiles | Support ramp, constant RPS, user counts and duration via env/system properties. |
| FR-04 | Assertions & SLA thresholds | Assert HTTP statuses and enforce performance thresholds (p95, p99, failure rate). CI must fail on violations. |
| FR-05 | CI Integration & reporting | Add Gradle tasks and CI steps to run Gatling headless, archive Gatling reports as artifacts. |

## Non-Functional Requirements (NFR)

| ID | Title | Description |
|----|-------|-------------|
| NFR-01 | Report generation | Produce Gatling HTML reports per run; store in artifact location for CI. |
| NFR-02 | Parametrization & reproducibility | Runs configurable via environment variables (e.g., GATLING_USERS, GATLING_RAMP, GATLING_RPS, GATLING_DURATION). |
| NFR-03 | CI gating | Pipeline must fail if thresholds violated; runtime should be headless and non-interactive. |
| NFR-04 | Minimal infra assumptions | Tests should be runnable locally and in CI without additional services except target API (mock/target host variable). |

## Acceptance Criteria & Test Scenarios (Gherkin)

Scenario: Signup flow (functional + performance)
Given a set of synthetic users from a feeder
When the user posts valid credentials to POST /gateway/sign-up
Then response status is 200 OK
And profile fields are present in response
Performance: during configured load, 95th percentile response time <= 800ms; failure rate < 1%

Scenario: Verify flow (functional + performance)
Given an unverified user created previously
When the user posts valid credentials to POST /gateway/verify
Then response status is 200 OK and user is marked verified
Performance: 95th percentile <= 700ms; failure rate < 1%

Scenario: Login flow (functional + performance)
Given a verified user
When the user posts valid credentials to POST /gateway/login
Then response status is 200 OK and a session token is returned and stored in session
Performance: 95th percentile <= 600ms; failure rate < 1%

> Note: The p95/p99/SLA numbers above are initial suggestions — make them configurable and evidence-driven.

## Technical Implementation Plan

High-level steps (subagents will own each subtask):

1. Setup module (subagent: setup-module)
   - Add new Gradle module at `performance/`.
   - Files to add: `performance/build.gradle.kts` (or `build.gradle`), `performance/src/test/kotlin/...`.
   - Add module entry in root `settings.gradle(.kts)`: include(":performance").
   - Create directory structure: `performance/src/test/kotlin/helpers` and `performance/src/test/kotlin/scenarios`.

2. Shared helpers (subagent: shared-helpers)
   - Add `BaseSimulation.kt`: common Gatling setup (baseUrl from env property), common HTTP protocol configuration, default headers.
   - Add `AuthFeeder.kt`: feeders for sign-up/login user data (CSV or in-memory feeder).
   - Add `SessionHelper.kt`: utility to extract tokens from responses and store to session attributes for chained requests.

3. Implement simulations (subagents: signup-scenario, verify-scenario, login-scenario)
   - `LoginSimulation.kt`, `SignupSimulation.kt`, `VerifySimulation.kt` each under `performance/src/test/kotlin/scenarios`.
   - Each simulation:
     - uses feeders
     - executes HTTP requests to endpoints
     - checks status codes, extracts token/session fields with `check` and JSONPath or regex
     - saves required session attributes for subsequent steps

4. Injection profiles & thresholds (subagent: injection-profiles)
   - Implement parameterized injection profiles using system/env properties:
     - users (GATLING_USERS), ramp (GATLING_RAMP), rps (GATLING_RPS), duration (GATLING_DURATION)
   - Define Gatling checks and set `setUp(...).protocols(httpProtocol).assertions(...)` with percentile and failure-rate checks.
   - Externalize default thresholds via project properties.

5. Local run instructions (subagent: local-run)
   - Document local run: `./gradlew :performance:gatlingRun -Dgatling.simulationClass=...` or Gradle task alias.
   - Provide smoke profile for quick verification (e.g., 10 users ramp 10s).

6. CI integration & reporting (subagent: ci-integration)
   - Add CI job step:
     - run Gradle for performance: `./gradlew :performance:gatlingRun -Dgatling.simulationClass=... -Dgatling.noReports=false -Dgatling.resultsFolder=build/reports/gatling`
   - Archive `build/reports/gatling` as artifact.
   - Make pipeline fail on non-zero exit (Gradle task should return non-zero when assertions fail); if Gradle plugin lacks that, add a post-run check to parse report metrics and fail on threshold violation.
   - For GitHub Actions: add step in `.github/workflows/ci.yml` under a performance job; store artifacts via `actions/upload-artifact`.
   - For Tekton: create task to run Gradle and upload artifacts to workspace.

## Required Files & Example Paths

- performance/
  - performance/build.gradle.kts (or build.gradle)
  - include in root `settings.gradle(.kts)`
  - performance/src/test/kotlin/helpers/BaseSimulation.kt
  - performance/src/test/kotlin/helpers/AuthFeeder.kt
  - performance/src/test/kotlin/helpers/SessionHelper.kt
  - performance/src/test/kotlin/scenarios/SignupSimulation.kt
  - performance/src/test/kotlin/scenarios/VerifySimulation.kt
  - performance/src/test/kotlin/scenarios/LoginSimulation.kt
  - performance/README.md (run instructions)

## Gradle changes & dependencies

- Add module to root settings:
  - `include(":performance")`
- `performance/build.gradle(.kts)` should declare:
  - Apply Kotlin JVM plugin (kotlin("jvm"))
  - Apply Gatling Gradle plugin (e.g., `id("io.gatling.gradle") version "<plugin-version>"`) or configure Gatling via dependencies/tasks
  - Dependencies (suggested):
    - `implementation("org.jetbrains.kotlin:kotlin-stdlib")`
    - `testImplementation("io.gatling:gatling-core:${gatlingVersion}")`
    - `testImplementation("io.gatling:gatling-http:${gatlingVersion}")`
    - `testImplementation("io.gatling.highcharts:gatling-charts-highcharts:${gatlingVersion}")`
- Use project conventions for versions and plugin compatibility.

## CI Integration Steps (concrete)

- GitHub Actions:
  - Add a new job "performance" or add step to existing pipeline:
    - Checkout code
    - Set up JDK matching project
    - Run `./gradlew :performance:gatlingRun -Dgatling.simulationClass=package.scenarios.SignupSimulation -DGATLING_USERS=${{ env.GATLING_USERS }} ...`
    - Archive artifacts: upload `build/reports/gatling/**` with `actions/upload-artifact`
  - Ensure job runs after deployment to an environment or against a test endpoint (set `GATLING_BASE_URL`).

- Tekton:
  - Add a task that runs the Gradle command, persists reports to workspace, and stores artifacts using cluster storage or pushes to artifact store.

## Checklist of subtasks (one per subtask, for subagents)
- [ ] setup-module: create performance module, add to settings.gradle, add build file
- [ ] shared-helpers: implement BaseSimulation.kt, AuthFeeder.kt, SessionHelper.kt
- [ ] signup-scenario: implement SignupSimulation.kt with checks and token extraction
- [ ] verify-scenario: implement VerifySimulation.kt with checks and session handling
- [ ] login-scenario: implement LoginSimulation.kt with token extraction and session assertions
- [ ] injection-profiles: implement externalized injection profiles and assertions/thresholds
- [ ] local-run: document local run steps and smoke profile in performance/README.md
- [ ] ci-integration: add CI job/steps to run performance tests and archive reports
- [ ] docs-lessons: add lessons entry in .github/memory/tasks/lessons/lessons.md

## Memory updates required

1. `.github/memory/requirements-specification.md`
   - Status for this feature is already `In-progress` (if not, update it to `In-progress`).
2. `.github/memory/active-context.md`
   - Append an active context entry referencing this feature (see suggested block below).

## Suggested active-context block to append

```
## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows
- Reference: .github/memory/requirements-specification.md##Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

### Steps worked on
- Created this issue and technical plan
- Scanned requirements-specification.md, scenarios.md, architecture.md

### Next possible steps (suggestions)
- Implement `performance/` module and shared helpers
- Implement scenario simulations and integrate into CI
```

## Suggested lessons to add to `.github/memory/tasks/lessons/lessons.md` after implementation
- How to run Gatling locally and in CI (commands, flags, common env vars).
- How to interpret Gatling HTML report and map metrics to system health.
- Troubleshooting token/session extraction failures in simulations.
- Best practices for feeders and for keeping test data idempotent.

---

*This issue was generated following the repository AGENTS.md rules and the Plan subagent. Next steps: create subagents for each checklist item and start implementing the module and tests.*

