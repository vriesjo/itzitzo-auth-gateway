# Introduction

This file documents the supported usage scenarios for **auth-gateway**.

Each scenario uses:

1. a Gherkin `Given` / `When` / `Then` description;
2. a short technical analysis of the implemented path;
3. acceptance criteria that match the current controllers and services.

The technical map for these flows is [architecture.md](./architecture.md).

Scenarios 1, 2, 3, 4, 10, 11, 12, 13, 14, and 17 are the browser and machine authentication flows in [Feature: Separate browser sessions from machine tokens](./specifications.md#feature-separate-browser-sessions-from-machine-tokens).

## Scenario 1: User login

### Gherkin

**Given** a user row with `verified = true` and a BCrypt password

**When** the client posts `AuthRequest` to `/gateway/login` and the password field is Base64 of the original password

**Then** the gateway returns HTTP 200 with the user, `csrfToken`, and `sessionCookieExpiresAt`

**And** the body has no access token, refresh token, or session key

**And** `Set-Cookie` is `cookie-session` with `HttpOnly`, `Secure`, `SameSite=Lax`, and `Path=/`

**And** Redis holds a new session id and a new `csrfToken`

**And** the access token stored in that session has `sid` set to the new session id

**Given** an unknown email, a password that does not match, or a user with `verified = false`

**When** the client posts a Base64 password to `/gateway/login`

**Then** the gateway returns HTTP 401

**Given** a password field that is not valid Base64

**When** the client posts to `/gateway/login`

**Then** the gateway returns HTTP 400

### Technical analysis

- Endpoint: `POST /gateway/login`
- Controller: `UserController.login`
- Service: `UserService.login`
- This is the browser login. Machine clients use [Scenario 17](#scenario-17-issue-a-machine-access-token).
- The controller Base64-decodes `password` before the service runs. `UserService` loads the user on `vtDispatcher`, checks BCrypt, and requires `verified == true`.
- Success replaces the anonymous session from `WebSessionCookieFilter` with a new Redis session id and a new `csrfToken`. `JwtTokenProvider` signs an access token and a refresh token with RS256. The access token `sid` is the new session id. Both tokens stay in Redis. The JSON returns the user profile, `csrfToken`, and `sessionCookieExpiresAt`.
- `POST /gateway/login` does not require `X-CSRF-Token`. The password is the secret on that call.
- A later request that sends only `Authorization: Bearer` does not reissue `cookie-session`.
- `UserLoginResult` carries 404 and 403 on some branches. The controller maps every non-success result to HTTP 401.
- Failed login does not leave an authenticated Redis session behind.

### Acceptance criteria

- HTTP 200 for a verified user and a correct Base64 password. The JSON has `csrfToken` and the user, and it has no access token, refresh token, or session key.
- The response sets `cookie-session` as `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`.
- The Redis session id is not the anonymous session id that arrived with the request.
- The stored access token validates with `GET /gateway/session/public-key` and contains `sid` for the new session.
- HTTP 401 for an unknown user, a wrong password, and an unverified user.
- HTTP 400 for a password that is not valid Base64.
- A bearer token does not set `cookie-session`.

## Scenario 2: User signup

### Gherkin

**Given** an email that is not already stored

**When** the client posts `AuthRequest` to `/gateway/sign-up`

**Then** the gateway inserts an unverified user and returns HTTP 200 with `SignupResponse`

**And** `redirectUrl` is `/gateway/verify?token=<rawToken>`

**And** Redis holds `verify:<sha256 of the raw token>` for 900 seconds

**Given** an email that already exists, or another insert failure

**When** the client posts to `/gateway/sign-up`

**Then** the gateway returns HTTP 401 with `SignupResponse` and no user

**And** Redis has no new verify key

### Technical analysis

- Endpoint: `POST /gateway/sign-up`
- Controller: `UserController.signUp`
- Service: `UserService.signup`
- The password is not Base64-decoded. `UserJooqRepository` and `UserHibernateRepository` store `BCrypt(password)` and set `username` and `email` to the submitted email, with `verified = false`.
- `UserJooqRepository.createUser` returns the generated `users.id`. That id is `userId` in `SignupResponse` and in the verify-token record.
- The raw verify token is 32 bytes from a CSPRNG. It is placed only in `redirectUrl`. The Redis key is the SHA-256 of that token. The value holds `userId`, purpose `verify`, and `createdAt`. Email delivery is later. The link is the delivery in this flow.
- Signup does not sign a JWT and does not call `saveSession`. `WebSessionCookieFilter` does not run for this path.
- Duplicate email fails the unique constraint, is caught, and becomes HTTP 401.

### Acceptance criteria

- HTTP 200 and a `SignupResponse.user` with `verified = false` for a new email.
- `redirectUrl` contains the raw token. Redis holds only `verify:<sha256>` and the TTL is 900 seconds.
- The new row has a BCrypt hash of the password string as submitted.
- HTTP 401 when the email is already present, and no verify key is written.
- No access token is created by signup.

## Scenario 3: Verify account

### Gherkin

**Given** a signup `redirectUrl` whose raw token is still stored as `verify:<sha256>`

**When** the client calls `GET /gateway/verify?token=<rawToken>`

**Then** the gateway sets `verified = true`, deletes that Redis key, and returns HTTP 200

**And** the body has `status` `verified`, a login message, and `redirectUrl` `/gateway/login`

**And** the response sets no session cookie

**Given** the token is missing, expired, or already consumed

**When** the client calls `GET /gateway/verify`

**Then** the gateway returns HTTP 401 and leaves `verified` unchanged

### Technical analysis

- Endpoint: `GET /gateway/verify`
- Controller: `UserController.verify`
- The raw query token is hashed with SHA-256. The gateway GETDEL's `verify:<hash>`. A present value marks that `userId` verified through `UserRepository.verifyUser`.
- `POST /gateway/verify` is removed. Verification no longer checks the email or password.
- `WebSessionCookieFilter` does not run for `/gateway/verify`, so this response does not set a session cookie.
- The only login path in the body is `/gateway/login`.

### Acceptance criteria

- HTTP 200 and `verified = true` for a token that is still in Redis. The Redis key is gone after the call.
- The body `redirectUrl` is `/gateway/login`.
- HTTP 401 for a missing, unknown, expired, or reused token.
- No `Set-Cookie` on this response.
- A later browser login with the Base64 password returns HTTP 200.

## Scenario 4: User logout

### Gherkin

**Given** a browser session cookie and a Redis session for that cookie

**And** `X-CSRF-Token` equals that session's `csrfToken`

**When** the client posts to `/gateway/logout`

**Then** the gateway returns HTTP 200 with an empty body

**And** the Redis session is deleted

**And** `cookie-session` is cleared with `Max-Age=0`

### Technical analysis

- Endpoint: `POST /gateway/logout`
- Controller: `UserController.logout`
- Service: `UserService.logout`
- Logout deletes the Redis document for the current session and writes the cookie with max-age zero.
- A machine access token has no gateway logout. The client discards it and it stays valid until `validityAccessTokenInHours`. See [Scenario 17](#scenario-17-issue-a-machine-access-token).

### Acceptance criteria

- HTTP 200 for a browser logout post that sends the matching `X-CSRF-Token`.
- HTTP 403 when the logout cookie is present and `X-CSRF-Token` is missing or different. The Redis session stays.
- The Redis key for that session is gone.
- The response clears `cookie-session`.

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

**And** `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD` are configured

**When** the client calls `GET /gateway/session/public-key` with HTTP Basic for that username and password

**Then** the gateway returns HTTP 200 and a PEM public key

**And** the response does not contain the private key

**When** the client calls `GET /gateway/session/public-key` with a missing `Authorization` header, a non-Basic scheme, or a wrong username or password

**Then** the gateway returns HTTP 401

**And** the response includes `WWW-Authenticate: Basic`

**And** the body does not contain the public key

### Technical analysis

- Endpoint: `GET /gateway/session/public-key`
- A WebFlux security chain on `:service` requires HTTP Basic only for this path. Every other exchange is permitted. A Basic header on another path does not change that path's result.
- The username and password come from `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. They are not a `users` row and they are not the UI `ADMIN_USERNAME` / `ADMIN_PASSWORD`.
- A blank username or password fails startup. The comparison is constant time. The password and the `Authorization` header are not logged.
- Controller: `SessionController.getPublicKey`
- `JwtTokenProvider.getWrappedPublicKey` wraps the configured Base64 key body with `BEGIN PUBLIC KEY` and `END PUBLIC KEY` and line-breaks every 64 characters.
- Tokens are signed by `JwtTokenProvider` with the PKCS#8 private key and RS256.
- `GET /gateway/session` and `GET /gateway/session/verify` keep their current checks.

### Acceptance criteria

- HTTP 200 and a PEM body that starts with `-----BEGIN PUBLIC KEY-----` when Basic credentials match.
- A token produced by login verifies with this public key.
- The private key is not in the response body.
- HTTP 401, `WWW-Authenticate: Basic`, and an empty body when the header is missing, the scheme is not Basic, or the username or password is wrong.
- `GET /gateway/session` and `GET /gateway/session/verify` are not challenged for Basic.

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

**And** the request has `cookie-session` for a Redis session that holds an access token

**And** the method is `GET`, `HEAD`, or `OPTIONS`

**When** the request reaches the gateway

**Then** `GatewayForwardFilter` sets `Authorization` to `Bearer <session access token>` and forwards the call to `targetUri`

**Given** the same cookie and a `POST`, `PUT`, `PATCH`, or `DELETE`

**And** `X-CSRF-Token` equals the Redis `csrfToken`

**When** the request reaches the gateway

**Then** the call is forwarded with the session access token

**Given** the same mutating call and a missing or different `X-CSRF-Token`

**When** the request reaches the gateway

**Then** the gateway returns HTTP 403 and does not forward

**Given** no session cookie and `Authorization: Bearer <access token>` signed by this gateway

**When** the request reaches the gateway

**Then** the gateway forwards that same bearer token

**And** it does not read Redis and does not set a cookie

**Given** the same host match and neither a session cookie nor a bearer token

**When** the request reaches the gateway

**Then** the call is still forwarded and the filter does not add `Authorization`

### Technical analysis

- Route construction: `GatewayRoutes`
- Filter: `GatewayForwardFilter` with `protocol: http`
- `protocol` defaults to `http`. The dev and acc profiles set `protocol: mcp` and are covered by [Scenario 12](#scenario-12-call-a-stockio-mcp-tool). Mutating `mcp` calls use the same cookie CSRF check or bearer check before `callTool`.
- Matching is by host, not by the `/gateway` prefix. `POST /gateway/login` on the service port is handled by `UserController` unless the host itself selects a downstream route.
- A browser forward reads the access token from the Redis session loaded by `WebSessionCookieFilter`. It compares `X-CSRF-Token` to that session's `csrfToken` on mutating methods. It does not accept the CSRF token from a cookie.
- A machine forward validates the incoming bearer with `JwtTokenProvider` and keeps that header. `reattachSessionFromBearer` does not run.
- CORS response headers `Access-Control-Allow-Origin`, `Allow-Methods`, `Allow-Headers`, and `Allow-Credentials` are deduplicated with `RETAIN_UNIQUE`.

### Acceptance criteria

- A configured `http` host is proxied to that service's `targetUri`.
- A cookie session on a safe method is forwarded with the Redis access token.
- A mutating cookie call with the matching `X-CSRF-Token` is forwarded with the Redis access token.
- A mutating cookie call with a missing or different `X-CSRF-Token` is HTTP 403 and is not forwarded.
- A valid bearer token and no session cookie is forwarded as that bearer, with no Redis write and no `Set-Cookie`.
- A request with neither credential is forwarded without a new `Authorization` header.
- A request that does not match a configured host is not forwarded by this route.

## Scenario 11: Hilla user screens

### Gherkin

**Given** the UI module is running

**When** a browser opens `/`, `/UserSignup`, `/UserLogin`, or `/UserVerify`

**Then** the matching Hilla view is shown

**And** signup, login, verify, and logout submit through `UserEndpoint` to the gateway REST API

**And** signup sends the typed password and opens `/UserVerify?token=` from `redirectUrl`

**And** verify calls `GET /gateway/verify?token=` and then opens `/UserLogin`

**And** login Base64-encodes the typed password, stores `csrfToken` in `sessionStorage`, and sets `cookie-session` on the UI host

**And** logout posts `/gateway/logout` with that cookie and `X-CSRF-Token`

**And** signup follows `redirectUrl`, verify calls `GET /gateway/verify?token=`, and login keeps `csrfToken` from the login JSON

### Technical analysis

- Routes come from the Hilla file router: `@index.tsx`, `UserSignup.tsx`, `UserLogin.tsx`, and `UserVerify.tsx`.
- `@index.tsx` renders `DashboardView`, which calls `getUserSummary` and `getUsers`.
- `UserAdapter` calls `${USER_SERVICE_URL}` (default `http://localhost:8080`).
- Signup posts the password as typed, as in [Scenario 2](#scenario-2-user-signup). Login Base64-encodes the typed password before `POST /gateway/login`, as in [Scenario 1](#scenario-1-user-login).
- Signup reads the raw token from `redirectUrl` (`/gateway/verify?token=<rawToken>`) and navigates to `/UserVerify?token=`. Verify reads that query token, calls `GET /gateway/verify`, and navigates to `/UserLogin`.
- Login reads `csrfToken` from the JSON and stores it in `sessionStorage`. It does not read an access token and it does not render the token. `UserEndpoint` copies the gateway `cookie-session` value onto the browser response for the UI host: `HttpOnly`, `SameSite=Lax`, `Path=/`. `Secure` follows the browser request scheme.
- Logout is a layout action. It forwards the browser `cookie-session` and the stored `csrfToken` as `X-CSRF-Token`, then clears both. See [Scenario 4](#scenario-4-user-logout).
- `SecurityConfig` permits `/`, `/UserSignup`, `/UserLogin`, and `/UserVerify`. The login view is `/UserLogin`.
- There is no delete-user view, no `/users` view, and no `/user/:id` view.

### Acceptance criteria

- `/` shows the dashboard summary and user list returned by the gateway.
- `/UserSignup`, `/UserLogin`, and `/UserVerify` render without a redirect to `/login`.
- Signup posts the raw password to `/gateway/sign-up` and navigates to `/UserVerify?token=`.
- Verify calls `GET /gateway/verify?token=` and navigates to `/UserLogin`.
- Login posts a Base64 password to `/gateway/login`, keeps `csrfToken` off the page, and sets `cookie-session` on the UI response.
- Logout posts `/gateway/logout` with `Cookie: cookie-session=...` and `X-CSRF-Token`.
- The login view does not expect `accessToken` in the login JSON.

## Scenario 12: Call a Stockio MCP tool

### Gherkin

**Given** a service whose `protocol` is `mcp`

**And** the gateway has exactly one SYNC MCP client

**When** a client sends `POST /allocation_and_stock_projection` to one of that service's hosts with a JSON object body

**And** the call has either a session cookie with a matching `X-CSRF-Token` or a valid bearer token and no session cookie

**Then** `GatewayForwardFilter` continues the chain and `GatewayMcpToolFilter` calls `McpSyncClient.callTool` with that path segment and those arguments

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
- A mutating `mcp` call uses the same gate as [Scenario 10](#scenario-10-forward-a-host-matched-http-request): cookie plus `X-CSRF-Token`, or a bearer token and no cookie. A failed check does not call the tool.
- The shared MCP client does not receive the caller access token on its own HTTP connection. The gate decides whether `callTool` runs.
- `callTool` is blocking and runs on `Schedulers.boundedElastic()`.

### Acceptance criteria

- `POST /{toolName}` on an `mcp` host calls that tool after the cookie CSRF check or the bearer check, and does not call the gateway proxy chain.
- A mutating call with a session cookie and a missing or different `X-CSRF-Token` is HTTP 403 and does not call the tool.
- Empty tool content is HTTP 204. Text content is HTTP 200. `isError` is HTTP 502.
- A non-object body is HTTP 400. A non-POST method is HTTP 405. A multi-segment path is HTTP 404.
- Route construction fails when an `mcp` service does not have exactly one `McpSyncClient`.

## Scenario 13: Ask the model to use an MCP tool

### Gherkin

**Given** the acc profile has created a `ChatClient` with the MCP `ToolCallbackProvider`

**And** the session has an access token

**And** `X-CSRF-Token` equals that session's `csrfToken`

**When** a client sends `POST /gateway/mcp/chat` with `{ "prompt": "allocate this demand" }`

**Then** the gateway returns HTTP 200 and the model text

**And** the model, not the gateway, chooses which MCP tool to call

**Given** the session has no access token

**When** the same request is sent

**Then** the response is HTTP 401 and the model is not called

### Technical analysis

- Controller: `McpChatController`
- Bean: `McpChatConfig.chatClient`, created only when `ChatClient.Builder` and `ToolCallbackProvider` exist.
- The chat model is Ollama at `OLLAMA_BASE_URL` (default `http://localhost:11434`). The model name is `OLLAMA_CHAT_MODEL` (default `llama3.1`). No API key is stored in the repository.
- Host-matched MCP calls use `McpSyncClient` and do not call Ollama. See [Scenario 12](#scenario-12-call-a-stockio-mcp-tool).
- The MCP client stays the SYNC streamable-HTTP connection to `http://127.0.0.1:9090/mcp`.
- A prompt does not guarantee `allocation_and_stock_projection`.

### Acceptance criteria

- HTTP 200 returns the model text when the session access token is present and `X-CSRF-Token` matches.
- HTTP 403 when the session cookie is present and `X-CSRF-Token` is missing or different. The model is not called.
- HTTP 401 when the session is missing or the access token is blank.
- The chat call runs on `Schedulers.boundedElastic()`.

## Scenario 14: Read the Redis session for a cookie

### Gherkin

**Given** Redis holds a session document at `session:cookie-session:<uuid>`

**When** the client calls `GET /gateway/session` with cookie `cookie-session=<uuid>`

**Then** the gateway returns HTTP 200 and the session fields for that cookie

**And** the body has no `accessToken`, `refreshToken`, or `sessionKey`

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
- The body returns `userId`, `authenticated`, `csrfToken`, and `sessionCookieExpiresAt`. It omits `accessToken`, `refreshToken`, and `sessionKey`. Those values stay in Redis.

### Acceptance criteria

- HTTP 200 returns `csrfToken` and the session profile for the cookie, and it does not return `accessToken`, `refreshToken`, or `sessionKey`.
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

## Scenario 17: Issue a machine access token

### Gherkin

**Given** a user row with `verified = true` and a BCrypt password

**When** the client posts `AuthRequest` to `/gateway/token` and the password field is Base64 of the original password

**Then** the gateway returns HTTP 200 with `userId`, `authenticated`, and `accessToken`

**And** the access token has no `sid` claim

**And** the response sets no cookie and writes no Redis session

**Given** an unknown email, a password that does not match, or a user with `verified = false`

**When** the client posts a Base64 password to `/gateway/token`

**Then** the gateway returns HTTP 401

**Given** a password field that is not valid Base64

**When** the client posts to `/gateway/token`

**Then** the gateway returns HTTP 400

**Given** a non-expired access token from this endpoint

**When** the client sends it as `Authorization: Bearer` on a later call and sends no session cookie

**Then** the gateway validates the signature and expiry and forwards that token

**And** it does not create a Redis session or set `cookie-session`

### Technical analysis

- Endpoint: `POST /gateway/token`
- Controller: `UserController`
- The credential check matches [Scenario 1](#scenario-1-user-login): Base64 password, BCrypt, and `verified = true`.
- `JwtTokenProvider` signs one RS256 access token with no `sid` and no refresh token. Lifetime is `validityAccessTokenInHours`.
- `WebSessionCookieFilter` does not run for `/gateway/token`, so login itself does not create an anonymous cookie.
- Logout for this token is the client discarding it. The gateway does not keep a denylist.
- A later host-matched call uses the bearer branch in [Scenario 10](#scenario-10-forward-a-host-matched-http-request).

### Acceptance criteria

- HTTP 200 and an access token without `sid` for a verified user and a correct Base64 password.
- No `Set-Cookie` and no new Redis session key.
- HTTP 401 for an unknown user, a wrong password, and an unverified user.
- HTTP 400 for a password that is not valid Base64.
- A following bearer call does not write a Redis session and does not set `cookie-session`.
