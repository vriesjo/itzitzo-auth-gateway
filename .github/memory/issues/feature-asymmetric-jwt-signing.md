# Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair

- Status: In-progress
- Priority: P0
- Context: After this implementation I have achieved a Cognito-like setup (private key for signing, public key for verification), you need to switch from symmetric (HS256) to asymmetric (RS256 or ES256) JWT signing.

## Functional Requirements (FR)

| ID    | Title                                  | Description                                                                                                                                                                                                                                                                  |
|-------|----------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| FR-01 | Asymmetric JWT Signing (Cognito-style) | Switch to RS256 (or ES256) for JWTs. The server signs tokens with a private key and exposes only the public key for verification (e.g., via /gateway/session/public-key). This mirrors Cognito’s approach and is secure for distributed verification. Follow the plan below. |

## Non-Functional Requirements (NFR)

Not yet

## Plan

Steps:
- Generate an RSA key pair (private/public) and store securely (e.g., environment variables for now).
- Update your JWT library/config to use RS256 for signing (private key) and verification (public key).
- Update SessionService:
    - Sign JWTs with the private key.
- Expose only the public key via getPublicKey().
- Update SessionController:
    - Ensure /gateway/session/public-key returns only the public key (never the private key).

## Relevant Architecture
- The backend is Spring Boot (Kotlin), using Controller-Service-Repository pattern.
- JWT tokens are generated and validated in the SessionService.
- SessionService manages session lifecycle and token management.
- Configuration/Properties pattern is used for environment flexibility (keys should be externalized).
- API endpoint for public key: /gateway/session/public-key (to be implemented/updated).

## Status
- In-progress
- Priority: P0

## Next Steps
- Implement the plan as described above.
- Update architecture.md if any architectural changes are made.
- Add/Update scenarios in scenarios.md if new flows are introduced.

---

*This issue was generated based on requirements-specification.md, architecture.md, and scenarios.md. Please update this issue with technical implementation details and acceptance criteria as the work progresses.*

