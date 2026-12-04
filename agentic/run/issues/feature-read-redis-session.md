# Feature: Read the Redis session for a cookie

## Status

Done

## Priority

Not set

## Context

A caller can read the Redis session document for the `cookie-session` cookie. The stored key is `session:cookie-session:<uuid>`.

## Bounded context

Session lookup

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Return the stored session | `GET /gateway/session` reads `cookie-session` and returns the deserialized `SessionDetails` from Redis key `session:cookie-session:<uuid>`. |
| FR-02 | Missing session and cookie | A present cookie with no Redis document is HTTP 404. A missing or blank cookie is HTTP 400. |
| FR-03 | Lookup skips the session filter | `SessionCookieFilter` does not create or reload a session for this path. |

## Non-functional requirements (NFR)

Not yet

## Plan

1. Load the cookie value through `SessionService.findSession`.
2. Expose `GET /gateway/session` on `SessionController`.
3. Skip `SessionCookieFilter` for that path.
4. Cover the status codes, the Redis key, and the filter skip.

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

- `SessionRedisRepository.findById` adds the `session:` prefix, so the service passes `cookie-session:<uuid>`.
- A cookie value that already contains `cookie-session:` is not prefixed again.
- The response body is the stored `SessionDetails`, including tokens when they are present.
- `SessionCookieFilter` skips `/gateway/session`. Without that skip, a missing Redis document throws before the controller, and a missing cookie creates a new session.

### Acceptance criteria

- HTTP 200 returns the deserialized Redis document for the cookie.
- HTTP 404 when the cookie is present and Redis has no document.
- HTTP 400 when the cookie is missing or blank.
- The session cookie filter does not run for this path.

## Affected components

- `SessionService.findSession`
- `SessionController.getSession`
- `SessionCookieFilter`
- `SessionControllerTest`, `SessionServiceTest`, `SessionCookieFilterTest`

## Resources

- [Scenario 14: Read the Redis session for a cookie](../../context/scenarios.md#scenario-14-read-the-redis-session-for-a-cookie)
- [Feature specification](../../context/specifications.md#feature-read-the-redis-session-for-a-cookie)
