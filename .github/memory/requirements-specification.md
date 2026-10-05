# Requirements Specification

For each feature, we will upfront define the requirements that the agent must meet.
This will help us ensure that we are building the right thing and that we are meeting
the needs of our users.

A feature has a

- Status:  [Draft / Approved / In-Progress/ Done]
- Priority: [P0 - Critical / P1 - High / P2 - Low]
- Context: A brief description of the feature, its purpose, and why we'e building this.

The agent should create and issue for each features with status "Approved".
The Title and Description should globally describe the feature and the requirements.

Once the issue is created, the agent should update it with the functional requirements (FR)
and non-functional requirements (NFR) that the agent must meet.

## Feature: Verify endpoint

- Status: Done
- Priority: P0
- Context: After signup, the user should be able to verify the created unverified account. This feature implements the
  verification endpoint and flow.

### Functional Requirements (FR)

| ID    | Title                                                                         | Description                                                                                                                 |
|-------|-------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------|
| FR-01 | After signup the user should be able to verify the created unverified account | After signup the user should be able to verify the created unverified account. Take a look at ## Scenario 3: Verify account |

### Non-Functional Requirements (NFR)

# Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair

- Status: In-progress
- Priority: P0
- Context: After this implementation I have achieved a Cognito-like setup (private key for signing, public key for
  verification), you need to switch from symmetric (HS256) to asymmetric (RS256 or ES256) JWT signing.

## Functional Requirements (FR)

| ID    | Title                                  | Description                                                                                                                                                                                                                                                                  |
|-------|----------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| FR-01 | Asymmetric JWT Signing (Cognito-style) | Switch to RS256 (or ES256) for JWTs. The server signs tokens with a private key and exposes only the public key for verification (e.g., via /gateway/session/public-key). This mirrors Cognito’s approach and is secure for distributed verification. Follow the plan below. |

### Plan

Steps:

- Generate an RSA key pair (private/public) and store securely (e.g., environment variables for now).
- Update your JWT library/config to use RS256 for signing (private key) and verification (public key).
- Update SessionService:
    - Sign JWTs with the private key.
- Expose only the public key via getPublicKey().
- Update SessionController:
    - Ensure /gateway/session/public-key returns only the public key (never the private key).

## Non-Functional Requirements (NFR)

Not yet

## Feature: Adopt Virtual Threads via Coroutine Offloading for Blocking Persistence Paths

- Status: In-progress
- Priority: P1
- Context: The gateway runs on WebFlux/Netty and currently combines reactive request handling with blocking JDBC repository access (jOOQ/JPA). This feature introduces a coroutine-first virtual-thread offloading approach so blocking persistence work no longer risks event-loop starvation, while keeping existing WebFlux/Gateway APIs unchanged.

## Functional Requirements (FR)

| ID | Title | Description |
|----|-------|-------------|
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

## Non-Functional Requirements (NFR)

Not yet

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

## Feature: Verify endpoint

- Status: Done
- Priority: P0
- Context: After signup, the user should be able to verify the created unverified account. This feature implements the
  verification endpoint and flow.

### Functional Requirements (FR)

| ID    | Title                                                                         | Description                                                                                                                 |
|-------|-------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------|
| FR-01 | After signup the user should be able to verify the created unverified account | After signup the user should be able to verify the created unverified account. Take a look at ## Scenario 3: Verify account |

### Non-Functional Requirements (NFR)

## Feature: Implement Kotlin Gatling tests for the login, verify and signup flows

- Status: In-progress
- Priority: P0
- Context: After this implementation I have a performance testing setup for the login, verify, and signup flows written
  in Kotlin using the Gatling library.

## Functional Requirements (FR)

| ID    | Title                                            | Description                                                                                                                                                                                                                                                                                                                             |
|-------|--------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| FR-01 | Implement Kotlin Gatling performance test module | Add a performance Gatling module using the Kotlin DSL that exercises login, sign-up, and verify flows. Use reusable feeders and session helpers to extract/store tokens, define parametrized injection profiles (ramp-up, constant RPS, durations), and assert functional + SLA thresholds. Integrate into CI and produce HTML reports. |

### Plan

**Steps**:

1. Create project module: add performance module at performance/ with performance/build.gradle and
performance/src/test/kotlin. (Subagent: setup-module)
2. Add shared helpers: create performance/src/test/kotlin/helpers/BaseSimulation.kt, helpers/AuthFeeder.kt,
helpers/SessionHelper.kt to manage base URL, feeders, token extraction (UserController.login) and session attributes. (
Subagent: shared-helpers)
3. Implement scenario simulations: performance/src/test/kotlin/scenarios/LoginSimulation.kt, SignupSimulation.kt,
VerifySimulation.kt. Each scenario should: feed user data, perform requests, check status, extract tokens, and store
into Session for downstream requests. (Subagents: login-scenario, signup-scenario, verify-scenario)
4. Design injection profiles & thresholds: add parametrized injection in each simulation (rampUsers, constantUsersPerSec,
splitUsers) and thresholds for response time percentiles and failure rate. Externalize parameters via system
properties/env variables (e.g., users, ramp, rps, duration). (Subagent: injection-profiles)
5. Local run and verification: define local run instructions, run a smoke profile, verify token extraction, ensure
assertions pass, and iterate on timings. Produce Gatling HTML report and validate metrics. (Subagent: local-run)
CI integration & reporting: add a CI step to run Gatling in headless mode, archive reports, and fail the pipeline on
threshold violations. Add Tekton task or GitHub Action referencing performance Gradle task. (Subagent: ci-integration)

## Non-Functional Requirements (NFR)

Not yet
