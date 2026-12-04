<!-- 4c821972-6603-4881-b375-03d997f1e9b2 -->
---
todos:
  - id: "feature-docs"
    content: "After plan approval, write the feature issue and update Scenario 11, specification FR-09, architecture, and active context. Stop for feature approval."
    status: pending
  - id: "adapter-contract"
    content: "Base64-encode login in UserAdapter, forward cookie and X-CSRF-Token on logout, and assert those requests in UserAdapterTest."
    status: pending
  - id: "cookie-bridge"
    content: "Copy cookie-session from the gateway response onto the browser response, and read it back on logout."
    status: pending
  - id: "views"
    content: "Navigate signup to verify and verify to login, store csrfToken without rendering it, and add layout logout."
    status: pending
  - id: "security-cleanup"
    content: "Permit the four public Hilla routes and remove the unused SignupFlow route."
    status: pending
  - id: "sync-docs"
    content: "Update Scenario 11, architecture, and FR-09 to match the implemented UI behavior."
    status: pending
isProject: false
---
# Align the Hilla UI with the browser flows

The gateway already implements signup, verify, cookie login, and logout. The Hilla UI calls that API from the server with `WebClient`, so the browser never receives `cookie-session` and login sends a password the gateway cannot accept. This plan makes the UI a browser client of those contracts. It does not change the gateway.

## Current behavior

The screens in [ui/src/main/frontend/views](../../../ui/src/main/frontend/views) are `/` (dashboard), `/user-signup`, `/user-login`, and `/user-verify`. [UserEndpoint](../../../ui/src/main/kotlin/nl/itzitzo/auth/gateway/UserEndpoint.kt) calls [UserAdapter](../../../ui/src/main/kotlin/nl/itzitzo/auth/gateway/adapter/UserAdapter.kt), which posts to `http://localhost:8080`.

- Signup posts the typed password. That matches [Scenario 2](../scenarios.md#scenario-2-user-signup). The view prints `redirectUrl` and does not open it. A failed signup has no error in the view.
- Verify posts the pasted token to `GET /gateway/verify?token=`. That matches [Scenario 3](../scenarios.md#scenario-3-verify-account). The signup link is `/gateway/verify?token=...` on the gateway, so the SPA never receives that click. Success prints `/gateway/login` instead of opening `/user-login`.
- Login posts the typed password. [Scenario 1](../scenarios.md#scenario-1-user-login) requires Base64. The gateway returns 400 for a normal password, and a user created by this signup form cannot log in through this form. The view prints `csrfToken`. `Set-Cookie` lands on the server-side `WebClient` and never reaches the browser.
- Logout exists only as `UserAdapter.logout`. No endpoint method and no button call it. The call sends neither `cookie-session` nor `X-CSRF-Token`, which [Scenario 4](../scenarios.md#scenario-4-user-logout) requires.
- The dashboard still loads the summary and both user lists. Those GETs need no session.
- [SignupFlow](../../../ui/src/main/kotlin/nl/itzitzo/auth/gateway/SignupFlow.kt) is a Vaadin Flow route at `/sign-up` whose button does nothing. [SecurityConfig](../../../ui/src/main/kotlin/nl/itzitzo/auth/gateway/config/SecurityConfig.kt) sends anonymous users to `/login`, which is not a Hilla view.
- [UserAdapterTest](../../../ui/src/test/kotlin/nl/itzitzo/auth/gateway/adapter/UserAdapterTest.kt) is the only UI test. The verify test checks the HTTP path. The signup assertions are commented out. Login, logout, and delete do not check the request.

## Target behavior

The gateway endpoints stay as documented. The UI encodes, stores, and forwards what the browser flow needs.

```mermaid
sequenceDiagram
  participant Browser
  participant Ui as HillaUserEndpoint
  participant Gateway
  Browser->>Ui: signup typed password
  Ui->>Gateway: POST /gateway/sign-up raw password
  Gateway-->>Ui: redirectUrl with raw token
  Ui-->>Browser: navigate to /user-verify?token=
  Browser->>Ui: verify token
  Ui->>Gateway: GET /gateway/verify?token=
  Gateway-->>Ui: redirectUrl /gateway/login
  Ui-->>Browser: navigate to /user-login
  Browser->>Ui: login typed password
  Ui->>Gateway: POST /gateway/login Base64 password
  Gateway-->>Ui: csrfToken and Set-Cookie cookie-session
  Ui-->>Browser: csrfToken in sessionStorage and cookie for the UI host
  Browser->>Ui: logout with cookie and csrfToken
  Ui->>Gateway: POST /gateway/logout Cookie and X-CSRF-Token
  Gateway-->>Ui: clear cookie
  Ui-->>Browser: drop cookie and csrfToken
```

- Signup still sends the password as typed. On success the view reads the token from `redirectUrl` (`/gateway/verify?token=<rawToken>`) and navigates to `/user-verify?token=`. On failure it shows an error and stays on the form.
- Verify reads `token` from the query string, calls `GET /gateway/verify?token=`, and on success navigates to `/user-login`. A missing or rejected token shows the existing error.
- Login Base64-encodes the typed password inside `UserAdapter.login` before `POST /gateway/login`. The JSON still has `csrfToken` and no access token. The view stores `csrfToken` in `sessionStorage` and does not print it. The UI copies `cookie-session` from the gateway `Set-Cookie` onto the browser response for the UI host: `HttpOnly`, `SameSite=Lax`, `Path=/`. `Secure` is set only when the browser request is HTTPS, because [application.yaml](../../../service/src/main/resources/application.yaml) sets `secure: true` and an HTTP dev UI would otherwise drop the cookie.
- Logout is a layout action. It sends the browser's `cookie-session` and the stored `csrfToken` as `X-CSRF-Token`, then clears both when the gateway returns the removal cookie.
- `/`, `/user-signup`, `/user-login`, and `/user-verify` stay reachable without the missing `/login` page. The unused Flow route `/sign-up` is removed.
- Delete user stays off the SPA. [Scenario 5](../scenarios.md#scenario-5-user-deletion) is a gateway call, and [Scenario 11](../scenarios.md#scenario-11-hilla-user-screens) has no delete screen. `UserAdapter.deleteUser` stays unexposed.

## Bounded context

The `ui` module only: `UserAdapter`, `UserEndpoint`, the four Hilla views, the layout, `SecurityConfig`, and the unused `SignupFlow`. Gateway controllers, Redis, and the machine token endpoint stay unchanged. Docs to update after this plan is approved: [Scenario 11](../scenarios.md#scenario-11-hilla-user-screens), the Hilla section of [../architecture.md](../architecture.md), FR-09 in [../specifications.md](../specifications.md), and the feature issue under `../../run/issues/`.

## Steps

1. After this plan is approved, write the feature document and update Scenario 11, the specification, and active context. Stop there until that feature is approved. Application code waits for that approval.
2. Teach `UserAdapter` the HTTP details: Base64 on login only, read `Set-Cookie` from login and logout, forward `Cookie` and `X-CSRF-Token` on logout. Fix `UserAdapterTest` so signup, login, verify, and logout each assert method, path, and the password or headers they send.
3. Copy `cookie-session` onto the current Vaadin response from `UserEndpoint` login and logout. Read the incoming browser cookie the same way on logout.
4. Update the views: signup navigates to `/user-verify?token=`, verify reads the query and navigates to `/user-login`, login stores `csrfToken` and does not render it, the layout offers logout.
5. Permit the four public routes in `SecurityConfig` and remove `SignupFlow`.
6. Update Scenario 11, the architecture Hilla notes, and FR-09 so they describe Base64 login, the forwarded cookie, and logout.

## Verification

- `./gradlew :ui:test` covers the adapter contract, including Base64 login, raw signup password, `GET /gateway/verify?token=`, and logout with `Cookie` plus `X-CSRF-Token`.
- With the UI and gateway running: signup, follow the verify link inside the SPA, log in, confirm the browser stored `cookie-session` for the UI host, then log out and confirm the cookie and the logout call succeed.
- No browser test runner is added in this change. The adapter tests are the automated check.

## Risks

- A `Secure` cookie copied unchanged is ignored on `http://localhost`. The UI must set `Secure` from the browser request scheme.
- Hilla endpoint calls must still be on the servlet thread so `VaadinResponse` can add the cookie. If that response is already committed, the cookie copy has to move to a servlet filter around the endpoint.
- `csrfToken` in `sessionStorage` is per tab. A new tab can send the cookie and still fail logout until the user logs in again in that tab.
- Vaadin's login redirect can still hide the screens if `/` stays authenticated. The security step has to be checked in the running UI, not only in unit tests.
