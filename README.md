# Itzitzo Auth Gateway

Kotlin and Spring Boot gateway for account signup, email verification, login, and session-backed RS256 tokens. The Hilla UI calls the gateway over HTTP. PostgreSQL stores accounts. Redis stores the session document. The browser receives an HttpOnly session cookie.

## Stack

- Kotlin 2.2 on Java 21, Spring Boot 3.4, Spring WebFlux, and Spring Cloud Gateway
- Vaadin 24 with Hilla and React in the `ui` module
- PostgreSQL through JDBC. jOOQ is the default `UserRepository`; Hibernate is selectable with `USER_REPOSITORY_TYPE=hibernate`
- Redis for session documents
- RSA JWTs signed with RS256
- Gradle Wrapper modules: `api`, `service`, `ui`, and `performance`
- JUnit 5, MockK, Testcontainers, and Gatling

The service listens on port `8080`. The UI listens on port `7070` and calls `http://localhost:8080` by default. A host-matched request can be forwarded to a configured downstream service. [agentic/context/architecture.md](agentic/context/architecture.md) describes that path.

## Requirements and configuration

- JDK 21
- Docker, for PostgreSQL and Redis
- The Gradle wrapper in this repository

`./run-service.sh` loads [`.local.env.auth.gateway`](.local.env.auth.gateway) when that file is present and exports its assignments. Quote values that contain spaces or `*`. The script then sets `SPRING_PROFILES_ACTIVE` from `SPRING_PROFILE` when Spring's variable is unset, which selects `local,dev` from the checked-in file.

| Variable | Default | Used by | Purpose |
| --- | --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5434/authgateway` | Service | PostgreSQL JDBC URL |
| `DB_USERNAME` | `authgateway` | Service | Database user |
| `DB_PASSWORD` | `authgateway` | Service | Database password |
| `REDIS_HOST` | `localhost` | Service | Redis host |
| `REDIS_PORT` | `6380` | Service | Redis port on the host |
| `JWT_PRIVATE_KEY_BASE64` | empty | Service | Base64 PKCS#8 private key used to sign tokens |
| `JWT_PUBLIC_KEY_BASE64` | empty | Service | Base64 X.509 public key |
| `PUBLIC_KEY_BASIC_USER` | empty | Service | HTTP Basic username for `GET /gateway/session/public-key`. Startup fails when blank |
| `PUBLIC_KEY_BASIC_PASSWORD` | empty | Service | HTTP Basic password for that endpoint. Startup fails when blank |
| `CORS_ALLOWED_ORIGINS` | none | Service | Allowed CORS origins. Required by `application.yaml` |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | none | Service | Allowed CORS origin patterns. Required by `application.yaml` |
| `SERVER_PORT` | `8080` | Service | Gateway HTTP port |
| `SPRING_PROFILE` | `local,dev` in the env file | `run-service.sh` | Copied to `SPRING_PROFILES_ACTIVE` when that variable is unset |
| `USER_SERVICE_URL` | `http://localhost:8080` | UI | Gateway base URL |
| `ADMIN_USERNAME` | `admin` | UI | Vaadin security username |
| `ADMIN_PASSWORD` | `password123` | UI | Vaadin security password |
| `USER_REPOSITORY_TYPE` | `jooq` | Service | `jooq` or `hibernate` |

`make run-ui` does not read the env file. Export `USER_SERVICE_URL`, `ADMIN_USERNAME`, and `ADMIN_PASSWORD` first when you need values other than the defaults.

## Run

Start PostgreSQL, Redis, the OpenTelemetry collector, and Prometheus:

```bash
make up
```

PostgreSQL is published on `localhost:5434`. Redis is published on `localhost:6380`. Prometheus is published on `localhost:6060`.

Start the gateway, then the UI:

```bash
make run-service
make run-ui
```

Open the UI at [http://localhost:7070](http://localhost:7070). The gateway is at [http://localhost:8080](http://localhost:8080).

`make run-service` also opens a debugger on port `5005`. `make run-ui` opens a debugger on port `5006`, so both processes can run together. Pass `-DdebugPort=<port>` to either Gradle `bootRun` to choose another port.

Other Make targets:

```bash
make up-postgres
make up-redis
make redis-cli
make down
make test
make build
```

`./run_bootjar.sh` builds the service jar and starts it with the same env file.

## UI

The drawer is titled **API Gateway**. It opens Dashboard, User login, User signup, and User verify.

The dashboard reads `GET /gateway/user/summary` and `GET /gateway/users`. **Active users** is the verified-account count. **Unverified signups** is the unverified-account count. Recent activity lists each returned account as verified or unverified.

![API Gateway dashboard with active users, unverified signups, and recent activity](docs/ui_snapshot.png)

User login stores the CSRF token returned by the gateway. After that token is present, the drawer shows **Log out**. Signup creates an unverified account and sends the browser to User verify with the token from the signup response. User verify accepts that token from the query string or from the form.

## Gateway API

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/gateway/login` | Check email and password, then store a session and tokens |
| `POST` | `/gateway/sign-up` | Create an unverified account and a verify token |
| `GET` | `/gateway/verify` | Consume a verify token and mark the account verified |
| `POST` | `/gateway/logout` | Delete the Redis session and expire the cookie |
| `POST` | `/gateway/token` | Issue an access token without a browser session |
| `POST` | `/gateway/user` | Delete the user on the current session |
| `GET` | `/gateway/users` | List accounts by the `isVerified` query flag |
| `GET` | `/gateway/user/summary` | Return verified and unverified counts |
| `GET` | `/gateway/session` | Read the current session |
| `GET` | `/gateway/session/public-key` | Return the PEM public key when HTTP Basic matches `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD` |
| `GET` | `/gateway/session/verify` | Accept or reject an `Authorization: Bearer` token |

Login and token requests send the password as Base64. Signup sends the password as entered. The supported flows are in [agentic/context/scenarios.md](agentic/context/scenarios.md).

## Tests

```bash
./gradlew test
./gradlew ktlintCheck
./gradlew ktlintFormat
```

Gatling signup, verify, and login simulations live in `performance/`. See [performance/README.md](performance/README.md).

## Further reading

- [Architecture](agentic/context/architecture.md)
- [Scenarios](agentic/context/scenarios.md)
- [Specifications](agentic/context/specifications.md)
- [UI module](ui/README.md)
- [Kubernetes notes](infra/k8s/README.md)
