# Feature: Verify endpoint

## Status
In-progress

## Priority
P0

## Context
After signup, the user should be able to verify the created unverified account. This feature implements the verification endpoint and flow.

The password POST is superseded by [feature-separate-browser-sessions-from-machine-tokens.md](feature-separate-browser-sessions-from-machine-tokens.md). Verify becomes `GET /gateway/verify?token=`.

## Functional Requirements (FR)
| ID    | Title                                                                         | Description                                                                                                                   |
|-------|-------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| FR-01 | After signup the user should be able to verify the created unverified account | After signup the user should be able to verify the created unverified account. Take a look at ## Scenario 3: Verify account   |

## Non-Functional Requirements (NFR)

## Scenario 3: Verify account

### Gherkin description
**Given** a user with an unverified account \
**When** the user submits a verification request to /gateway/verify \
**Then** the system verifies the user's account and returns 200 OK \
**And** if verification fails, returns 401 Unauthorized

### Technical Implementation
- Endpoint: POST /gateway/verify
- Controller: UserController.verify
- Service: UserService.verify
- UserRepository.verifyUser

### Acceptance Criteria
- 200 OK for successful verification
- 401 Unauthorized for verification failure

