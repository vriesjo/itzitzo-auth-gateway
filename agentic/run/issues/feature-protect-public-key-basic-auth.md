# Feature: Protect the JWT public-key endpoint with HTTP Basic

## Status

In-progress

## Priority

Not set

## Context

`GET /gateway/session/public-key` returns the PEM public key with no credential. Downstream callers use that key to verify RS256 tokens. This feature requires HTTP Basic on that one call. The approved plan is [protect-public-key-basic-auth.plan.md](../../context/plans/protect-public-key-basic-auth.plan.md).

## Bounded context

The public-key read on the service request path. `GET /gateway/session`, `GET /gateway/session/verify`, JWT signing, Redis sessions, and the UI stay unchanged.

## Functional requirements (FR)

| ID | Title | Description |
| --- | --- | --- |
| FR-01 | Authorized public-key read | `GET /gateway/session/public-key` with HTTP Basic for `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD` returns HTTP 200 and the PEM from `JwtTokenProvider.getWrappedPublicKey`. The body contains no private key. See [Scenario 8](../../context/scenarios.md#scenario-8-retrieve-jwt-public-key). |
| FR-02 | Reject an unauthorized read | A missing `Authorization` header, a non-Basic scheme, or a wrong username or password returns HTTP 401 with `WWW-Authenticate: Basic` and an empty body. |
| FR-03 | Dedicated credentials | The username and password are those two environment variables. They are not a `users` row and they are not the UI `ADMIN_USERNAME` / `ADMIN_PASSWORD`. |
| FR-04 | Other routes stay open to this check | The security chain permits every exchange except this path. A Basic header on another path does not change that path's result. `GET /gateway/session` and `GET /gateway/session/verify` keep their current status rules. |

## Non-functional requirements (NFR)

| ID | Title | Description |
| --- | --- | --- |
| NFR-01 | Secrets stay out of logs | Logs and span attributes do not include the password or the `Authorization` header. |
| NFR-02 | Constant-time compare | The username and password comparison does not return early on the first mismatched character. |
| NFR-03 | Fail closed at startup | A blank `PUBLIC_KEY_BASIC_USER` or `PUBLIC_KEY_BASIC_PASSWORD` prevents the service from starting. |

## Application contract

`GET /gateway/session/public-key`

- Success: `Authorization: Basic` for the configured user and password. HTTP 200. Body is the PEM string. `Content-Type` stays the current string response.
- Failure: HTTP 401, `WWW-Authenticate: Basic`, empty body.
- `GET /gateway/session` and `GET /gateway/session/verify` are not part of this contract change.

## Plan

1. Add `spring-boot-starter-security` to `:service` and a WebFlux chain that authenticates only `GET /gateway/session/public-key`. Disable Spring Security CSRF so the existing `CsrfFilter` stays the CSRF check. Do not enable form login.
2. Bind `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD`. Fail startup when either is blank. Compare them in constant time.
3. Leave PEM formatting in `JwtTokenProvider.getWrappedPublicKey`.
4. Cover HTTP 200 with valid Basic credentials and HTTP 401 for a missing header, a non-Basic scheme, and a wrong password. Assert that another route is not challenged.
5. When the code matches these requirements, update the public-key row and sequence in `agentic/context/architecture.md` and the endpoint table in `README.md`.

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

## Technical analysis

`SessionController.getPublicKey` returns `jwtTokenProvider.getWrappedPublicKey()` with no check. `:service` depends on `spring-security-crypto` only. `spring-boot-starter-security` is on the root project for the UI, whose `ADMIN_USERNAME` and `ADMIN_PASSWORD` are a Vaadin user. The service has no `SecurityWebFilterChain`.

`SessionControllerTest` calls the controller method directly and expects HTTP 200. That test can stay. The new cases belong on the filter chain, because the credential check sits in front of the controller.

Adding the starter without an explicit chain would authenticate every route with a generated user. The chain must permit every exchange except `GET /gateway/session/public-key`. Spring Security CSRF must stay disabled, because `CsrfFilter` already checks `X-CSRF-Token`. Form login must stay off. The Basic authentication filter must match only this path, so a Basic header on login, session read, or bearer verify does not turn those calls into HTTP 401.

Configuration follows `JwtTokenSettings`: a `@ConfigurationProperties` type fed from `application.yaml`, with the environment variables as the source. An empty value fails bean creation. Comparison uses a constant-time equality check on both the username and the password.

`agentic/context/architecture.md` and `README.md` describe the Basic check. Scenario 8 is the behavior contract.

Callers of the open endpoint, including the local note in `infra/k8s/README.md`, will receive HTTP 401 until they send Basic. No in-repo test currently calls the HTTP path without credentials. `JwtTokenProviderTest` covers PEM formatting and stays as it is.

## Acceptance criteria

- HTTP 200 and a PEM body that starts with `-----BEGIN PUBLIC KEY-----` when Basic credentials match.
- A token produced by login verifies with this public key.
- The private key is not in the response body.
- HTTP 401, `WWW-Authenticate: Basic`, and an empty body when the header is missing, the scheme is not Basic, or the username or password is wrong.
- `GET /gateway/session` and `GET /gateway/session/verify` are not challenged for Basic.
- Startup fails when `PUBLIC_KEY_BASIC_USER` or `PUBLIC_KEY_BASIC_PASSWORD` is blank.
- Logs and spans do not contain the password or the `Authorization` header.

## Affected components

- `:service` dependency on `spring-boot-starter-security`
- New WebFlux security chain and credential properties
- `service/src/main/resources/application.yaml`
- Filter-chain test beside `SessionControllerTest`
- `agentic/context/architecture.md` and `README.md` once the code matches

## Resources

- [Scenario 8: Retrieve JWT public key](../../context/scenarios.md#scenario-8-retrieve-jwt-public-key)
- [Feature specification](../../context/specifications.md#feature-protect-the-jwt-public-key-endpoint-with-http-basic)
- [Plan: protect the public-key endpoint](../../context/plans/protect-public-key-basic-auth.plan.md)
