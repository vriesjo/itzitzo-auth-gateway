# Auth Gateway Software Architecture

## Stack

- **Backend:** Kotlin 2.2 on Java 21, Spring Boot 3.4.4, Spring WebFlux, and Spring Cloud Gateway.
- **Frontend:** Vaadin 24.10 with Hilla and React. The UI is a separate Gradle module that calls the gateway over HTTP.
- **Database:** PostgreSQL. User persistence is blocking JDBC behind a `UserRepository` port. Runtime configuration selects jOOQ (default) or Hibernate/JPA.
- **Session store:** Redis, through Spring Data Redis reactive. The browser receives an HttpOnly session cookie. Redis holds the session document, including tokens.
- **Tokens:** RSA JWTs signed with RS256. The private key signs tokens. `GET /gateway/session/public-key` returns the public key as PEM after HTTP Basic authentication.
- **Testing:** JUnit 5, MockK, Testcontainers, and a separate Gatling Kotlin module.
- **Telemetry:** A server span wraps each exchange. Manual OpenTelemetry spans on controller, service, and repository methods are children of that span. `spring.reactor.context-propagation` is `auto`. Reactor operators also restore the OpenTelemetry context that was current when they subscribed, so a span started after a thread hop stays on that trace. The service exports OTLP to `http://127.0.0.1:4318` by default. `make up` starts `otel/opentelemetry-collector-contrib`, which writes traces, metrics, and logs to `service/telemetry/my-telemetry-output.json` and exposes metrics on `:8889`. Prometheus on host port `6060` scrapes that endpoint. The logs pipeline also exports to Loki at `http://host.docker.internal:3100/otlp`. The traces pipeline also exports to Tempo at `http://host.docker.internal:4418`. There is no Java agent.
- **Build:** Gradle Wrapper with modules `api`, `service`, `ui`, and `performance`. `./gradlew ktlintCheck` and `./gradlew ktlintFormat` check and format hand-written Kotlin. GitHub Actions runs `ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. Build, test, Trivy, and image jobs stay manual. Tekton can run Gatling.

## Overview

The auth gateway is two deployable applications:

1. The `service` module authenticates users, stores accounts in PostgreSQL, keeps session documents in Redis, signs JWTs, and can forward host-matched HTTP calls to a configured downstream service with a bearer token.
2. The `ui` module is a Hilla application. Its browser-callable `UserEndpoint` uses `UserAdapter` to call the gateway REST API. It does not talk to PostgreSQL or Redis itself.

A request to the gateway service passes WebFlux filters before a controller or a gateway route:

1. `RequestTelemetryFilter` starts a server span for the exchange and keeps it current for the rest of the chain. An incoming W3C `traceparent` becomes the parent. The span records the method, path, and response status. When the chain finishes, the same filter logs the method, path, status, duration, remote address, cookies, and headers.
2. `SessionCookieFilter` creates a session cookie when none is present, or reloads the Redis session when the cookie is present. A request with no cookie and `Authorization: Bearer <accessToken>` reissues the existing cookie when the token's `sid` claim names a Redis session whose stored access token is that same token. `GET /gateway/session`, `POST /gateway/verify`, and `GET /favicon.ico` skip this filter. `/swagger-ui/**` and `/v3/api-docs/**` also skip it, so the documentation pages do not set `cookie-session`.
3. `/gateway/**` requests are handled by `UserController` and `SessionController`.
4. A request whose `Host` matches a configured `gateway.services[].baseDomains` entry is a Spring Cloud Gateway route. `GatewayServiceFilter` continues that route. `protocol: http` copies the session access token into `Authorization` and forwards the call to `targetUri`. `protocol: mcp` continues to `McpToolCallFilter`, which calls one MCP tool and does not proxy `targetUri`.

Local controller routes and downstream forwarding are different paths. A call to `localhost:8080/gateway/login` is a controller call. A call whose host is `services.dev.itzitzo.nl` is eligible for forwarding when that host is configured.

This document describes the implemented source. Checked-in dev, acc, and prd profiles name downstream hosts and target URIs. Dev and prd proxy HTTP. Acc calls the Stockio MCP server. Those files do not prove that DNS, ECS, or the downstream service are deployed.

### Design patterns

- **Ports and adapters:** `UserRepository` is the persistence port. `UserJooqRepository` and `UserHibernateRepository` are the adapters. `UserAdapter` is the UI's outbound HTTP adapter to the gateway.
- **Constructor injection:** Spring constructs services, repositories, filters, and controllers. Tests replace collaborators with mocks or test containers.
- **Runtime adapter selection:** `user.repository.type` selects `jooq` or `hibernate`. Any other value fails startup. jOOQ is the default when the property is missing.
- **Thin inbound controllers:** Controllers map sealed results to HTTP status codes. Password checks, token creation, and repository calls stay in `UserService` and `SessionService`.
- **Filter chain:** WebFilters run for every exchange. `GatewayServiceFilter` is a per-route `GatewayFilter`, so it runs only for a matched gateway route.
- **Coroutine offload:** Blocking JDBC calls from `UserService`, and the user lookup inside token rotation, run in `withContext(vtDispatcher)`. The dispatcher is a virtual-thread-per-task executor. Redis session I/O stays on the reactive Redis client.
- **Externalized configuration:** Database, Redis, CORS, JWT keys, cookie flags, and downstream routes come from YAML and environment variables.

## Modules and technology

| Area | Purpose |
| --- | --- |
| `api/` | Shared request and response types: `AuthRequest`, `LoginResponse`, `SignupResponse`, `UserResponse`, `UserSummaryResponse`, `SessionDetails`, `ErrorResponse`. |
| `service/.../adapter/inbound` | REST controllers, WebFilters, host routes, the downstream `Authorization` header, HTTP exceptions, and Base64 password decoding. |
| `service/.../application` | `UserService`, `JwtTokenProvider`, the session cookie, and the exchange session holder. |
| `service/.../domain` | `SessionService`, `User`, query types, result types, and BCrypt password checks. |
| `service/.../domain/port` | `UserRepository`. |
| `service/.../infra` | jOOQ and Hibernate adapters, the repository-type check, Redis sessions, and Redis client configuration. |
| `ui/` | Hilla views, `UserEndpoint`, and `UserAdapter`. |
| `performance/` | Gatling simulations for signup, verify, and login. |
| `service/src/main/resources/db/migration` | `users` DDL applied by Spring SQL init, plus an unused `sessions` DDL file. |

The service uses Spring Cloud Gateway, WebFlux, jOOQ, Hibernate, HikariCP, the PostgreSQL JDBC driver, Spring Data Redis reactive, jjwt, Spring Security's BCrypt, and Kotlin coroutines. The UI uses Vaadin, Hilla, and Spring Security (`VaadinWebSecurity`). There is no R2DBC driver on the user path. JDBC remains blocking and is moved off the Netty event loop at the service boundary.

## System context

```mermaid
flowchart LR
    Browser["Browser"] --> UI["Hilla UI<br/>port 7070"]
    Client["HTTP client"] --> GW["Auth gateway service<br/>port 8080"]
    UI -->|"WebClient REST"| GW
    GW --> DB[("PostgreSQL users")]
    GW --> Redis[("Redis session documents")]
    GW -->|"Host-matched route"| Downstream["Configured downstream HTTP service"]
    Operator["Operator"] --> GW
```

The UI base URL defaults to `http://localhost:8080` through `user.service.base-url` / `USER_SERVICE_URL`. The gateway default port is `8080`. The UI default port is `7070`.

PostgreSQL is the account store. Redis is the session store. The `sessions` SQL script in `db/migration/V2_create_sessions.sql` is not referenced by `spring.sql.init` and is not read by `SessionRedisRepository`.

Downstream forwarding happens only when the request host matches `gateway.services`. The checked-in profiles each define one service id, `itzitzo`:

| Profile | Hosts | Target |
| --- | --- | --- |
| `dev` | `services.dev.itzitzo.nl`, `services.dev.itzitzo.nl:8080` | MCP at `http://127.0.0.1:9090/mcp`. `protocol: mcp`. `targetUri` is not proxied. |
| test | `services.dev.itzitzo.nl`, `services.dev.itzitzo.nl:8080` | `https://services.dev.itzitzo.nl` in test YAML |
| `acc` | `services.acc.itzitzo.nl`, `services.acc.itzitzo.nl:8080` | MCP at `http://127.0.0.1:9090/mcp`. `protocol: mcp`. `targetUri` is not proxied. |
| `prd` | `services.prd.itzitzo.nl`, `services.prd.itzitzo.nl:8080` | `http://10.1.102.157:8081/feeds` |

`application.yaml` does not define `gateway.services`. A profile or other property source must supply that list because `GatewayRoutes` builds routes from it.

## Security boundaries

### Session cookie and tokens

`application.yaml` sets the session cookie to `HttpOnly`, `Secure`, `SameSite=Lax`, and path `/`. The cookie name defaults to `cookie-session`. The cookie value is a random UUID. The Redis key is `session:` plus the session key `cookie-session:<uuid>`.

The cookie does not contain the JWT. Redis stores a `SessionDetails` JSON document: session key, optional user id, authenticated flag, access token, refresh token, CSRF token, and cookie expiry.

`POST /gateway/login` returns the user, `csrfToken`, and `sessionCookieExpiresAt`. The access token and refresh token stay in Redis. `POST /gateway/token` returns an access token with no `sid`, no cookie, and no Redis session. Downstream services validate tokens with the public key. A browser forward attaches the Redis access token. A request with no session cookie forwards the incoming bearer token after signature and expiry checks.

There is no key pool and no key rotation. Both PEM bodies are supplied as Base64 environment values, `JWT_PRIVATE_KEY_BASE64` and `JWT_PUBLIC_KEY_BASE64`, without the PEM header and footer. The public-key endpoint adds the `BEGIN PUBLIC KEY` / `END PUBLIC KEY` framing. The private key is not returned by any endpoint. That endpoint requires HTTP Basic for `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. A blank value for either variable prevents startup.

### Authentication of gateway endpoints

| Rule | Where it is enforced |
| --- | --- |
| Login and machine token require a known user, a BCrypt password match, and `verified = true`. | `UserService.login` and `UserService.issueAccessToken`. The controller maps every failure to HTTP 401. |
| Login and machine token decode the password as Base64 before the BCrypt check. | `UserController` calls `decodeBase64`. Invalid Base64 becomes HTTP 400 through `CustomException`. |
| Signup stores BCrypt of the password string as received and a one-time verify token. | `UserService.signup` does not Base64-decode. Redis key `verify:<sha256>` expires after 900 seconds. |
| Verification consumes that token and sets `verified = true` for the matching unverified user. | `GET /gateway/verify?token=` GETDEL's the Redis key, then `UserRepository.verifyUser`. A missing or reused token is HTTP 401. |
| `GET /gateway/session/verify` requires `Authorization: Bearer <jwt>` and checks the RS256 signature and expiry. | `SessionController.verifyToken`. It does not read Redis or the user table. |
| `GET /gateway/users` and `GET /gateway/user/summary` have no session or role check. | `UserController`. |
| JWT `roles` claims are written as `ROLE_USER`. Validation does not enforce them. | `JwtTokenProvider.validateToken`. |
| Mutating requests that send `cookie-session` require `X-CSRF-Token` equal to the Redis `csrfToken`. | `CsrfFilter`. `POST /gateway/login` is exempt. A missing or different header is HTTP 403. |
| A browser forward sends the Redis access token. A bearer request with no session cookie sends that bearer when it validates. | `GatewayForwardFilter`. An invalid bearer and no session is HTTP 401 and is not forwarded. |

Access tokens are signed with RS256 and expire after `validityAccessTokenInHours` (minimum 4). Refresh tokens expire after `validityRefreshTokenInDays` (minimum 10) and exist only in the browser Redis session. A machine access token has no `sid` and no refresh token.

`SessionService.rotateTokens` runs while an existing cookie is reloaded. When the access token fails validation and the refresh token still validates, it creates a new access token on the in-request session parameters. That method does not call `saveSession`, so the new access token is not written back to Redis by the rotation method.

### UI authentication

The UI `SecurityConfig` extends `VaadinWebSecurity`, permits `/`, `/UserSignup`, `/UserLogin`, and `/UserVerify`, and calls `setLoginView(http, "/UserLogin")`. Those Hilla views set `loginRequired: false`.

| Route | View |
| --- | --- |
| `/` | `@index.tsx`, which renders `DashboardView` |
| `/UserLogin` | `UserLogin.tsx` |
| `/UserSignup` | `UserSignup.tsx` |
| `/UserVerify` | `UserVerify.tsx` |

`UserEndpoint` is annotated `@AnonymousAllowed`. Signup posts the typed password and the view opens `/UserVerify?token=` from `redirectUrl`. Verify calls `GET /gateway/verify?token=` and opens `/UserLogin`. Login Base64-encodes the typed password. The endpoint copies the gateway `cookie-session` value onto the UI host as `HttpOnly`, `SameSite=Lax`, `Path=/`, and sets `Secure` only when the browser request is HTTPS. The view stores `csrfToken` in `sessionStorage` and does not render it. The layout logout sends that cookie and `X-CSRF-Token` to `POST /gateway/logout`, then clears both. There is no delete-user view, no `/users` route, and no `/user/:id` route. Spring Security's in-memory user is `ADMIN_USERNAME` / `ADMIN_PASSWORD`, defaulting to `admin` / `password123`, and is separate from gateway accounts in PostgreSQL.

## C4 - level 3 component diagram

- **Inbound adapters** accept REST calls and host-matched gateway routes.
- **Application services** log in, sign up, verify, and delete users.
- **Domain services** manage the session: create, extend, rotate, and verify it.
- **Domain port** is `UserRepository`.
- **Outbound adapters** implement PostgreSQL and Redis.

```mermaid
flowchart LR
    UI["Hilla UserEndpoint"] --> Adapter["UserAdapter"]
    Client["HTTP client"] --> Filters

    subgraph Core["Gateway service"]
        subgraph Inbound["Inbound adapters"]
            Filters["RequestTelemetryFilter then SessionCookieFilter"]
            Users["UserController"]
            Sessions["SessionController"]
            Routes["GatewayRoutes"]
            ServiceFilter["GatewayServiceFilter"]
        end
        subgraph UseCases["Application services"]
            UserSvc["UserService"]
            Jwt["JwtTokenProvider"]
        end
        subgraph Domain["Domain"]
            SessionSvc["SessionService"]
        end
        subgraph Ports["Ports"]
            Repo["UserRepository"]
        end
        subgraph Adapters["Outbound adapters"]
            Jooq["UserJooqRepository"]
            Hibernate["UserHibernateRepository"]
            RedisRepo["SessionRedisRepository"]
        end
    end

    Adapter --> Users
    Filters --> Users
    Filters --> Sessions
    Filters --> Routes
    Routes --> ServiceFilter
    Users --> UserSvc
    Sessions --> SessionSvc
    UserSvc --> Repo
    UserSvc --> SessionSvc
    UserSvc --> Jwt
    SessionSvc --> Jwt
    SessionSvc --> RedisRepo
    SessionSvc --> Repo
    Jooq -.->|"user.repository.type=jooq"| Repo
    Hibernate -.->|"user.repository.type=hibernate"| Repo
    ServiceFilter --> Downstream["Downstream targetUri"]
    Jooq --> DB[("PostgreSQL")]
    Hibernate --> DB
    RedisRepo --> Redis[("Redis")]

    classDef inbound fill:#e3f2fd,stroke:#1565c0
    classDef usecase fill:#e8f5e9,stroke:#2e7d32
    classDef domain fill:#fff3e0,stroke:#ef6c00
    classDef port fill:#f3e5f5,stroke:#7b1fa2
    classDef adapter fill:#fce4ec,stroke:#ad1457
    classDef external fill:#eeeeee,stroke:#616161
    class Filters,Users,Sessions,Routes,ServiceFilter inbound
    class UserSvc,Jwt usecase
    class SessionSvc domain
    class Repo port
    class Jooq,Hibernate,RedisRepo adapter
    class UI,Client,Adapter,Downstream,DB,Redis external
```

`Application` defines the Hikari data source and the `vtDispatcher` bean. `WebFluxGlobalExceptionHandler` maps `CustomException` to its status, binding failures and malformed JSON to HTTP 400, and any other uncaught exception to HTTP 500 with a generic message.

### Component responsibilities

| Component | Responsibility |
| --- | --- |
| `RequestTelemetryFilter` | Start one server span for the exchange and keep it current for the rest of the chain. Log method, path, status, duration, remote address, cookies, and headers after the exchange completes. Order is `HIGHEST_PRECEDENCE`. |
| `SessionCookieFilter` | Create a 10-day session cookie and Redis document when the cookie and `Authorization` bearer are both absent. When the cookie is present, load Redis and reissue the cookie. A bearer token with no cookie does not create a session. `GET /gateway/session`, `POST /gateway/sign-up`, `GET /gateway/verify`, `POST /gateway/token`, `GET /favicon.ico`, `/swagger-ui/**`, and `/v3/api-docs/**` skip this filter. Order is `HIGHEST_PRECEDENCE + 200`. |
| `CsrfFilter` | On `POST`, `PUT`, `PATCH`, and `DELETE` with `cookie-session`, require `X-CSRF-Token` to match the session. Order is `HIGHEST_PRECEDENCE + 300`. |
| `UserController` | Map signup, verify, browser login, machine token, logout, delete, user list, and summary onto `UserService`. |
| `PublicKeyBasicSecurityConfig` | Require HTTP Basic on `GET /gateway/session/public-key`. Every other exchange skips this chain. |
| `SessionController` | Return the session profile for the `cookie-session` cookie, without tokens or the session key. Return the PEM public key after the Basic check. Verify a bearer token's signature and expiry. |
| `UserService` | Check credentials, create RS256 tokens on login, and offload repository calls onto `vtDispatcher`. |
| `SessionService` | Save and reload Redis sessions, return the document for a cookie value, format the public key, and rotate an expired access token in memory when the refresh token is still valid. |
| `JwtTokenProvider` | Parse PKCS#8 and X.509 RSA keys, sign RS256 JWTs, and validate them with the public key. |
| `UserRepository` | Create, verify, delete, find, count, and paginate users without exposing jOOQ or JPA types. |
| `GatewayRoutes` | Build one route per configured service, matched by host. `protocol: http` proxies `targetUri`. `protocol: mcp` installs `McpToolCallFilter` and uses route URI `no://op`. |
| `GatewayForwardFilter` | Continue the gateway chain. A session access token becomes `Authorization`. A request with no session keeps a valid incoming bearer and does not read Redis. |
| `McpToolCallFilter` | `POST /{toolName}` calls `McpSyncClient.callTool` and does not continue the proxy chain. |
| `McpChatController` | `POST /gateway/mcp/chat` sends a prompt to `ChatClient`. Local Ollama chooses the MCP tool. Requires a session access token. Host-matched MCP calls do not use this model. |
| `UserAdapter` | Call the gateway from the UI with a blocking `WebClient`. |
| `WebFluxGlobalExceptionHandler` | Map exceptions to `ErrorResponse` (`httpStatus`, `code`, `path`, `error`, `message`, `details`, `timestamp`). |

## Interfaces

Controller routes on the auth gateway service. A call to these paths on the service port is handled by `UserController`, `SessionController`, or `McpChatController`. A request whose host matches `gateway.services` is a separate Spring Cloud Gateway route and is not one of these paths.

```mermaid
---
config:
  look: handDrawn
  theme: dark
---
flowchart LR
    subgraph ClientGroup["Client"]
        direction TB
        HttpClient["HTTP client"]
        Hilla["Hilla UI"]
    end

    subgraph API["Auth gateway"]
        direction TB

        subgraph Account["📁 /gateway"]
            direction LR
            SignUp(["POST /sign-up"]):::postMethod
            Verify(["POST /verify"]):::postMethod
            Login(["POST /login"]):::postMethod
            Logout(["POST /logout"]):::postMethod
        end

        subgraph Users["📁 /gateway/user"]
            direction LR
            UserList(["GET /users"]):::getMethod
            UserSummary(["GET /user/summary"]):::getMethod
            UserDelete(["POST /user"]):::postMethod
        end

        subgraph Session["📁 /gateway/session"]
            direction LR
            SessionGet(["GET /session"]):::getMethod
            PublicKey(["GET /public-key"]):::getMethod
            SessionVerify(["GET /verify"]):::getMethod
        end

        subgraph Mcp["📁 /gateway/mcp"]
            Chat(["POST /chat"]):::postMethod
        end
    end

    subgraph Outcomes["HTTP status"]
        direction TB
        S200(("200")):::successStatus
        S4XX(("400 · 401 · 404")):::clientErrStatus
        S500(("500")):::serverErrStatus
    end

    ClientGroup -- "Request" --> API
    API -- "Response" --> ClientGroup
    API --> Outcomes

    classDef default fill:#18181b,stroke:#e4e4e7,stroke-width:2px,color:#f4f4f5;
    classDef getMethod fill:#18181b,stroke:#4ade80,stroke-width:2px,color:#4ade80;
    classDef postMethod fill:#18181b,stroke:#38bdf8,stroke-width:2px,color:#38bdf8;

    classDef successStatus fill:#166534,stroke:#4ade80,stroke-width:2px,color:#f4f4f5;
    classDef clientErrStatus fill:#854d0e,stroke:#facc15,stroke-width:2px,color:#f4f4f5;
    classDef serverErrStatus fill:#991b1b,stroke:#f87171,stroke-width:2px,color:#f4f4f5;

    style ClientGroup fill:transparent,stroke:none,color:#facc15
    style API fill:#141618,stroke:#4ade80,stroke-width:3px,color:#facc15
    style Account fill:#18181b,stroke:#38bdf8,stroke-width:2px,color:#f4f4f5
    style Users fill:#18181b,stroke:#38bdf8,stroke-width:2px,color:#f4f4f5
    style Session fill:#18181b,stroke:#38bdf8,stroke-width:2px,color:#f4f4f5
    style Mcp fill:#18181b,stroke:#38bdf8,stroke-width:2px,color:#f4f4f5
    style Outcomes fill:#18181b,stroke:#a1a1aa,stroke-width:2px,color:#f4f4f5
```

Paths in the diagram are suffixes of the group. `POST /sign-up` is `POST /gateway/sign-up`.

### HTTP endpoints

| Method and path | Behavior |
| --- | --- |
| `POST /gateway/sign-up` | Body `AuthRequest` (`email`, `password`). Inserts an unverified user. Password is hashed as received. HTTP 200 with `SignupResponse`, `redirectUrl` `/gateway/verify?token=<rawToken>`, and `UserResponse`. HTTP 401 with `SignupResponse` and no user when insert fails, including a duplicate email. |
| `GET /gateway/verify?token=` | Hashes the token, GETDEL's `verify:<sha256>`, and sets `verified = true`. HTTP 200 with `status`, `message`, and `redirectUrl` `/gateway/login`. HTTP 401 when the token is missing, expired, or already used. No session cookie. |
| `POST /gateway/login` | Body `AuthRequest`. Password is Base64-decoded. HTTP 200 with the user, `csrfToken`, and `sessionCookieExpiresAt` when the user exists, the password matches, and `verified` is true. The body has no access token, refresh token, or session key. Login replaces the anonymous session with a new session id. HTTP 401 for unknown user, bad password, or unverified user. HTTP 400 for invalid Base64. |
| `POST /gateway/token` | Same credential check as login. HTTP 200 with `userId`, `authenticated`, and an access token that has no `sid`. No cookie and no Redis session. HTTP 401 or 400 as for login. |
| `POST /gateway/logout` | Requires the session cookie and a matching `X-CSRF-Token`. Deletes the Redis session, clears the cookie, and returns HTTP 200. |
| `POST /gateway/user` | Deletes the PostgreSQL user when the session parameters contain a user id. The controller returns HTTP 200 and ignores `UserDeleteResult`. The Redis session is not deleted. |
| `GET /gateway/users?isVerified=` | Required boolean query parameter. Returns up to 20 `UserResponse` rows for that verification flag. No authentication check. |
| `GET /gateway/user/summary` | Returns `activeUsers` (verified count) and `expiredSignups` (unverified count). No authentication check. |
| `GET /gateway/session` | Reads the `cookie-session` cookie and returns `userId`, `authenticated`, `csrfToken`, and `sessionCookieExpiresAt`. The body omits `accessToken`, `refreshToken`, and `sessionKey`. HTTP 404 when the Redis document is missing. HTTP 400 when the cookie is missing or blank. `SessionCookieFilter` does not run for this path. |
| `GET /gateway/session/public-key` | Requires `Authorization: Basic` for `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. HTTP 200 returns the configured public key as a PEM string. HTTP 401 with `WWW-Authenticate: Basic` and an empty body when the header is missing, is not Basic, or the credentials are wrong. A blank key fails the request. |
| `GET /gateway/session/verify` | Requires `Authorization: Bearer <token>`. HTTP 200 when the signature and expiry validate. HTTP 401 when the header is missing, is not a Bearer token, or validation fails. |
| Host-matched `http` route | Forwards to the configured `targetUri` and deduplicates CORS response headers. A session cookie on a mutating method also needs a matching `X-CSRF-Token`. The forward then sends the Redis access token. A bearer token with no cookie is forwarded when it validates. |
| Host-matched `mcp` route | `POST /{toolName}` calls that MCP tool with the JSON object body. HTTP 204 when the tool returns no content, HTTP 200 with text content, HTTP 502 when the tool reports an error. `generate_excel_report` returns a filesystem path as text. The route does not proxy `targetUri`. |
| `POST /gateway/mcp/chat` | Body `{ "prompt": "..." }`. HTTP 200 with the Ollama model text when the session has an access token. HTTP 401 otherwise. Present when the Ollama chat model and MCP client beans exist. Host-matched MCP calls do not use the model. |
| Malformed JSON | HTTP 400 `ErrorResponse` from `WebFluxGlobalExceptionHandler`. |
| Uncaught server error | HTTP 500 `ErrorResponse` with message `An unexpected error occurred`. |

Signup's `UserResponse` contains `userId`, `email`, and `verified`. `userId` is the generated `users.id`.

Browser login response shape:

```json
{
  "httpStatus": 200,
  "user": {
    "userId": 1,
    "email": "user@example.com",
    "verified": true
  },
  "csrfToken": "<uuid>",
  "sessionCookieExpiresAt": "2026-11-20T12:00:00.000+0100"
}
```

The JWT subject is the user's `username` column, which signup sets to the email. The claims map includes `roles.auth = ROLE_USER`.

### Hilla endpoint

`UserEndpoint` exposes `getUserSummary`, `getUsers`, `signup`, `verify`, `login`, and `logout` to the browser. Signup returns `SignupResponse`, including `redirectUrl`, and the view navigates to `/UserVerify?token=`. Verify takes the raw token and calls `GET /gateway/verify`, then the view navigates to `/UserLogin`. Login Base64-encodes the typed password, returns `LoginResponse` with `csrfToken`, and throws when the status is not 200. The view stores `csrfToken` in `sessionStorage`. `logout` forwards the browser `cookie-session` and that token as `X-CSRF-Token`.

## Supported flows

| Flow | Trigger | Outcome |
| --- | --- | --- |
| [Session cookie](#session-cookie-flow) | Any gateway request | A Redis session and `cookie-session` cookie exist for the exchange. |
| [Signup](#signup-flow) | `POST /gateway/sign-up` | Unverified PostgreSQL user, or HTTP 401. |
| [Verify](#verify-flow) | `GET /gateway/verify?token=` | `verified` becomes true, or HTTP 401. |
| [Login](#login-flow) | `POST /gateway/login` | New Redis session, cookie, and `csrfToken` in the body, or HTTP 401 / 400. |
| [Machine token](#login-flow) | `POST /gateway/token` | Access token with no session, or HTTP 401 / 400. |
| [Logout](#logout-flow) | `POST /gateway/logout` | Redis session deleted and cookie cleared. |
| [Delete user](#delete-user-flow) | `POST /gateway/user` | User row deleted when a session user id is present. |
| [Session lookup](#session-lookup) | `GET /gateway/session` | Stored `SessionDetails`, HTTP 404, or HTTP 400. |
| [Public key and bearer check](#public-key-and-bearer-check-flow) | `GET /gateway/session/public-key` or `GET /gateway/session/verify` | PEM public key, or token accepted / rejected. |
| [Downstream forward](#downstream-forward-flow) | Host matches `gateway.services` | Request forwarded, with `Authorization` when a session access token exists. |
| [User list and summary](#user-list-and-summary-flow) | GET list or summary | Counts and rows from the selected repository. |

Email delivery, account recovery, RBAC enforcement, key rotation, a public user-detail route, and GitHub Actions execution of Gatling are not implemented. The SQL `sessions` table is not part of the runtime session path.

### Session cookie flow

```mermaid
sequenceDiagram
    actor Client
    participant Filter as SessionCookieFilter
    participant Sessions as SessionService
    participant Redis as Redis

    Client->>Filter: Request
    alt Cookie cookie-session is absent
        Filter->>Sessions: createSessionCookie
        Sessions->>Sessions: UUID cookie, 10 day max-age, new CSRF token
        Sessions->>Redis: SET session:cookie-session:uuid
        Sessions-->>Client: Set-Cookie
    else Cookie is present
        Filter->>Sessions: extendSessionCookie
        Sessions->>Redis: GET session document
        Sessions->>Sessions: rotateTokens when access is invalid and refresh is valid
        Sessions-->>Client: Reissued Set-Cookie
    end
    Filter->>Filter: Continue the filter chain
```

`GET /gateway/session`, `POST /gateway/sign-up`, `GET /gateway/verify`, `POST /gateway/token`, `GET /favicon.ico`, `/swagger-ui/**`, and `/v3/api-docs/**` do not pass through this filter. A bearer token with no cookie does not create a session and does not set `cookie-session`.

The first cookie uses a max-age of 10 days. Reloading a session reissues the cookie from the stored expiry. Redis TTL is the duration from slightly before now until `sessionCookieExpiresAt`. A missing Redis document on reload throws `IllegalStateException` from `extendSessionCookie`. The filter's `doOnError` callback calls `createSessionCookie`, which adds a new `Set-Cookie` immediately, and the chain still continues. That callback does not subscribe to the Mono returned by `createSessionCookie`, so the replacement session is not saved to Redis from that error path.

### Signup flow

```mermaid
sequenceDiagram
    actor User
    participant UI as Hilla UserEndpoint
    participant API as UserController
    participant Svc as UserService
    participant DB as PostgreSQL

    User->>UI: Email and password
    UI->>API: POST /gateway/sign-up
    API->>Svc: signup(email, password as received)
    Svc->>DB: Insert unverified user, BCrypt password
    alt Insert succeeds
        DB-->>API: Repository result
        API-->>UI: 200 SignupResponse
    else Unique violation or other insert error
        API-->>UI: 401 SignupResponse
    end
```

Signup does not sign a JWT and does not call `saveSession`. The controller writes the repository result onto the request session attribute.

### Verify flow

```mermaid
sequenceDiagram
    actor User
    participant API as UserController
    participant Svc as UserService
    participant DB as PostgreSQL

    User->>API: POST /gateway/verify
    API->>API: Base64-decode password
    API->>Svc: verify(email, decoded password)
    Svc->>DB: Find by email
    alt Missing user, bad password, or already verified
        Svc-->>User: 401
    else Unverified user and matching password
        Svc->>DB: Set verified=true
        Svc-->>User: 200 empty body
    end
```

### Login flow

```mermaid
sequenceDiagram
    actor User
    participant API as UserController
    participant Svc as UserService
    participant DB as PostgreSQL
    participant JWT as JwtTokenProvider
    participant Redis as Redis

    User->>API: POST /gateway/login
    API->>API: Base64-decode password
    API->>Svc: login
    Svc->>DB: Find by email
    alt Unknown, bad password, or unverified
        Svc-->>User: 401 LoginResponse
    else Verified user and session has no access token
        Svc->>JWT: Sign access and refresh RS256 tokens
        Svc->>Redis: Save SessionDetails
        Svc-->>User: 200 LoginResponse with tokens
    else Verified user and session already has an access token
        Svc-->>User: 200 LoginResponse reusing the existing tokens
    end
```

Failed login clears tokens on the in-request session parameters. It does not delete the Redis document created earlier by `SessionCookieFilter`.

### Logout flow

`UserController.logout` completes as an empty HTTP 200 after `SessionService.deleteSession` deletes the Redis document and sets the cookie max-age to zero. `CsrfFilter` rejects the call first when `X-CSRF-Token` does not match.

### Delete user flow

When session parameters contain a user id, `UserService.delete` deletes that id on `vtDispatcher` and then returns `UserDeleteFailed`. The controller ignores the result and responds HTTP 200. When the user id is null, the repository is not called. Redis is left as it was.

### Session lookup

`GET /gateway/session` reads the `cookie-session` cookie and returns the Redis document. The Redis key is `session:` plus `cookie-session:<uuid>`. `SessionCookieFilter` does not run, so a missing document is HTTP 404 from `SessionController` instead of an error from the filter. A missing or blank cookie is HTTP 400.

### Public key and bearer check flow

```mermaid
sequenceDiagram
    actor Client
    participant Chain as PublicKeyBasicSecurity
    participant API as SessionController
    participant JWT as JwtTokenProvider

    Client->>Chain: GET /gateway/session/public-key
    alt Basic credentials match
        Chain->>API: getPublicKey
        API->>JWT: getWrappedPublicKey
        API-->>Client: 200 PEM public key
    else Missing, non-Basic, or wrong credentials
        Chain-->>Client: 401 WWW-Authenticate Basic
    end

    Client->>API: GET /gateway/session/verify, Bearer token
    API->>JWT: validateToken
    alt Signature and expiry are valid
        API-->>Client: 200
    else Missing header or invalid token
        API-->>Client: 401
    end
```

### Downstream forward flow

```mermaid
sequenceDiagram
    actor Client
    participant Route as GatewayRoutes
    participant Filter as GatewayServiceFilter
    participant Tool as McpToolCallFilter
    participant Downstream as targetUri
    participant Stockio as MCP server

    Client->>Route: Request with a configured Host
    alt protocol http
        Route->>Filter: Gateway filter chain
        alt Session access token is non-blank
            Filter->>Filter: Set Authorization Bearer token
        else No access token
            Filter->>Filter: Leave Authorization unchanged
        end
        Filter->>Downstream: Forwarded request
        Downstream-->>Client: Downstream response
    else protocol mcp
        Route->>Filter: Gateway filter chain
        Filter->>Tool: chain.filter
        Tool->>Stockio: callTool
        Stockio-->>Client: 204, text, or 502
    end
```

Controller routes under `/gateway` are not this flow. They run when the host does not select a gateway route. `POST /gateway/mcp/chat` is a controller route. It uses `ChatClient` with the MCP tools and requires a session access token. Local Ollama chooses the tool. A host-matched `mcp` call does not contact Ollama.

### User list and summary flow

`GET /gateway/users?isVerified=true|false` calls `findUsersByQuery` with a limit of 20 and offset 0. `GET /gateway/user/summary` counts verified rows into `activeUsers` and unverified rows into `expiredSignups`. Both repository calls run on `vtDispatcher`. The list response uses `userId`, `email`, and `verified`. It does not return the password hash.

## Persistence model

| Store | Identity | What is stored |
| --- | --- | --- |
| PostgreSQL `users` | `id` serial primary key, unique `username`, unique `email` | `password` BCrypt hash, `created_at`, `verified` default false. Signup writes the email into both `username` and `email`. |
| Redis session | `session:cookie-session:<uuid>` | JSON `SessionDetails`, with TTL derived from the cookie expiry. |
| PostgreSQL `sessions` script | Unused by the running service | `V2_create_sessions.sql` is not loaded by `spring.sql.init`. |

`spring.sql.init` runs `V1__create_users.sql` with `mode: always`. Hikari uses the PostgreSQL driver, pool name `HikariPool-AuthGateway`, autocommit off, and `TRANSACTION_READ_COMMITTED`. Pool defaults are maximum 20, minimum idle 5, connection timeout 20 seconds.

The jOOQ and Hibernate adapters implement the same operations: create, delete, verify, find, filtered list, count, and pagination. Query types include email, user id, verified flag, email-like, created-after, and composite queries. List endpoints in `UserController` only pass a verified-flag query.

## Configuration and operations

| Setting | Default / source                                           | Purpose |
| --- |------------------------------------------------------------| --- |
| `SERVER_PORT` | `8080` service, `7070` UI                                  | Listen ports. |
| `DB_URL` | `jdbc:postgresql://localhost:5434/authgateway`             | JDBC URL. Compose publishes PostgreSQL on host port 5434. |
| `DB_USERNAME` / `DB_PASSWORD` | `authgateway` / `authgateway`                              | Database credentials. |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6380`                                       | Redis. |
| `JWT_PRIVATE_KEY_BASE64` | Empty unless set                                           | PKCS#8 RSA private key body. Required for signing. |
| `JWT_PUBLIC_KEY_BASE64` | Empty unless set                                           | X.509 RSA public key body. Required for validation and the public-key endpoint. |
| `PUBLIC_KEY_BASIC_USER` / `PUBLIC_KEY_BASIC_PASSWORD` | Empty unless set | HTTP Basic credentials for `GET /gateway/session/public-key`. A blank value prevents startup. Not a `users` row and not the UI admin user. |
| `security.jwt.token.expire-length` | Unset, refresh default 10                                  | Refresh token lifetime in hours. Access tokens stay at 10 seconds. |
| `USER_REPOSITORY_TYPE` | `jooq`                                                     | `jooq` or `hibernate`. |
| `CORS_ALLOWED_ORIGINS` / `CORS_ALLOWED_ORIGIN_PATTERNS` | Required placeholders in YAML                              | Global CORS. Credentials are allowed. Methods and headers are `*`. |
| `gateway.services` | Profile YAML                                               | Host list, `protocol` (`http` or `mcp`), and downstream `targetUri`. |
| `spring.ai.mcp.client` | Enabled in `application.yaml`                              | SYNC streamable-HTTP client to `http://127.0.0.1:9090/mcp`. Startup fails when that server is down. Host-matched tool calls use this client and do not call a model. |
| `OLLAMA_BASE_URL` | `http://localhost:11434`                                   | Local Ollama server for `POST /gateway/mcp/chat`. |
| `OLLAMA_CHAT_MODEL` | `llama3.1`                                                 | Ollama chat model. It must support tool calls. |
| `spring.ai.model.embedding`, `image`, `moderation`, `audio.speech`, `audio.transcription` | `none` | Stops leftover OpenAI auto-configuration from requiring an API key. |
| `USER_SERVICE_URL` | `http://localhost:8080`                                    | UI WebClient base URL. |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / `password123`                                    | UI Spring Security user, not a gateway account. |
| Session cookie | `cookie-session`, HttpOnly, Secure, SameSite Lax, path `/` | Browser session id. |

Local PostgreSQL and Redis come from `service/docker-compose.yml` under the `local` and `dev` profiles. The Compose file also defines MySQL under the `notused` profile. The running gateway dialect and driver are PostgreSQL.

GitHub Actions `ci.yml` runs `./gradlew ktlintCheck` on pull requests to `main`, pushes to `main`, and manual dispatch. The build, `./gradlew test` against PostgreSQL 17, and Trivy jobs run only on manual dispatch. The image job is defined for pushes to `main` and does not run while build and test are manual. `deploy-staging.yml` and `deploy-production.yml` can build and push images to ECR. Their ECS deploy and rollback jobs are disabled. Their health URLs in the workflow text are `example.com` placeholders, and the health curls are commented out. Gatling is wired in `cicd/tekton/task-gradle-performance.yaml` and the Tekton pipeline. The GitHub Actions workflows do not run the Gatling task.

Useful local commands:

```sh
docker compose -f service/docker-compose.yml --profile dev up postgres redis
./gradlew :service:bootRun
./gradlew :ui:bootRun
./gradlew :service:test
./gradlew ktlintCheck
./gradlew ktlintFormat
```

MicroK8s on the Multipass VM uses `kubectl --kubeconfig="$HOME/.kube/microk8s-config"`. `infra/k8s/deployment.yaml` runs the gateway, Redis, and the OpenTelemetry collector in one pod. They share localhost. PostgreSQL is the StatefulSet in namespace `datastores`. `infra/k8s/kustomization.yaml` mounts `gateway-config.yaml` and `otel-collector-config.yaml`. The collector exports logs and traces to `obseye` and exposes metrics on port `8889`. The JWT signing secret is created from `infra/keys/*.pem` and is not stored in the manifest. Apply with `kubectl apply -k infra/k8s`, then port-forward `service/itzitzo-auth-gateway` `8080:8080`. The cluster image is `docker.io/library/itzitzo-auth-gateway:local` with `imagePullPolicy: Never`. `gateway-config.yaml` turns the MCP client off so the pod can start without Stockio on `127.0.0.1:9090`.

Set `JWT_PRIVATE_KEY_BASE64`, `JWT_PUBLIC_KEY_BASE64`, `PUBLIC_KEY_BASIC_USER`, and `PUBLIC_KEY_BASIC_PASSWORD` before expecting token creation or the public-key endpoint to succeed. Do not commit key material or the Basic password into this document or into profile YAML.

## Tests

Service tests cover login, signup, verify, logout, and user queries, session cookies and token rotation, JWT signing and validation, password hashing, request logging, host routes, downstream `Authorization`, exception mapping, repository adapter behavior for jOOQ and Hibernate, invalid `user.repository.type`, and Redis session save and load. `UserFlowIntegrationTest` is disabled, so those HTTP cases do not run. UI tests cover `UserAdapter` with MockWebServer. Gatling simulations live in `performance/` and are not part of `./gradlew test`.

```sh
./gradlew :service:test :ui:test
./gradlew :performance:gatlingRun -Dgatling.simulationClass=nl.itzitzo.auth.gateway.performance.scenarios.LoginSimulation
```

See [scenarios](./scenarios.md) for the supported HTTP flows, [specification](./specifications.md) for feature requirements, and [service test gaps](./service-test-gaps.md) for the disabled user-flow integration test.
