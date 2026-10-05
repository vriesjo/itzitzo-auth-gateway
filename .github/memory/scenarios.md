# Introduction

This file documents key usage scenarios and architectural flows for **auth-gateway**, 

All scenarios are written in the Gherkin format and contain the following information:
- given/when/then description
- Technical implementation
- Acceptance criteria

## Scenario 1: User Login

### Gherkin description
**Given** a registered user with valid credentials \
**When** the user submits a login request to /gateway/login \
**Then** the system authenticates the user and returns a 200 OK with a session token \
**And** if credentials are invalid, returns 401 Unauthorized

### Technical Implementation
- Endpoint: POST /gateway/login
- Controller: UserController.login
- Service: UserService.login
- JWT token generation, session management, password check

### Acceptance Criteria
- 200 OK with LoginResponse for valid credentials
- 401 Unauthorized for invalid credentials

## Scenario 2: User Signup

### Gherkin description
**Given** a new user with a valid email and password \
**When** the user submits a signup request to /gateway/sign-up \
**Then** the system creates a new user and returns 200 OK with user info \
**And** if signup fails, returns 401 Unauthorized

### Technical Implementation
- Endpoint: POST /gateway/sign-up
- Controller: UserController.signUp
- Service: UserService.signup
- UserRepository.createUser, password hashing

### Acceptance Criteria
- 200 OK with SignupResponse for successful signup
- 401 Unauthorized for signup failure

## Scenario 3: Verify account

#### Gherkin description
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

## Scenario 4: User Logout

### Gherkin description
**Given** an authenticated user \
**When** the user submits a logout request to /gateway/logout \
**Then** the system ends the session and returns 200 OK \

### Technical Implementation
- Endpoint: POST /gateway/logout
- Controller: UserController.logout
- Service: UserService.logout
- Session cookie deletion, token invalidation

### Acceptance Criteria
- 200 OK for successful logout

## Scenario 4: User Deletion

### Gherkin description
**Given** an authenticated user \
**When** the user submits a delete request to /gateway/user \
**Then** the system deletes the user account and returns 200 OK \

### Technical Implementation
- Endpoint: POST /gateway/user
- Controller: UserController.delete
- Service: UserService.delete
- UserRepository.deleteUser

### Acceptance Criteria
- 200 OK for successful deletion

## Scenario 5: Get Users by Verification Status

### Gherkin description
**Given** a requestor \
**When** a GET request is made to /gateway/users?isVerified={true|false} \
**Then** the system returns a list of users filtered by verification status \

### Technical Implementation
- Endpoint: GET /gateway/users
- Controller: UserController.getUsers
- Service: UserService.findUsersByQuery
- UserRepository.findUsersByQuery

### Acceptance Criteria
- 200 OK with a list of UserResponse objects

## Scenario 6: Get User Summary

### Gherkin description
**Given** a requestor \
**When** a GET request is made to /gateway/user/summary \
**Then** the system returns a summary of user statistics

### Technical Implementation
- Endpoint: GET /gateway/user/summary
- Controller: UserController.getUserSummary
- Service: UserService.getUserSummary

### Acceptance Criteria
- 200 OK with UserSummaryResponse

## Scenario 7: Retrieve JWT Public Key

### Gherkin description
**Given** a client that needs to verify gateway-issued JWTs \
**When** a GET request is made to /gateway/session/public-key \
**Then** the system returns only the RSA public key in PEM format \
**And** the private key is never exposed by the endpoint

### Technical Implementation
- Endpoint: GET /gateway/session/public-key
- Controller: SessionController.getPublicKey
- Service: SessionService.getPublicKey
- JWT signer/verifier: JwtTokenProvider signs with RSA private key (RS256) and validates with RSA public key

### Acceptance Criteria
- 200 OK with a PEM-formatted public key
- JWTs signed by the gateway are verifiable with the returned public key
- No private key material is returned by the endpoint
