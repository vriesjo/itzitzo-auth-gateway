# Requirements Specification

Each feature records the requirements the implementation has to meet.

A feature has:

- Status: Draft / Approved / In-progress / Done
- Priority: P0 - Critical / P1 - High / P2 - Low
- Context: what the feature is for

Functional requirements use stable `FR-01`, `FR-02`, ... identifiers. Behavior for the implemented flows is in [scenarios.md](./scenarios.md). The system map is in [architecture.md](./architecture.md).

## Feature: Verify endpoint

- Status: Done
- Priority: P0
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: user verification
- Context: After signup, the user can verify the unverified account through `POST /gateway/verify`.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | After signup the user should be able to verify the created unverified account | After signup the user should be able to verify the created unverified account. See [Scenario 3: Verify account](./scenarios.md#scenario-3-verify-account). |

### Non-functional requirements (NFR)

Not yet

### Resources

- [Scenario 3: Verify account](./scenarios.md#scenario-3-verify-account)

## Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair

- Status: Done
- Priority: P0
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: JWT signing
- Context: Gateway-issued JWTs are signed with an RSA private key (RS256). Callers verify them with the public key from `GET /gateway/session/public-key`. This replaces symmetric HS256 signing.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Asymmetric JWT Signing (Cognito-style) | Switch to RS256 (or ES256) for JWTs. The server signs tokens with a private key and exposes only the public key for verification (e.g., via /gateway/session/public-key). This mirrors Cognito’s approach and is secure for distributed verification. Follow the plan below. |

### Plan

1. Generate an RSA key pair (private/public) and store securely (e.g., environment variables for now).
2. Update the JWT library and config to use RS256 for signing (private key) and verification (public key).
3. Sign JWTs with the private key in `JwtTokenProvider`.
4. Expose only the public key via `SessionService.getPublicKey`.
5. `GET /gateway/session/public-key` returns only the public key.

`JwtTokenProvider` signs with RS256 and a PKCS#8 private key from `JWT_PRIVATE_KEY_BASE64`. `SessionController` returns the PEM public key. Access-token lifetime is 10 seconds in `createToken` and is described in [architecture.md](./architecture.md#session-cookie-and-tokens). That lifetime is outside this feature's requirements. There is no key pool and no rotation.

### Non-functional requirements (NFR)

Not yet

### Resources

- [Scenario 1: User login](./scenarios.md#scenario-1-user-login)
- [Scenario 8: Retrieve JWT public key](./scenarios.md#scenario-8-retrieve-jwt-public-key)
- [Scenario 9: Verify a bearer token](./scenarios.md#scenario-9-verify-a-bearer-token)

## Feature: Adopt Virtual Threads via Coroutine Offloading for Blocking Persistence Paths

- Status: In-progress
- Priority: P1
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: request-path threading
- Context: The gateway runs on WebFlux/Netty and uses blocking JDBC (jOOQ or Hibernate). Blocking repository work is offloaded onto a virtual-thread dispatcher so it does not run on the Netty event loop. REST paths and response contracts stay as they are.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Shared virtual-thread coroutine dispatcher | Provide one shared coroutine dispatcher backed by Java virtual threads for blocking persistence offloading. |
| FR-02 | Offload blocking repository calls from request paths | Ensure blocking PostgreSQL repository operations used during request handling are executed through coroutine offloading (`withContext(vtDispatcher)` or equivalent bridge), not on Netty event-loop threads. |
| FR-03 | Preserve current external API behavior | Keep existing REST endpoints, gateway routing behavior, and response contracts unchanged while introducing virtual-thread offloading internally. |
| FR-04 | Remove unsafe async/blocking anti-patterns | Remove fire-and-forget request-path side effects (for example unmanaged `subscribe()` in service logic) and prohibit `runBlocking` in request execution paths. |
| FR-05 | Verify thread-model safety and regression risk | Add focused tests/observability checks demonstrating request-path blocking work is offloaded and does not regress functional behavior or key latency/error expectations. |

### Plan

1. Add a virtual-thread-backed coroutine dispatcher bean and wire it as the standard dispatcher for blocking persistence sections.
2. Trace user/session request flows that currently touch blocking repositories and refactor them to coroutine-first offloading boundaries while preserving controller contracts.
3. Replace unmanaged async usage in request paths (for example service-level fire-and-forget subscription) with structured coroutine/reactive composition.
4. Add guardrails/documentation in code and tests to prevent `runBlocking` use on request paths.
5. Add focused integration/behavior checks plus lightweight observability assertions that confirm offloading behavior and no API contract regression.

`Application` exposes `vtDispatcher` from `Executors.newVirtualThreadPerTaskExecutor`. `UserService` repository calls and the user lookup in `SessionService.rotateTokens` use `withContext(vtDispatcher)`. Login saves the Redis session with `awaitSingleOrNull` instead of an unmanaged `subscribe()`. `runBlocking` remains in tests only. FR-05 is still open: there is no test or metric that asserts repository work is off the event loop. Status stays In-progress until that check exists.

### Non-functional requirements (NFR)

Not yet

### Resources

- [architecture.md](./architecture.md#design-patterns)

## Feature: Switchable User Repository Implementations

- Status: Done
- Priority: P1
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: user persistence
- Context: `UserRepository` has a jOOQ adapter and a Hibernate/JPA adapter. `user.repository.type` selects one at startup. jOOQ is the default. Services depend on the port, not on either framework.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Persistence-neutral user repository port | Refactor the shared `UserRepository` contract and its query/model types so they do not expose jOOQ-generated records, jOOQ conditions, or other persistence-specific types. |
| FR-02 | Multiple repository adapters | Provide jOOQ and Hibernate/JPA adapters that implement the same user operations, including create, delete, verification, lookup, filtering, counting, and pagination. |
| FR-03 | Runtime repository selection | Select exactly one adapter using Spring runtime configuration. Keep jOOQ as the default for existing deployments, support an explicit Hibernate/JPA choice, and fail clearly for an unsupported selection value. |
| FR-04 | Consistent repository behavior | Preserve the existing user query semantics and result behavior across both adapters so callers do not need implementation-specific branches. |

### Plan

1. Introduce persistence-neutral user and query types, then refactor `UserRepository`, `UserQuery`, and service callers to use them instead of jOOQ records, conditions, and generated table fields.
2. Update the jOOQ adapter to implement the persistence-neutral contract without changing the current default behavior.
3. Add Hibernate/JPA persistence dependencies and user entity mappings for the existing users table, then implement the same repository operations using Hibernate/JPA.
4. Configure mutually exclusive Spring repository beans using a runtime property (`user.repository.type=jooq|hibernate`), with jOOQ as the default and invalid values rejected clearly.
5. Add focused repository behavior tests for both adapters and configuration tests for default, explicit Hibernate/JPA selection, and invalid selection.

`UserJooqRepository` is active when `user.repository.type` is `jooq` or missing. `UserHibernateRepository` is active when the value is `hibernate`. `UserRepositoryTypeConfiguration` rejects any other value at startup. Adapter and configuration tests live under `service/src/test/kotlin/nl/itzitzo/auth/gateway/user/`.

### Non-functional requirements (NFR)

Not yet

### Resources

- [Scenario 6: Get users by verification status](./scenarios.md#scenario-6-get-users-by-verification-status)
- [Scenario 7: Get user summary](./scenarios.md#scenario-7-get-user-summary)

## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

- Status: In-progress
- Priority: P0
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: performance tests
- Context: A `performance/` Gradle module contains Gatling Kotlin simulations for login, signup, and verify. Tekton can run one simulation and keep the HTML report. GitHub Actions does not run Gatling. A calibrated smoke run against a reachable gateway is still outstanding, so the feature stays In-progress.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Implement Kotlin Gatling performance test module | Add a performance Gatling module using the Kotlin DSL that exercises login, sign-up, and verify flows. Use reusable feeders and session helpers to extract/store tokens, define parametrized injection profiles (ramp-up, constant RPS, durations), and assert functional + SLA thresholds. Integrate into CI and produce HTML reports. |

### Plan

1. Create the `performance/` module with `performance/build.gradle` and `performance/src/test/kotlin`.
2. Add shared helpers: `BaseSimulation`, `AuthFeeder`, and `SessionHelper` for base URL, feeders, and session attributes.
3. Implement `LoginSimulation`, `SignupSimulation`, and `VerifySimulation`.
4. Parameterize injection (`rampUsers`, `constantUsersPerSec`) and SLA thresholds through system properties and environment variables.
5. Document a local smoke run and produce the Gatling HTML report.
6. Run Gatling from CI and fail on threshold violations.

The module, helpers, three simulations, and `performance/README.md` are present. `cicd/tekton/task-gradle-performance.yaml` runs `:performance:gatlingRun` and copies the HTML report. `.github/workflows/ci.yml` does not invoke that task. Login and verify simulations must send Base64 passwords, because those endpoints decode Base64 before BCrypt. Signup sends the password as received. See [Scenario 1](./scenarios.md#scenario-1-user-login), [Scenario 2](./scenarios.md#scenario-2-user-signup), and [Scenario 3](./scenarios.md#scenario-3-verify-account).

### Non-functional requirements (NFR)

Not yet

### Resources

- [Scenario 1: User login](./scenarios.md#scenario-1-user-login)
- [Scenario 2: User signup](./scenarios.md#scenario-2-user-signup)
- [Scenario 3: Verify account](./scenarios.md#scenario-3-verify-account)
- [performance/README.md](../performance/README.md)
