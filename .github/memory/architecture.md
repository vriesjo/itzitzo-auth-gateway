# Software Architecture

The service can be used as gateway to forward requests to downstream services.
It also provides authentication and user management functionality, exposing REST endpoints for user operations 
and finally being able to forwarding requests to downstream services including a JWT token in the header for authentication.

## Stack
- **Backend:** Spring Boot (Kotlin)
- **Frontend:** Vaadin (Hilla, React)
- **Database:** PostgreSQL (runtime-selectable jOOQ or Hibernate/JPA adapters)
- **Session/Cache:** Redis
- **Testing:** JUnit, Testcontainers, Mockk
- **Build:** Gradle

## Architecture

### Filters

This application uses two types of filters:

- **WebFilter**: Standard Spring WebFlux filters (implementing `org.springframework.web.server.WebFilter`). 
These filters are applied to all incoming HTTP requests and always run before any GatewayFilter.

- **GatewayFilter**: Spring Cloud Gateway-specific filters (implementing `org.springframework.cloud.gateway.filter.GatewayFilter`). 
These filters are applied within the gateway routing context, after WebFilters have run. 
They are used for gateway-specific concerns such as header manipulation, request forwarding, or custom routing logic. 
Example: `GatewayForwardFilter` adds an Authorization header to forwarded requests if an access token is present in the session.

### Session management

Sessions are managed by cookies and stored in Redis with sessionId used as the key. A secure cookie containing that session ID is set in the user's browser.

This way the frontend never sees the AccessToken.

**Step 1**: The user logs in. S session is created in Redis with a unique session ID \
**Step 2**: The server gets the AccessToken but keeps it in a secure database/cache (Redis). \
**Step 3**: The server sends a Session ID to the user in a Secure; HttpOnly cookie. \
**Step 4**: For every request, the server sees the Session ID, looks up the AccessToken in the DB, and attaches it to the Authorization header before talking to the Database or Microservices. 

This is High Security. It protects the token from XSS and keeps the client "dumb" about sensitive credentials.

Once the browser is closed the session cookie will be deleted, but the session data in Redis will remain 
until it expires based on the configured TTL (Time To Live).

The properties `session.cookie.name` and `session.cookie.secure` are configured to ensure that the cookie is properly named 
and only sent over secure connections (HTTPS).

The gateway service always sets a session cookie, also if the user is not authenticated. 
Once the user logs in, the session is updated with the access token and user information.

### Key management

The application uses asymmetric JWT signing with RSA keys. The private key is used to sign access tokens, while the public key is used to validate them. 
The public key is exposed through the `/gateway/session/public-key` endpoint, allowing downstream services to retrieve it for token validation without exposing the private key.

The private key is a 2048-bit RSA private key in PEM (PKCS#8) format. PKCS#8 isa standard syntax for storing private key information,
including the algorithm and key data. 

The public key is derived from the private key and is also in PEM format, containing the RSA public key information.
The keys consist of three part: header, payload and footer. Only the payload should be used as environment variables:

For example:
```
JWT_PRIVATE_KEY_BASE64=MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDsUwgKhhAtGz+xzX4j5a3NWUWoleduouJBhRb0ZQsxFc2thUIgRLh6K8oKYuMqo3LhaUK5SMOarBt5QaKomLm7W788sWuLjqutRwpzKeTnUjt/DQXmc8tRUQbFJa4+NvtbGebwlAGuHiwW7rVIkh/1X4U6KMb/X3L/ES+1PVveyrEHwc+s1fFFrhSlDe1vV9HYEJ3fn6YoVswUIE+3I6KqdeWKYIls0c9Slzu7KtrwXiqmXzMIznAMv5xEIr0yuy3A9zPxpM9pzTK8swWRzF4sSmnF/aE7eXfCOL9tWQ7+GMEqIiIYepKYegSkyak6smO728TVzNng5/Vv+AHeRnZPAgMBAAECggEAJxGhAjBgqzxWftwEjwWxAoJQMEs7+//knMVWYqfzvjUnEBk4MeJ6hwQHPklT2eA0pUxEEiKT59WtIxI1RF8fUXic+HkyWNuIyTg1440ZAR8Io/vwrkUVZ0eYcW5FzJZFXq29DqfBUVo+mrny8WDq9KNKgK9uGpjah419UB6pOf8CCeMMAAwElMNzHP9fle/OIq59+j17HWVF2v2fXO+xznsd5uQwXTr72ntEN4reUIAhzLMu6BAteSNghUcd1DJlkorkOlcVkFTXS42JXN13hgb7JdmVIVA92Ik9sIEdhEgq1r9pUsoZuRCwodpjo7lZ63K9mljl88MBPCRNUdXaOQKBgQD4H0kaFc0CorhgT98c9cpYhqwemKrVGSpPQXHkGXsTORcBaRdvd6VX2TZG922rFPnHQKtTgwJoguKNbMS6b8pXWhPME3C5ANSmX43nOuIAZrY71MgJAEcC612Z2qvTdi8njC/Xa/Hk4NNzIcg6VNZLylNO/Bp08HLI43cgGBuKiQKBgQDz09qXiFyAjs3ewisaTkGpOXdKJ8qq1OvJnstVPRCdAFXF/fWOyhRUF3jsGPnO/AAXV4y6/9i6j+dwVui9y4xE+Lv/0MyD9txSRr/ZlW2QjIpJcxCLyx6g6UKoHPQj7cHy9RHSZswH0dg37J+NrstcgWnQNuX6vQswj+q2slPkFwKBgQDQvYlDf7nEkN6qcCeU9pcv2MSuzONTeeNlX/qP2nv3VR0sm5wSs8aPXHbUR06lEnV8ksRP8rSw9gPg1PPAoVHKIUbsdiJsEe3UtijsslX13nNLbJyJLgmPxDEvwY6yzQeorsCE7BRJ6Hcbsf0ATeUnR+TEW0VqwerfZLYQcxegeQKBgQDuwa6033Qk9rEkxeFLGwI04O6skJZl/aT9gx78UpVoB6H2BJ5luf958JoaJsLHKgA02ygVHN5uoOcyHAg/gYfTKfV9pEn/lsVbU6gdObNV7iijj6bOHJHbY05ALEnsvK5EaDGRY9O6fINLD8uVA2pjJN4mYvuEMYU5glOFns2C9QKBgH4N840cdB5gsBKjMSRhevufk05Nc0q2+j3nF/24r3LATAbjBb3ydMrAaQOWKAn/P1HHhpc353pzMrkbaYOxfpHuN+J/RPSvKhkF8zS/94fb/g/61LbBIIbpvfNFFo2bv6uYSYVZYmepONFk1LgXG/VZ5OmGfpQDR+B17KLAH0Hv
JWT_PUBLIC_KEY_BASE64=MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA7FMICoYQLRs/sc1+I+WtzVlFqJXnbqLiQYUW9GULMRXNrYVCIES4eivKCmLjKqNy4WlCuUjDmqwbeUGiqJi5u1u/PLFri46rrUcKcynk51I7fw0F5nPLUVEGxSWuPjb7Wxnm8JQBrh4sFu61SJIf9V+FOijG/19y/xEvtT1b3sqxB8HPrNXxRa4UpQ3tb1fR2BCd35+mKFbMFCBPtyOiqnXlimCJbNHPUpc7uyra8F4qpl8zCM5wDL+cRCK9MrstwPcz8aTPac0yvLMFkcxeLEppxf2hO3l3wji/bVkO/hjBKiIiGHqSmHoEpMmpOrJju9vE1czZ4Of1b/gB3kZ2TwIDAQAB
```
When the user logs a signed JWT token is stored in Redis associated with the session ID, 
and the public key is used to validate the token on subsequent requests.

By using the public key endpoint, downstream services can retrieve the public key to validate incoming JWT tokens without needing access to the private key, 
ensuring secure token validation while keeping the signing key confidential. This way the gateway kind of acts the same as
AWS Cognito in terms of JWT key management, where the public key is exposed for token validation and the private key is securely stored and used for signing.
No pools of keys or key rotation is implemented for now, but this can be added in the future if needed.


```mermaid
flowchart TD
    subgraph WebFlux Layer
        A[RequestLogFilter] <--> B[SessionCookieFilter] 
    end
    subgraph Gateway Layer
        D[GatewayForwardFilter] <--> E[GatewayRouter]
        D[GatewayForwardFilter] <--> C[Controllers] <--> G[Services] <--> H[Repositories]
    end
    
    B <--> D
    E --> F[Downstream Services]
```

In preserved order, the following WebFilters are executed:
- `RequestLogFilter` - Logs request and response details for observability and debugging.
- `SessionCookieFilter` - Validates JWT tokens and sets authentication context for downstream processing.
- `GatewayForwardFilter` - Adds an Authorization header to forwarded requests if an access token is present in the session.

**Filter Execution Order:**
- All WebFilters are executed before any GatewayFilters for a given request.
- This ensures that global concerns (e.g., logging, security) are handled before gateway-specific routing and forwarding logic.

### Design Patterns

- **Hexagonal Architecture (Api, Ports, Infra):** Clear separation of concerns between the HTTP layer, business logic, and persistence.
- **Dependency Injection:** Spring's @Service, @Repository, and constructor injection for loose coupling and testability.
- **DTOs (Data Transfer Objects):** Used for request and response payloads to decouple API and domain models.
- **Singleton:** Spring beans are singletons by default, ensuring one instance per application context.
- **Factory:** jOOQ and WebClient use builder/factory patterns for instantiation.
- **Adapter:** UserAdapter integrates with external user services, abstracting implementation details.
- **Adapter Selection by Configuration:** `user.repository.type` selects either `jooq` (default) or `hibernate`; unsupported values fail startup clearly.
- **Filter:** GatewayForwardFilter implements request filtering and header manipulation in the gateway.
- **Configuration/Properties:** Externalized configuration using YAML and @ConfigurationProperties for environment flexibility.
- **Asymmetric JWT signing:** Access tokens are signed with an RSA private key (RS256) and validated with the paired RSA public key; only the public key is exposed through `/gateway/session/public-key`.

### Component diagrams

```mermaid
flowchart TD
	UI[Web UI Vaadin/Hilla]
	Gateway[Spring Boot Gateway]
	Redis[Redis - Session/Cache]
	Postgres[PostgreSQL DB]
	Downstream[Downstream Services]

	UI -- REST/BrowserCallable --> Gateway
	Gateway -- JDBC/jOOQ --> Postgres
	Gateway -- Redis Client --> Redis
	Gateway -- HTTP --> Downstream
```

### Sequence diagrams

##### Signup Flow

Signup flow involves the user submitting their email and password,
which are then processed by the gateway to create a new user in the database and establish a session in Redis.

At this point, the user is not yet verified, so the `verified` field in the database will be set to `false`.

```mermaid
sequenceDiagram
	participant U as User
	participant UI as Web UI
	participant GW as Gateway
	participant DB as PostgreSQL
	participant R as Redis
	U->>UI: Enter email/password
	UI->>GW: POST /gateway/sign-up
	GW->>DB: Create user
	GW->>R: Create session
	GW-->>UI: SignupResponse (200 OK)
```
##### Verify Flow

Next steps would involve the user verifying their account (e.g., through email verification or a separate verification endpoint),
which would then update the `verified` field to `true` in the database. Currently only a verification endpoint is implemented,
so the user can verify their account by calling the `/gateway/verify` endpoint with their credentials.

```mermaid
sequenceDiagram
	participant U as User
	participant UI as Web UI
	participant GW as Gateway
	participant DB as PostgreSQL
	U->>UI: Enter email/password
	UI->>GW: POST /gateway/verify
	GW->>DB: Find user, check password
	GW->>DB: Set verified=true
	GW-->>UI: 200 OK (or 401 Unauthorized)
```

##### Login Flow

After the user has verified their account, they can log in by submitting their credentials to the login endpoint. 
The gateway will check the credentials against the database, and if valid, it will create a session in Redis and respond with a successful login response.

The response will include session details and a JWT token that can be used for authenticated requests to downstream services. 
A secure cookie will be set in the browser to maintain the session. The cookie contains the id of the session stored in Redis, 
and the JWT token is stored in Redis associated with that session ID.

```mermaid
sequenceDiagram
	participant U as User
	participant UI as Web UI
	participant GW as Gateway
	participant DB as PostgreSQL
	participant R as Redis
	U->>UI: Enter email/password
	UI->>GW: POST /gateway/login
	GW->>DB: Find user, check password
	GW->>R: Create session
	GW-->>UI: LoginResponse (200 OK)
```

### API Endpoints

| Method | Path | Description | Response |
|--------|------|-------------|----------|
| GET    | /gateway/users?isVerified= | Get users by verification status | [UserResponse] |
| GET    | /gateway/user/summary      | Get user summary                | UserSummaryResponse |
| POST   | /gateway/login             | User login                      | LoginResponse (200/401) |
| POST   | /gateway/sign-up           | User signup                     | SignupResponse (200/401) |
| POST   | /gateway/logout            | User logout                     | 200 OK |
| POST   | /gateway/user              | Delete user                     | 200 OK |
| POST   | /gateway/verify            | Verify user account                | 200 OK / 401 Unauthorized |

### Error handling

- Standardized error responses using ErrorResponse schema (message, status, error, path, code).
- 401 Unauthorized for failed login/signup.
- 200 OK for successful operations.
- 
### Web UI (Vaadin)

| Route         | View            |
|---------------|-----------------|
| /             | DashboardView   |
| /login        | LoginView       |
| /signup       | SignupView      |
| /users        | UsersView       |
| /user/:id     | UserDetailView  |

### Observability

| Path              | Description         |
|-------------------|--------------------|
| /actuator/health  | Health check       |
| /actuator/metrics | Metrics endpoint   |
| /actuator/info    | Info endpoint      |

## How it flows

### 1. Signup flow
1. User submits email and password to /gateway/sign-up.
2. Gateway creates user in PostgreSQL, hashes password.
3. Session is created in Redis.
4. Response with user info and session details.

### 2. Login flow
1. User submits credentials to /gateway/login.
2. Gateway verifies user and password from PostgreSQL.
3. JWT token is generated, session is created in Redis.
4. Response with session and token.

### 3. Logout flow
1. User calls /gateway/logout.
2. Session is deleted from Redis.
3. Response 200 OK.

### 4. Delete user flow
1. User calls /gateway/user.
2. User is deleted from PostgreSQL.
3. Session/token is invalidated.
4. Response 200 OK.

### 5. Verify flow
1. User submits email and password to /gateway/verify.
2. Gateway finds user in PostgreSQL and checks password.
3. If valid, sets verified=true for the user.
4. Responds 200 OK for success, 401 Unauthorized for failure.

### Database 

***PostgreSQL with switchable repositories***
- All user data is stored in PostgreSQL.
- jOOQ and Hibernate/JPA adapters both implement the same `UserRepository` contract, selected at runtime via `user.repository.type` (default `jooq`).
- UserRepository handles all user CRUD operations.

***Redis for caching and session management***
- Redis is used to store session data and cache tokens.
- SessionService manages session lifecycle (create, delete, validate).
