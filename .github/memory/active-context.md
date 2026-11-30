# Active Context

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

## Feature: Use a local Ollama model for MCP chat

- Reference: [docs/specification.md](../../docs/specification.md#feature-use-a-local-ollama-model-for-mcp-chat)
- Scenarios: [Scenario 13](../../docs/scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool), [Scenario 12](../../docs/scenarios.md#scenario-12-call-a-stockio-mcp-tool)
- Issue: [feature-ollama-mcp-chat.md](issues/feature-ollama-mcp-chat.md)
- Plan: [.cursor/plans/ollama-chat-model.plan.md](../../.cursor/plans/ollama-chat-model.plan.md)
- Status: Done

### Steps worked on

- Approved the plan to replace the OpenAI chat model with local Ollama.
- Implemented that plan before this feature approval, because the plan was approved for implementation in the same pass.
- Approved the feature in [feature-ollama-mcp-chat.md](issues/feature-ollama-mcp-chat.md). The code already matched it.
- Updated Scenario 13, the architecture chat notes, and the specification. Host-matched MCP calls stay on `McpSyncClient`.
- Replaced the OpenAI starter with the Ollama starter. `application.yaml` points chat at `http://localhost:11434` and `llama3.1`, and no longer stores an API key.
- `:service:ktlintCheck`, `McpChatControllerTest`, and `McpToolGatewayFilterTest` passed without a running model.

### Next possible steps (suggestions)

- Rotate the OpenAI key that was previously committed. Removing it from `application.yaml` does not remove it from git history.
- With `ollama serve`, `ollama pull llama3.1`, and Stockio on port 9090, post a prompt to `/gateway/mcp/chat` and confirm the model can call a tool.

## Feature: Separate browser sessions from machine tokens

- Reference: [docs/specification.md](../../docs/specification.md#feature-separate-browser-sessions-from-machine-tokens)
- Scenarios: [Scenario 1](../../docs/scenarios.md#scenario-1-user-login), [Scenario 2](../../docs/scenarios.md#scenario-2-user-signup), [Scenario 3](../../docs/scenarios.md#scenario-3-verify-account), [Scenario 4](../../docs/scenarios.md#scenario-4-user-logout), [Scenario 10](../../docs/scenarios.md#scenario-10-forward-a-host-matched-http-request), [Scenario 17](../../docs/scenarios.md#scenario-17-issue-a-machine-access-token)
- Issue: [feature-separate-browser-sessions-from-machine-tokens.md](issues/feature-separate-browser-sessions-from-machine-tokens.md)
- Plan: [.cursor/plans/separate-machine-to-machine-spa-webapp-flow-concerns.md](../../.cursor/plans/separate-machine-to-machine-spa-webapp-flow-concerns.md)
- Status: Done

### Steps worked on

- Approved the plan that splits browser cookie sessions from machine bearer tokens.
- Wrote the feature issue, updated Scenarios 1, 2, 3, 4, 10, 11, 12, 13, and 14, added Scenario 17, and added the specification entry.
- Approved the feature and implemented FR-01 through FR-09.
- `:service:test` passed. `:ui:compileKotlin` and `:performance:compileTestKotlin` passed. `docs/architecture.md` now describes the split.

### Next possible steps (suggestions)

- Run the Gatling signup, verify, and login simulations against a live gateway when a load target is available.

## Feature: Export controller call telemetry

- Reference: [docs/specification.md](../../docs/specification.md#feature-export-controller-call-telemetry)
- Scenario: [Scenario 16](../../docs/scenarios.md#scenario-16-export-a-controller-call-as-opentelemetry-signals)
- Issue: [feature-export-controller-call-telemetry.md](issues/feature-export-controller-call-telemetry.md)
- Plan: [.cursor/plans/export-to-obseye.plan.md](../../.cursor/plans/export-to-obseye.plan.md)
- Status: Done

### Steps worked on

- Approved the plan for manual OpenTelemetry spans on the controller, service, and repository chain, a file-exporting collector, and Prometheus.
- Wrote the feature issue, Scenario 16, and the specification entry.
- Added a manual OpenTelemetry SDK, spans on the controller, service, jOOQ, and awaited Redis calls, a Logback OTLP appender, and the local collector and Prometheus Compose services.
- The OpenTelemetry Kotlin extension 1.68 does not compile on Kotlin 2.2, so `Span.asContextElement()` is implemented in the service.
- `:service:ktlintCheck` and `:service:test` passed. FR-01 through FR-07 are implemented.
- Approved the plan to export collector logs to obseye Loki and traces to a Tempo endpoint. obseye itself is a later plan.
- Extended the same feature, Scenario 16, and the specification with FR-08 and FR-09.
- Added `otlp_http/loki` and `otlp_http/tempo` beside the file exporter, and `host.docker.internal` on the collector service. Collector `validate` and Compose config succeeded. The architecture telemetry bullet now names both exporters.

### Next possible steps (suggestions)

- With `make up` and obseye Loki on port 3100, post a login and confirm the log line arrives in Loki and the JSON file still has the trace. Tempo retries until the obseye plan publishes OTLP HTTP on host port 4418.

## Feature: Introduce ktlint static analysis

- Reference: [docs/specification.md](../../docs/specification.md#feature-introduce-ktlint-static-analysis)
- Scenario: [Scenario 15](../../docs/scenarios.md#scenario-15-check-kotlin-style-with-ktlint)
- Issue: [feature-introduce-ktlint-static-analysis.md](issues/feature-introduce-ktlint-static-analysis.md)
- Plan: [.cursor/plans/harden-ktlint-setup.plan.md](../../.cursor/plans/harden-ktlint-setup.plan.md)
- Status: Done

### Steps worked on

- Compared the current Gradle ktlint 13.1.0 setup with stockio's plugin 14.2.0, EditorConfig, and generated-source exclusion.
- Wrote the approved feature issue, Scenario 15, and the specification entry.
- Applied plugin 14.2.0, the stockio Kotlin EditorConfig, and jOOQ exclusion. Formatted the Kotlin files ktlint could not leave as they were, including renaming `AuthGatewayException.kt`.
- CI runs `ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. Build, test, and security stay manual.
- `./gradlew ktlintCheck` passed. Kotlin compilation passed for api, service, ui, and performance. `:service:ktlintCheck --dry-run` does not run `jooqCodegen`.

### Next possible steps (suggestions)

- None for this feature.

## Feature: Read the Redis session for a cookie

- Reference: [docs/specification.md](../../docs/specification.md#feature-read-the-redis-session-for-a-cookie)
- Scenario: [Scenario 14](../../docs/scenarios.md#scenario-14-read-the-redis-session-for-a-cookie)
- Issue: [feature-read-redis-session.md](issues/feature-read-redis-session.md)
- Status: Done

### Steps worked on

- Added `GET /gateway/session`, which reads the `cookie-session` cookie and returns the deserialized Redis `SessionDetails`.
- `SessionCookieFilter` skips that path so a missing document is HTTP 404 and a missing cookie is HTTP 400.
- Covered the controller statuses, the Redis key, and the filter skip.

### Next possible steps (suggestions)

- None for this feature.

Tell us what is the current active context for the agent. This should include:
- Reference to the feature definition in `.github/memory/requirements-specification.md` in the `## Feature` section.
- Steps worked on, including brief summary of the AGENTS.md `Workflow orchestration` routine in the `### Steps worked on` section.
- If you have any suggestions for next steps, add them in the `### Next possible steps (suggestions)` section.

## Feature: Adopt Virtual Threads via Coroutine Offloading for Blocking Persistence Paths
- Reference: `.github/memory/requirements-specification.md`##Feature: Adopt Virtual Threads via Coroutine Offloading for Blocking Persistence Paths

### Steps worked on
- Reviewed AGENTS guidance, lessons, requirements, architecture, scenarios, existing feature issues, and relevant WebFlux/session/repository source paths.
- Completed repository-wide impact analysis for virtual-thread adoption in the current WebFlux + blocking JDBC mixed model.
- Confirmed feature decisions with user: Priority `P1`, and scope limited to Phase 1 (keep WebFlux/Gateway, coroutine-first virtual-thread offloading, unchanged API contracts).
- Prepared and synchronized feature specification entries in requirements and issue documents:
  - `.github/memory/requirements-specification.md`
  - `.github/memory/issues/feature-virtual-threads-blocking-persistence.md`
- Moved feature status to `In-progress` and started implementation from `.github/memory/issues/feature-virtual-threads-blocking-persistence.md`.
- Added shared `vtDispatcher` bean backed by virtual threads and injected it into request-path services that touch blocking persistence.
- Offloaded blocking user repository calls with coroutine boundaries (`withContext(vtDispatcher)`) in `UserService` and `SessionService.rotateTokens`.
- Converted user controller/service request-path methods to coroutine `suspend` flow while keeping endpoint routes and payload contracts unchanged.
- Removed unmanaged request-path `subscribe()` side-effect in login flow and replaced it with structured suspension (`awaitSingleOrNull`).
- Verified style and behavior with `./gradlew --no-daemon :service:ktlintCheck :service:test` (successful).

### Next possible steps (suggestions)
- Review whether the feature can be moved to `Done` in requirements after stakeholder validation of migration scope.
- Add focused thread-observability assertions (if desired) to prove no event-loop execution for blocking repository calls under load.

## Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair
- Reference: [docs/specification.md](../../docs/specification.md#feature-switch-from-symmetric-secretkey-used-for-signing-and-verifying-to-an-asymmetric-secretkey-pair)
- Status: Done

### Steps worked on
- Created issue for Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair, including FR, NFR, plan, and architectural context.
- Implemented RS256 JWT signing/verification using RSA private/public keys in `JwtTokenProvider`.
- Updated session public key endpoint flow to return PEM-formatted public key only.
- Added/updated focused tests for asymmetric JWT behavior and public key exposure.
- Reconciled `docs/architecture.md`, `docs/scenarios.md`, and `docs/specification.md` with the implemented RS256 flow. Specification status is Done.

### Next possible steps (suggestions)
- None for this feature. Token lifetime is documented in `docs/architecture.md` and is separate from the signing algorithm.

## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows
- Reference: .github/memory/requirements-specification.md##Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

### Steps worked on
- Created issue and technical plan at `.github/memory/issues/feature-kotlin-gatling-auth-tests.md`.
- Scanned `requirements-specification.md`, `scenarios.md`, and `architecture.md` for authentication flows and performance testing needs.
- Added new `performance/` Gradle module with Gatling Kotlin simulations for signup, verify, and login.
- Implemented shared helpers (`BaseSimulation`, `AuthFeeder`, `SessionHelper`) with env/system-driven load profile and SLA thresholds.
- Added Tekton CI integration (`task-gradle-performance.yaml`) and wired pipeline step to run Gatling and persist HTML report artifacts.

### Next possible steps (suggestions)
- Run the performance task against a reachable test endpoint to calibrate default SLA thresholds with real baseline metrics.
- Extend Tekton artifact publication if a dedicated artifact store path/convention is introduced.

## Feature: Switchable User Repository Implementations
- Reference: `.github/memory/requirements-specification.md`##Feature: Switchable User Repository Implementations

### Steps worked on
- Reviewed the requirements, issue plan, active context, architecture, scenarios, lessons, relevant persistence source, tests, configuration, and current worktree changes.
- Recreated the feature issue document after it was no longer present in the worktree.
- Set the feature status to In-progress and updated this active context before code changes, following the root `AGENTS.md` pre-execution steps.
- Refactored the `UserRepository` contract and `UserQuery` types to persistence-neutral models and query types.
- Implemented both `UserJooqRepository` and `UserHibernateRepository` adapters over the same operations (create, delete, verify, lookup, filtering, count, pagination) and wired runtime selection with `user.repository.type` defaulting to `jooq`.
- Added adapter behavior tests (jOOQ and Hibernate slices) and repository-selection property tests including invalid value failure behavior.

### Next possible steps (suggestions)
- Resolve unrelated baseline test failures (`GatewayForwardFilterIntegrationTest`, `RedisSessionRepositoryTest`) before broad green builds.

## Feature: Switchable User Repository Implementations

- Status: Done
- Priority: P1
- Context: The service currently relies on a jOOQ-backed user repository. Supporting a Hibernate/JPA implementation will allow the persistence technology to be selected through runtime configuration, while keeping application services independent of either persistence framework.

## Functional Requirements (FR)

| ID | Title | Description |
|----|-------|-------------|
| FR-01 | Persistence-neutral user repository port | Refactor the shared `UserRepository` contract and its query/model types so they do not expose jOOQ-generated records, jOOQ conditions, or other persistence-specific types. |
| FR-02 | Multiple repository adapters | Provide jOOQ and Hibernate/JPA adapters that implement the same user operations, including create, delete, verification, lookup, filtering, counting, and pagination. |
| FR-03 | Runtime repository selection | Select exactly one adapter using Spring runtime configuration. Keep jOOQ as the default for existing deployments, support an explicit Hibernate/JPA choice, and fail clearly for an unsupported selection value. |
| FR-04 | Consistent repository behavior | Preserve the existing user query semantics and result behavior across both adapters so callers do not need implementation-specific branches. |

### Plan

1. Introduce persistence-neutral user and query types, then refactor `UserRepository`, `UserQuery`, and service callers to use them instead of jOOQ records, conditions, and generated table fields.
2. Update the jOOQ adapter to implement the persistence-neutral contract without changing the current default behavior.
3. Add Hibernate/JPA persistence dependencies and user entity mappings for the existing users table, then implement the same repository operations using Hibernate/JPA.
4. Configure mutually exclusive Spring repository beans using a runtime property (for example, `user.repository.type=jooq|hibernate`), with jOOQ as the default and invalid values rejected clearly.
5. Add focused repository behavior tests for both adapters and configuration tests for default, explicit Hibernate/JPA selection, and invalid selection.

## Non-Functional Requirements (NFR)

Not yet
