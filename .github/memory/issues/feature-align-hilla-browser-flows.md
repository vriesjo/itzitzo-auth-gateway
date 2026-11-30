# Feature: Align the Hilla UI with the browser flows

## Status

In-progress

## Priority

P1

## Context

The gateway signup, verify, cookie login, and logout contracts are in place. The Hilla UI calls them with a server-side `WebClient`. The browser never receives `cookie-session`, and the login form sends the typed password while `POST /gateway/login` expects Base64. Logout is not on a screen. The approved plan is [align-hilla-browser-flows.plan.md](../../../.cursor/plans/align-hilla-browser-flows.plan.md).

## Bounded context

The `ui` module: `UserAdapter`, `UserEndpoint`, the Hilla signup, verify, login, and dashboard views, the layout logout action, and `SecurityConfig`. The unused Flow route `SignupFlow` is removed. Gateway controllers, Redis, and `POST /gateway/token` stay unchanged. Delete user stays a gateway API with no Hilla screen.

## Application contract

The gateway JSON stays as in [Scenario 1](../../../docs/scenarios.md#scenario-1-user-login), [Scenario 2](../../../docs/scenarios.md#scenario-2-user-signup), [Scenario 3](../../../docs/scenarios.md#scenario-3-verify-account), and [Scenario 4](../../../docs/scenarios.md#scenario-4-user-logout).

The UI adds these browser steps:

- Signup posts the typed password to `POST /gateway/sign-up`. It reads the raw token from `redirectUrl` and navigates to `/UserVerify?token=`.
- Verify calls `GET /gateway/verify?token=` and navigates to `/UserLogin`.
- Login Base64-encodes the typed password, stores `csrfToken` in `sessionStorage`, and sets `cookie-session` on the UI host. The cookie is `HttpOnly`, `SameSite=Lax`, `Path=/`. `Secure` follows the browser request scheme.
- Logout posts `POST /gateway/logout` with that cookie and `X-CSRF-Token`, then clears both.

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Signup opens verify | Signup posts the password as typed. On success the view navigates to `/UserVerify?token=` using the token in `redirectUrl`. A failure stays on the form and shows an error. See [Scenario 11](../../../docs/scenarios.md#scenario-11-hilla-user-screens). |
| FR-02 | Verify opens login | `/UserVerify` reads `token` from the query string, calls `GET /gateway/verify?token=`, and on success navigates to `/UserLogin`. A missing or rejected token shows an error. |
| FR-03 | Login encodes and stores the session | `UserAdapter.login` Base64-encodes the typed password. The view stores `csrfToken` in `sessionStorage` and does not render it. It does not read an access token from the body. |
| FR-04 | Forward the session cookie | Login copies the gateway `cookie-session` value onto the browser response for the UI host. Logout reads that cookie from the browser request and sends it with `X-CSRF-Token`. Success clears the cookie and `sessionStorage`. |
| FR-05 | Public Hilla routes | `/`, `/UserSignup`, `/UserLogin`, and `/UserVerify` render without a redirect to `/login`. The login view path is `/UserLogin`. The unused `/sign-up` Flow route is removed. |
| FR-06 | Adapter contract tests | `UserAdapterTest` asserts the signup raw password, the login Base64 password, `GET /gateway/verify?token=`, and logout `Cookie` plus `X-CSRF-Token`. |

## Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | CSRF token stays off the page | The login view does not print `csrfToken`. The session cookie stays `HttpOnly`. |
| NFR-02 | Local HTTP can store the cookie | `Secure` is set only when the browser request is HTTPS, so `http://localhost` still stores `cookie-session`. |

## Plan

1. Base64-encode login in `UserAdapter`, forward `Cookie` and `X-CSRF-Token` on logout, and assert those requests in `UserAdapterTest`.
2. Copy `cookie-session` onto the Vaadin response from `UserEndpoint`, and read it back on logout.
3. Navigate signup to verify and verify to login. Store `csrfToken` in `sessionStorage`. Add layout logout.
4. Permit the four public routes and remove `SignupFlow`.
5. Update Scenario 11, the architecture Hilla notes, and FR-09 of the browser-session feature so they describe this UI behavior.

## Scenarios

### Scenario 11: Hilla user screens

**Given** the UI module is running

**When** a browser opens `/`, `/UserSignup`, `/UserLogin`, or `/UserVerify`

**Then** the matching Hilla view is shown

**And** signup sends the typed password and opens `/UserVerify?token=` from `redirectUrl`

**And** verify calls `GET /gateway/verify?token=` and then opens `/UserLogin`

**And** login Base64-encodes the typed password, stores `csrfToken` in `sessionStorage`, and sets `cookie-session` on the UI host

**And** logout posts `/gateway/logout` with that cookie and `X-CSRF-Token`

## Acceptance criteria

- `/` shows the dashboard summary and user list returned by the gateway.
- `/UserSignup`, `/UserLogin`, and `/UserVerify` render without a redirect to `/login`.
- Signup posts the raw password to `/gateway/sign-up` and navigates to `/UserVerify?token=`.
- Verify calls `GET /gateway/verify?token=` and navigates to `/UserLogin`.
- Login posts a Base64 password to `/gateway/login`, keeps `csrfToken` off the page, and sets `cookie-session` on the UI response.
- Logout posts `/gateway/logout` with `Cookie: cookie-session=...` and `X-CSRF-Token`.
- The login view does not expect `accessToken` in the login JSON.
- There is no delete-user screen.
