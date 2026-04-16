# Architecture

- **Backend:** Spring Boot (Kotlin)
- **Frontend:** Vaadin (Hilla, React)
- **Database:** PostgreSQL (with jOOQ)
- **Session/Cache:** Redis
- **API Spec:** OpenAPI 3.0
- **Testing:** JUnit, Testcontainers, Mockk
- **Build:** Gradle
## Introduction

The system is a gateway for authentication and user management, exposing REST endpoints for user operations and forwarding requests to downstream services. It uses JWT for authentication, Redis for session management, and PostgreSQL for persistent storage.
## Stack

## Architecture

### Design Patterns

- **Controller-Service-Repository:** Clear separation of HTTP layer (Controller), business logic (Service), and persistence (Repository).
- **Dependency Injection:** Spring's @Service, @Repository, and constructor injection for loose coupling and testability.
- **DTOs (Data Transfer Objects):** Used for request and response payloads to decouple API and domain models.
- **Singleton:** Spring beans are singletons by default, ensuring one instance per application context.
- **Factory:** jOOQ and WebClient use builder/factory patterns for instantiation.
- **Adapter:** UserAdapter integrates with external user services, abstracting implementation details.
- **Filter:** GatewayForwardFilter implements request filtering and header manipulation in the gateway.
- **Configuration/Properties:** Externalized configuration using YAML and @ConfigurationProperties for environment flexibility.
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

#### Signup Flow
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

#### Login Flow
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

#### Verify Flow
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

## API Endpoints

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
