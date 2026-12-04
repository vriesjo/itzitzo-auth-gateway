# Protect the JWT public-key endpoint with HTTP Basic

## Current behavior

`GET /gateway/session/public-key` is open. `SessionController.getPublicKey` returns the PEM from `JwtTokenProvider.getWrappedPublicKey`. No cookie, bearer token, or password is required.

[Scenario 8](../scenarios.md#scenario-8-retrieve-jwt-public-key) says a client that calls the endpoint receives HTTP 200 and a PEM public key, and the body does not contain the private key. [architecture.md](../architecture.md) describes the same contract. The `:service` module has no Spring Security filter chain. `SessionControllerTest` calls `getPublicKey()` directly and expects HTTP 200.

`GET /gateway/session` still requires `cookie-session`. `GET /gateway/session/verify` still requires `Authorization: Bearer`. Those paths are unchanged by this request.

## Target behavior

`GET /gateway/session/public-key` requires HTTP Basic authentication.

- A request with `Authorization: Basic` and the configured username and password returns HTTP 200 and the same PEM body as today. The body still contains no private key.
- A missing header, a non-Basic scheme, or a wrong username or password returns HTTP 401 and `WWW-Authenticate: Basic`. The body is empty.
- The credentials are one configured username and password, supplied by environment variables. They are not a row in the user table and they are not the browser session.
- `GET /gateway/session`, `GET /gateway/session/verify`, login, signup, verify, logout, and forwarded routes stay as they are.

Scenario 8 changes. This is a supported-behavior change, so the next approved step writes the feature, updates that scenario, and links the specification. This plan does not do that.

## Bounded context

The public-key read on the service request path: `SessionController.getPublicKey` and the security check in front of it. JWT signing, bearer verification, Redis sessions, and the UI are out of scope.

## Steps

1. Add a WebFlux security chain on `:service` that requires HTTP Basic only for `GET /gateway/session/public-key` and permits every other exchange. Adding `spring-boot-starter-security` without that permit would lock the rest of the gateway.
2. Read the username and password from environment variables, for example `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. Compare them in constant time. Do not log the password or the Authorization header.
3. Keep PEM formatting in `JwtTokenProvider.getWrappedPublicKey`. The controller method stays the success path.
4. Cover HTTP 200 with valid Basic credentials and HTTP 401 for a missing header, a non-Basic scheme, and a wrong password. Keep the existing direct controller test for the PEM body.
5. After approval, update Scenario 8, the architecture endpoint row, and the specification. Callers that fetch the public key today, including downstream verifiers, must send Basic.

## Verification

- `:service:ktlintCheck` and the focused session-controller and security tests.
- A call without Basic credentials is HTTP 401 and has no PEM body.
- A call with the configured user and password is HTTP 200 and the body starts with `-----BEGIN PUBLIC KEY-----`.
- `GET /gateway/session` and `GET /gateway/session/verify` keep their current status rules.

## Risks

- A security filter chain that does not explicitly permit the other routes will reject login, signup, and forwarding.
- Downstream clients that call the public-key endpoint today will start receiving HTTP 401 until they send Basic.
- The password must stay out of logs, span attributes, and the repository. An empty password in configuration should fail startup rather than leave the endpoint open.

## Open decisions

- Priority is not chosen. Proposed status for the feature, after this plan is approved, is `Draft`.
- Credential source is the pair of environment variables above, not the user table. Say if you want a different source or different variable names.
