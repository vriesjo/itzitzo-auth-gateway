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
- Context: After signup, the user can verify the unverified account through `POST /gateway/verify`. The verify contract is superseded by [Feature: Separate browser sessions from machine tokens](#feature-separate-browser-sessions-from-machine-tokens).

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
4. Expose only the public key via `SessionController.getPublicKey`.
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
- [performance/README.md](../../performance/README.md)

## Feature: Forward acc routes to the Stockio MCP server

- Status: Done
- Priority: Not set
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: downstream routing
- Context: The dev and acc host routes call a named Stockio MCP tool. Prd keeps the HTTP proxy. A separate chat endpoint lets the model choose a tool.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | HTTP services stay proxied | `protocol: http` still forwards to `targetUri` and adds `Authorization` when the session has an access token. See [Scenario 10](./scenarios.md#scenario-10-forward-a-host-matched-http-request). |
| FR-02 | MCP services call one tool | `POST /{toolName}` on an `mcp` host calls `McpSyncClient.callTool` with the JSON object body and does not proxy `targetUri`. See [Scenario 12](./scenarios.md#scenario-12-call-a-stockio-mcp-tool). |
| FR-03 | Tool results map to HTTP | No content is HTTP 204. Text content is HTTP 200. A tool error is HTTP 502. A non-object body is HTTP 400. |
| FR-04 | Chat uses the model to choose a tool | `POST /gateway/mcp/chat` returns the Ollama model text when the session has an access token, and HTTP 401 otherwise. The gateway does not choose the tool. Host-matched MCP calls do not use the model. See [Scenario 13](./scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool). |
| FR-05 | Other profiles do not open the clients | The chat model in `application.yaml` is Ollama. The MCP client stays the Stockio connection and does not call that model. |

### Non-functional requirements (NFR)

`callTool` and `ChatClient.call()` run on `Schedulers.boundedElastic()`. The dev and acc MCP request timeout is 2 minutes. Startup initializes the SYNC client, so the process fails when `http://127.0.0.1:9090` is down.

### Plan

1. Add the Spring AI 1.1.2 MCP client starter and the Ollama chat starter.
2. Configure the stockio streamable-HTTP client and `protocol: mcp` on dev and acc.
3. Route `mcp` services through `GatewayServiceFilter` with route URI `no://op`.
4. Add `POST /gateway/mcp/chat` with a `ChatClient` that registers the MCP tools.
5. Cover the route, the tool filter, and the chat endpoint without a live MCP server or Ollama.

### Resources

- [Scenario 10: Forward a host-matched HTTP request](./scenarios.md#scenario-10-forward-a-host-matched-http-request)
- [Scenario 12: Call a Stockio MCP tool](./scenarios.md#scenario-12-call-a-stockio-mcp-tool)
- [Scenario 13: Ask the model to use an MCP tool](./scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool)

## Feature: Use a local Ollama model for MCP chat

- Status: Done
- Priority: P2
- Parent specs: [architecture.md](./architecture.md), [Feature: Forward acc routes to the Stockio MCP server](#feature-forward-acc-routes-to-the-stockio-mcp-server)
- Bounded context: The chat model for `POST /gateway/mcp/chat`. Host-matched MCP forwarding stays on `McpSyncClient` and does not call a model.
- Context: The chat endpoint used OpenAI. Local Ollama replaces that model. The Stockio MCP client URL stays `http://127.0.0.1:9090/mcp`. The approved plan is [ollama-chat-model.plan.md](plans/ollama-chat-model.plan.md).

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Ollama answers chat | `POST /gateway/mcp/chat` uses the Ollama model at `OLLAMA_BASE_URL` (default `http://localhost:11434`) and `OLLAMA_CHAT_MODEL` (default `llama3.1`). The model chooses the MCP tool. See [Scenario 13](./scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool). |
| FR-02 | No OpenAI key | The OpenAI starter and `spring.ai.openai` are removed. No API key is stored in the repository. |
| FR-03 | Direct MCP forwarding stays model-free | `spring.ai.mcp.client` still points at `http://127.0.0.1:9090/mcp`. A host-matched tool call does not contact Ollama. See [Scenario 12](./scenarios.md#scenario-12-call-a-stockio-mcp-tool). |

### Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Tests stay offline | The chat controller test and the MCP filter tests mock their clients. They do not call Ollama or a live MCP server. |

### Plan

1. Replace `spring-ai-starter-model-openai` with `spring-ai-starter-model-ollama`.
2. Point `spring.ai.model.chat` at Ollama and delete the OpenAI key default.
3. Leave `McpChatConfig` and the MCP client URL unchanged.

### Resources

- [Scenario 13: Ask the model to use an MCP tool](./scenarios.md#scenario-13-ask-the-model-to-use-an-mcp-tool)
- [Scenario 12: Call a Stockio MCP tool](./scenarios.md#scenario-12-call-a-stockio-mcp-tool)
- [Issue: Use a local Ollama model for MCP chat](../run/issues/feature-ollama-mcp-chat.md)
- [Plan: Ollama chat model](plans/ollama-chat-model.plan.md)

## Feature: Read the Redis session for a cookie

- Status: Done
- Priority: Not set
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: session lookup
- Context: A caller can read the Redis session document for the `cookie-session` cookie.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Return the stored session | `GET /gateway/session` reads `cookie-session` and returns the deserialized `SessionDetails` from Redis key `session:cookie-session:<uuid>`. See [Scenario 14](./scenarios.md#scenario-14-read-the-redis-session-for-a-cookie). |
| FR-02 | Missing session and cookie | A present cookie with no Redis document is HTTP 404. A missing or blank cookie is HTTP 400. |
| FR-03 | Lookup skips the session filter | `SessionCookieFilter` does not create or reload a session for this path. |

### Non-functional requirements (NFR)

Not yet

### Plan

1. Load the cookie value through `SessionService.findSession`.
2. Expose `GET /gateway/session` on `SessionController`.
3. Skip `SessionCookieFilter` for that path.
4. Cover the status codes, the Redis key, and the filter skip.

### Resources

- [Scenario 14: Read the Redis session for a cookie](./scenarios.md#scenario-14-read-the-redis-session-for-a-cookie)
- [Issue: Read the Redis session for a cookie](../run/issues/feature-read-redis-session.md)

## Feature: Introduce ktlint static analysis

- Status: Done
- Priority: P2
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: Build and static analysis
- Context: Hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance` uses the same ktlint setup as stockio. Generated jOOQ sources stay out of the check. CI runs `ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. Build, test, Trivy, and image jobs stay manual.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Gradle ktlint plugin | Declare `org.jlleitschuh.gradle.ktlint` 14.2.0 on the root build with `apply false`, apply it to every subproject, and pin the ktlint engine to 1.8.0. |
| FR-02 | Exclude generated sources | Exclude `**/generated/**` and `**/build/**` from format and check. Service main ktlint tasks also drop source directories under `/build/generated/` and `/build/generated-src/`. `ktlintCheck` does not depend on `jooqCodegen`. |
| FR-03 | EditorConfig | Keep the existing `[*]` and `[*.md]` sections. For `*.kt`, `*.kts`, and `*.kt.ftl`, set 2-space indent, `max_line_length` off, and disable trailing commas on call sites and declaration sites. Leave `ktlint_code_style` unset. Do not disable `import-ordering`. |
| FR-04 | Format existing Kotlin | Format hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance` so `ktlintCheck` passes with no baseline file. Do not format jOOQ output. |
| FR-05 | CI lint gate | Run `./gradlew ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. That task covers all four modules and does not run Gatling. Build, test, Trivy, and image jobs stay on `workflow_dispatch`. |
| FR-06 | Document the tasks | After the tasks match this feature, name `ktlintCheck` and `ktlintFormat` in the architecture build line and in the README. |

### Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Style-only diff | Formatting changes indentation, imports, spacing, wrapping, and trailing commas. It does not change program behavior. |
| NFR-02 | Stable ktlint release | Use ktlint 1.8.0. Do not adopt a 2.0 alpha. |
| NFR-03 | Unset code style | Leave `ktlint_code_style` unset so ktlint 1.8 keeps `ktlint_official` for every rule that EditorConfig does not disable. |

### Plan

1. Declare plugin 14.2.0 with `apply false` in `build.gradle`. In `template-setup.gradle`, apply it on every subproject, pin `version.set("1.8.0")`, exclude `**/generated/**` and `**/build/**`, and remove the `disabledRules` try/catch.
2. On `:service`, remove the `runKtlintCheckOverMainSourceSet` dependency on `jooqCodegen`. Drop `/build/generated/` and `/build/generated-src/` directories from `BaseKtLintCheckTask` tasks whose name contains `MainSourceSet`.
3. Replace the `[*.{kt,kts}]` EditorConfig section with the stockio Kotlin section. Keep the existing `[*]` and `[*.md]` sections.
4. Run `ktlintFormat` on `:api`, `:service`, `:ui`, and `:performance`. Fix violations the formatter cannot correct.
5. Restore pull-request and `main` push triggers for the lint job only. Gate build, test, and security so they stay manual. Make the report job treat those skipped jobs as acceptable.
6. Update `agentic/context/architecture.md` and `README.md`, then run `ktlintCheck` and compile the Kotlin modules.

### Resources

- [Scenario 15: Check Kotlin style with ktlint](./scenarios.md#scenario-15-check-kotlin-style-with-ktlint)
- [Issue: Introduce ktlint static analysis](../run/issues/feature-introduce-ktlint-static-analysis.md)

## Feature: Export controller call telemetry

- Status: Done
- Priority: P2
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: Service request path from a controller method through the service method to the repository call. This extension is the collector export to Loki and Tempo.
- Context: A `/gateway/*` call exports a manual OpenTelemetry trace for the controller, service, and repository chain. A local collector writes traces, metrics, and logs to a file and exposes metrics for Prometheus. FR-01 through FR-07 are implemented. FR-08 and FR-09 add a Loki log exporter and a Tempo trace exporter on that collector. Gateway route filters, the UI, and the obseye stack are out of scope.

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Manual spans | Create a custom span for each public method on `UserController`, `SessionController`, `UserService`, `SessionService`, and `UserJooqRepository`, and for `McpChatController.chat`. `logout` and `chat` are blocking. The other controller and service methods are suspending. |
| FR-02 | Nested call chain | A controller span is the parent of the service span, which is the parent of the repository span. Redis spans are opened in `SessionService` around the `await` of `SessionRedisRepository`, so the span covers the round-trip. |
| FR-03 | Operation metrics | The same helper records histogram `gateway.operation.duration` and counter `gateway.operation.count`. Attributes are the operation name and whether the call failed. |
| FR-04 | Log export | Existing Logback events are exported as OTLP logs and carry the active trace id. Console logging stays. |
| FR-05 | Collector file | `service/otel-collector-config.yaml` receives OTLP over gRPC and HTTP and writes traces, metrics, and logs through the file exporter to `/data/my-telemetry-output.json`, flushed every 5 seconds. |
| FR-06 | Prometheus scrape | The collector also exposes metrics on `0.0.0.0:8889`. `service/prometheus.yml` scrapes `otel-collector:8889` every 5 seconds. |
| FR-07 | Local stack | `otel-collector` and `prometheus` run on the `dev` and `local` Compose profiles, on `appnet`, with `4317`, `4318`, and `8889` published. `make up` starts them with Postgres and Redis. The image is `otel/opentelemetry-collector-contrib`. Gateway Prometheus stays on host `6060`. |
| FR-08 | Loki logs | The logs pipeline exports to the file exporter and to `otlp_http/loki` at `http://host.docker.internal:3100/otlp`. The exporter appends `/v1/logs`. |
| FR-09 | Tempo traces | The traces pipeline exports to the file exporter and to `otlp_http/tempo` at `http://host.docker.internal:4418`. The exporter appends `/v1/traces`. The `otel-collector` service sets `extra_hosts` so `host.docker.internal` resolves to `host-gateway`. |

### Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Manual SDK only | Use the OpenTelemetry API and SDK directly. Do not attach the Java agent and do not auto-instrument Spring, JDBC, or Redis. |
| NFR-02 | No secrets | Span and metric attributes are the operation name and the error flag. Tokens, passwords, emails, and session ids are not recorded. |
| NFR-03 | Coroutine context | Suspend spans use `Span.asContextElement()` so the parent survives a coroutine thread hop. The function is local because the OpenTelemetry Kotlin extension 1.68 requires Kotlin 2.4. Blocking spans use `makeCurrent()`. |
| NFR-04 | Tests do not export | The test profile disables the SDK. The helper is tested with an in-memory exporter. |
| NFR-05 | Remote export is independent | A down Loki or Tempo does not stop the file exporter. Each remote exporter retries on its own. |

### Plan

1. Add the OpenTelemetry BOM, API, SDK, OTLP exporter, Kotlin context extension, and Logback appender to `:service`. Build one `OpenTelemetrySdk` bean from `OTEL_EXPORTER_OTLP_ENDPOINT` (default `http://127.0.0.1:4318`) and service name `itzitzo-auth-gateway`. Disable the SDK in `application-test.yml`.
2. Add the suspend and blocking span helper. Both record the exception, set error status, end the span, and record `gateway.operation.duration` and `gateway.operation.count`.
3. Wrap the controller, service, and jOOQ methods named in FR-01. Wrap each Redis call in `SessionService` around `await`.
4. Install `OpenTelemetryAppender` from the SDK bean and add it to `service/src/main/resources/logback-spring.xml`.
5. Add `service/otel-collector-config.yaml` and `service/prometheus.yml` as specified in FR-05 and FR-06.
6. Add the Compose services and extend `make up`. Ignore `service/telemetry/*.json`.
7. When the code matches FR-01 through FR-07, describe the local collector in `agentic/context/architecture.md`. This step is done.
8. Add `otlp_http/loki` at `http://host.docker.internal:3100/otlp` on the logs pipeline beside `file`, and `otlp_http/tempo` at `http://host.docker.internal:4418` on the traces pipeline beside `file`. Leave the metrics pipeline as `file` plus `prometheus`.
9. Set `extra_hosts` on the `otel-collector` service so `host.docker.internal` resolves to `host-gateway`.
10. When the collector config matches FR-08 and FR-09, update the telemetry bullet in `agentic/context/architecture.md`.

### Resources

- [Scenario 16: Export a controller call as OpenTelemetry signals](./scenarios.md#scenario-16-export-a-controller-call-as-opentelemetry-signals)
- [Issue: Export controller call telemetry](../run/issues/feature-export-controller-call-telemetry.md)
- [Plan: export to obseye](plans/export-to-obseye.plan.md)

## Feature: Separate browser sessions from machine tokens

- Status: Done
- Priority: P1
- Parent specs: [architecture.md](./architecture.md)
- Bounded context: Gateway authentication and the host-matched forward path. Signup, verify, browser login, machine login, CSRF on cookie mutations, browser logout, and the downstream `Authorization` header. The Hilla signup, verify, and login views follow the same contracts.
- Context: Browser and machine clients stop sharing `POST /gateway/login`. A browser is authenticated by `cookie-session` and `X-CSRF-Token` on mutating calls. A machine client is authenticated by a bearer access token with no Redis session. A bearer token does not become a cookie. Signup returns a one-time verify link. `GET /gateway/verify?token=` consumes it. The approved plan is [separate-machine-to-machine-spa-webapp-flow-concerns.md](plans/separate-machine-to-machine-spa-webapp-flow-concerns.md).

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Signup verify link | `POST /gateway/sign-up` still inserts an unverified BCrypt user and returns `redirectUrl` with a raw 32-byte token. Redis stores `verify:<sha256>` for 900 seconds with `userId`, purpose `verify`, and `createdAt`. See [Scenario 2](./scenarios.md#scenario-2-user-signup). |
| FR-02 | Consume the verify token | `GET /gateway/verify?token=` GETDEL's that key and sets `verified = true`. A missing, expired, or reused token is HTTP 401. `POST /gateway/verify` is removed. See [Scenario 3](./scenarios.md#scenario-3-verify-account). |
| FR-03 | Browser login | `POST /gateway/login` creates a new Redis session id and `csrfToken`, stores the access and refresh tokens there, sets the HttpOnly cookie, and returns the user, `csrfToken`, and `sessionCookieExpiresAt` only. See [Scenario 1](./scenarios.md#scenario-1-user-login). |
| FR-04 | Machine token | `POST /gateway/token` returns an access token with no `sid`, no cookie, no refresh token, and no Redis session. See [Scenario 17](./scenarios.md#scenario-17-issue-a-machine-access-token). |
| FR-05 | CSRF on cookie mutations | `POST`, `PUT`, `PATCH`, and `DELETE` with `cookie-session` require `X-CSRF-Token` equal to the Redis `csrfToken`. A mismatch is HTTP 403. Safe methods and the login POST do not require the header. |
| FR-06 | Forward the matching credential | A browser forward attaches the Redis access token after FR-05. A machine forward validates the incoming bearer and forwards that token. `reattachSessionFromBearer` is removed. See [Scenario 10](./scenarios.md#scenario-10-forward-a-host-matched-http-request). |
| FR-07 | Browser logout | `POST /gateway/logout` deletes the Redis session and clears the cookie. A machine token is discarded by the client until `validityAccessTokenInHours`. See [Scenario 4](./scenarios.md#scenario-4-user-logout). |
| FR-08 | Session read hides tokens | `GET /gateway/session` omits `accessToken`, `refreshToken`, and `sessionKey`. See [Scenario 14](./scenarios.md#scenario-14-read-the-redis-session-for-a-cookie). |
| FR-09 | Hilla follows the contracts | Signup opens `/UserVerify` from `redirectUrl`. Verify calls `GET /gateway/verify?token=` and opens `/UserLogin`. Login Base64-encodes the password, stores `csrfToken` in `sessionStorage`, and copies `cookie-session` onto the UI host. Logout sends that cookie and `X-CSRF-Token`. See [Scenario 11](./scenarios.md#scenario-11-hilla-user-screens) and [Align the Hilla UI with the browser flows](#feature-align-the-hilla-ui-with-the-browser-flows). |

### Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Secrets stay out of logs | Logs and span attributes do not include the raw verify token, access token, refresh token, session id, password, or email. |
| NFR-02 | Token lifetime | Access tokens use `validityAccessTokenInHours`. Refresh tokens stay in the browser Redis session only. |
| NFR-03 | Verify token storage | Redis stores the SHA-256 of the raw token. The raw token is not the key. |

### Plan

1. Add the verify-token Redis record on signup and return `redirectUrl`.
2. Replace `POST /gateway/verify` with `GET /gateway/verify?token=` and GETDEL.
3. Split `POST /gateway/login` and `POST /gateway/token`. Skip the session filter for `/gateway/token`.
4. Require `X-CSRF-Token` on mutating cookie requests, including host-matched routes, before the session access token is attached. Forward a valid incoming bearer when no session cookie is present.
5. Remove `reattachSessionFromBearer`.
6. Delete the Redis session and clear the cookie on browser logout.
7. Omit tokens and `sessionKey` from `GET /gateway/session`.
8. Point the Hilla views and the Gatling signup, verify, and login simulations at the new contracts.
9. When the code matches these requirements, update `agentic/context/architecture.md`.

### Resources

- [Scenario 1: User login](./scenarios.md#scenario-1-user-login)
- [Scenario 2: User signup](./scenarios.md#scenario-2-user-signup)
- [Scenario 3: Verify account](./scenarios.md#scenario-3-verify-account)
- [Scenario 4: User logout](./scenarios.md#scenario-4-user-logout)
- [Scenario 10: Forward a host-matched HTTP request](./scenarios.md#scenario-10-forward-a-host-matched-http-request)
- [Scenario 11: Hilla user screens](./scenarios.md#scenario-11-hilla-user-screens)
- [Scenario 14: Read the Redis session for a cookie](./scenarios.md#scenario-14-read-the-redis-session-for-a-cookie)
- [Scenario 17: Issue a machine access token](./scenarios.md#scenario-17-issue-a-machine-access-token)
- [Issue: Separate browser sessions from machine tokens](../run/issues/feature-separate-browser-sessions-from-machine-tokens.md)
- [Plan: separate machine and browser flows](plans/separate-machine-to-machine-spa-webapp-flow-concerns.md)

## Feature: Align the Hilla UI with the browser flows

- Status: In-progress
- Priority: P1
- Parent specs: [architecture.md](./architecture.md), [Feature: Separate browser sessions from machine tokens](#feature-separate-browser-sessions-from-machine-tokens)
- Bounded context: The `ui` module. Signup, verify, browser login, session-cookie forwarding, and browser logout. Gateway contracts and the machine token endpoint stay unchanged. Delete user stays off the SPA.
- Context: The Hilla screens call the gateway with a server-side client. This feature makes them a browser client of the existing cookie session: Base64 login, `cookie-session` on the UI host, `csrfToken` in `sessionStorage`, and logout. The approved plan is [align-hilla-browser-flows.plan.md](plans/align-hilla-browser-flows.plan.md).

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Signup opens verify | Signup posts the password as typed. On success the view navigates to `/UserVerify?token=` using the token in `redirectUrl`. A failure stays on the form and shows an error. See [Scenario 11](./scenarios.md#scenario-11-hilla-user-screens). |
| FR-02 | Verify opens login | `/UserVerify` reads `token` from the query string, calls `GET /gateway/verify?token=`, and on success navigates to `/UserLogin`. A missing or rejected token shows an error. |
| FR-03 | Login encodes and stores the session | `UserAdapter.login` Base64-encodes the typed password. The view stores `csrfToken` in `sessionStorage` and does not render it. It does not read an access token from the body. |
| FR-04 | Forward the session cookie | Login copies the gateway `cookie-session` value onto the browser response for the UI host. Logout reads that cookie from the browser request and sends it with `X-CSRF-Token`. Success clears the cookie and `sessionStorage`. |
| FR-05 | Public Hilla routes | `/`, `/UserSignup`, `/UserLogin`, and `/UserVerify` render without a redirect to `/login`. The login view path is `/UserLogin`. The unused `/sign-up` Flow route is removed. |
| FR-06 | Adapter contract tests | `UserAdapterTest` asserts the signup raw password, the login Base64 password, `GET /gateway/verify?token=`, and logout `Cookie` plus `X-CSRF-Token`. |

### Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | CSRF token stays off the page | The login view does not print `csrfToken`. The session cookie stays `HttpOnly`. |
| NFR-02 | Local HTTP can store the cookie | `Secure` is set only when the browser request is HTTPS, so `http://localhost` still stores `cookie-session`. |

### Plan

1. Base64-encode login in `UserAdapter`, forward `Cookie` and `X-CSRF-Token` on logout, and assert those requests in `UserAdapterTest`.
2. Copy `cookie-session` onto the Vaadin response from `UserEndpoint`, and read it back on logout.
3. Navigate signup to verify and verify to login. Store `csrfToken` in `sessionStorage`. Add layout logout.
4. Permit the four public routes and remove `SignupFlow`.
5. Update Scenario 11, the architecture Hilla notes, and FR-09 of the browser-session feature so they describe this UI behavior.

### Resources

- [Scenario 11: Hilla user screens](./scenarios.md#scenario-11-hilla-user-screens)
- [Issue: Align the Hilla UI with the browser flows](../run/issues/feature-align-hilla-browser-flows.md)
- [Plan: align Hilla browser flows](plans/align-hilla-browser-flows.plan.md)

## Feature: Protect the JWT public-key endpoint with HTTP Basic

- Status: In-progress
- Priority: Not set
- Parent specs: [architecture.md](./architecture.md), [Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair](#feature-switch-from-symmetric-secretkey-used-for-signing-and-verifying-to-an-asymmetric-secretkey-pair)
- Bounded context: The public-key read on the service request path. `GET /gateway/session`, `GET /gateway/session/verify`, JWT signing, Redis sessions, and the UI stay unchanged.
- Context: `GET /gateway/session/public-key` is open. This feature requires one configured HTTP Basic username and password before the PEM is returned. The approved plan is [protect-public-key-basic-auth.plan.md](plans/protect-public-key-basic-auth.plan.md).

### Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Authorized public-key read | `GET /gateway/session/public-key` with HTTP Basic for `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD` returns HTTP 200 and the PEM from `JwtTokenProvider.getWrappedPublicKey`. The body contains no private key. See [Scenario 8](./scenarios.md#scenario-8-retrieve-jwt-public-key). |
| FR-02 | Reject an unauthorized read | A missing `Authorization` header, a non-Basic scheme, or a wrong username or password returns HTTP 401 with `WWW-Authenticate: Basic` and an empty body. |
| FR-03 | Dedicated credentials | The username and password are those two environment variables. They are not a `users` row and they are not the UI `ADMIN_USERNAME` / `ADMIN_PASSWORD`. |
| FR-04 | Other routes stay open to this check | The security chain permits every exchange except this path. A Basic header on another path does not change that path's result. `GET /gateway/session` and `GET /gateway/session/verify` keep their current status rules. |

### Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Secrets stay out of logs | Logs and span attributes do not include the password or the `Authorization` header. |
| NFR-02 | Constant-time compare | The username and password comparison does not return early on the first mismatched character. |
| NFR-03 | Fail closed at startup | A blank `PUBLIC_KEY_BASIC_USER` or `PUBLIC_KEY_BASIC_PASSWORD` prevents the service from starting. |

### Plan

1. Add `spring-boot-starter-security` to `:service` and a WebFlux chain that authenticates only `GET /gateway/session/public-key`. Disable Spring Security CSRF so the existing `CsrfFilter` stays the CSRF check. Do not enable form login.
2. Bind `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. Fail startup when either is blank. Compare them in constant time.
3. Leave PEM formatting in `JwtTokenProvider.getWrappedPublicKey`.
4. Cover HTTP 200 with valid Basic credentials and HTTP 401 for a missing header, a non-Basic scheme, and a wrong password. Assert that another route is not challenged.
5. When the code matches these requirements, update the public-key row and sequence in `agentic/context/architecture.md` and the endpoint table in `README.md`.

### Resources

- [Scenario 8: Retrieve JWT public key](./scenarios.md#scenario-8-retrieve-jwt-public-key)
- [Issue: Protect the JWT public-key endpoint with HTTP Basic](../run/issues/feature-protect-public-key-basic-auth.md)
- [Plan: protect the public-key endpoint](plans/protect-public-key-basic-auth.plan.md)
