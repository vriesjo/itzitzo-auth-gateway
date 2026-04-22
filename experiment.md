# Experiment

**Problem**: 

In a project I faced the following problem: 

API Gateway needs to authenticate clients and forwards the requests to a backend service. 
Client always fetches a token by basic credentials instead of re-using a still valid token. 

Wrong workflow:
- Client authenticates ALWAYS to get a JWT.
- Client sends JWT in the header for all subsequent calls.
- API Gateway validates the JWT.

The `InitiateAuth` Cognito flow can get expensive and is by default slow.

Out of curiosity, I wanted to experiment with implementing core authentication gateway flows (login, logout, token verification) using JWTs 
signed with RSA keys, similar to Cognito's approach.

## Overview & goals
- **Experiment:** to verify and complete the core authentication gateway flows and try to simulate the Cognito-like JWT signing setup with RSA keys.
  - login, 
  - verify
  - logout, 
  - token validation, 
  - and forwarding of Authorization to backend services.
- **Goal:** 
  - Run the service locally, 
  - Validate the behavior against scenarios 
  - Add appropriate tests.
  - Add a performance test simulating the flows.

## Out-of-Scope
- Out-of-scope: 
  - Refresh-token implementation,
  - No user pool support with claims and groups for now,
  - No email to trigger the verify flow (just talk endpoints and JWT signing for now),
  - Completed UI work, 
  - CI/CD, 
  - Performance tuning.

## Functional requirements
1. POST /gateway/login authenticates email + base64(password). Success returns 200 and sessionDetails including accessToken; failure returns 401 and clears session.
2. POST /gateway/logout ends the current session (clears session cookie/state) and returns 200 on success; returns 401 when logout cannot proceed due to invalid/absent token as per existing semantics.
3. GET /gateway/session/verify/{token} validates a token using the service public key; 200 on valid, 401 on invalid.
4. GET /gateway/session/public-key returns the public RSA key string used by the gateway.
5. Gateway forwarding attaches Authorization: Bearer <accessToken> header to proxied requests when session has an accessToken; otherwise forward unchanged.
6. Provide integration tests (or documented manual test steps) matching the Gherkin scenarios.

## Non-functional constraints
- Keep changes confined to the `service` module and follow existing Kotlin/Spring Boot patterns.
- RSA keys supplied via env vars:
  - SECURITY_JWT_TOKEN_PRIVATE_KEY_BASE64
  - SECURITY_JWT_TOKEN_PUBLIC_KEY_BASE64

## Gherkin scenarios (6)

**Feature: Login and session**

Scenario: Successful login
  Given a verified user exists with email "user@example.com" and password "correct-password"
  When I POST /gateway/login with {"email":"user@example.com","password":"<base64(correct-password)>"}
  Then response status is 200 and sessionDetails contains a non-empty accessToken

Scenario: Login fails with wrong password
  Given a user exists with email "user@example.com"
  When I POST /gateway/login with {"email":"user@example.com","password":"<base64(wrong)>"}
  Then response status is 401 and sessionDetails contains no accessToken

**Feature: Logout**

Scenario: Successful logout clears session
  Given I have an active session with a valid accessToken
  When I POST /gateway/logout with session cookie
  Then response status is 200 and session cookie is cleared

Scenario: Logout with invalid token
  Given I have a session whose accessToken is invalid or expired
  When I POST /gateway/logout with session cookie
  Then the response indicates failure (401 or UserLogoutFailed) according to service semantics

**Feature: Token validation & gateway forwarding**

Scenario: Token verification succeeds
  Given a valid JWT signed by the service private key
  When I GET /gateway/session/verify/{token}
  Then response status is 200

Scenario: Gateway forwards Authorization header when session has accessToken
  Given a backend service endpoint expecting Authorization header
  And the gateway session contains a valid accessToken
  When I call the backend via its host routed through the gateway
  Then the backend receives "Authorization: Bearer <accessToken>" and responds successfully

## API endpoints (examples)
- POST /gateway/login
  - Request: { "email":"user@example.com", "password":"<base64(password)>" }
  - Success: 200 { "status":200, "sessionDetails": { "accessToken":"<jwt>", ... } }
  - Failure: 401 { "status":401, "sessionDetails": { } }
- POST /gateway/logout
  - Uses session cookie; Success: 200 (cookie cleared)
- GET /gateway/session/verify/{token}
  - Path param: token; 200 valid / 401 invalid
- GET /gateway/session/public-key
  - Returns Base64 public key string
- Gateway forwarding
  - For routed hosts, gateway should add Authorization header when session contains accessToken

## Stack 
- **Backend:** Spring Boot (Kotlin)
- **Frontend:** Vaadin (Hilla, React)
- **Database:** PostgreSQL (with jOOQ)
- **Session/Cache:** Redis
- **API Spec:** OpenAPI 3.0
- **Testing:** JUnit, Testcontainers, Mockk

## Setup & run (local)
1. Start dependencies (Postgres, Redis). If repo includes docker-compose for `service`, run from repo root:
   ```bash
   cd service
   docker compose -f docker-compose.yml up -d
   ```
2. Generate RSA keys and export Base64 env vars:
   For example:
   ```bash
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
   openssl rsa -pubout -in private.pem -out public.pem
   export SECURITY_JWT_TOKEN_PRIVATE_KEY_BASE64=$(base64 < private.pem | tr -d '\n')
   export SECURITY_JWT_TOKEN_PUBLIC_KEY_BASE64=$(base64 < public.pem | tr -d '\n')
   ```
3. Run service:
   ```bash
   ./gradlew :service:bootRun
   ```
   or run tests:
   ```bash
   ./gradlew :service:test
   ```
4. Manual verification:
   - POST /gateway/login, examine response body and Set-Cookie header
   - GET /gateway/session/public-key and /gateway/session/verify/{token}
   - For forwarding test, run a simple HTTP backend and route via gateway host config

## Deliverables
1. Passing integration tests for the Gherkin scenarios OR documented manual test results.
2. Code changes limited to the `service` module (if any). Include concise commit message(s).
3. Short report (1 page) describing what was changed, how to run tests, and any issues.
4. Optional: Add a Gatling performance test simulating flows.


## Notes & pointers
- Use `openapi.yaml` for request/response examples.
- Ensure RSA env vars are set before starting the service.
- Gateway forwarding behavior is host-based; set Host header accordingly in tests to match configured routes.

