# Active Context

This file is the in-progress handoff. It lists only features whose status in [docs/specification.md](../../docs/specification.md) is `In-progress`. Finished features stay in that specification.

## Feature: Align the Hilla UI with the browser flows

- Reference: [docs/specification.md](../../docs/specification.md#feature-align-the-hilla-ui-with-the-browser-flows)
- Scenario: [Scenario 11](../../docs/scenarios.md#scenario-11-hilla-user-screens)
- Issue: [feature-align-hilla-browser-flows.md](issues/feature-align-hilla-browser-flows.md)
- Plan: [.cursor/plans/align-hilla-browser-flows.plan.md](../../.cursor/plans/align-hilla-browser-flows.plan.md)
- Status: In-progress

### Steps worked on

- Compared the Hilla screens with Scenarios 1, 2, 3, 4, and 11. Signup and verify reach the gateway. Login sends a plain password and drops `cookie-session` on the server-side client. Logout has no screen.
- Approved the plan to make the UI a browser client of the existing gateway contracts.
- Wrote the feature issue, updated Scenario 11, and added the specification entry.
- Implemented Base64 login, cookie forwarding, signup and verify navigation, layout logout, and the public route permit. Removed the unused Flow route `/sign-up`.
- `:ui:ktlintCheck` and `:ui:test` cover the adapter contract.

### Next possible steps (suggestions)

- With the UI and gateway running, sign up, follow verify inside the SPA, log in, and log out. Confirm the browser stored `cookie-session` for the UI host.

## Feature: Adopt Virtual Threads via Coroutine Offloading for Blocking Persistence Paths

- Reference: [docs/specification.md](../../docs/specification.md#feature-adopt-virtual-threads-via-coroutine-offloading-for-blocking-persistence-paths)
- Issue: [feature-virtual-threads-blocking-persistence.md](issues/feature-virtual-threads-blocking-persistence.md)
- Status: In-progress

### Steps worked on

- Reviewed AGENTS guidance, lessons, the specification, architecture, scenarios, existing feature issues, and relevant WebFlux, session, and repository source paths.
- Completed repository-wide impact analysis for virtual-thread adoption in the current WebFlux and blocking JDBC mixed model.
- Confirmed feature decisions with the user: priority `P1`, and scope limited to phase 1 (keep WebFlux and the gateway, coroutine-first virtual-thread offloading, unchanged API contracts).
- Prepared and synchronized the feature in [docs/specification.md](../../docs/specification.md) and [feature-virtual-threads-blocking-persistence.md](issues/feature-virtual-threads-blocking-persistence.md).
- Moved the feature status to `In-progress` and started implementation from the issue document.
- Added a shared `vtDispatcher` bean backed by virtual threads and injected it into request-path services that touch blocking persistence.
- Offloaded blocking user repository calls with coroutine boundaries (`withContext(vtDispatcher)`) in `UserService` and `SessionService.rotateTokens`.
- Converted user controller and service request-path methods to a coroutine `suspend` flow while keeping endpoint routes and payload contracts unchanged.
- Removed the unmanaged request-path `subscribe()` side effect in the login flow and replaced it with structured suspension (`awaitSingleOrNull`).
- Verified style and behavior with `./gradlew --no-daemon :service:ktlintCheck :service:test` (successful).

### Next possible steps (suggestions)

- Review whether the feature can be moved to `Done` in [docs/specification.md](../../docs/specification.md) after stakeholder validation of the migration scope. FR-05 is still open.
- Add focused thread-observability assertions to prove blocking repository calls do not run on the event loop under load.

## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

- Reference: [docs/specification.md](../../docs/specification.md#feature-implement-kotlin-gatling-tests-for-the-login-verify-and-signup-flows)
- Scenarios: [Scenario 1](../../docs/scenarios.md#scenario-1-user-login), [Scenario 2](../../docs/scenarios.md#scenario-2-user-signup), [Scenario 3](../../docs/scenarios.md#scenario-3-verify-account)
- Issue: [feature-kotlin-gatling-auth-tests.md](issues/feature-kotlin-gatling-auth-tests.md)
- Status: In-progress

### Steps worked on

- Created the issue and technical plan at [feature-kotlin-gatling-auth-tests.md](issues/feature-kotlin-gatling-auth-tests.md).
- Scanned [docs/specification.md](../../docs/specification.md), [docs/scenarios.md](../../docs/scenarios.md), and [docs/architecture.md](../../docs/architecture.md) for the authentication flows and the performance testing needs.
- Added the `performance/` Gradle module with Gatling Kotlin simulations for signup, verify, and login.
- Implemented shared helpers (`BaseSimulation`, `AuthFeeder`, `SessionHelper`) with an environment- and system-driven load profile and SLA thresholds.
- Added the Tekton task `cicd/tekton/task-gradle-performance.yaml` and wired a pipeline step to run Gatling and persist the HTML report.

### Next possible steps (suggestions)

- Run the performance task against a reachable test endpoint to calibrate the default SLA thresholds with real baseline metrics.
- Extend Tekton artifact publication if a dedicated artifact store path or convention is introduced.
