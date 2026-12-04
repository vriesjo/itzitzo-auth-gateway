# Separate browser sessions from machine tokens

The split is the right fix for the current dual mode. [`WebSessionCookieFilter`](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/infra/inbound/filter/WebSessionCookieFilter.kt) turns a bearer token into a session cookie, and the login body returns that same session's access token. One endpoint then behaves as both a browser session and a raw token API. Separate the clients so a browser request is authenticated only by the cookie, and a machine request only by `Authorization`.

```mermaid
flowchart LR
  signup[Signup] --> verifyLink[VerifyLink]
  verifyLink --> spaLogin[SpaLogin]
  verifyLink --> machineLogin[MachineLogin]
  spaLogin --> cookie[HttpOnlyCookie plus csrf header]
  machineLogin --> bearer[Bearer access token]
  cookie --> forward[Downstream forward]
  bearer --> forward
```

The target behavior below already follows this review. The change list is what the first draft still mixed together, and what the code has to do.

## Keep

- Signup stays a BCrypt user with `verified = false`. Add a one-time verify token: raw 32-byte value only in the signup JSON link, Redis key `verify:<sha256>` with `userId`, TTL 15 minutes, consumed with GETDEL. No email yet.
- Browser cookie stays `HttpOnly`, `Secure`, `SameSite=Lax`. Mutating browser calls send `X-CSRF-Token`, compared to the Redis session `csrfToken`, then the gateway forwards the access token stored in that session.
- Machine calls send `Authorization: Bearer` and do not use cookies or CSRF. The gateway validates the signature and expiry and forwards that token. [`GatewayForwardFilter`](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/infra/inbound/filter/GatewayForwardFilter.kt) today copies the Redis session token instead, so this path has to branch.
- Remove bearer-to-cookie reattach. That is the dual-mode hole.

## Changes in the proposal

- The browser login JSON still returned `accessToken`, `refreshToken`, and `sessionKey`. That puts the bearer token and the session id in JavaScript, which is the XSS exposure the prose says to avoid. Return `csrfToken` and the user profile only. The cookie carries the session id.
- Login is not AS-IS. Today login reuses the anonymous session already created by the filter. Issuing a new session id and `csrfToken` at login is the session-fixation control, and it replaces that anonymous session.
- Do not use one login route for both clients. `POST /gateway/login` sets the cookie and returns `csrfToken`. `POST /gateway/token` returns only the access token and sets no cookie.
- The machine example token still had a `sid` claim. With nothing in Redis, omit `sid`. There is no refresh token. Logout cannot revoke a stateless JWT. Machine logout means the client discards the token and waits for expiry. A denylist would be Redis again.
- Verify currently is `POST /gateway/verify` with email and password, and the session filter skips that path. Replace it with `GET /gateway/verify?token=...`, GETDEL, then mark the user verified. The login link in the sample was both `/auth/login` and `/gateway/login`. Use `/gateway/login` only.
- `csrfToken` in the browser login body is on time for later mutating calls. It does not protect the login POST. A foreign page still cannot complete login without the password.

## Out of this change

Browser login CSRF, email delivery, and machine refresh tokens. Access-token lifetime stays the configured `validityAccessTokenInHours`.

## Current behavior

`POST /gateway/login` checks the BCrypt password, reuses the anonymous Redis session created by `WebSessionCookieFilter`, signs an access token and a refresh token, stores both in that session, sets the `cookie-session` cookie, and returns `SessionDetails` in the body. The body includes `sessionKey`, `accessToken`, `refreshToken`, and `csrfToken`.

A later request with no cookie and `Authorization: Bearer` reattaches that Redis session and sets the cookie again (`SessionService.reattachSessionFromBearer`). After that, the cookie alone authenticates the call. `csrfToken` is stored and returned, and no request checks it.

`POST /gateway/sign-up` stores an unverified user. `POST /gateway/verify` checks the email and Base64 password and marks the user verified. The session filter skips `/gateway/sign-up`, `/gateway/verify`, and `/gateway/session`.

Host-matched forwarding reads the access token from the Redis session and adds `Authorization` on the downstream call. It does not validate an incoming bearer token as a machine credential, and it does not check `csrfToken`.

Logout does not delete the Redis session. Access tokens last `validityAccessTokenInHours` (minimum 4). Refresh tokens last `validityRefreshTokenInDays` (minimum 10).

## Target behavior

Signup and verify are shared. Login, the following calls, and logout are not.

### Signup and verify

Signup still stores a BCrypt password and `verified = false`. It also creates a one-time verify token.

- Raw token: 32 bytes from a CSPRNG. It appears only in the signup JSON link.
- Redis key: `verify:<sha256 of the raw token>`. The raw token is never the key.
- Value: `userId`, purpose `verify`, and `createdAt`. Email is optional.
- TTL: 900 seconds. Expiry removes the key.

Signup returns:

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

`GET /gateway/verify?token=<rawToken>` hashes the token, GETDEL's `verify:<hash>`, and marks that user verified. A missing or reused token is rejected. The response tells the client to log in:

```json
{
  "status": "verified",
  "message": "Account verified. Please log in.",
  "redirectUrl": "/gateway/login"
}
```

Email delivery is later. The link is the only delivery in this change. The password-based `POST /gateway/verify` goes away.

### Browser

`POST /gateway/login` is the browser login.

1. Check the password and `verified = true`.
2. Create a new Redis session id and a new `csrfToken`. Delete the anonymous session for the cookie that was sent, when one exists.
3. Sign the access and refresh tokens into that Redis document. The access token `sid` is this session id.
4. Set `cookie-session` as `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`.
5. Return `csrfToken` and the user profile. Do not return `accessToken`, `refreshToken`, or `sessionKey`.

```json
{
  "httpStatus": 200,
  "user": {
    "userId": 39,
    "email": "admin206@email.com",
    "verified": true
  },
  "csrfToken": "a639f52e-6ff6-41f2-8192-984ad1a0a591",
  "sessionCookieExpiresAt": "2026-12-02T10:17:11.404+0000"
}
```

Later browser calls send the cookie automatically. `POST`, `PUT`, `PATCH`, and `DELETE` also send `X-CSRF-Token`. The gateway loads the Redis session and compares the header to `csrfToken`. A missing or different header is HTTP 403. Safe methods do not require the header.

Forwarding a mutating browser call does that check first, then adds the session's access token as `Authorization` on the downstream request. The browser does not send a bearer token.

Logout deletes the Redis session and sets the cookie `Max-Age=0`.

`csrfToken` in the login body is for those later mutating calls. The login POST itself is not CSRF-protected. The password is the secret on that call.

### Machine

`POST /gateway/token` is the machine login. Signup and verify are the same as the browser.

The response is an access token and nothing else that belongs to a browser session. No cookie, no `csrfToken`, no refresh token, no Redis session, and no `sid` claim.

```json
{
  "httpStatus": 200,
  "userId": 39,
  "authenticated": true,
  "accessToken": "<rs256-access-token-without-sid>"
}
```

Later machine calls send `Authorization: Bearer <accessToken>` on every method. The gateway checks the signature and expiry and forwards that same token. It does not create or look up a Redis session.

Machine logout is the client discarding the token. The gateway cannot revoke a stateless JWT before `validityAccessTokenInHours`. A denylist is out of this change.

### What leaves

`SessionService.reattachSessionFromBearer` leaves. A bearer token must not set `cookie-session`.

## Bounded context

Gateway authentication and the host-matched forward path. Signup, verify, browser login, machine login, CSRF on cookie mutations, logout, and attaching the downstream `Authorization` header. The downstream service only receives a bearer token. It does not learn whether the caller was a browser or a machine.

## Steps

1. Write the feature, the Gherkin scenarios, and the specification entry, and link them.
2. Replace password verify with the Redis one-time token and the signup link.
3. Split `POST /gateway/login` and `POST /gateway/token` as above.
4. Require `X-CSRF-Token` on mutating cookie requests, including forwarded ones, before the session access token is attached downstream.
5. Remove bearer-to-cookie reattach.

## Verification

- Signup returns `redirectUrl` with a raw token, and Redis holds only the SHA-256 key with a 900 second TTL.
- One successful `GET /gateway/verify?token=...` sets `verified = true` and deletes the key. A second call is rejected.
- Browser login sets the cookie and returns `csrfToken` and the user. The JSON has no access token, refresh token, or session key.
- A mutating call with the cookie and the matching `X-CSRF-Token` forwards the session access token. A missing or different header is HTTP 403 and is not forwarded.
- `POST /gateway/token` sets no cookie and returns an access token without `sid`.
- A machine call with that bearer token forwards it and does not write a Redis session or a `Set-Cookie`.
- Browser logout deletes the Redis session and clears the cookie.

## Risks

- Replacing `POST /gateway/verify` breaks current password-verify clients.
- Browser clients that read `accessToken` from the login body must switch to the cookie and `X-CSRF-Token`.
- A 4 hour access token cannot be revoked for a machine client.
- The raw verify token in `redirectUrl` will show up in client logs. It must stay out of gateway logs and out of the Redis key.
