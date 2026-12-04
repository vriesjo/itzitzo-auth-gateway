# Active Context

This file is the in-progress handoff. It lists only features whose status in [specifications.md](../context/specifications.md) is `In-progress`. Finished features stay in that specification.

## Feature: Protect the JWT public-key endpoint with HTTP Basic

- Reference: [specifications.md](../context/specifications.md#feature-protect-the-jwt-public-key-endpoint-with-http-basic)
- Scenario: [Scenario 8](../context/scenarios.md#scenario-8-retrieve-jwt-public-key)
- Issue: [feature-protect-public-key-basic-auth.md](issues/feature-protect-public-key-basic-auth.md)
- Plan: [plans/protect-public-key-basic-auth.plan.md](../context/plans/protect-public-key-basic-auth.plan.md)
- Status: In-progress

### Steps worked on

- Approved the plan and the feature specification. Priority stays unset.
- Added a WebFlux security chain that requires HTTP Basic only for `GET /gateway/session/public-key`. Credentials are `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. A blank value fails startup.
- The access log no longer includes the `Authorization` header.
- `:service:ktlintCheck` passed. Focused session, authenticator, and security tests passed. The gateway integration test did not start because Docker is not available.

### Next possible steps (suggestions)

- Review the change and mark the feature `Done` when the behavior is accepted. Set `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD` before starting the service or the cluster pod.

## Feature: Align the Hilla UI with the browser flows

- Reference: [specifications.md](../context/specifications.md#feature-align-the-hilla-ui-with-the-browser-flows)
- Scenario: [Scenario 11](../context/scenarios.md#scenario-11-hilla-user-screens)
- Issue: [feature-align-hilla-browser-flows.md](issues/feature-align-hilla-browser-flows.md)
- Plan: [plans/align-hilla-browser-flows.plan.md](../context/plans/align-hilla-browser-flows.plan.md)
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

- Reference: [specifications.md](../context/specifications.md#feature-adopt-virtual-threads-via-coroutine-offloading-for-blocking-persistence-paths)
- Issue: [feature-virtual-threads-blocking-persistence.md](issues/feature-virtual-threads-blocking-persistence.md)
- Status: In-progress

### Steps worked on

- Reviewed AGENTS guidance, lessons, the specification, architecture, scenarios, existing feature issues, and relevant WebFlux, session, and repository source paths.
- Completed repository-wide impact analysis for virtual-thread adoption in the current WebFlux and blocking JDBC mixed model.
- Confirmed feature decisions with the user: priority `P1`, and scope limited to phase 1 (keep WebFlux and the gateway, coroutine-first virtual-thread offloading, unchanged API contracts).
- Prepared and synchronized the feature in [specifications.md](../context/specifications.md) and [feature-virtual-threads-blocking-persistence.md](issues/feature-virtual-threads-blocking-persistence.md).
- Moved the feature status to `In-progress` and started implementation from the issue document.
- Added a shared `vtDispatcher` bean backed by virtual threads and injected it into request-path services that touch blocking persistence.
- Offloaded blocking user repository calls with coroutine boundaries (`withContext(vtDispatcher)`) in `UserService` and `SessionService.rotateTokens`.
- Converted user controller and service request-path methods to a coroutine `suspend` flow while keeping endpoint routes and payload contracts unchanged.
- Removed the unmanaged request-path `subscribe()` side effect in the login flow and replaced it with structured suspension (`awaitSingleOrNull`).
- Verified style and behavior with `./gradlew --no-daemon :service:ktlintCheck :service:test` (successful).

### Next possible steps (suggestions)

- Review whether the feature can be moved to `Done` in [specifications.md](../context/specifications.md) after stakeholder validation of the migration scope. FR-05 is still open.
- Add focused thread-observability assertions to prove blocking repository calls do not run on the event loop under load.

## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

- Reference: [specifications.md](../context/specifications.md#feature-implement-kotlin-gatling-tests-for-the-login-verify-and-signup-flows)
- Scenarios: [Scenario 1](../context/scenarios.md#scenario-1-user-login), [Scenario 2](../context/scenarios.md#scenario-2-user-signup), [Scenario 3](../context/scenarios.md#scenario-3-verify-account)
- Issue: [feature-kotlin-gatling-auth-tests.md](issues/feature-kotlin-gatling-auth-tests.md)
- Status: In-progress

### Steps worked on

- Created the issue and technical plan at [feature-kotlin-gatling-auth-tests.md](issues/feature-kotlin-gatling-auth-tests.md).
- Scanned [specifications.md](../context/specifications.md), [scenarios.md](../context/scenarios.md), and [architecture.md](../context/architecture.md) for the authentication flows and the performance testing needs.
- Added the `performance/` Gradle module with Gatling Kotlin simulations for signup, verify, and login.
- Implemented shared helpers (`BaseSimulation`, `AuthFeeder`, `SessionHelper`) with an environment- and system-driven load profile and SLA thresholds.
- Added the Tekton task `cicd/tekton/task-gradle-performance.yaml` and wired a pipeline step to run Gatling and persist the HTML report.

### Next possible steps (suggestions)

- Run the performance task against a reachable test endpoint to calibrate the default SLA thresholds with real baseline metrics.
- Extend Tekton artifact publication if a dedicated artifact store path or convention is introduced.
