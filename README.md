# PayLedger

**A bank-style digital wallet and transaction ledger — built to demonstrate production-grade financial transaction processing in Java and Spring Boot.**

---

## Overview

PayLedger is a full-stack application that simulates core banking operations: user registration, wallet management, peer-to-peer fund transfers, double-entry ledger bookkeeping, and audit logging. It is backed by a React frontend that talks to a Spring Boot REST API secured with JWT authentication.

The project demonstrates several engineering challenges specific to financial systems — atomic transaction management, idempotency enforcement to prevent duplicate payments, optimistic locking for concurrent balance updates, and a complete audit trail of all user actions.

---

## Key Features

- **User registration and login** — email/password authentication with BCrypt hashing
- **JWT access + refresh token authentication** — short-lived access tokens (15 min), long-lived refresh tokens (7 days) with rotation and revocation
- **Wallet management** — each user gets one wallet provisioned automatically on registration with ACTIVE status
- **Fund transfers** — transfer by recipient wallet ID or email address
- **Double-entry ledger** — every successful transfer creates two `ledger_entries` rows (DEBIT + CREDIT)
- **Transaction lifecycle** — transactions move through PENDING → SUCCESS / FAILED states; PENDING is written in a separate transaction before business validation
- **Idempotency** — transfers require an `Idempotency-Key` header; duplicate requests with the same key and payload return the original result without reprocessing
- **Optimistic locking** — wallet `version` column prevents concurrent balance corruption
- **Wallet freeze/unfreeze** — admin-controlled; frozen wallets reject all transfers
- **Role-based authorization** — `USER` and `ADMIN` roles enforced via Spring Security
- **Admin panel** — paginated views of all users, all transactions, and audit logs; ability to freeze/activate wallets
- **Audit logging** — registration, login, logout, token rotation, transfers, and wallet status changes are all logged
- **Filterable, paginated transaction history** — filter by status, date range, and keyword search
- **Bean Validation** — all request DTOs validated with Jakarta Validation constraints
- **Global exception handling** — structured `ErrorResponse` with error codes for all known failure scenarios
- **Database migrations** — Flyway manages schema lifecycle with versioned SQL scripts
- **OpenAPI / Swagger UI** — fully documented API with JWT security scheme
- **Docker support** — multi-stage backend Dockerfile; `docker-compose.yml` orchestrates app + PostgreSQL

---

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.3.1 |
| Frontend | React 18, Vite 5, Tailwind CSS 3 |
| Database | PostgreSQL 16 |
| ORM | Spring Data JPA, Hibernate 6 |
| Security | Spring Security 6, JJWT 0.12.6 (HMAC-SHA256) |
| Validation | Jakarta Bean Validation (Hibernate Validator) |
| DB Migrations | Flyway |
| API Docs | SpringDoc OpenAPI 3 (Swagger UI) |
| Build | Maven 3.9 |
| Containerization | Docker, Docker Compose |
| Testing | JUnit 5, Mockito, Testcontainers (PostgreSQL), Spring Security Test |
| Frontend HTTP | Axios (with request/response interceptors) |
| Frontend Forms | React Hook Form, Zod |
| Frontend Routing | React Router v6 |

---

## System Architecture

```mermaid
graph TD
    Browser["React Frontend\n(Vite · port 5173)"]
    Proxy["Vite Dev Proxy\n/api → localhost:8080"]
    Security["Spring Security Filter Chain\nJwtAuthFilter"]
    Auth["AuthController\n/api/auth/**"]
    Wallet["WalletController\n/api/wallet/**"]
    Tx["TransactionController\n/api/transactions/**"]
    Admin["AdminController\n/api/admin/**"]
    AuthSvc["AuthService"]
    WalletSvc["WalletService"]
    TxSvc["TransactionService"]
    LifecycleSvc["TransactionLifecycleService\n(REQUIRES_NEW)"]
    AuditSvc["AuditService"]
    Repos["Repositories\n(Spring Data JPA)"]
    DB["PostgreSQL"]

    Browser --> Proxy --> Security
    Security --> Auth --> AuthSvc
    Security --> Wallet --> WalletSvc
    Security --> Tx --> TxSvc
    Security --> Admin --> TxSvc
    AuthSvc --> AuditSvc
    TxSvc --> LifecycleSvc
    TxSvc --> AuditSvc
    WalletSvc --> AuditSvc
    AuthSvc --> Repos
    WalletSvc --> Repos
    TxSvc --> Repos
    LifecycleSvc --> Repos
    AuditSvc --> Repos
    Repos --> DB
```

---

## Transaction Processing Flow

When a user submits a fund transfer via `POST /api/transactions/transfer`:

1. **Authentication** — `JwtAuthFilter` validates the `Authorization: Bearer <token>` header and sets the security context with the user's ID and role.
2. **Idempotency check** — the `Idempotency-Key` header value is looked up in `idempotency_keys`. If a non-expired, hash-matching key exists, the original result is returned immediately without further processing.
3. **Wallet resolution** — source wallet is loaded by `userId`; destination wallet is loaded by wallet UUID or by email.
4. **Self-transfer check** — if source and destination wallet IDs match, `SelfTransferException` is thrown.
5. **PENDING transaction created** — `TransactionLifecycleService.createPendingTransaction()` runs in `Propagation.REQUIRES_NEW`, committing the PENDING row independently so it is visible even if the outer transaction rolls back.
6. **Business validation** — wallet statuses checked (FROZEN → 403); source balance checked against amount (insufficient → 409).
7. **Balance update** — source wallet debited, destination wallet credited. Both `save()` calls flush the updated `version` column; a concurrent update from another thread causes `ObjectOptimisticLockingFailureException` (HTTP 409).
8. **Ledger entries** — two `LedgerEntry` rows are created: `DEBIT` against the source wallet, `CREDIT` against the destination wallet.
9. **Transaction marked SUCCESS** — the transaction row status is updated within the same outer transaction.
10. **Audit log** — a `WALLET_TRANSFER` audit log is written.
11. **Idempotency key stored** — the key, transaction reference, SHA-256 hash of the request payload, and 24-hour expiry are persisted.
12. **Commit or rollback** — if any step in 6–11 throws, the outer transaction rolls back (balances, ledger entries, and SUCCESS status are all reverted). `markTransactionFailed()` then updates the PENDING row to FAILED in a new independent transaction.

---

## Database Design

Schema is managed by Flyway. Two migration scripts exist:

- `V1__Initial_Schema.sql` — creates all tables, constraints, and indexes
- `V2__Add_Failure_Reason_And_Request_Hash.sql` — adds `failure_reason` to `transactions` and `request_hash` to `idempotency_keys`

```mermaid
erDiagram
    users {
        UUID id PK
        VARCHAR email UK
        VARCHAR password_hash
        VARCHAR role
        TIMESTAMP created_at
    }
    wallets {
        UUID id PK
        UUID user_id FK
        NUMERIC balance
        VARCHAR status
        INTEGER version
        TIMESTAMP created_at
    }
    transactions {
        UUID id PK
        UUID from_wallet_id FK
        UUID to_wallet_id FK
        NUMERIC amount
        VARCHAR status
        VARCHAR failure_reason
        TIMESTAMP created_at
    }
    ledger_entries {
        UUID id PK
        UUID wallet_id FK
        UUID transaction_id FK
        VARCHAR entry_type
        NUMERIC amount
        TIMESTAMP created_at
    }
    idempotency_keys {
        VARCHAR key_value PK
        UUID transaction_id FK
        TIMESTAMP expires_at
        VARCHAR request_hash
    }
    refresh_tokens {
        UUID id PK
        UUID user_id FK
        VARCHAR token_hash UK
        TIMESTAMP expires_at
        BOOLEAN revoked
        TIMESTAMP created_at
    }
    audit_logs {
        UUID id PK
        UUID user_id FK
        VARCHAR action
        TEXT details
        TIMESTAMP created_at
    }

    users ||--|| wallets : "owns"
    users ||--o{ refresh_tokens : "has"
    users ||--o{ audit_logs : "generates"
    wallets ||--o{ transactions : "sends (from_wallet)"
    wallets ||--o{ transactions : "receives (to_wallet)"
    wallets ||--o{ ledger_entries : "has entries"
    transactions ||--o{ ledger_entries : "has entries"
    transactions ||--o| idempotency_keys : "protected by"
```

**Notable schema decisions:**
- `wallets.version` enables optimistic locking via JPA `@Version`
- `wallets.status` is constrained to `('ACTIVE', 'FROZEN')` at the database level
- `transactions.amount` has a `CHECK (amount > 0)` constraint
- `idempotency_keys.key_value` is the primary key — string lookup, no sequence overhead
- Indexed: `transactions(from_wallet_id)`, `transactions(to_wallet_id)`, `ledger_entries(wallet_id)`, `audit_logs(user_id)`

---

## Security

### Authentication Flow

1. Client sends credentials to `POST /api/auth/login`
2. Server verifies password via `BCryptPasswordEncoder`
3. Server returns a signed JWT access token (15 min) and a raw refresh token (7 days)
4. The raw refresh token is SHA-256 hashed and stored in `refresh_tokens`; only the hash lives in the database
5. Subsequent requests carry `Authorization: Bearer <access_token>`
6. `JwtAuthFilter` validates the token signature (HMAC-SHA256), extracts `userId` and `role`, and populates the `SecurityContext`

### Token Rotation

`POST /api/auth/refresh` exchanges a valid refresh token for a new token pair. The old refresh token is marked `revoked = true` immediately; replayed tokens are rejected.

### Authorization

- Public: `/api/auth/register`, `/api/auth/login`, `/api/auth/refresh`, Swagger endpoints
- `ROLE_USER`: wallet, transfer, and transaction history endpoints
- `ROLE_ADMIN`: all `/api/admin/**` endpoints, enforced with `@EnableMethodSecurity` and URL-level rules in `SecurityFilterChain`

### Other

- Sessions are stateless (`SessionCreationPolicy.STATELESS`)
- CSRF disabled (JWT-based API)
- Custom `authenticationEntryPoint` and `accessDeniedHandler` return structured JSON error responses instead of default Spring Security HTML responses

---

## Idempotency

In payment systems, network failures can cause clients to retry requests. Without idempotency, a retry results in a duplicate charge. PayLedger prevents this with a client-supplied `Idempotency-Key` header on every transfer.

**Implementation:**

1. On receipt, the key is looked up in `idempotency_keys`
2. If found and non-expired, the SHA-256 hash of the current request payload (`toWalletId | toEmail | amount`) is compared against the stored `request_hash`
3. **Match** → the original `Transaction` is returned immediately; no business logic runs
4. **Hash mismatch** → `IdempotencyKeyConflictException` (HTTP 409); the key was used for a different request
5. **Expired** → the old key is deleted and the request is processed fresh
6. On success, the new key is stored with a 24-hour expiry

**Example — duplicate request prevention:**

```
# First request
POST /api/transactions/transfer
Idempotency-Key: abc-123
{ "toEmail": "bob@example.com", "amount": 500.00 }
→ 200 OK, transaction created, key stored

# Retry (network timeout)
POST /api/transactions/transfer
Idempotency-Key: abc-123
{ "toEmail": "bob@example.com", "amount": 500.00 }
→ 200 OK, same transaction returned — Bob is NOT charged twice
```

---

## Transaction Consistency

Each transfer operation involves multiple writes: two wallet balance updates, two ledger entries, a transaction status update, an audit log, and an idempotency key. All of these must succeed together or not at all.

**Transaction boundaries:**

- `TransactionService.transfer()` — annotated `@Transactional`; the main business unit of work
- `TransactionLifecycleService.createPendingTransaction()` — `Propagation.REQUIRES_NEW`; commits the PENDING row before the outer transaction begins its work, ensuring a record exists even if the outer transaction rolls back
- `TransactionLifecycleService.markTransactionFailed()` — `Propagation.REQUIRES_NEW`; updates the transaction to FAILED in a new transaction when the outer transaction is rolling back
- `AuditService.logAction()` — `@Transactional`; joins the caller's transaction, so audit logs roll back if the transfer fails

**Concurrency:**

The `Wallet` entity carries a `@Version` field. When two concurrent transfers attempt to update the same wallet, only one succeeds — the other receives `ObjectOptimisticLockingFailureException`, which is caught by `GlobalExceptionHandler` and returned as HTTP 409. The concurrency test (`TransactionConcurrencyTest`) verifies this with 20 concurrent threads: final balances and ledger entry counts are asserted to match exactly the number of successful transactions.

---

## Audit Logging

The following actions are recorded in `audit_logs`:

| Action | Trigger |
|---|---|
| `USER_REGISTRATION` | Successful registration |
| `USER_LOGIN` | Successful login |
| `USER_LOGOUT` | Logout with valid refresh token |
| `TOKEN_REFRESH` | Successful token rotation |
| `WALLET_TRANSFER` | Successful fund transfer |
| `WALLET_STATUS_CHANGE` | Admin updates wallet status |

Each log entry contains the acting user's ID, a fixed action string, a human-readable details field, and a timestamp.

---

## API Documentation

Swagger UI is available when the backend is running:

```
http://localhost:8080/swagger-ui.html
```

The OpenAPI JSON spec is at:

```
http://localhost:8080/v3/api-docs
```

All endpoints require a JWT Bearer token (configurable in the Swagger UI "Authorize" dialog).

---

## API Endpoints

### Authentication

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register a new user; provisions a wallet automatically |
| `POST` | `/api/auth/login` | Public | Authenticate; returns access token + refresh token |
| `POST` | `/api/auth/refresh` | Public | Rotate refresh token; returns new token pair |
| `POST` | `/api/auth/logout` | Public | Revoke refresh token |

### Wallet

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/wallet/me` | User | Retrieve the authenticated user's wallet balance and status |

### Transactions

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/transactions/transfer` | User | Execute a fund transfer (requires `Idempotency-Key` header) |
| `GET` | `/api/transactions` | User | Paginated transaction history; filterable by status, date range, and keyword |

### Admin

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/admin/users` | Admin | Paginated list of all registered users with wallet summary |
| `GET` | `/api/admin/transactions` | Admin | Paginated list of all platform transactions with filters |
| `GET` | `/api/admin/audit-logs` | Admin | Paginated audit logs; filterable by user ID and keyword |
| `PATCH` | `/api/admin/wallets/{walletId}/status` | Admin | Update wallet status (ACTIVE / FROZEN) |

---

## Project Structure

```
PayLedger/
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/payledger/
│   │   │   │   ├── config/          # SecurityConfig, OpenApiConfig
│   │   │   │   ├── controller/      # AuthController, WalletController,
│   │   │   │   │                    # TransactionController, AdminController
│   │   │   │   ├── dto/
│   │   │   │   │   ├── request/     # LoginRequest, RegisterRequest,
│   │   │   │   │   │                # TransferRequest, RefreshRequest,
│   │   │   │   │   │                # WalletStatusRequest
│   │   │   │   │   └── response/    # AuthResponse, WalletResponse,
│   │   │   │   │                    # TransactionResponse, PagedResponse,
│   │   │   │   │                    # UserResponse, AuditLogResponse,
│   │   │   │   │                    # ErrorResponse
│   │   │   │   ├── entity/          # User, Wallet, Transaction, LedgerEntry,
│   │   │   │   │                    # AuditLog, IdempotencyKey, RefreshToken
│   │   │   │   ├── enums/           # Role, WalletStatus, TransactionStatus,
│   │   │   │   │                    # EntryType
│   │   │   │   ├── exception/       # GlobalExceptionHandler + 9 typed exceptions
│   │   │   │   ├── repository/      # Spring Data JPA repositories +
│   │   │   │   │                    # TransactionSpecifications
│   │   │   │   ├── security/        # JwtUtil, JwtAuthFilter,
│   │   │   │   │                    # UserDetailsServiceImpl
│   │   │   │   └── service/         # AuthService, WalletService,
│   │   │   │                        # TransactionService,
│   │   │   │                        # TransactionLifecycleService,
│   │   │   │                        # AuditService
│   │   │   └── resources/
│   │   │       ├── application.properties
│   │   │       └── db/migration/
│   │   │           ├── V1__Initial_Schema.sql
│   │   │           └── V2__Add_Failure_Reason_And_Request_Hash.sql
│   │   └── test/
│   │       └── java/com/payledger/service/
│   │           ├── TransactionServiceTest.java   # Mockito unit tests
│   │           └── TransactionConcurrencyTest.java # Testcontainers integration test
│   ├── Dockerfile
│   ├── pom.xml
│   └── .env.example
├── frontend/
│   ├── src/
│   │   ├── api/         # axiosClient, auth, wallet, transactions, admin
│   │   ├── components/  # Layout, Navbar, ProtectedRoute, FilterBar,
│   │   │                # PaginatedTable, StatusBadge, ErrorAlert,
│   │   │                # LoadingScreen, NotFound
│   │   ├── context/     # AuthContext (token management, silent refresh)
│   │   ├── pages/       # LoginPage, RegisterPage, DashboardPage,
│   │   │                # TransferPage, TransactionHistoryPage
│   │   ├── pages/admin/ # AdminUsersPage, AdminTransactionsPage,
│   │   │                # AdminAuditLogsPage
│   │   └── utils/       # currency.js, dateFormatter.js
│   ├── package.json
│   └── vite.config.js
├── docker-compose.yml
├── .gitignore
└── README.md
```

---

## Configuration

All sensitive values are supplied via environment variables. The backend reads them using Spring's `${VAR:default}` syntax.

Copy `.env.example` to `.env` inside the `backend/` directory and fill in your values:

```env
PAYLEDGER_DB_HOST=localhost
PAYLEDGER_DB_PORT=5432
PAYLEDGER_DB_NAME=payledger
PAYLEDGER_DB_USER=postgres
PAYLEDGER_DB_PASSWORD=<your_postgres_password>
PAYLEDGER_JWT_SECRET=<base64_encoded_256bit_secret>
```

JWT configuration (in `application.properties`):

| Property | Value |
|---|---|
| `payledger.jwt.access-expiration-ms` | `900000` (15 minutes) |
| `payledger.jwt.refresh-expiration-ms` | `604800000` (7 days) |

---

## Running Locally

### Prerequisites

- Java 21
- Maven 3.9+
- Node.js 18+
- PostgreSQL 16 (running locally or via Docker)

### 1. Clone the repository

```bash
git clone <repository-url>
cd PayLedger
```

### 2. Create the database

```sql
CREATE DATABASE payledger;
```

### 3. Configure the backend

```bash
cp backend/.env.example backend/.env
# Edit backend/.env with your database credentials and JWT secret
```

### 4. Start the backend

```bash
cd backend
mvn spring-boot:run
```

Flyway will automatically run all pending migrations on startup. The API will be available at `http://localhost:8080`.

### 5. Start the frontend

```bash
cd frontend
npm install
npm run dev
```

The app will be available at `http://localhost:5173`. Vite proxies all `/api` requests to `localhost:8080`.

---

## Docker

Docker Compose orchestrates two services:

| Service | Image | Port |
|---|---|---|
| `db` | `postgres:16-alpine` | `5432` |
| `app` | Built from `backend/Dockerfile` | `8080` |

The `app` service waits for `db` to pass a `pg_isready` health check before starting.

The backend Dockerfile uses a two-stage build:
- **Stage 1** (`maven:3.9.8-eclipse-temurin-21-alpine`): downloads dependencies offline, then builds the JAR
- **Stage 2** (`eclipse-temurin:21-jre-alpine`): minimal runtime image

```bash
# From the project root
docker-compose up --build
```

The backend will be available at `http://localhost:8080`. Configure environment variables in `backend/.env` before running — the compose file reads them via `env_file`.

---

## Testing

### Unit Tests — `TransactionServiceTest`

Six Mockito-based tests covering the core transfer scenarios:

- Happy path: balances updated, ledger entries created, idempotency key stored
- Insufficient balance: exception thrown, transaction marked FAILED
- Wallet not found: exception thrown before any lifecycle methods run
- Frozen wallet: exception thrown, transaction marked FAILED
- Self-transfer: `SelfTransferException` thrown before PENDING is created
- Duplicate idempotency key with matching hash: original transaction returned, no re-processing
- Duplicate idempotency key with mismatching hash: `IdempotencyKeyConflictException` thrown

### Integration Test — `TransactionConcurrencyTest`

A `@SpringBootTest` test using Testcontainers (PostgreSQL) that spins up a real database and launches 20 concurrent transfer threads against the same sender wallet. Assertions verify:

- Final sender and receiver balances are arithmetically correct for the number of successful transactions
- Ledger entry count equals exactly `2 × successful_transactions`
- Number of idempotency key records matches successful transactions
- Every thread produced exactly one persisted transaction row (SUCCESS or FAILED)

Run all tests from the `backend/` directory:

```bash
mvn test
```

> The concurrency test requires Docker (for Testcontainers) and uses the `test` Spring profile (`src/test/resources/application-test.yml`).

---

## Example User Flow

```
1. POST /api/auth/register       → account created, wallet provisioned (balance: 0.00)
2. POST /api/auth/login          → access token (15 min) + refresh token (7 days) returned
3. GET  /api/wallet/me           → wallet balance and status retrieved
4. POST /api/transactions/transfer
        Idempotency-Key: <uuid>
        { toEmail: "alice@example.com", amount: 250.00 }
                                 → PENDING created → validated → balances updated
                                 → 2 ledger entries written → status → SUCCESS
                                 → audit log created → idempotency key stored
5. GET  /api/transactions        → transaction appears in paginated history
6. POST /api/auth/refresh        → new token pair issued, old refresh token revoked
7. POST /api/auth/logout         → refresh token revoked
```

---

## Error Handling

`GlobalExceptionHandler` (`@ControllerAdvice`) maps all known exceptions to structured JSON responses:

```json
{
  "timestamp": "2026-08-07T10:30:00",
  "status": 409,
  "errorCode": "INSUFFICIENT_BALANCE",
  "message": "Insufficient funds in source wallet"
}
```

| Scenario | HTTP Status | Error Code |
|---|---|---|
| Wallet not found | 404 | `WALLET_NOT_FOUND` |
| Wallet frozen | 403 | `WALLET_FROZEN` |
| Insufficient balance | 409 | `INSUFFICIENT_BALANCE` |
| Self-transfer | 400 | `SELF_TRANSFER_NOT_ALLOWED` |
| Idempotency key conflict | 409 | `IDEMPOTENCY_KEY_CONFLICT` |
| Concurrent wallet modification | 409 | `CONCURRENT_MODIFICATION` |
| Invalid credentials | 401 | `INVALID_CREDENTIALS` |
| Invalid / expired refresh token | 401 | `INVALID_REFRESH_TOKEN` |
| Access denied | 403 | `ACCESS_DENIED` |
| Bean validation failure | 400 | `VALIDATION_FAILED` |
| Unhandled exception | 500 | `INTERNAL_SERVER_ERROR` |

The frontend Axios client handles 401 responses with a silent token refresh and a failed-request queue to avoid concurrent refresh races.

---

## Engineering Highlights

**Separate transaction for lifecycle management** — using `Propagation.REQUIRES_NEW` in `TransactionLifecycleService` ensures a PENDING record always exists before business logic begins, and a FAILED record is always written even when the outer transaction rolls back. This gives a complete audit trail of every transfer attempt.

**Idempotency with content hashing** — rather than trusting the client key alone, the request payload is SHA-256 hashed and stored with the key. A matching key with a mismatching hash is treated as a conflict, not a replay.

**Optimistic locking instead of pessimistic locks** — the `@Version` column on `Wallet` avoids database-level row locks, which would serialize all concurrent transfers and become a bottleneck. Under high concurrency, some transfers fail fast with a 409 rather than waiting.

**Refresh token hashing** — raw refresh tokens are never stored. Only the SHA-256 hash is persisted, so a database leak does not expose valid tokens.

**`JpaSpecificationExecutor` for dynamic filtering** — the transaction history query has four optional filters. Using `Specification` predicates built in Java avoids the nullable parameter type inference issues that arise with native SQL queries in PostgreSQL/Hibernate 6.

**Stateless, layered architecture** — controllers handle HTTP concerns only; services own all business logic and transaction boundaries; repositories are pure data access. No business logic in controllers or entities.

---

## Future Improvements

> The following are **not currently implemented**.

- Redis-based idempotency store with TTL instead of database rows
- Asynchronous audit logging via a message queue (Kafka / RabbitMQ)
- Rate limiting on transfer and authentication endpoints
- Structured logging with correlation IDs (e.g., via MDC + Logback)
- Distributed tracing (OpenTelemetry)
- CI/CD pipeline (GitHub Actions)
- Cloud deployment (AWS / GCP)
- HttpOnly Secure Cookies for refresh tokens instead of localStorage
- Automated end-to-end API tests (Postman / RestAssured)

---

## Author

Built as a portfolio project demonstrating Java backend engineering skills for professional job applications.

> No personal links were found in the repository metadata.
