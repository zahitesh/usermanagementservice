# User Management Service (`usermanagementservice`)

A Spring Boot microservice for user registration (email and social profiles), stateless HMAC-SHA256 JWT and HTTP session authentication, temporary brute-force account lockout, profile & address management, single-use link-based password reset, and asynchronous Kafka integration for cross-service user verification.

Built with **Java 21**, **Spring Boot 4.2.0**, **Spring Security**, **Spring Data JPA**, **MySQL 8.4**, and **Spring Kafka**.

---

## Table of Contents

- [Features](#features)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Database Schema](#database-schema)
- [Configuration & Environment Variables](#configuration--environment-variables)
- [Security & Authentication](#security--authentication)
- [Running Locally](#running-locally)
- [API Endpoints Summary](#api-endpoints-summary)
- [cURL Examples](#curl-examples)
  - [Public Auth & Registration Endpoints](#public-auth--registration-endpoints)
  - [Public Password Reset Endpoints](#public-password-reset-endpoints)
  - [Authenticated Profile & Social Endpoints](#authenticated-profile--social-endpoints)
- [Kafka Event Contracts](#kafka-event-contracts)
- [Error Response Format](#error-response-format)

---

## Features

- **Email & Social Registration**:
  - Email/password signup (`POST /api/v1/auth/register`) with `BCrypt` hashing, email normalization, duplicate detection (`409 Conflict`), and `@ValidPassword` complexity checks (8–100 chars with uppercase, lowercase, digit, and special character).
  - Social login/registration (`POST /api/v1/auth/social`) for `GOOGLE`, `GITHUB`, and `FACEBOOK` plus optional browser-based OAuth2/OIDC (`/oauth2/authorization/{provider}`), automatically linking social accounts by email.
- **Dual JWT + Session Lifecycle**:
  - Credential login (`POST /api/v1/auth/login`) tracks failed attempts and enforces temporary account lockout (`423 Locked` after 5 failed attempts for 15 minutes by default).
  - Issues signed HMAC-SHA256 JWTs (`accessToken` in JSON body and `X-Auth-Token` response header) and establishes an HTTP session (`JSESSIONID`).
  - `POST /api/v1/auth/logout` clears the Spring Security context and invalidates the HTTP session.
- **Profile & Linked Account Management**:
  - Authenticated `/api/v1/users/me/**` endpoints to inspect (`GET`), partially update (`PATCH`), or fully replace (`PUT`) profile & shipping address details, update or initialize local passwords, and list or unlink social accounts.
  - Validates optional `X-User-Email` header against the authenticated principal (`403 Forbidden` on mismatch).
- **Single-Use Password Reset Flow**:
  - Generates cryptographically random, expiring tokens stored as SHA-256 hashes in `password_reset_tokens`, invalidating prior active tokens and publishing `PASSWORD_RESET_REQUESTED` events with the reset URL and TTL to Kafka.
  - Exposes token validation (`GET /api/v1/auth/password-reset/validate`) and confirmation (`POST /api/v1/auth/password-reset/confirm`), clearing any login lockout upon reset.
- **Kafka Event Integration**:
  - **Producer (`user.events`)**: Emits `USER_REGISTERED`, `PASSWORD_RESET_REQUESTED`, `USER_VERIFIED`, `USER_SUSPENDED`, and `USER_NOT_FOUND`.
  - **Consumers**: Listens on `order.user.verification.requested` to confirm account existence/status and on `order.status.updated` to log order milestones.

---

## Tech Stack

| Component | Technology |
|---|---|
| Language & Runtime | Java 21 |
| Framework | Spring Boot 4.2.0 (`spring-boot-starter-webmvc`, `security`, `oauth2-client`, `data-jpa`, `kafka`, `validation`) |
| Primary Database | MySQL (`user_management` schema via `com.mysql:mysql-connector-j`) |
| Messaging | Apache Kafka (`user.events`, `order.user.verification.requested`, `order.status.updated`) |
| Security & Hashing | Spring Security, BCrypt, HMAC-SHA256 JWT (`JwtTokenService`), SHA-256 reset tokens |
| Build Tool | Gradle (Wrapper included: `./gradlew`) |
| Utilities | Lombok |

---

## Project Structure

```text
usermanagementservice/
├── build.gradle
├── settings.gradle
├── gradlew
└── src/main/
    ├── java/com/hitesh/usermanagementservice/
    │   ├── UsermanagementserviceApplication.java
    │   ├── config/
    │   │   ├── AppProperties.java
    │   │   └── SecurityConfig.java
    │   ├── controller/
    │   │   ├── AuthController.java
    │   │   └── UserProfileController.java
    │   ├── domain/
    │   │   ├── AuthProvider.java
    │   │   ├── PasswordResetToken.java
    │   │   ├── Role.java
    │   │   ├── SocialAccount.java
    │   │   └── User.java
    │   ├── dto/
    │   │   ├── ApiErrorResponse.java
    │   │   ├── ChangePasswordRequest.java
    │   │   ├── LoginRequest.java
    │   │   ├── MessageResponse.java
    │   │   ├── PasswordResetConfirmRequest.java
    │   │   ├── PasswordResetRequest.java
    │   │   ├── PasswordResetTokenStatusResponse.java
    │   │   ├── RegisterRequest.java
    │   │   ├── SocialAccountResponse.java
    │   │   ├── SocialLoginRequest.java
    │   │   ├── UpdateProfileRequest.java
    │   │   ├── UserProfileResponse.java
    │   │   └── ValidPassword.java
    │   ├── exception/
    │   │   ├── AccountLockedException.java
    │   │   ├── ApiException.java
    │   │   ├── BadRequestException.java
    │   │   ├── EmailAlreadyExistsException.java
    │   │   ├── GlobalExceptionHandler.java
    │   │   ├── InvalidCredentialsException.java
    │   │   ├── InvalidTokenException.java
    │   │   ├── ResourceNotFoundException.java
    │   │   └── SocialAuthenticationException.java
    │   ├── kafka/
    │   │   ├── UserEventProducer.java
    │   │   ├── UserKafkaConsumer.java
    │   │   └── event/
    │   │       ├── OrderStatusUpdatedEvent.java
    │   │       ├── UserEvent.java
    │   │       └── UserVerificationRequestedEvent.java
    │   ├── repository/
    │   │   ├── PasswordResetTokenRepository.java
    │   │   ├── SocialAccountRepository.java
    │   │   └── UserRepository.java
    │   ├── security/
    │   │   ├── CustomUserDetailsService.java
    │   │   ├── JwtAuthenticationFilter.java
    │   │   ├── JwtTokenService.java
    │   │   ├── RestAccessDeniedHandler.java
    │   │   ├── RestAuthenticationEntryPoint.java
    │   │   ├── TokenHashUtils.java
    │   │   ├── UserPrincipal.java
    │   │   └── social/
    │   │       ├── CustomOAuth2UserService.java
    │   │       ├── CustomOidcUserService.java
    │   │       ├── DefaultSocialTokenVerifier.java
    │   │       ├── OAuth2AuthenticationFailureHandler.java
    │   │       ├── OAuth2AuthenticationSuccessHandler.java
    │   │       ├── SocialTokenVerifier.java
    │   │       ├── SocialUserInfo.java
    │   │       └── SocialUserInfoExtractor.java
    │   └── service/
    │       ├── AuthService.java
    │       ├── PasswordResetService.java
    │       ├── SocialAccountService.java
    │       ├── UserLookup.java
    │       └── UserProfileService.java
    └── resources/
        └── application.properties
```

---

## Database Schema

Hibernate (`spring.jpa.hibernate.ddl-auto=update`) manages the `user_management` MySQL schema:

| Table | Purpose | Key Relationships / Columns |
|---|---|---|
| `users` | Core user identity & address profile | `id` (UUID PK), `email` (UQ), `password_hash`, `first_name`, `last_name`, `email_verified`, `enabled`, `failed_login_attempts`, `lock_until` |
| `user_roles` | Assigned Spring Security roles | `user_id` (FK -> `users.id`), `role` (`ROLE_USER`, `ROLE_ADMIN`) |
| `social_accounts` | Linked OAuth/social provider accounts | `id` (PK), `user_id` (FK -> `users.id`), (`provider`, `provider_user_id` UQ), `email`, `display_name`, `avatar_url` |
| `password_reset_tokens` | Single-use hashed password reset tokens | `id` (PK), `user_id` (FK -> `users.id`), `token_hash` (SHA-256), `expires_at`, `used_at` |

---

## Configuration & Environment Variables

All runtime settings live in `src/main/resources/application.properties` and can be overridden with environment variables:

| Environment Variable | Property | Default | Description |
|---|---|---|---|
| `SERVER_PORT` | `server.port` | `8083` | HTTP port exposed by the service |
| `DB_URL` | `spring.datasource.url` | `jdbc:mysql://localhost:3306/user_management?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | MySQL JDBC connection URL |
| `DB_USERNAME` | `spring.datasource.username` | `root` | Database username |
| `DB_PASSWORD` | `spring.datasource.password` | `rootpassword` | Database password |
| `JPA_DDL_AUTO` | `spring.jpa.hibernate.ddl-auto` | `update` | Hibernate DDL strategy |
| `SESSION_TIMEOUT` | `server.servlet.session.timeout` | `30m` | HTTP session timeout |
| `MAX_FAILED_LOGIN_ATTEMPTS` | `app.security.max-failed-login-attempts` | `5` | Failed login attempts before temporary lockout |
| `LOCK_DURATION_MINUTES` | `app.security.lock-duration-minutes` | `15` | Account lock duration in minutes |
| `JWT_SECRET` | `app.security.jwt-secret` | `scaler-ecomm-super-secret-jwt-key-2026` | HMAC-SHA256 signing secret for Bearer JWTs |
| `JWT_EXPIRATION_SECONDS` | `app.security.jwt-expiration-seconds` | `1800` | JWT access token TTL in seconds |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | `app.password-reset.token-expiration-minutes` | `30` | Password reset token validity in minutes |
| `PASSWORD_RESET_BASE_URL` | `app.password-reset.base-url` | `http://localhost:3000/reset-password` | Base URL embedded in reset links |
| `OAUTH2_REDIRECT_URI` | `app.oauth2.authorized-redirect-uri` | *(empty)* | Optional frontend redirect URI for browser OAuth2 login |
| `GOOGLE_CLIENT_ID` | `app.oauth2.google-client-id` | *(empty)* | Optional Google client ID for `aud` claim verification |
| `KAFKA_BOOTSTRAP_SERVERS` | `spring.kafka.bootstrap-servers` | `localhost:9092` | Kafka broker address(es) |
| `KAFKA_CONSUMER_GROUP_ID` | `spring.kafka.consumer.group-id` | `user-management-group` | Kafka consumer group ID |
| `TOPIC_USER_EVENTS` | `app.kafka.topics.user-events` | `user.events` | Outbound user lifecycle & verification topic |
| `TOPIC_USER_VERIFICATION_REQUESTED` | `app.kafka.topics.user-verification-requested` | `order.user.verification.requested` | Inbound verification request topic |
| `TOPIC_ORDER_STATUS_UPDATED` | `app.kafka.topics.order-status-updated` | `order.status.updated` | Inbound order status update topic |

---

## Security & Authentication

`SecurityConfig` + `JwtAuthenticationFilter` govern endpoint access:

- **Public Access (no auth required)**:
  - `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/social`, `POST /api/v1/auth/logout`
  - `POST /api/v1/auth/password-reset/request`, `GET /api/v1/auth/password-reset/validate`, `POST /api/v1/auth/password-reset/confirm`
  - `/oauth2/**`, `/login/oauth2/**`, `/error`
- **Protected Access** (`/api/v1/users/**` and any other route):
  - Provide a valid **HMAC-SHA256 JWT**:
    ```text
    Authorization: Bearer <accessToken>
    ```
  - **OR** the HTTP session cookie (`JSESSIONID`) issued during `/register`, `/login`, or `/social`.
  - Optional `X-User-Email` header validation rejects mismatched emails with `403 Forbidden`.

---

## Running Locally

### Prerequisites

- **Java 21**
- **MySQL 8.x** running on `localhost:3306` (`user_management` is created automatically if missing)
- **Apache Kafka** running on `localhost:9092` (`missing-topics-fatal=false` prevents startup failure if topics do not yet exist)

### Start MySQL (Example via Docker)

```bash
docker run -d --name usermanagement-mysql \
  -e MYSQL_ROOT_PASSWORD=rootpassword \
  -e MYSQL_DATABASE=user_management \
  -p 3306:3306 \
  mysql:8.4
```

### Build & Run the Service

```bash
# Build executable JAR
./gradlew clean bootJar

# Run on default port 8083
./gradlew bootRun
```

Or run with custom environment variables:

```bash
SERVER_PORT=8083 \
DB_URL="jdbc:mysql://localhost:3306/user_management?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC" \
DB_USERNAME=root \
DB_PASSWORD=rootpassword \
KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
./gradlew bootRun
```

---

## API Endpoints Summary

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Public | Register a new email/password account and issue JWT + session |
| `POST` | `/api/v1/auth/login` | Public | Authenticate credentials and issue JWT + session (lockout on 5 failures) |
| `POST` | `/api/v1/auth/social` | Public | Register/login via `GOOGLE`, `GITHUB`, or `FACEBOOK` provider token |
| `POST` | `/api/v1/auth/logout` | Public | Clear security context and invalidate HTTP session |
| `POST` | `/api/v1/auth/password-reset/request` | Public | Request a single-use password reset token & Kafka event |
| `GET` | `/api/v1/auth/password-reset/validate` | Public | Check whether a password reset token is valid and unexpired |
| `POST` | `/api/v1/auth/password-reset/confirm` | Public | Confirm password reset using token and clear account lock |
| `GET` | `/api/v1/users/me` | Required | Fetch authenticated user's profile and address details |
| `PATCH` | `/api/v1/users/me` | Required | Partially update profile fields supplied in payload |
| `PUT` | `/api/v1/users/me` | Required | Full replace of profile details (`firstName` & `lastName` required) |
| `PUT` | `/api/v1/users/me/password` | Required | Change existing local password or initialize password for social users |
| `GET` | `/api/v1/users/me/social-accounts` | Required | List social providers linked to the authenticated account |
| `DELETE` | `/api/v1/users/me/social-accounts/{provider}` | Required | Unlink a social provider (`GOOGLE`, `GITHUB`, `FACEBOOK`) |

---

## cURL Examples

Set shared variables before running the examples below:

```bash
BASE_URL="http://localhost:8083"
```

### Public Auth & Registration Endpoints

#### 1. Register with Email & Password
Password must be 8–100 characters with uppercase, lowercase, digit, and a special character. Returns `201 Created`, `accessToken`, `X-Auth-Token` header, and session cookie.

```bash
curl -i -c cookies.txt -X POST "${BASE_URL}/api/v1/auth/register" \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "StrongPass1!",
    "firstName": "Alice",
    "lastName": "Smith",
    "phoneNumber": "+1-555-0100"
  }'
```

#### 2. Login with Credentials
```bash
curl -i -c cookies.txt -X POST "${BASE_URL}/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "StrongPass1!"
  }'
```

#### 3. Social Login / Registration
Supported `provider` values: `GOOGLE`, `GITHUB`, `FACEBOOK`.

```bash
curl -i -c cookies.txt -X POST "${BASE_URL}/api/v1/auth/social" \
  -H "Content-Type: application/json" \
  -d '{
    "provider": "GOOGLE",
    "token": "<provider-id-or-access-token>"
  }'
```

#### 4. Logout
```bash
curl -i -b cookies.txt -c cookies.txt -X POST "${BASE_URL}/api/v1/auth/logout"
```

---

### Public Password Reset Endpoints

#### 5. Request Password Reset Link
Always returns `200 OK` without leaking account existence. For active users, creates a hashed single-use token and emits `PASSWORD_RESET_REQUESTED` to `user.events`.

```bash
curl -i -X POST "${BASE_URL}/api/v1/auth/password-reset/request" \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com"
  }'
```

#### 6. Validate Password Reset Token
```bash
curl -i "${BASE_URL}/api/v1/auth/password-reset/validate?token=<reset-token>"
```

#### 7. Confirm Password Reset
```bash
curl -i -X POST "${BASE_URL}/api/v1/auth/password-reset/confirm" \
  -H "Content-Type: application/json" \
  -d '{
    "token": "<reset-token>",
    "newPassword": "NewStrongPass2@"
  }'
```

---

### Authenticated Profile & Social Endpoints

Pass either `Authorization: Bearer ${TOKEN}` (using the `accessToken` from `/register`, `/login`, or `/social`) or `-b cookies.txt`:

```bash
TOKEN="<YOUR_ACCESS_TOKEN>"
```

#### 8. View Authenticated User Profile
```bash
curl -sS "${BASE_URL}/api/v1/users/me" \
  -H "Authorization: Bearer ${TOKEN}"
```

#### 9. Partially Update Profile (`PATCH`)
Updates only fields provided in the request body.

```bash
curl -sS -X PATCH "${BASE_URL}/api/v1/users/me" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "phoneNumber": "+1-555-0199",
    "city": "London",
    "country": "UK"
  }'
```

#### 10. Full Replace Profile (`PUT`)
`firstName` and `lastName` are required; omitted optional fields are cleared.

```bash
curl -sS -X PUT "${BASE_URL}/api/v1/users/me" \
  -H "Authorization: Bearer ${TOKEN}" \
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

#### 11. Change Password
`currentPassword` is required for accounts with an existing local password and optional for social-only accounts setting a local password for the first time.

```bash
curl -sS -X PUT "${BASE_URL}/api/v1/users/me/password" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "currentPassword": "StrongPass1!",
    "newPassword": "NewStrongPass2@"
  }'
```

#### 12. List Linked Social Accounts
```bash
curl -sS "${BASE_URL}/api/v1/users/me/social-accounts" \
  -H "Authorization: Bearer ${TOKEN}"
```

#### 13. Unlink Social Account
```bash
curl -sS -X DELETE "${BASE_URL}/api/v1/users/me/social-accounts/GOOGLE" \
  -H "Authorization: Bearer ${TOKEN}"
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
  "previousStatus": "PENDING_PAYMENT",
  "currentStatus": "CONFIRMED",
  "paymentStatus": "CONFIRMED",
  "trackingNumber": "TRK-123",
  "carrier": "MockExpress Logistics",
  "location": "Hub",
  "description": "Order confirmed",
  "totalAmount": 149.99,
  "currency": "USD",
  "updatedAt": "2026-12-03T09:35:00Z"
}
```

---

## Error Response Format

All validation, lookup, conflict, lockout, and authorization errors return a structured JSON payload (`ApiErrorResponse`):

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

| HTTP Status | Trigger |
|---|---|
| `400 Bad Request` | Bean validation failures (`fieldErrors` populated), invalid password/token syntax, or bad input |
| `401 Unauthorized` | Invalid login credentials (`InvalidCredentialsException`) or missing/expired JWT/session |
| `403 Forbidden` | Authenticated user principal mismatch with `X-User-Email` or unauthorized resource access |
| `404 Not Found` | User account or linked social provider not found |
| `409 Conflict` | Email already registered (`EmailAlreadyExistsException`) |
| `423 Locked` | Account temporarily locked after repeated failed login attempts or disabled (`AccountLockedException`) |
