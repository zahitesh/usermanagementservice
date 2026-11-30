# User Management Service

A Spring Boot microservice providing user registration (email and social profiles), credential login/logout, profile management, and secure link-based password reset.

## Features

- **Registration**: Create accounts via email/password (`BCrypt` hashed) or social providers (`GOOGLE`, `GITHUB`, `FACEBOOK`), with automatic linking when emails match.
- **Login & Lockout Protection**: Credential authentication with failed-attempt tracking and temporary account lockout (`423 Locked`), plus session-based login/logout.
- **Profile Management**: View, partially update (`PATCH`), or replace (`PUT`) profile details, change passwords, and view/unlink linked social accounts using the `X-User-Email` request header.
- **Password Reset**: Generate cryptographically random, single-use, expiring password reset tokens (stored as SHA-256 hashes), validate reset links, and confirm password resets.

## Tech Stack

- Java 21
- Spring Boot 4.2.0 (`spring-boot-starter-webmvc`, `spring-boot-starter-security`, `spring-boot-starter-oauth2-client`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`)
- MySQL (`com.mysql:mysql-connector-j`) for runtime, H2 (`MODE=MySQL`) for tests
- Gradle Wrapper (`9.9.3`)

## Configuration

Default settings are defined in `src/main/resources/application.properties` and can be overridden with environment variables:

| Variable | Default | Description |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/usermanagement?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | MySQL JDBC URL |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | *(empty)* | MySQL password |
| `JPA_DDL_AUTO` | `update` | Hibernate DDL strategy |
| `MAX_FAILED_LOGIN_ATTEMPTS` | `5` | Failed attempts before temporary lock |
| `LOCK_DURATION_MINUTES` | `15` | Account lock duration in minutes |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | `30` | Reset link validity in minutes |
| `PASSWORD_RESET_BASE_URL` | `http://localhost:3000/reset-password` | Base URL used in generated reset links |
| `OAUTH2_REDIRECT_URI` | *(empty)* | Optional frontend redirect URI for browser OAuth2 login |
| `GOOGLE_CLIENT_ID` | *(empty)* | Optional Google client ID for `aud` verification |

## Running & Testing

Run the test suite (uses in-memory H2 in MySQL compatibility mode):

```bash
./gradlew test
```

Start the service against MySQL:

```bash
./gradlew bootRun
```

---

## API Reference (`curl`)

All examples below assume the service is running on `http://localhost:8080`.

### 1. Authentication & Registration

#### 1.1 Register with Email (`POST /api/v1/auth/register`)

Password must be 8–100 characters and include uppercase, lowercase, digit, and special character.

```bash
curl -i -c cookies.txt -X POST http://localhost:8080/api/v1/auth/register \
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
curl -i -c cookies.txt -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "StrongPass1!"
  }'
```

#### 1.3 Register / Login with Social Profile (`POST /api/v1/auth/social`)

Supported `provider` values: `GOOGLE`, `GITHUB`, `FACEBOOK`.

```bash
curl -i -c cookies.txt -X POST http://localhost:8080/api/v1/auth/social \
  -H "Content-Type: application/json" \
  -d '{
    "provider": "GOOGLE",
    "token": "<provider-id-or-access-token>"
  }'
```

#### 1.4 Logout (`POST /api/v1/auth/logout`)

```bash
curl -i -b cookies.txt -c cookies.txt -X POST http://localhost:8080/api/v1/auth/logout
```

---

### 2. Password Reset

#### 2.1 Request Password Reset Link (`POST /api/v1/auth/password-reset/request`)

```bash
curl -i -X POST http://localhost:8080/api/v1/auth/password-reset/request \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com"
  }'
```

#### 2.2 Validate Reset Token (`GET /api/v1/auth/password-reset/validate`)

```bash
curl -i "http://localhost:8080/api/v1/auth/password-reset/validate?token=<reset-token>"
```

#### 2.3 Confirm Password Reset (`POST /api/v1/auth/password-reset/confirm`)

```bash
curl -i -X POST http://localhost:8080/api/v1/auth/password-reset/confirm \
  -H "Content-Type: application/json" \
  -d '{
    "token": "<reset-token>",
    "newPassword": "NewStrongPass2@"
  }'
```

---

### 3. Profile Management (`X-User-Email` Header)

All profile management endpoints identify the user via the `X-User-Email` header.

#### 3.1 View User Details (`GET /api/v1/users/me`)

```bash
curl -i http://localhost:8080/api/v1/users/me \
  -H "X-User-Email: alice@example.com"
```

#### 3.2 Partially Update Profile (`PATCH /api/v1/users/me`)

```bash
curl -i -X PATCH http://localhost:8080/api/v1/users/me \
  -H "X-User-Email: alice@example.com" \
  -H "Content-Type: application/json" \
  -d '{
    "phoneNumber": "+1-555-0199",
    "city": "London",
    "country": "UK"
  }'
```

#### 3.3 Full Replace Profile (`PUT /api/v1/users/me`)

```bash
curl -i -X PUT http://localhost:8080/api/v1/users/me \
  -H "X-User-Email: alice@example.com" \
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
curl -i -X PUT http://localhost:8080/api/v1/users/me/password \
  -H "X-User-Email: alice@example.com" \
  -H "Content-Type: application/json" \
  -d '{
    "currentPassword": "StrongPass1!",
    "newPassword": "NewStrongPass2@"
  }'
```

#### 3.5 List Linked Social Accounts (`GET /api/v1/users/me/social-accounts`)

```bash
curl -i http://localhost:8080/api/v1/users/me/social-accounts \
  -H "X-User-Email: alice@example.com"
```

#### 3.6 Unlink Social Account (`DELETE /api/v1/users/me/social-accounts/{provider}`)

```bash
curl -i -X DELETE http://localhost:8080/api/v1/users/me/social-accounts/GOOGLE \
  -H "X-User-Email: alice@example.com"
```
