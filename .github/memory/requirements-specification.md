# Requirements Specification

For each feature, we will upfront define the requirements that the agent must meet.
This will help us ensure that we are building the right thing and that we are meeting
the needs of our users.

A feature has a

- Status:  [Draft / Approved / In-Progress/ Done]
- Priority: [P0 - Critical / P1 - High / P2 - Low]
- Context: A brief description of the feature, its purpose, and why we'e building this.

The agent should create and issue for each features with status "Approved".
The Title and Description should globally describe the feature and the requirements.

Once the issue is created, the agent should update it with the functional requirements (FR)
and non-functional requirements (NFR) that the agent must meet.

## Feature: Verify endpoint
- Status: In-progress
- Priority: P0
- Context: After signup, the user should be able to verify the created unverified account. This feature implements the verification endpoint and flow.

### Functional Requirements (FR)
| ID    | Title                                                                         | Description                                                                                                                   |
|-------|-------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| FR-01 | After signup the user should be able to verify the created unverified account | After signup the user should be able to verify the created unverified account. Take a look at ## Scenario 3: Verify account   |

### Non-Functional Requirements (NFR)

# Feature: Switch from symmetric secretKey used for signing and verifying to an asymmetric secretKey pair

- Status: In-progress
- Priority: P0
- Context: After this implementation I have achieved a Cognito-like setup (private key for signing, public key for verification), you need to switch from symmetric (HS256) to asymmetric (RS256 or ES256) JWT signing.

## Functional Requirements (FR)

| ID    | Title                                  | Description                                                                                                                                                                                                                                                                  |
|-------|----------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| FR-01 | Asymmetric JWT Signing (Cognito-style) | Switch to RS256 (or ES256) for JWTs. The server signs tokens with a private key and exposes only the public key for verification (e.g., via /gateway/session/public-key). This mirrors Cognito’s approach and is secure for distributed verification. Follow the plan below. |

### Plan

Steps:
- Generate an RSA key pair (private/public) and store securely (e.g., environment variables for now).
- Update your JWT library/config to use RS256 for signing (private key) and verification (public key).
- Update SessionService:
    - Sign JWTs with the private key.
- Expose only the public key via getPublicKey().
- Update SessionController:
    - Ensure /gateway/session/public-key returns only the public key (never the private key).

## Non-Functional Requirements (NFR)

Not yet
