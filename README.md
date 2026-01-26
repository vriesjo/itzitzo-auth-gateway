# Itzitzo Auth Gateway

[![CI](https://github.com/vriesjo/itzitzo-auth-gateway/actions/workflows/ci.yml/badge.svg)](https://github.com/vriesjo/itzitzo-auth-gateway/actions/workflows/ci.yml)
[![Deploy to Staging](https://github.com/vriesjo/itzitzo-auth-gateway/actions/workflows/deploy-staging.yml/badge.svg)](https://github.com/vriesjo/itzitzo-auth-gateway/actions/workflows/deploy-staging.yml)
[![Deploy to Production](https://github.com/vriesjo/itzitzo-auth-gateway/actions/workflows/deploy-production.yml/badge.svg)](https://github.com/vriesjo/itzitzo-auth-gateway/actions/workflows/deploy-production.yml)

A secure authentication gateway built with Spring Boot, Kotlin, and Vaadin. This application provides JWT-based authentication and session management for microservices architectures.

## 📋 Table of Contents

- [Features](#features)
- [Technology Stack](#technology-stack)
- [Getting Started](#getting-started)
- [CI/CD Pipeline](#cicd-pipeline)
- [Deployment](#deployment)
- [JWT Authentication](#jwt-authentication)

## ✨ Features

- JWT-based stateless authentication
- Secure session management with CSRF protection
- Spring Cloud Gateway for routing
- Vaadin UI for administration
- PostgreSQL database with Flyway migrations
- JOOQ for type-safe database queries
- Docker support with Spring Boot build images

## 🚀 Technology Stack

- **Backend:** Kotlin, Spring Boot 3.4, Spring Cloud Gateway, Spring Security
- **Frontend:** Vaadin 24.5, React
- **Database:** PostgreSQL 17 with JOOQ
- **Build Tool:** Gradle 8.6
- **Container:** Docker (via Spring Boot build images)
- **CI/CD:** GitHub Actions
- **Cloud:** AWS ECS, ECR

## 🏁 Getting Started

### Prerequisites

- JDK 21
- Node.js 20
- Docker & Docker Compose (for local database)

### Local Development

1. **Clone the repository:**
   ```bash
   git clone https://github.com/vriesjo/itzitzo-auth-gateway.git
   cd itzitzo-auth-gateway
   ```

2. **Start the database:**
   ```bash
   docker compose up postgres
   ```

3. **Run the service (backend):**
   ```bash
   ./gradlew :service:bootRun
   ```

4. **Run the UI (frontend):**
   ```bash
   ./gradlew :ui:bootRun
   ```

5. **Access the application:**
   - UI: http://localhost:7070
   - Service: http://localhost:8081

### Building

```bash
# Build all modules
./gradlew build

# Run tests
./gradlew test

# Run linting
./gradlew ktlintCheck

# Build Docker images
./gradlew :service:bootBuildImage
./gradlew :ui:bootBuildImage
```

## 🔄 CI/CD Pipeline

This project uses GitHub Actions for continuous integration and deployment.

> **📖 Setup Guide:** See [CI-CD-SETUP.md](CI-CD-SETUP.md) for detailed instructions on configuring the CI/CD pipeline.

### Continuous Integration (CI)

The CI pipeline runs on every push and pull request to the main branch:

- **Code Quality:** ktlint checks for Kotlin code style
- **Build:** Compiles all modules (api, service, ui)
- **Tests:** Runs unit and integration tests with PostgreSQL
- **Security:** Trivy vulnerability scanning
- **Docker:** Builds Docker images on main branch pushes

**Workflow:** [`.github/workflows/ci.yml`](.github/workflows/ci.yml)

### Staging Deployment

Automatically deploys to staging environment on push to main branch:

- Builds and pushes Docker images to AWS ECR
- Tags images with `staging-{sha}` and `staging-latest`
- Deploys to AWS ECS staging cluster
- Performs health checks
- Automatic rollback on failure

**Workflow:** [`.github/workflows/deploy-staging.yml`](.github/workflows/deploy-staging.yml)

### Production Deployment

Deploys to production on release tags or manual approval:

- Triggered by GitHub releases (e.g., `v1.0.0`) or manual workflow dispatch
- Runs full test suite before deployment
- Scans images for critical vulnerabilities
- Deploys to AWS ECS production cluster
- Requires manual approval via GitHub environments
- Performs smoke tests after deployment
- Automatic rollback on failure with incident issue creation

**Workflow:** [`.github/workflows/deploy-production.yml`](.github/workflows/deploy-production.yml)

### Required Secrets

Configure the following secrets in your GitHub repository:

**For Staging:**
- `AWS_ACCESS_KEY_ID` - AWS access key for staging deployments
- `AWS_SECRET_ACCESS_KEY` - AWS secret key for staging deployments

**For Production:**
- `AWS_ACCESS_KEY_ID_PROD` - AWS access key for production deployments
- `AWS_SECRET_ACCESS_KEY_PROD` - AWS secret key for production deployments

### GitHub Environments

Set up the following environments in GitHub Settings > Environments:

1. **staging** - For staging deployments
2. **production** - For production deployments with protection rules:
   - Required reviewers
   - Wait timer (optional)
   - Restrict to protected branches

### Deployment Process

1. **Development Flow:**
   ```
   Feature Branch → PR → Review → Merge to Main → Staging Deployment
   ```

2. **Release Flow:**
   ```
   Main Branch → Create Release Tag → Production Deployment (with approval)
   ```

3. **Manual Production Deployment:**
   - Go to Actions → Deploy to Production → Run workflow
   - Enter the release tag (e.g., `v1.0.0`)
   - Approve the deployment in the production environment

### Rollback Capabilities

Both staging and production workflows include automatic rollback on failure:
- Failed health checks trigger rollback
- ECS services are updated to force new deployment with previous task definition
- Production failures create GitHub issues for tracking

### Getting Started with CI/CD

To set up the CI/CD pipeline for your own deployment:

1. **Configure GitHub Secrets** - Add AWS credentials
2. **Set up GitHub Environments** - Create staging and production environments with protection rules
3. **Configure AWS Resources** - Set up ECR, ECS, and related infrastructure
4. **Update Workflow Variables** - Adjust resource names and regions as needed
5. **Test the Pipeline** - Start with a test PR to verify CI, then test staging deployment

For detailed step-by-step instructions, see [CI-CD-SETUP.md](CI-CD-SETUP.md).

## 🚢 Deployment

See [README-DEPLOYMENT.md](README-DEPLOYMENT.md) for detailed deployment instructions, including:
- AWS ECS configuration
- Secrets Manager setup
- Environment variables
- IAM permissions
- Task definitions

## 🔐 JWT Authentication

Example here: https://github.com/murraco/spring-boot-jwt/tree/master

### Overview (inspired by https://jwt.io/):

### How JWT Works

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

### Running with Docker Compose

```bash
docker compose up postgres
```

## 📝 License

This project is licensed under the terms specified in the repository.

## 🤝 Contributing

Contributions are welcome! Please feel free to submit a Pull Request.





