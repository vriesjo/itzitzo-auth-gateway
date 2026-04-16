# Software Architecture

The service can be used as gateway to forward requests to downstream services.
It also provides authentication and user management functionality, exposing REST endpoints for user operations 
and finally being able to forwarding requests to downstream services including a JWT token in the header for authentication.

## Stack
- **Backend:** Spring Boot (Kotlin)
- **Frontend:** Vaadin (Hilla, React)
- **Database:** PostgreSQL (with jOOQ)
- **Session/Cache:** Redis
- **API Spec:** OpenAPI 3.0
- **Testing:** JUnit, Testcontainers, Mockk
- **Build:** Gradle

## Architecture

### Overview

### Filters

This application uses two types of filters:

- **WebFilter**: Standard Spring WebFlux filters (implementing `org.springframework.web.server.WebFilter`). 
These filters are applied to all incoming HTTP requests and always run before any GatewayFilter.
- **GatewayFilter**: Spring Cloud Gateway-specific filters (implementing `org.springframework.cloud.gateway.filter.GatewayFilter`). 
These filters are applied within the gateway routing context, after WebFilters have run. They are used for gateway-specific concerns such as header manipulation, request forwarding, or custom routing logic. Example: `GatewayForwardFilter` adds an Authorization header to forwarded requests if an access token is present in the session.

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

- **Controller-Service-Repository:** Clear separation of HTTP layer (Controller), business logic (Service), and persistence (Repository).
- **Dependency Injection:** Spring's @Service, @Repository, and constructor injection for loose coupling and testability.
- **DTOs (Data Transfer Objects):** Used for request and response payloads to decouple API and domain models.
- **Singleton:** Spring beans are singletons by default, ensuring one instance per application context.
- **Factory:** jOOQ and WebClient use builder/factory patterns for instantiation.
- **Adapter:** UserAdapter integrates with external user services, abstracting implementation details.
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

##### Login Flow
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

##### Verify Flow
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

***PostgreSQL with jOOQ repositories***
- All user data is stored in PostgreSQL.
- jOOQ is used for type-safe SQL queries and schema management.
- UserRepository handles all user CRUD operations.

***Redis for caching and session management***
- Redis is used to store session data and cache tokens.
- SessionService manages session lifecycle (create, delete, validate).
