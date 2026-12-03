# User Management Service

A Spring Boot microservice providing user registration (email and social profiles), JWT and session-based authentication, profile management, secure link-based password reset, and Kafka event integration for order-service user verification.

## Features

- **Registration**: Create accounts via email/password (`BCrypt` hashed) or social providers (`GOOGLE`, `GITHUB`, `FACEBOOK`), with automatic linking when emails match. Publishes `USER_REGISTERED` events to Kafka.
- **Login & Authentication**: Credential authentication with failed-attempt tracking and temporary account lockout (`423 Locked`). Issues signed HMAC-SHA256 JWTs (`accessToken` in JSON body and `X-Auth-Token` response header) alongside HTTP sessions.
- **Profile Management**: Authenticated endpoints (`Authorization: Bearer <token>` or session cookie) to view, partially update (`PATCH`), or replace (`PUT`) profile details, change passwords, and view/unlink linked social accounts.
- **Password Reset**: Generate cryptographically random, single-use, expiring password reset tokens (stored as SHA-256 hashes), publish `PASSWORD_RESET_REQUESTED` events to Kafka, validate reset links, and confirm password resets.
- **Kafka Event Integration**:
  - **Produces** `UserEvent` messages (`USER_REGISTERED`, `PASSWORD_RESET_REQUESTED`, `USER_VERIFIED`, `USER_SUSPENDED`, `USER_NOT_FOUND`) to `user.events`.
  - **Consumes** `order.user.verification.requested` to validate user existence/active status and `order.status.updated` to observe order lifecycle updates.

## Tech Stack

- Java 21
- Spring Boot 4.2.0 (`spring-boot-starter-webmvc`, `spring-boot-starter-security`, `spring-boot-starter-oauth2-client`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `spring-boot-starter-kafka`)
- MySQL (`com.mysql:mysql-connector-j`)
- Apache Kafka (`spring-kafka`)
- Gradle Wrapper (`9.9.3`)

## Configuration

Default settings are defined in `src/main/resources/application.properties` and can be overridden with environment variables:

| Variable | Default | Description |
| --- | --- | --- |
| `SERVER_PORT` | `8083` | HTTP server port |
| `DB_URL` | `jdbc:mysql://localhost:3306/user_management?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | MySQL JDBC URL |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | `rootpassword` | MySQL password |
| `JPA_DDL_AUTO` | `update` | Hibernate DDL strategy |
| `SESSION_TIMEOUT` | `30m` | HTTP session timeout |
| `MAX_FAILED_LOGIN_ATTEMPTS` | `5` | Failed attempts before temporary lock |
| `LOCK_DURATION_MINUTES` | `15` | Account lock duration in minutes |
| `JWT_SECRET` | `scaler-ecomm-super-secret-jwt-key-2026` | HMAC-SHA256 signing secret |
| `JWT_EXPIRATION_SECONDS` | `1800` | Access token TTL in seconds |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | `30` | Reset link validity in minutes |
| `PASSWORD_RESET_BASE_URL` | `http://localhost:3000/reset-password` | Base URL used in generated reset links |
| `OAUTH2_REDIRECT_URI` | *(empty)* | Optional frontend redirect URI for browser OAuth2 login |
| `GOOGLE_CLIENT_ID` | *(empty)* | Optional Google client ID for `aud` verification |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka bootstrap servers |
| `KAFKA_CONSUMER_GROUP_ID` | `user-management-group` | Kafka consumer group ID |
| `TOPIC_USER_EVENTS` | `user.events` | Outbound user events topic |
| `TOPIC_USER_VERIFICATION_REQUESTED` | `order.user.verification.requested` | Inbound user verification topic |
| `TOPIC_ORDER_STATUS_UPDATED` | `order.status.updated` | Inbound order status topic |

## Running

Start the service against MySQL and Kafka:

```bash
./gradlew bootRun
```

---

## API Reference (`curl`)

All examples below assume the service is running on `http://localhost:8083`.

### 1. Authentication & Registration

#### 1.1 Register with Email (`POST /api/v1/auth/register`)

Password must be 8–100 characters and include uppercase, lowercase, digit, and special character. Returns the user profile along with `accessToken` (`tokenType: "Bearer"`, `expiresInSeconds`) and sets the `X-Auth-Token` header and session cookie.

```bash
curl -i -c cookies.txt -X POST http://localhost:8083/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "StrongPass1!",
    "firstName": "Alice",
    "lastName": "Smith",
    "phoneNumber": "+1-555-0100"
  }'
```

#### 1.2 Login with Credentials (`POST /api/v1/auth/login`)

```bash
curl -i -c cookies.txt -X POST http://localhost:8083/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "StrongPass1!"
  }'
```

#### 1.3 Register / Login with Social Profile (`POST /api/v1/auth/social`)

Supported `provider` values: `GOOGLE`, `GITHUB`, `FACEBOOK`.

```bash
curl -i -c cookies.txt -X POST http://localhost:8083/api/v1/auth/social \
  -H "Content-Type: application/json" \
  -d '{
    "provider": "GOOGLE",
    "token": "<provider-id-or-access-token>"
  }'
```

#### 1.4 Logout (`POST /api/v1/auth/logout`)

```bash
curl -i -b cookies.txt -c cookies.txt -X POST http://localhost:8083/api/v1/auth/logout
```

---

### 2. Password Reset

#### 2.1 Request Password Reset Link (`POST /api/v1/auth/password-reset/request`)

```bash
curl -i -X POST http://localhost:8083/api/v1/auth/password-reset/request \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com"
  }'
```

#### 2.2 Validate Reset Token (`GET /api/v1/auth/password-reset/validate`)

```bash
curl -i "http://localhost:8083/api/v1/auth/password-reset/validate?token=<reset-token>"
```

#### 2.3 Confirm Password Reset (`POST /api/v1/auth/password-reset/confirm`)

```bash
curl -i -X POST http://localhost:8083/api/v1/auth/password-reset/confirm \
  -H "Content-Type: application/json" \
  -d '{
    "token": "<reset-token>",
    "newPassword": "NewStrongPass2@"
  }'
```

---

### 3. Profile Management (Authenticated)

All `/api/v1/users/**` endpoints require authentication via `Authorization: Bearer <access-token>` (or an authenticated session cookie via `-b cookies.txt`). If `X-User-Email` is supplied, it must match the authenticated user's email.

#### 3.1 View User Details (`GET /api/v1/users/me`)

```bash
curl -i http://localhost:8083/api/v1/users/me \
  -H "Authorization: Bearer <access-token>"
```

#### 3.2 Partially Update Profile (`PATCH /api/v1/users/me`)

```bash
curl -i -X PATCH http://localhost:8083/api/v1/users/me \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{
    "phoneNumber": "+1-555-0199",
    "city": "London",
    "country": "UK"
  }'
```

#### 3.3 Full Replace Profile (`PUT /api/v1/users/me`)

```bash
curl -i -X PUT http://localhost:8083/api/v1/users/me \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{
    "firstName": "Alice",
    "lastName": "Taylor",
    "phoneNumber": "+1-555-0199",
    "avatarUrl": "https://cdn.example.com/alice.png",
    "addressLine1": "221B Baker Street",
    "addressLine2": "Apt 2",
    "city": "London",
    "state": "Greater London",
    "postalCode": "NW1 6XE",
    "country": "UK"
  }'
```

#### 3.4 Change Password (`PUT /api/v1/users/me/password`)

`currentPassword` is required if the user already has a local password (optional for social-registered users setting a local password for the first time).

```bash
curl -i -X PUT http://localhost:8083/api/v1/users/me/password \
  -H "Authorization: Bearer <access-token>" \
  -H "Content-Type: application/json" \
  -d '{
    "currentPassword": "StrongPass1!",
    "newPassword": "NewStrongPass2@"
  }'
```

#### 3.5 List Linked Social Accounts (`GET /api/v1/users/me/social-accounts`)

```bash
curl -i http://localhost:8083/api/v1/users/me/social-accounts \
  -H "Authorization: Bearer <access-token>"
```

#### 3.6 Unlink Social Account (`DELETE /api/v1/users/me/social-accounts/{provider}`)

```bash
curl -i -X DELETE http://localhost:8083/api/v1/users/me/social-accounts/GOOGLE \
  -H "Authorization: Bearer <access-token>"
```
