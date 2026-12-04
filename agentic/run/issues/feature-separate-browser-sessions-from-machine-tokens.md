# Feature: Separate browser sessions from machine tokens

## Status

Done

## Priority

P1

## Context

`POST /gateway/login` is both a browser session and a raw token API. The login body returns the Redis session, including `accessToken`, `refreshToken`, and `sessionKey`. `WebSessionCookieFilter` then turns a later `Authorization: Bearer` into that same cookie through `SessionService.reattachSessionFromBearer`. After that, the cookie alone authenticates the call, and no request checks `csrfToken`.

This feature splits the clients. A browser is authenticated by the `cookie-session` cookie. A machine client is authenticated by a bearer access token. A bearer token does not become a cookie. The approved plan is [separate-machine-to-machine-spa-webapp-flow-concerns.md](../../context/plans/separate-machine-to-machine-spa-webapp-flow-concerns.md).

Signup still stores a BCrypt password and `verified = false`. Verify stops taking the email and password. It consumes a one-time Redis token created at signup.

## Bounded context

Gateway authentication and the host-matched forward path: signup, verify, browser login, machine login, CSRF on cookie mutations, browser logout, and the downstream `Authorization` header. The Hilla signup, verify, and login views follow the same JSON contracts. The downstream service receives a bearer token and does not learn whether the caller was a browser or a machine.

Email delivery, a CSRF check on the login POST, machine refresh tokens, and a JWT denylist are out of this feature. Access-token lifetime stays `validityAccessTokenInHours`.

## Application contract

`POST /gateway/sign-up` body stays `AuthRequest`. The password is stored as submitted. HTTP 200 adds `redirectUrl`. HTTP 401 stays an empty user when the email already exists.

```json
{
  "httpStatus": 200,
  "redirectUrl": "/gateway/verify?token=<rawToken>",
  "user": {
    "userId": 1,
    "email": "admin206@email.com",
    "verified": false
  }
}
```

`GET /gateway/verify?token=<rawToken>` replaces `POST /gateway/verify`. HTTP 200:

```json
{
  "status": "verified",
  "message": "Account verified. Please log in.",
  "redirectUrl": "/gateway/login"
}
```

A missing, expired, or already consumed token is HTTP 401. The response sets no cookie.

`POST /gateway/login` body stays `AuthRequest` with a Base64 password. HTTP 200:

```json
{
  "httpStatus": 200,
  "user": {
    "userId": 39,
    "email": "admin206@email.com",
    "verified": true
  },
  "csrfToken": "<uuid>",
  "sessionCookieExpiresAt": "2026-12-02T10:17:11.404+0000"
}
```

The body has no `accessToken`, `refreshToken`, or `sessionKey`. The response sets `cookie-session` as `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`. Unknown user, wrong password, and `verified = false` stay HTTP 401. Invalid Base64 stays HTTP 400.

`POST /gateway/token` takes the same `AuthRequest`. HTTP 200:

```json
{
  "httpStatus": 200,
  "userId": 39,
  "authenticated": true,
  "accessToken": "<rs256-access-token-without-sid>"
}
```

No `Set-Cookie`, no `csrfToken`, no refresh token.

Mutating calls (`POST`, `PUT`, `PATCH`, `DELETE`) that send `cookie-session` also send `X-CSRF-Token`. The gateway compares that header with the Redis session `csrfToken`. A missing or different header is HTTP 403 and the call is not forwarded. `GET`, `HEAD`, and `OPTIONS` do not require the header. `POST /gateway/login` does not require it.

`POST /gateway/logout` stays an empty HTTP 200. It deletes the Redis session and sets the cookie `Max-Age=0`.

`GET /gateway/session` still reads the cookie. The JSON omits `accessToken`, `refreshToken`, and `sessionKey`.

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Signup verify link | `POST /gateway/sign-up` still inserts an unverified BCrypt user. It also stores a one-time verify record. The raw token is 32 CSPRNG bytes and appears only in `redirectUrl`. The Redis key is `verify:<sha256 of the raw token>`. The value holds `userId`, purpose `verify`, and `createdAt`. TTL is 900 seconds. See [Scenario 2](../../context/scenarios.md#scenario-2-user-signup). |
| FR-02 | Consume the verify token | `GET /gateway/verify?token=` hashes the query value, GETDEL's the Redis key, and sets `verified = true`. A second call, an unknown token, or an expired key is HTTP 401 and does not change the user. The session filter does not run for this path. `POST /gateway/verify` is removed. See [Scenario 3](../../context/scenarios.md#scenario-3-verify-account). |
| FR-03 | Browser login | `POST /gateway/login` checks the Base64 password and `verified = true`, then creates a new Redis session id and a new `csrfToken`. It deletes the anonymous session for the cookie that was sent, when one exists. The access token `sid` is this session id. The refresh token stays in Redis. The JSON returns the user, `csrfToken`, and `sessionCookieExpiresAt` only. See [Scenario 1](../../context/scenarios.md#scenario-1-user-login). |
| FR-04 | Machine token | `POST /gateway/token` uses the same credential checks and returns an access token only. The token has no `sid`. The call writes no Redis session and sets no cookie. The session filter skips this path. There is no refresh token. See [Scenario 17](../../context/scenarios.md#scenario-17-issue-a-machine-access-token). |
| FR-05 | CSRF on cookie mutations | A `cookie-session` on `POST`, `PUT`, `PATCH`, or `DELETE` requires `X-CSRF-Token` equal to the Redis `csrfToken`. The comparison uses the Redis value. A cookie copy of the token is not accepted. Failure is HTTP 403. Safe methods and `POST /gateway/login` do not require the header. A bearer request with no session cookie is not a CSRF check. |
| FR-06 | Forward the matching credential | On a host-matched route, a browser call attaches the Redis access token as `Authorization` only after FR-05 passes. A machine call validates the incoming bearer and forwards that same token. It does not read or write Redis and does not set a cookie. `SessionService.reattachSessionFromBearer` is removed. A request with neither a session cookie nor a bearer is still forwarded without a new `Authorization` header. See [Scenario 10](../../context/scenarios.md#scenario-10-forward-a-host-matched-http-request). |
| FR-07 | Browser logout | `POST /gateway/logout` deletes the Redis session and clears `cookie-session`. Machine logout is the client discarding the access token. The gateway does not revoke it before `validityAccessTokenInHours`. See [Scenario 4](../../context/scenarios.md#scenario-4-user-logout). |
| FR-08 | Session read hides tokens | `GET /gateway/session` returns the cookie's session without `accessToken`, `refreshToken`, or `sessionKey`. Missing cookie and missing document stay HTTP 400 and HTTP 404. See [Scenario 14](../../context/scenarios.md#scenario-14-read-the-redis-session-for-a-cookie). |
| FR-09 | Hilla follows the contracts | The signup view opens `/UserVerify` from `redirectUrl`. The verify view calls `GET /gateway/verify?token=` and opens `/UserLogin`. Login Base64-encodes the password, stores `csrfToken` in `sessionStorage`, and copies `cookie-session` onto the UI host. Logout sends that cookie and `X-CSRF-Token`. See [Scenario 11](../../context/scenarios.md#scenario-11-hilla-user-screens). |

## Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Secrets stay out of logs | Gateway logs and span attributes do not include the raw verify token, access token, refresh token, session id, password, or email. |
| NFR-02 | Token lifetime | Browser and machine access tokens use `validityAccessTokenInHours`. Refresh tokens stay `validityRefreshTokenInDays` and exist only in the browser Redis session. |
| NFR-03 | Verify token storage | Redis stores the SHA-256 of the raw token. The raw token is not the key. |

## Plan

1. Add the verify-token Redis record on signup and return `redirectUrl`.
2. Replace `POST /gateway/verify` with `GET /gateway/verify?token=` and GETDEL.
3. Split `POST /gateway/login` and `POST /gateway/token` as FR-03 and FR-04. Skip the session filter for `/gateway/token`.
4. Require `X-CSRF-Token` on mutating cookie requests, including host-matched `http` and `mcp` routes, before `GatewayForwardFilter` attaches the session access token. Validate and forward an incoming bearer when no session cookie is present.
5. Remove `reattachSessionFromBearer`.
6. Delete the Redis session and clear the cookie on browser logout.
7. Omit tokens and `sessionKey` from `GET /gateway/session`.
8. Point the Hilla signup, verify, and login views at the new contracts. Update the Gatling signup, verify, and login simulations to the same contracts.
9. When the code matches FR-01 through FR-09, update `agentic/context/architecture.md`. The scenarios and this feature already describe the target.

## Scenarios

### Scenario 1: User login

**Given** a user row with `verified = true` and a BCrypt password

**When** the client posts `AuthRequest` to `/gateway/login` and the password field is Base64 of the original password

**Then** the gateway returns HTTP 200 with the user, `csrfToken`, and `sessionCookieExpiresAt`

**And** the body has no access token, refresh token, or session key

**And** `Set-Cookie` is `cookie-session` with `HttpOnly`, `Secure`, `SameSite=Lax`, and `Path=/`

**And** Redis holds a new session whose access token `sid` is that session id

### Scenario 2: User signup

**Given** an email that is not already stored

**When** the client posts `AuthRequest` to `/gateway/sign-up`

**Then** the gateway inserts an unverified user and returns HTTP 200 with `redirectUrl` `/gateway/verify?token=<rawToken>`

**And** Redis holds `verify:<sha256>` for 900 seconds and does not hold the raw token as the key

### Scenario 3: Verify account

**Given** a signup `redirectUrl` whose token is still in Redis

**When** the client calls `GET /gateway/verify?token=<rawToken>`

**Then** the gateway sets `verified = true`, deletes the Redis key, and returns `redirectUrl` `/gateway/login`

**When** the same token is used again

**Then** the gateway returns HTTP 401

### Scenario 4: User logout

**Given** a browser session cookie

**And** `X-CSRF-Token` equals that session's `csrfToken`

**When** the client posts to `/gateway/logout`

**Then** the gateway deletes the Redis session, clears the cookie, and returns HTTP 200

### Scenario 17: Issue a machine access token

**Given** a verified user

**When** the client posts `AuthRequest` to `/gateway/token` with a Base64 password

**Then** the gateway returns HTTP 200 with `accessToken` and sets no cookie

**And** the token has no `sid` and Redis has no new session

## Acceptance criteria

- Signup returns `redirectUrl` with a raw token, and Redis holds only the SHA-256 key with a 900 second TTL.
- One successful `GET /gateway/verify?token=` sets `verified = true` and deletes the key. A second call is HTTP 401.
- Browser login sets the cookie and returns `csrfToken` and the user. The JSON has no access token, refresh token, or session key. The Redis session id is new.
- A mutating call with the cookie and the matching `X-CSRF-Token` forwards the session access token. A missing or different header is HTTP 403 and is not forwarded.
- `POST /gateway/token` sets no cookie and returns an access token without `sid`.
- A machine call with that bearer token forwards it and does not write a Redis session or a `Set-Cookie`.
- A bearer token does not reissue `cookie-session`.
- Browser logout deletes the Redis session and clears the cookie.
- `GET /gateway/session` does not return `accessToken`, `refreshToken`, or `sessionKey`.
