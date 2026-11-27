# Introduction

This file documents the supported usage scenarios for **auth-gateway**.

Each scenario uses:

1. a Gherkin `Given` / `When` / `Then` description;
2. a short technical analysis of the implemented path;
3. acceptance criteria that match the current controllers and services.

The technical map for these flows is [architecture.md](./architecture.md).

## Scenario 1: User login

### Gherkin

**Given** a user row with `verified = true` and a BCrypt password

**When** the client posts `AuthRequest` to `/gateway/login` and the password field is Base64 of the original password

**Then** the gateway returns HTTP 200 with `LoginResponse`

**And** `sessionDetails` contains an RS256 access token and refresh token

**And** the same session document is stored in Redis

**Given** an unknown email, a password that does not match, or a user with `verified = false`

**When** the client posts a Base64 password to `/gateway/login`

**Then** the gateway returns HTTP 401 with `LoginResponse`

**Given** a password field that is not valid Base64

**When** the client posts to `/gateway/login`

**Then** the gateway returns HTTP 400

### Technical analysis

- Endpoint: `POST /gateway/login`
- Controller: `UserController.login`
- Service: `UserService.login`
- The controller Base64-decodes `password` before the service runs. `UserService` loads the user on `vtDispatcher`, checks BCrypt, and requires `verified == true`.
- On success, when the session has no access token yet, `JwtTokenProvider` signs an access token and a refresh token with RS256. The access token carries `sid` set to `cookie-session:<uuid>` for the current session. The refresh token does not. `SessionService.saveSessionDetails` writes `SessionDetails` to Redis. The HTTP body includes that session document, so the tokens are visible to the caller.
- A later request that sends `Authorization: Bearer <accessToken>` and no `cookie-session` cookie reissues that session's cookie when `sid` names a Redis document whose `accessToken` is the same token. An invalid token, a missing `sid`, or a different stored token creates a new anonymous session. An old access token does not revive a session after rotation.
- When the session already has an access token, a successful credential check reuses the existing token pair.
- `UserLoginResult` carries 404 and 403 on some branches. The controller maps every non-success result to HTTP 401.
- Failed login clears tokens on the request session parameters. It does not delete the Redis session created by `SessionCookieFilter`.

### Acceptance criteria

- HTTP 200 and a `LoginResponse` whose `sessionDetails.accessToken` and `refreshToken` are non-null for a verified user and a correct Base64 password.
- HTTP 401 for an unknown user, a wrong password, and an unverified user.
- HTTP 400 for a password that is not valid Base64.
- The access token validates with the public key from `GET /gateway/session/public-key` and contains `sid` for the session that was current at login.
- A bearer access token whose `sid` matches the stored access token reissues that session cookie. A bearer token that does not match creates a new anonymous session.

## Scenario 2: User signup

### Gherkin

**Given** an email that is not already stored

**When** the client posts `AuthRequest` to `/gateway/sign-up`

**Then** the gateway inserts an unverified user and returns HTTP 200 with `SignupResponse`

**Given** an email that already exists, or another insert failure

**When** the client posts to `/gateway/sign-up`

**Then** the gateway returns HTTP 401 with `SignupResponse` and no user

### Technical analysis

- Endpoint: `POST /gateway/sign-up`
- Controller: `UserController.signUp`
- Service: `UserService.signup`
- The password is not Base64-decoded. `UserJooqRepository` and `UserHibernateRepository` store `BCrypt(password)` and set `username` and `email` to the submitted email, with `verified = false`.
- Both adapters return `1` from `createUser` after a successful insert. The `userId` in `SignupResponse` is that return value, not the generated `users.id`.
- Signup does not sign a JWT and does not call `saveSession`.
- Duplicate email fails the unique constraint, is caught, and becomes HTTP 401.

### Acceptance criteria

- HTTP 200 and a `SignupResponse.user` for a new email.
- The new row has `verified = false` and a BCrypt hash of the password string as submitted.
- HTTP 401 when the email is already present.
- No access token is created by signup.

## Scenario 3: Verify account

### Gherkin

**Given** a user with `verified = false`

**When** the client posts `AuthRequest` to `/gateway/verify` and the password field is Base64 of the password that was stored at signup

**Then** the gateway sets `verified = true` and returns HTTP 200 with an empty body

**Given** a missing user, a password mismatch, or a user that is already verified

**When** the client posts a valid Base64 password to `/gateway/verify`

**Then** the gateway returns HTTP 401

### Technical analysis

- Endpoint: `POST /gateway/verify`
- Controller: `UserController.verify`
- Service: `UserService.verify`
- Repository: `UserRepository.verifyUser`, which updates a row only when `email` matches and `verified` is false.
- The controller Base64-decodes the password before the BCrypt check. Invalid Base64 returns HTTP 400.
- `SessionCookieFilter` does not run for `POST /gateway/verify`, so this response does not set a session cookie.
- The Hilla verify view sends the typed password through `UserEndpoint` without Base64 encoding. A direct HTTP client must send Base64 to satisfy this endpoint.

### Acceptance criteria

- HTTP 200 and `verified = true` for an unverified user and the matching Base64 password.
- HTTP 401 when the email is unknown, the password does not match, or the user is already verified.
- HTTP 400 when the password is not valid Base64.
- A later login with the same Base64 password returns HTTP 200.

## Scenario 4: User logout

### Gherkin

**Given** a session cookie

**When** the client posts to `/gateway/logout`

**Then** the gateway returns HTTP 200 with an empty body

**Given** the session access token is present and fails RS256 validation

**When** the client posts to `/gateway/logout`

**Then** the gateway also clears the session cookie

**Given** the session access token is present and still validates

**When** the client posts to `/gateway/logout`

**Then** the cookie and the Redis session stay in place

### Technical analysis

- Endpoint: `POST /gateway/logout`
- Controller: `UserController.logout`
- Service: `UserService.logout`
- The controller ignores `UserLogoutResult`. Spring responds HTTP 200 because the handler returns no body.
- `deleteSessionCookie` runs only when an access token exists and `JwtTokenProvider.validateToken` is false. That writes a cookie with max-age zero. It does not call `SessionRedisRepository.deleteById`.
- A valid access token, or a missing access token, takes the failed-logout branch and leaves the cookie unchanged.

### Acceptance criteria

- HTTP 200 for a logout post.
- The session cookie is cleared only when the current access token fails validation.
- A validated access token is still present on the Redis session after logout.

## Scenario 5: User deletion

### Gherkin

**Given** session parameters that contain a user id

**When** the client posts to `/gateway/user`

**Then** the gateway deletes that user row and returns HTTP 200

**Given** session parameters without a user id

**When** the client posts to `/gateway/user`

**Then** the gateway returns HTTP 200 and does not delete a row

### Technical analysis

- Endpoint: `POST /gateway/user`
- Controller: `UserController.delete`
- Service: `UserService.delete`
- The delete runs on `vtDispatcher` through `UserRepository.deleteUser`.
- The service result is discarded. A present user id still ends in `UserDeleteResult.UserDeleteFailed` inside the service, and the HTTP status stays 200.
- The Redis session is not removed.

### Acceptance criteria

- HTTP 200 when a session user id is present, and that id is removed from `users`.
- HTTP 200 when no user id is present, with no delete.
- The Redis session document remains after a successful row delete.

## Scenario 6: Get users by verification status

### Gherkin

**Given** users with mixed `verified` values

**When** the client calls `GET /gateway/users?isVerified=true` or `isVerified=false`

**Then** the gateway returns HTTP 200 and a list of `UserResponse` for that flag

### Technical analysis

- Endpoint: `GET /gateway/users`
- Controller: `UserController.getUsers`
- Service: `UserService.findUsersByQuery` with `VerifiedUserQuery`
- The repository list defaults to limit 20 and offset 0.
- The handler has no authentication check. The response includes `userId`, `email`, and `verified`, and omits the password hash.

### Acceptance criteria

- HTTP 200 and only verified users when `isVerified=true`.
- HTTP 200 and only unverified users when `isVerified=false`.
- At most 20 rows.
- A missing `isVerified` parameter is rejected by request binding.

## Scenario 7: Get user summary

### Gherkin

**Given** verified and unverified users

**When** the client calls `GET /gateway/user/summary`

**Then** the gateway returns HTTP 200 with `activeUsers` equal to the verified count and `expiredSignups` equal to the unverified count

### Technical analysis

- Endpoint: `GET /gateway/user/summary`
- Controller: `UserController.getUserSummary`
- Service: `UserService.getUserSummary`
- Both counts run on `vtDispatcher`. There is no authentication check.

### Acceptance criteria

- HTTP 200 and a `UserSummaryResponse`.
- `activeUsers` matches `count(verified = true)`.
- `expiredSignups` matches `count(verified = false)`.

## Scenario 8: Retrieve JWT public key

### Gherkin

**Given** `JWT_PUBLIC_KEY_BASE64` is configured

**When** the client calls `GET /gateway/session/public-key`

**Then** the gateway returns HTTP 200 and a PEM public key

**And** the response does not contain the private key

### Technical analysis

- Endpoint: `GET /gateway/session/public-key`
- Controller: `SessionController.getPublicKey`
- `JwtTokenProvider.getWrappedPublicKey` wraps the configured Base64 key body with `BEGIN PUBLIC KEY` and `END PUBLIC KEY` and line-breaks every 64 characters.
- Tokens are signed by `JwtTokenProvider` with the PKCS#8 private key and RS256.

### Acceptance criteria

- HTTP 200 and a PEM body that starts with `-----BEGIN PUBLIC KEY-----`.
- A token produced by login verifies with this public key.
- The private key is not in the response body.

## Scenario 9: Verify a bearer token

### Gherkin

**Given** a non-expired RS256 access token signed by this gateway

**When** the client calls `GET /gateway/session/verify` with `Authorization: Bearer <token>`

**Then** the gateway returns HTTP 200

**Given** a missing header, a non-Bearer header, or a token that fails signature or expiry checks

**When** the client calls `GET /gateway/session/verify`

**Then** the gateway returns HTTP 401

### Technical analysis

- Endpoint: `GET /gateway/session/verify`
- Controller: `SessionController.verifyToken`
- `JwtTokenProvider.validateToken`
- Validation parses the public key and calls jjwt `parseClaimsJws`. It does not read Redis, does not load the user, and does not check the `roles` claim.
- Access tokens expire 10 seconds after they are created.

### Acceptance criteria

- HTTP 200 for a freshly signed gateway token with a Bearer header.
- HTTP 401 when the header is absent or does not start with `Bearer `.
- HTTP 401 for a tampered token or an expired token.

## Scenario 10: Forward a host-matched HTTP request

### Gherkin

**Given** a request whose `Host` is one of `gateway.services[].baseDomains`

**And** that service's `protocol` is `http`

**And** the session document contains an access token

**When** the request reaches the gateway

**Then** `GatewayServiceFilter` sets `Authorization` to `Bearer <accessToken>` and forwards the call to `targetUri`

**Given** the same host match and a session without an access token

**When** the request reaches the gateway

**Then** the call is still forwarded and the filter does not add `Authorization`

### Technical analysis

- Route construction: `GatewayRoutes`
- Filter: `GatewayServiceFilter` with `protocol: http`
- `protocol` defaults to `http`. The dev and acc profiles set `protocol: mcp` and are covered by [Scenario 12](#scenario-12-call-a-stockio-mcp-tool).
- Matching is by host, not by the `/gateway` prefix. `POST /gateway/login` on the service port is handled by `UserController` unless the host itself selects a downstream route.
- The filter reads `SessionParameters.accessToken` from the exchange. That value was loaded from Redis by `SessionCookieFilter` or set earlier in the request.
- CORS response headers `Access-Control-Allow-Origin`, `Allow-Methods`, `Allow-Headers`, and `Allow-Credentials` are deduplicated with `RETAIN_UNIQUE`.

### Acceptance criteria

- A configured `http` host is proxied to that service's `targetUri`.
- A session access token is copied into `Authorization`.
- A session without an access token is forwarded without a new `Authorization` header.
- A request that does not match a configured host is not forwarded by this route.

## Scenario 11: Hilla user screens

### Gherkin

**Given** the UI module is running

**When** a browser opens `/`, `/user-signup`, `/user-login`, or `/user-verify`

**Then** the matching Hilla view is shown

**And** signup, login, and verify submit through `UserEndpoint` to the gateway REST API

### Technical analysis

- Routes come from the Hilla file router: `@index.tsx`, `UserSignup.tsx`, `UserLogin.tsx`, and `UserVerify.tsx`.
- `@index.tsx` renders `DashboardView`, which calls `getUserSummary` and `getUsers`.
- `UserAdapter` posts and gets `${USER_SERVICE_URL}` (default `http://localhost:8080`).
- The views submit the password as typed. They do not Base64-encode it. Login and verify on the gateway expect Base64, as in Scenario 1 and Scenario 3.
- `SecurityConfig` sets the Vaadin login view to `/login`. That path is not one of the Hilla views above.
- There is no `/users` view and no `/user/:id` view.

### Acceptance criteria

- `/` shows the dashboard summary and user list returned by the gateway.
- `/user-signup`, `/user-login`, and `/user-verify` render email and password fields.
- Signup, verify, and login call `/gateway/sign-up`, `/gateway/verify`, and `/gateway/login`.

## Scenario 12: Call a Stockio MCP tool

### Gherkin

**Given** a service whose `protocol` is `mcp`

**And** the gateway has exactly one SYNC MCP client

**When** a client sends `POST /allocation_and_stock_projection` to one of that service's hosts with a JSON object body

**Then** `GatewayServiceFilter` continues the chain and `McpToolCallFilter` calls `McpSyncClient.callTool` with that path segment and those arguments

**And** the gateway does not proxy the request to `targetUri`

**And** an empty tool result is HTTP 204

**And** text content is HTTP 200 with that text

**And** a tool error is HTTP 502 with the text content

### Technical analysis

- Dev configures host `services.dev.itzitzo.nl` and acc configures host `services.acc.itzitzo.nl`. Both use `protocol: mcp` and `targetUri: http://127.0.0.1:9090`.
- `McpToolCallFilter` calls `McpSyncClient.initialize()` only when `isInitialized()` is false, then `callTool`. That initialize sends `notifications/initialized`. The filter does not send it again on a later request. It does not continue the proxy chain.
- The MCP connection is `spring.ai.mcp.client.streamable-http.connections.stockio`, URL `http://127.0.0.1:9090` and endpoint `/mcp`. The route URI is `no://op`, so Spring Cloud Gateway does not open an HTTP proxy.
- The tool name is the single path segment. A path with more than one segment is HTTP 404. A method other than POST is HTTP 405.
- An empty body is an empty argument object. A body that is not a JSON object is HTTP 400.
- `allocation_and_stock_projection` returns no content, so the response is HTTP 204. `generate_excel_report` returns a filesystem path as text, not a file.
- The shared MCP session does not receive the gateway access token. A session is not required.
- `callTool` is blocking and runs on `Schedulers.boundedElastic()`.

### Acceptance criteria

- `POST /{toolName}` on an `mcp` host calls that tool and does not call the gateway proxy chain.
- Empty tool content is HTTP 204. Text content is HTTP 200. `isError` is HTTP 502.
- A non-object body is HTTP 400. A non-POST method is HTTP 405. A multi-segment path is HTTP 404.
- Route construction fails when an `mcp` service does not have exactly one `McpSyncClient`.

## Scenario 13: Ask the model to use an MCP tool

### Gherkin

**Given** the acc profile has created a `ChatClient` with the MCP `ToolCallbackProvider`

**And** the session has an access token

**When** a client sends `POST /gateway/mcp/chat` with `{ "prompt": "allocate this demand" }`

**Then** the gateway returns HTTP 200 and the model text

**And** the model, not the gateway, chooses which MCP tool to call

**Given** the session has no access token

**When** the same request is sent

**Then** the response is HTTP 401 and the model is not called

### Technical analysis

- Controller: `McpChatController`
- Bean: `McpChatConfig.chatClient`, created only when `ChatClient.Builder` and `ToolCallbackProvider` exist.
- The OpenAI API key is `SPRING_AI_OPENAI_API_KEY`. It is not stored in the repository.
- Dev and acc enable the OpenAI chat model and the MCP client. Test and prd set `spring.ai.model.chat` to `none` and `spring.ai.mcp.client.enabled` to false.
- A prompt does not guarantee `allocation_and_stock_projection`.

### Acceptance criteria

- HTTP 200 returns the model text when the session access token is present.
- HTTP 401 when the session is missing or the access token is blank.
- The chat call runs on `Schedulers.boundedElastic()`.

## Scenario 14: Read the Redis session for a cookie

### Gherkin

**Given** Redis holds a session document at `session:cookie-session:<uuid>`

**When** the client calls `GET /gateway/session` with cookie `cookie-session=<uuid>`

**Then** the gateway returns HTTP 200 and the deserialized `SessionDetails`

**When** the cookie is present and Redis has no document

**Then** the gateway returns HTTP 404

**When** the cookie is missing or blank

**Then** the gateway returns HTTP 400

### Technical analysis

- Endpoint: `GET /gateway/session`
- Controller: `SessionController.getSession`
- Service: `SessionService.findSession`
- A raw cookie value `dc3d6afd-ce1b-4953-a515-14fd48bdfacf` is loaded with Redis key `session:cookie-session:dc3d6afd-ce1b-4953-a515-14fd48bdfacf`. `SessionRedisRepository` adds the `session:` prefix.
- A cookie value that already starts with `cookie-session:` is not prefixed again.
- `SessionCookieFilter` does not create or reload a session for this path. A missing document is HTTP 404 from the controller.
- The body is the stored `SessionDetails`, including `accessToken` and `refreshToken` when they are present.

### Acceptance criteria

- HTTP 200 returns the deserialized Redis document for the cookie.
- HTTP 404 when the cookie is present and Redis has no document.
- HTTP 400 when the cookie is missing or blank.
- The session cookie filter does not run for this path.

## Scenario 15: Check Kotlin style with ktlint

### Gherkin

**Given** hand-written Kotlin in `:api`, `:service`, `:ui`, and `:performance`

**And** jOOQ-generated Kotlin under `service/build/generated-src`

**When** a developer or CI runs `./gradlew ktlintCheck`

**Then** style violations in hand-written Kotlin fail the check

**And** generated jOOQ sources are not part of the check

**And** the check does not run `jooqCodegen` or Gatling

**And** `./gradlew ktlintFormat` rewrites hand-written Kotlin to the repository EditorConfig

### Technical analysis

- The approved setup declares `org.jlleitschuh.gradle.ktlint` 14.2.0 on the root build with `apply false`. `template-setup.gradle` applies it to every subproject and pins the ktlint engine to 1.8.0. `ktlint_code_style` stays unset, so ktlint 1.8 keeps `ktlint_official` except where EditorConfig disables a rule.
- The Kotlin EditorConfig section sets 2-space indentation, turns `max_line_length` off, and disables trailing commas on call sites and declaration sites. Import ordering stays enabled. The existing `[*]` and `[*.md]` sections stay.
- Filters exclude `**/generated/**` and `**/build/**`. Service main ktlint tasks also drop source directories whose path contains `/build/generated/` or `/build/generated-src/`, because jOOQ output is on the main Kotlin source set at `service/build/generated-src/jooq/main`. `ktlintCheck` does not depend on `jooqCodegen`.
- `ktlintCheck` is part of `check`. CI runs `./gradlew ktlintCheck` for `:api`, `:service`, `:ui`, and `:performance`. That command does not run Gatling. The performance `test` task stays disabled in the root aggregation. Build, test, Trivy, and image jobs stay on `workflow_dispatch` because of the Actions usage pause.
- Hand-written Kotlin is formatted so the check passes with no baseline file. The format diff is style only. `AuthGatewayException` lives in `AuthGatewayException.kt`.

### Acceptance criteria

- `:api`, `:service`, `:ui`, and `:performance` fail `ktlintCheck` when hand-written Kotlin breaks the EditorConfig or the enabled ktlint rules.
- Generated jOOQ Kotlin is excluded from both format and check, and `ktlintCheck` does not run `jooqCodegen`.
- Hand-written Kotlin is formatted to the EditorConfig, and no baseline file is required.
- CI runs `./gradlew ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. It does not run Gatling. Build, test, Trivy, and image jobs stay manual.
- Kotlin compilation still succeeds after formatting.
- The architecture build line and the README name `ktlintCheck` and `ktlintFormat` only after those tasks match this scenario.

## Scenario 16: Export a controller call as OpenTelemetry signals

### Gherkin

**Given** the service exports OTLP to the local collector

**And** the collector writes traces, metrics, and logs to `service/telemetry/my-telemetry-output.json`

**And** Prometheus scrapes the collector on port 8889

**And** the collector exports logs to Loki at `http://host.docker.internal:3100/otlp`

**And** the collector exports traces to Tempo at `http://host.docker.internal:4418`

**When** a client posts a login to `/gateway/login`

**Then** the file contains a trace whose spans are `UserController.login`, `UserService.login`, and `UserJooqRepository.findUser`, nested in that order

**And** the file contains `gateway.operation.duration` and `gateway.operation.count` for those operations

**And** log events for that call carry the same trace id

**And** those log events are sent to the Loki endpoint

**And** that trace is sent to the Tempo endpoint

**And** a refused Loki or Tempo export still leaves the file records in place

**And** the spans do not contain the password, token, email, or session id

### Technical analysis

- The service builds one `OpenTelemetrySdk` and exports OTLP. There is no Java agent. Spring, JDBC, and Redis are not auto-instrumented.
- Controller and service methods are suspending, except `UserController.logout` and `McpChatController.chat`. Suspend spans keep the parent with `Span.asContextElement()`. That function lives in the service because the OpenTelemetry Kotlin extension 1.68 is compiled for a newer Kotlin than 2.2. Blocking jOOQ spans use `makeCurrent()`.
- `SessionRedisRepository` returns Reactor types. A span around the method return would close before Redis replies, so `SessionService` opens the repository span around `await`.
- The collector image is `otel/opentelemetry-collector-contrib` because the file exporter and the Prometheus exporter are not in the core image. One file exporter serves the traces, metrics, and logs pipelines. The metrics pipeline also exports to Prometheus on `:8889`. `prometheus.yml` scrapes `otel-collector:8889` every 5 seconds. Gateway Prometheus stays on host `6060`.
- The logs pipeline exports to the file and to `otlp_http/loki` at `http://host.docker.internal:3100/otlp`. The exporter appends `/v1/logs`, so the request path is `/otlp/v1/logs`. The traces pipeline exports to the file and to `otlp_http/tempo` at `http://host.docker.internal:4418`. The exporter appends `/v1/traces`. The `otel-collector` service maps `host.docker.internal` to `host-gateway`.
- obseye's Prometheus scrape of `host.docker.internal:8889`, its Grafana datasources, and its Tempo service are outside this repository.
- The test profile disables export. The span helper is covered with an in-memory exporter.

### Acceptance criteria

- `POST /gateway/login` writes a nested trace for `UserController.login`, `UserService.login`, and `UserJooqRepository.findUser` to `service/telemetry/my-telemetry-output.json` within the 5 second flush.
- The same file contains the duration histogram and the call counter for those operations, and Prometheus can scrape `localhost:8889`.
- Log events emitted during that call are in the file and carry the trace id. Console logging still works.
- A failed operation marks its span as error and increments the counter with the error flag set.
- Span and metric attributes do not include tokens, passwords, emails, or session ids.
- `:service:test` does not open an OTLP connection. The helper test proves parentage, error status, and one histogram point without a collector.
- The logs pipeline exporters are `file` and `otlp_http/loki` with endpoint `http://host.docker.internal:3100/otlp`.
- The traces pipeline exporters are `file` and `otlp_http/tempo` with endpoint `http://host.docker.internal:4418`.
- The metrics pipeline stays `file` and `prometheus` on `0.0.0.0:8889`.
- The `otel-collector` service maps `host.docker.internal` to `host-gateway`.
- With Loki listening on host port 3100, a login's log lines are accepted there, and the file still contains them.
- While nothing listens on host port 4418, the file still contains the login trace and the collector retries the Tempo export.
