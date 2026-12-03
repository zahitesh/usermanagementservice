# User Management Service

A Spring Boot microservice for the e-commerce platform (`scaler_ecomm`) providing user registration (email and social profiles), JWT and session-based authentication, profile management, secure link-based password reset, and Kafka event integration for order-service user verification.

---

## Features

- **User Registration (`1.1`)**:
  - Email/password registration with `BCrypt` hashing, email normalization, duplicate detection (`409 Conflict`), and strong password validation.
  - Social profile registration & login (`GOOGLE`, `GITHUB`, `FACEBOOK`) via token verification (`POST /api/v1/auth/social`) or browser-based OAuth2/OIDC (`/oauth2/authorization/{provider}` when client registrations are configured), automatically linking social accounts by email.
  - Publishes `USER_REGISTERED` events to Kafka.
- **Secure Login & Session/JWT Lifecycle (`1.2`)**:
  - Credential login (`POST /api/v1/auth/login`) with failed-attempt tracking and temporary account lockout (`423 Locked` after 5 failed attempts by default).
  - Dual authentication: issues signed HMAC-SHA256 JWTs (`accessToken` in the JSON response body and `X-Auth-Token` response header) and establishes an HTTP session (`JSESSIONID`).
  - `POST /api/v1/auth/logout` clears the security context and invalidates the HTTP session.
- **Profile Management (`1.3`)**:
  - Authenticated endpoints (`Authorization: Bearer <token>` or session cookie) to view (`GET`), partially update (`PATCH`), or fully replace (`PUT`) profile and address details, change/set local passwords, and list or unlink linked social accounts.
  - If an `X-User-Email` header is also sent, it is verified against the authenticated principal (`403 Forbidden` on mismatch).
- **Password Reset (`1.4`)**:
  - Generates cryptographically random, single-use, expiring tokens stored as SHA-256 hashes (`password_reset_tokens`), invalidates prior active tokens, and publishes `PASSWORD_RESET_REQUESTED` events (including the reset link and TTL) to Kafka.
  - Provides token validation (`GET /api/v1/auth/password-reset/validate`) and confirmation (`POST /api/v1/auth/password-reset/confirm`), clearing any login lockout on reset.
- **Kafka Event Integration**:
  - **Producer (`user.events`)**: Publishes `USER_REGISTERED`, `PASSWORD_RESET_REQUESTED`, `USER_VERIFIED`, `USER_SUSPENDED`, and `USER_NOT_FOUND`.
  - **Consumer (`order.user.verification.requested`)**: Validates whether the user exists and is active/unlocked, and emits the verification result to `user.events`.
  - **Consumer (`order.status.updated`)**: Listens to and logs order lifecycle updates.

---

## Tech Stack

- **Language**: Java 21
- **Framework**: Spring Boot `4.2.0` (`spring-boot-starter-webmvc`, `spring-boot-starter-security`, `spring-boot-starter-oauth2-client`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `spring-boot-starter-kafka`)
- **Database**: MySQL 8+ (`com.mysql:mysql-connector-j`)
- **Messaging**: Apache Kafka (`spring-kafka`)
- **Build Tool**: Gradle Wrapper (`9.9.3`)

---

## Project Structure

```text
src/main/java/com/hitesh/usermanagementservice/
├── config/          # AppProperties, SecurityConfig
├── controller/      # AuthController, UserProfileController
├── domain/          # User, SocialAccount, PasswordResetToken, Role, AuthProvider
├── dto/             # Request/response records, @ValidPassword, ApiErrorResponse
├── exception/       # Domain exceptions & GlobalExceptionHandler
├── kafka/           # UserEventProducer, UserKafkaConsumer, kafka/event/*
├── repository/      # Spring Data JPA repositories
├── security/        # JwtTokenService, JwtAuthenticationFilter, UserPrincipal, social/*
└── service/         # AuthService, UserProfileService, SocialAccountService, PasswordResetService
```

### Database Tables

JPA/Hibernate manages the following tables in MySQL (`user_management` by default):

- `users`: Core user identity, `password_hash`, profile & address fields, `email_verified`, `enabled`, `failed_login_attempts`, `lock_until`, timestamps.
- `user_roles`: Assigned roles (`ROLE_USER`, `ROLE_ADMIN`).
- `social_accounts`: Linked external identities (`provider`, `provider_user_id` unique pair, `email`, `display_name`, `avatar_url`).
- `password_reset_tokens`: Single-use reset tokens (`token_hash`, `expires_at`, `used_at`).

---

## Prerequisites & Local Setup

1. **Java 21** installed (`java -version`).
2. **MySQL** running on `localhost:3306` (the default JDBC URL includes `createDatabaseIfNotExist=true` to auto-create `user_management`).
3. **Apache Kafka** running on `localhost:9092` (note: `spring.kafka.listener.missing-topics-fatal=false` is enabled so startup does not fail if topics are not yet created).

### Environment Variables

All defaults live in `src/main/resources/application.properties`:

| Variable | Default | Description |
| --- | --- | --- |
| `SERVER_PORT` | `8083` | HTTP server port |
| `DB_URL` | `jdbc:mysql://localhost:3306/user_management?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | MySQL JDBC URL |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | `rootpassword` | MySQL password |
| `JPA_DDL_AUTO` | `update` | Hibernate DDL strategy |
| `SESSION_TIMEOUT` | `30m` | HTTP session timeout |
| `MAX_FAILED_LOGIN_ATTEMPTS` | `5` | Failed login attempts before temporary lock |
| `LOCK_DURATION_MINUTES` | `15` | Account lock duration in minutes |
| `JWT_SECRET` | `scaler-ecomm-super-secret-jwt-key-2026` | HMAC-SHA256 signing secret (override in production) |
| `JWT_EXPIRATION_SECONDS` | `1800` | JWT access token TTL in seconds |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | `30` | Password reset link validity in minutes |
| `PASSWORD_RESET_BASE_URL` | `http://localhost:3000/reset-password` | Base URL used when generating reset links |
| `OAUTH2_REDIRECT_URI` | *(empty)* | Optional frontend redirect URI for browser OAuth2 login |
| `GOOGLE_CLIENT_ID` | *(empty)* | Optional Google client ID for `aud` claim verification |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka bootstrap servers |
| `KAFKA_CONSUMER_GROUP_ID` | `user-management-group` | Kafka consumer group ID |
| `TOPIC_USER_EVENTS` | `user.events` | Outbound user events topic |
| `TOPIC_USER_VERIFICATION_REQUESTED` | `order.user.verification.requested` | Inbound order verification request topic |
| `TOPIC_ORDER_STATUS_UPDATED` | `order.status.updated` | Inbound order status update topic |

### Build & Run

```bash
# Compile the application
./gradlew compileJava

# Run the service (port 8083 by default)
./gradlew bootRun
```

---

## Kafka Event Contracts

### Outbound: `user.events` (`UserEvent`)

Published on registration, password reset request, and user verification responses:

```json
{
  "eventId": "uuid",
  "eventType": "USER_REGISTERED | PASSWORD_RESET_REQUESTED | USER_VERIFIED | USER_SUSPENDED | USER_NOT_FOUND",
  "userId": "uuid",
  "email": "alice@example.com",
  "fullName": "Alice Smith",
  "verified": true,
  "active": true,
  "reason": "User registered",
  "resetLink": "http://localhost:3000/reset-password?token=...",
  "expiresInMinutes": 30,
  "occurredAt": "2026-12-03T09:30:00Z"
}
```
*(Null fields such as `resetLink` and `expiresInMinutes` on non-reset events are omitted.)*

### Inbound: `order.user.verification.requested` (`UserVerificationRequestedEvent`)

```json
{
  "eventId": "uuid",
  "orderId": "uuid",
  "orderNumber": "ORD-1001",
  "userId": "uuid",
  "userEmail": "alice@example.com",
  "requestedAt": "2026-12-03T09:30:00Z"
}
```

### Inbound: `order.status.updated` (`OrderStatusUpdatedEvent`)

```json
{
  "eventId": "uuid",
  "orderId": "uuid",
  "orderNumber": "ORD-1001",
  "confirmationNumber": "CONF-1001",
  "userId": "uuid",
  "userEmail": "alice@example.com",
  "previousStatus": "PENDING",
  "currentStatus": "CONFIRMED",
  "paymentStatus": "PAID",
  "trackingNumber": "TRK-123",
  "carrier": "UPS",
  "location": "Hub",
  "description": "Order confirmed",
  "totalAmount": 149.99,
  "currency": "USD",
  "updatedAt": "2026-12-03T09:35:00Z"
}
```

---

## Error Responses

Errors return a consistent JSON structure (`ApiErrorResponse`):

```json
{
  "timestamp": "2026-12-03T09:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/v1/auth/register",
  "fieldErrors": {
    "password": "Password must be 8-100 characters and include uppercase, lowercase, digit, and special character"
  }
}
```

Common status codes: `400 Bad Request`, `401 Unauthorized`, `403 Forbidden`, `404 Not Found`, `409 Conflict` (duplicate email), `423 Locked` (account temporarily locked or disabled).

---

## API Reference (`curl`)

All examples below assume the service is running on `http://localhost:8083`.

### 1. Authentication & Registration

#### 1.1 Register with Email (`POST /api/v1/auth/register`)

Password must be 8–100 characters and include uppercase, lowercase, digit, and a special character. Returns `201 Created` with the user profile, `accessToken`, `tokenType: "Bearer"`, `expiresInSeconds`, the `X-Auth-Token` response header, and a session cookie.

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

Always returns `200 OK` without leaking whether the email exists. For active accounts, generates a single-use token and publishes a `PASSWORD_RESET_REQUESTED` event to `user.events`.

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

All `/api/v1/users/**` endpoints require authentication via `Authorization: Bearer <access-token>` (copy `accessToken` from `/register`, `/login`, or `/social`, or pass `-b cookies.txt` instead). If `X-User-Email` is provided, it must match the authenticated user's email.

#### 3.1 View User Details (`GET /api/v1/users/me`)

```bash
curl -i http://localhost:8083/api/v1/users/me \
  -H "Authorization: Bearer <access-token>"
```

#### 3.2 Partially Update Profile (`PATCH /api/v1/users/me`)

Updates only the fields supplied in the JSON payload.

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

`firstName` and `lastName` are required; omitted optional fields are cleared.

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
