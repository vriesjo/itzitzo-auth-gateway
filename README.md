# Background (inspired by https://jwt.io/):

A JSON Web Token (JWT) is a compact, URL-safe means of representing claims to be transferred between two parties. 
JWTs are often used for authentication and authorization in web applications.

A JWT is a string composed of three parts, separated by dots (.). These parts are the header, the payload, and the signature.

1. **Header:** The header is a JSON object that specifies the token's type (which is always JWT) and the signing algorithm used (such as HMAC SHA256 or RSA). 
   This JSON object is then Base64Url encoded to form the first part of the JWT.

2. **Payload:** The payload is another JSON object that contains the claims. Claims are statements about an entity (typically, the user) and additional data.
   - Registered claims: Pre-defined claims that are not mandatory but are recommended (e.g., iss for issuer, exp for expiration time).
   - Public claims: These are custom claims defined by those using JWTs.
   - Private claims: Custom claims created to share information between parties that agree on using them.
   The payload is also Base64Url encoded to form the second part of the JWT.

3. **Signature:** To create the signature, you take the encoded header, the encoded payload, a secret key, and the algorithm specified in the header. 
   You then sign this combination. This signature is used to verify that the sender of the JWT is who they say they are and to ensure the message wasn't tampered with.

### Example JWT

A typical JWT looks something like this:

```
eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiYWRtaW4iOnRydWUsImlhdCI6MTUxNjIzOTAyMn0.KMUFsIDTnFmyG3nMiGM6H9FNFUROf3wh7SmqJp-QV30
```

Using a secret-key: `a-string-secret-at-least-256-bits-long`

**Decoded header:**
```json
{
  "alg": "HS256",
  "typ": "JWT"
}
```

**Decoded payload:**
```json
{
  "sub": "1234567890",
  "name": "John Doe",
  "admin": true,
  "iat": 1516239022
}
```

### When to Use JWT

JWTs are commonly used in a stateless authentication model. 
When a user logs in, the server creates a JWT, signs it, and sends it back to the client (e.g., a web browser or mobile app). 
The client then stores this token (e.g., in localStorage or a cookie) and includes it in the header of subsequent requests to the server.

The server can then use the signature to verify the token's authenticity without having to query a database every time. 
This makes JWTs ideal for stateless microservices and APIs, as any service can validate a JWT as long as it has access to the secret key.

### Stateless Session Management

In a stateless session management system, the server does not store any session information about the user.

#### User Login

A `/login` request is sent with credentials (username/password) to your server.

#### Server Authentication

- The server checks credentials.
- If valid, the server creates a JWT access token.
- A unique cookie is added with `httpOnly`, `secure`, `sameSite` set to prevent XSS and CSRF. 
- Session data is stored including a CSRF token (not the access token).

#### Subsequent Requests

Future requests include this cookie, allowing the server to identify the session and check the CSRF token. 
CSRF token needs to be sent as a separate header in the request. This way, the server can verify that the request is 
coming from the same session identified by the secure cookie.

## 🛠️ Development

Kotlin style:

```bash
./gradlew ktlintCheck
./gradlew ktlintFormat
```

## Local Development Setup

## Running Locally

The application is configured with sensible defaults that allow it to run locally without any environment variables:

First the required services using Docker Compose:

```bash
# Start PostgreSQL database
docker compose up postgres
```

## 📝 License

This project is licensed under the terms specified in the repository.

## 🤝 Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

# Start Redis for session persistence (optional)
docker compose up redis

# Start both PostgreSQL and Redis
docker compose up postgres redis
```

### Using Environment Variables

For local development with custom configuration:

1. **Copy the `.local.env.auth.gateway` environment file:**
   ```bash
   cp .local.env.auth.gateway .env
   ```

2. **Edit `.env` with your local values:**
   ```bash
   # Edit with your preferred editor
   vi .env
   ```

3. **Export environment variables:**
   ```bash
   # On Linux/Mac
   export $(cat .env | xargs)
   ```

4. **Run the application:**
   ```bash
   ./gradlew :service:bootRun
   ./gradlew :ui:bootRun
   ```

### Using Spring Profiles

You can create profile-specific configuration files:

```bash
# service/src/main/resources/application-dev.yaml
# ui/src/main/resources/application-dev.properties
```

Run with profile:
```bash
SPRING_PROFILES_ACTIVE=dev ./gradlew :service:bootRun
```

**Note:** Profile-specific files are gitignored to prevent committing sensitive data.

---

## Environment Variables

### Required Environment Variables

| Variable | Description | Default Value | Service |
|----------|-------------|---------------|---------|
| `DB_URL` | PostgreSQL database JDBC URL | `jdbc:postgresql://localhost:5434/authgateway` | Service |
| `DB_USERNAME` | Database username | `authgateway` | Service |
| `DB_PASSWORD` | Database password | `authgateway` | Service |
| `JWT_SECRET_KEY` | Base64-encoded JWT signing key | See `.env.example` | Service |
| `ADMIN_USERNAME` | UI admin username | `admin` | UI |
| `ADMIN_PASSWORD` | UI admin password | `password123` | UI |
| `USER_SERVICE_URL` | Backend service URL | `http://localhost:8081` | UI |

### Optional Environment Variables

| Variable | Description | Default Value | Service |
|----------|-------------|---------------|---------|
| `CORS_ALLOWED_ORIGINS` | Comma-separated list of allowed CORS origins | `http://localhost:7070` | Service |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | Comma-separated list of allowed CORS origin patterns | `http://localhost:*` | Service |
| `SERVER_PORT` | Server port | `8080` (Service), `7070` (UI) | Both |
| `SPRING_PROFILES_ACTIVE` | Active Spring profiles | `local` | Both |

```bash
# Service (Gateway)
./gradlew :service:bootRun

# UI (Frontend)
./gradlew :ui:bootRun
```

How to get into the redis container:

```bash
  docker exec -it 26be7a4999a2_itzitzo_redis redis-cli
```



