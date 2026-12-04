---
todos:
  - id: "sid-claim"
    content: "Add optional sid claim on access-token creation and a verified sid reader"
    status: completed
  - id: "mint-sid"
    content: "Pass the current session id from login and token rotation"
    status: completed
  - id: "reattach"
    content: "Reissue the existing cookie from a matching bearer token before createSessionCookie"
    status: completed
  - id: "tests-docs"
    content: "Cover reattach and fallback paths, and update the architecture and login scenario"
    status: completed
isProject: false
---
# Reattach a session from the bearer access token

A request with only `Authorization: Bearer <accessToken>` currently falls through the no-cookie branch of [WebSessionCookieFilter.kt](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/infra/inbound/filter/WebSessionCookieFilter.kt) and creates a new anonymous session. Redis is keyed by `session:cookie-session:<uuid>`, and the JWT has no session id, so the token cannot be matched to the existing document. The access token will carry that id, and the filter will load it before creating a cookie.

```mermaid
flowchart TD
  request[Request] --> skip{session or verify path}
  skip -->|yes| chain[Continue chain]
  skip -->|no| hasCookie{cookie-session present}
  hasCookie -->|yes| extend[extendSessionCookie]
  hasCookie -->|no| bearer{Bearer access token}
  bearer -->|sid matches stored accessToken| reissue[Reissue existing cookie]
  bearer -->|missing invalid or mismatch| create[createSessionCookie]
  extend --> chain
  reissue --> chain
  create --> chain
```

## Token claim

In [JwtTokenProvider.kt](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/domain/provider/JwtTokenProvider.kt), add an optional `sessionId: String? = null` to `createToken`. When it is present, set claim `sid` to that value. Add a read method that verifies the signature and returns `sid`, or null when the token is invalid or the claim is absent. `validateToken` stays a boolean check.

The session id is the existing Redis session key without the `session:` prefix: `cookie-session:<uuid>`, which [SessionParameters.createSessionDetails](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/domain/model/SessionParameters.kt) already builds as `"$cookieName:$cookieValue"`.

Mint `sid` on access tokens only:

- [UserService.login](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/application/service/UserService.kt) passes the current session id into the access-token `createToken` call. The refresh token stays unchanged.
- [SessionTokenRotator.rotate](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/domain/rotator/SessionTokenRotator.kt) receives that same session id and puts it on the replacement access token. Otherwise a rotated token could not reattach, and an old access token must still fail the equality check below.

## Filter branch

Remove the `getSessionParametersAttribute(exchange)` call in the no-cookie branch. Nothing has stored a session yet, so that call throws before a cookie can be created.

When `cookie-session` is absent and the header is `Authorization: Bearer <token>`:

1. Read `sid` from the validated access token.
2. Load Redis with the existing `session:<sid>` key. Do not scan keys.
3. Continue only when the stored `accessToken` is exactly the presented token.
4. Reissue the cookie with `SessionCookieProvider.createCookie(sessionDetails, exchange)`.
5. Store a `SessionParameters` on the exchange copied from that document: same `userId`, tokens, `csrfToken`, and expiry. `cookieValue` stays the uuid portion of `sid`, so a later save does not turn the key into `cookie-session:cookie-session:<uuid>`.
6. Do not call `createSessionCookie`.

If the header is missing, the signature is invalid, `sid` is missing, Redis has no document, or the stored token differs, call `createSessionCookie` and continue. Do not fail the request. A cookie that is already present still uses `extendSessionCookie`. `/gateway/session` and `/gateway/verify` stay skipped.

Put the lookup and comparison on [SessionService](../../../service/src/main/kotlin/nl/itzitzo/auth/gateway/application/service/SessionService.kt). The filter only chooses reattach or create.

## Tests and docs

- [JwtTokenProviderTest](../../../service/src/test/kotlin/nl/itzitzo/auth/gateway/domain/provider/JwtTokenProviderTest.kt): `sid` is present when passed, and absent when omitted.
- [SessionTokenRotatorTest](../../../service/src/test/kotlin/nl/itzitzo/auth/gateway/domain/rotator/SessionTokenRotatorTest.kt) and [UserServiceTest](../../../service/src/test/kotlin/nl/itzitzo/auth/gateway/application/service/UserServiceTest.kt): access-token creation receives the session id.
- [SessionCookieFilterTest](../../../service/src/test/kotlin/nl/itzitzo/auth/gateway/infra/inbound/filter/SessionCookieFilterTest.kt): a matching bearer token reissues and does not create; an invalid token, a missing `sid`, or a different stored token creates an anonymous session; an existing cookie still extends.
- Update the session-filter description in [../architecture.md](../architecture.md) and the login flow in [../scenarios.md](../scenarios.md). No new endpoint.

Verify with `./gradlew :service:ktlintCheck :service:test --tests nl.itzitzo.auth.gateway.infra.inbound.filter.SessionCookieFilterTest --tests nl.itzitzo.auth.gateway.domain.provider.JwtTokenProviderTest --tests nl.itzitzo.auth.gateway.domain.rotator.SessionTokenRotatorTest --tests nl.itzitzo.auth.gateway.application.service.UserServiceTest`.
