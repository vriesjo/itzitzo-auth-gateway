Example here:
https://github.com/murraco/spring-boot-jwt/tree/master

# Instruction (inspired by https://jwt.io/):

A JSON Web Token (JWT) is a compact, URL-safe means of representing claims to be transferred between two parties. 
JWTs are often used for authentication and authorization in web applications.

A JWT is a string composed of three parts, separated by dots (.). These parts are the header, the payload, and the signature.

1. Header: The header is a JSON object that specifies the token's type (which is always JWT) and the signing algorithm used (such as HMAC SHA256 or RSA). 
This JSON object is then Base64Url encoded to form the first part of the JWT.
2. Payload: The payload is another JSON object that contains the claims. Claims are statements about an entity (typically, the user) and additional data.
   - Registered claims: Pre-defined claims that are not mandatory but are recommended (e.g., iss for issuer, exp for expiration time).
   - Public claims: These are custom claims defined by those using JWTs.
   - Private claims: Custom claims created to share information between parties that agree on using them.
   The payload is also Base64Url encoded to form the second part of the JWT.
3. Signature: To create the signature, you take the encoded header, the encoded payload, a secret key, and the algorithm specified in the header. 
You then sign this combination. This signature is used to verify that the sender of the JWT is who they say they are and to ensure the message wasn't tampered with.

A typical JWT looks something like this:

```
eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiYWRtaW4iOnRydWUsImlhdCI6MTUxNjIzOTAyMn0.KMUFsIDTnFmyG3nMiGM6H9FNFUROf3wh7SmqJp-QV30
```

Using a secret-key: `a-string-secret-at-least-256-bits-long`

Decoded header:
```json
{
  "alg": "HS256",
  "typ": "JWT"
}
```

Decoded payload:
```json
{
  "sub": "1234567890",
  "name": "John Doe",
  "admin": true,
  "iat": 1516239022
}
```

# When to use a JWT

JWTs are commonly used in a stateless authentication model. 
When a user logs in, the server creates a JWT, signs it, and sends it back to the client (e.g., a web browser or mobile app). 
The client then stores this token (e.g., in localStorage or a cookie) and includes it in the header of subsequent requests to the server.

The server can then use the signature to verify the token's authenticity without having to query a database every time. 
This makes JWTs ideal for stateless microservices and APIs, as any service can validate a JWT as long as it has access to the secret key.

# Stateless session management

In a stateless session management system, the server does not store any session information about the user.

## User logs in

A /login request is send with credentials (username/password) to your server.

## Server authenticates
- The server checks credentials.
- If valid, the server creates a JWT access token.
- A unique cookie is added with `httpOnly`, `secure`, `sameSite` set to prevent XSS and CSRF. 
Session data is stored including a CSRF token (not the access token).

## Subsequent requests 
Future requests include this cookie, allowing the server to identify the session and check the CSRF token. 
CSRF token needs to be send as a separate header in the request. This way, the server can verify that the request is 
coming from the same session identified by the secure cookie. 

## Local Development Setup

Start the required services using Docker Compose:

```bash
# Start PostgreSQL database
docker compose up postgres

# Start Redis for session persistence (optional)
docker compose up redis

# Start both PostgreSQL and Redis
docker compose up postgres redis
```

Redis is used for reactive session data persistence and is integrated using Spring Data Redis with the Lettuce driver.





