# LibraryHub 📚

A microservices-based library management system built with Spring Boot 4, developed as a final project for a Java Backend course. LibraryHub manages a book catalog, user accounts, and borrowing operations across two independently deployable services.

## Overview

- **Book Management** — catalog, categories, ISBN uniqueness, copy tracking
- **User Management** — registration, JWT authentication, profile management
- **Borrowing System** — borrow/return flow with overdue tracking
- **Event-driven communication** — RabbitMQ links the two services asynchronously
- **Caching** — Redis-backed response caching in `book-service`

## 🏗️ Architecture

LibraryHub is **two fully independent Spring Boot / Gradle projects** — not a multi-module build. Each has its own `build.gradle`, `gradlew`, and Postgres database (Database-per-Service pattern). They never call each other directly over REST; all cross-service communication goes through RabbitMQ.

```
libraryHub/
├── user-service/     — registration, login (JWT), profile, borrow history
├── book-service/     — book catalog, categories, borrowing, Redis cache
└── docker-compose.yml
```

| Service | Port | Database |
|---|---|---|
| user-service | 8081 | `users_db` (Postgres, port 5432) |
| book-service | 8082 | `books_db` (Postgres, port 5433) |
| RabbitMQ | 5672 (AMQP) / 15672 (management UI) | — |
| Redis | 6379 | JWT revocation in both services and book caching |

Both services use the servlet context path `/api` — every endpoint below is prefixed with it.

### Inter-service communication (RabbitMQ)

`book-service` is the producer, `user-service` is the consumer, on a shared topic exchange `library.events`:

| Routing key | Published by | Consumed by | Purpose |
|---|---|---|---|
| `borrow.created` | book-service | user-service | New borrow → written to `borrow_history` |
| `borrow.returned` | book-service | user-service | Return → `borrow_history` status updated |

## 🛠️ Technology Stack

- **Spring Boot 4.1.3**, **Java 25**, **Gradle 9.5.1** (Groovy DSL)
- **PostgreSQL** + **Spring Data JPA** + **Liquibase** (versioned migrations, one DB per service)
- **Spring Security** + **JWT** (JJWT 0.12.x, HMAC, shared signing secret across both services)
- **RabbitMQ** (Spring AMQP) for async events
- **Redis** — JWT revocation in both services and response caching in `book-service`
- **Spring AOP** — method-level service-layer logging
- **MapStruct** — entity/DTO mapping
- **Lombok**
- **Spock 2.5 (Groovy 5)** — unit tests, built-in mocking, no Spring context
- **Docker / Docker Compose**

## 🚀 Getting Started

Run these commands from the repository root with Docker Desktop or Docker Engine and the Compose plugin. Use a trusted local machine. The applications obtain their credentials through Spring Cloud Vault.

### Start Vault first

Vault 2.2.2 runs as a single Raft node. Both services require an unsealed Vault. The default Compose group runs the databases, broker and Redis. Start Vault explicitly before launching the Java processes.

```bash
docker compose up -d vault
docker compose exec vault vault status
```

Open [Vault UI](http://127.0.0.1:8200/ui/). The host port is restricted to loopback. API TLS is disabled for trusted local development only. Other containers on the Compose network can reach the API at http://vault:8200.

On a fresh volume, expect Initialized=false and Sealed=true. Docker reports unhealthy until Vault is unsealed because the check measures readiness. For local learning, initialize once in the UI with three key shares and a threshold of two. Save all shares separately and protect the initial root token in secure storage outside this repository. Never share credentials in chat or screenshots. Losing the required shares can permanently lock you out.

After initialization or a restart, run the following command twice, entering a different share at each hidden prompt.

```bash
docker compose exec vault vault operator unseal
docker compose exec vault vault status
```

Verify Initialized=true and Sealed=false. Use `docker compose stop vault` to stop it. The vault-raft named volume persists across container replacement. Do not delete volumes with `down -v`. Single-node storage provides no redundancy.

### One-time setup for a fresh installation

Use the Vault UI to enable KV v2 at `secret/`. Create the following entries as strings.

| Relative path | Keys |
|---|---|
| libraryhub/local/user-service | spring.datasource.username, spring.datasource.password, spring.rabbitmq.username, spring.rabbitmq.password |
| libraryhub/local/book-service | Same four keys with independent credentials |
| libraryhub/local/shared | jwt.secret |

Use libraryhub_user and libraryhub_book respectively as the database and RabbitMQ usernames. Use distinct randomly generated passwords. Generate a fresh shared HMAC key with `openssl rand -hex 64`. Replacing that key invalidates old JWTs after restart.

Enable AppRole at approle/. Create one ACL policy per service named libraryhub-user-service or libraryhub-book-service. Grant only read on the matching secret/data/libraryhub/local/<service> path and secret/data/libraryhub/local/shared. Attach the corresponding policy to each role. For this development setup, token TTL is 30 minutes, maximum token TTL is four hours and SecretID TTL is seven days. Issue replacement SecretIDs before expiry, update the relevant run configurations and restart. Keep root tokens and unseal keys out of application settings.

On first initialization of empty PostgreSQL volumes supply distinct USERS_DB_ADMIN_PASSWORD and BOOKS_DB_ADMIN_PASSWORD through your private shell environment. The postgres image ignores these settings on already initialized volumes. Use interactive psql `\password postgres` to rotate an existing administrator password separately.

After starting the databases and broker, provision matching accounts. For each fresh database, connect with `docker compose exec postgres-users psql -U postgres -d users_db` or the equivalent postgres-books and books_db. For the user database, run the following in psql. Substitute libraryhub_book in the book database.

```sql
CREATE ROLE libraryhub_user LOGIN;
\password libraryhub_user
GRANT USAGE, CREATE ON SCHEMA public TO libraryhub_user;
```

Enter the corresponding Vault database password at the prompt. For migrated databases, ensure the service role owns the existing application and Liquibase tables. Each role manages its own schema for Liquibase.

In RabbitMQ Management create the two users with the matching Vault broker passwords and no admin tags. For vhost / set configure, write and read permissions to the matching expression.

- User service — `^(library\.events|user\.borrow\.queue(\.dl[qx])?)$`
- Book service — `^library\.events$`

These accounts persist in the database and RabbitMQ named volumes. Updating KV alone does not update account passwords. Coordinate credential rotation and restart the affected service.


### Hybrid development (default)

Install JDK 25. In IntelliJ, select it as both the project SDK and the Gradle JVM for each service. The services have separate Gradle builds. Set USER_SERVICE_ROLE_ID and USER_SERVICE_SECRET_ID only on UserServiceApplication. Set BOOK_SERVICE_ROLE_ID and BOOK_SERVICE_SECRET_ID only on BookServiceApplication. Keep IntelliJ run configurations private. For bootRun, export the same pair in the corresponding shell.

```bash
docker compose up -d --wait
```

This starts two PostgreSQL instances, RabbitMQ and Redis. Run UserServiceApplication and BookServiceApplication in IntelliJ, or run these commands in separate terminals.

```bash
(cd user-service && ./gradlew bootRun)
(cd book-service && ./gradlew bootRun)
```

Spring defaults to the local profile, which uses localhost and the published ports above.

### Full Docker environment

Stop any locally running Java services first to free ports 8081 and 8082. Supply all four AppRole environment variables to Compose from a private shell. IntelliJ run variables do not propagate to Compose. Docker administrators can inspect container environment variables. Use this method only for local development. Avoid printing expanded Compose configuration.

```bash
docker compose --profile apps up -d --build
docker compose --profile apps logs -f user-service book-service
```

The Compose apps profile adds the two Java containers. Each selects Spring's docker profile, which uses Compose service names and internal ports. Both modes share the same database volumes. Shared settings are in application.yaml and connection details are in application-local.yaml and application-docker.yaml.

After startup, open [User API](http://localhost:8081/api/swagger-ui/index.html) and [Book API](http://localhost:8082/api/swagger-ui/index.html). To switch back to IntelliJ, run `docker compose --profile apps stop user-service book-service`. To stop all services while preserving named volumes, run `docker compose --profile apps down`.

### Optional centralized logging

Run `./infrastructure/observability/prepare.sh` once, then `docker compose --profile observability up -d`. The services keep logging locally when this profile is off. See the [logging guide](infrastructure/observability/README.md) for TLS, Kibana login, Vault options, retention and how to stop just the logging stack.

## 📚 API Reference


All endpoints are prefixed with `/api`. Authenticated endpoints require:
```
Authorization: Bearer <jwt_token>
```

### user-service — `http://localhost:8081/api`

**Authentication**
| Method | Path | Description |
|---|---|---|
| POST | `/auth/register` | Register a new user |
| POST | `/auth/login` | Public login, returns a one-hour JWT |
| POST | `/auth/logout` | Bearer JWT required. Revokes only this token. Returns 204. |

In Swagger, authorize with a fresh login token, call logout and clear the saved authorization. Postman clears the collection token on 204. Log in again after expiry or when upgrading from tokens without a `jti`. There is no refresh endpoint.

**Users**
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/users/me` | JWT | Current user's profile |
| PUT | `/users/me` | JWT | Update profile (fullName, email) |
| GET | `/users/me/borrows` | JWT | Current user's borrow history |
| GET | `/users/{id}` | ADMIN | Any user's profile |
| GET | `/users` | ADMIN | List all active users (paginated) |
| DELETE | `/users/{id}` | ADMIN | Deactivate a user |

### book-service — `http://localhost:8082/api`

**Categories**
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/categories` | Public | List all categories |
| GET | `/categories/{id}` | Public | Get category by id |
| POST | `/categories` | ADMIN | Create category |
| PUT | `/categories/{id}` | ADMIN | Update category |
| DELETE | `/categories/{id}` | ADMIN | Delete category |

**Books**
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/books` | Public | List books (paginated, sortable) |
| GET | `/books/{id}` | Public | Book details (cached) |
| GET | `/books/search?keyword=` | Public | Search by title/author |
| GET | `/books/category/{categoryId}` | Public | Books in a category |
| POST | `/books` | ADMIN | Create book |
| PUT | `/books/{id}` | ADMIN | Update book |
| DELETE | `/books/{id}` | ADMIN | Soft-delete (deactivate) book |

**Borrows**
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/borrows` | JWT | Borrow a book |
| POST | `/borrows/{id}/return` | JWT | Return a borrowed book |
| GET | `/borrows/my` | JWT | Current user's borrows (all statuses) |
| GET | `/borrows/overdue` | ADMIN | All overdue borrows |
| GET | `/borrows/{id}` | ADMIN | Borrow details by id |

### Example: login then borrow a book

```bash
curl -X POST http://localhost:8081/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"johndoe","password":"Secret123!"}'

# copy accessToken from the response, then:

curl -X POST http://localhost:8082/api/borrows \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"bookId": 1}'
```

## 🧪 Testing

Run each build from the repository root. Both services include correlation tests. Book-service also tests catalog, loan and scheduler behavior.

```bash
(cd user-service && ./gradlew clean test bootJar)
(cd book-service && ./gradlew clean test bootJar)
```

Test reports are written to `build/reports/tests/test/index.html` inside each service's directory.

## ⏰ Scheduled Jobs

| Service | Schedule | Job |
|---|---|---|
| book-service | Daily at 00:00 | Mark overdue borrows (`due_date` passed, still `BORROWED`) |
| user-service | Mondays at 09:00 | Log users with no login in 90+ days |

## 🗄️ Database Migrations

Liquibase runs automatically on startup for both services. Migration files live under:
```
{service}/src/main/resources/db/changelog/
```
Each change is a versioned, individually-numbered `.sql` file, grouped by release folder (`v1.0/`, `v1.1/`, …) and wired together in `db.changelog-master.yaml`.

## 🔐 Security Notes

- Passwords are hashed with BCrypt.
- JWTs are signed with HMAC using a secret shared by both services (required so `book-service` can verify tokens issued by `user-service`).
- Both services check `auth:revoked:{jti}` in the same Redis database until JWT expiry. Deactivation updates PostgreSQL and writes `denylist:user:{id}` directly for one token lifetime. User Service also checks the account in PostgreSQL. RabbitMQ handles borrowing events only.
- Revocation reads fail open on Redis errors. A signed, unexpired logged-out token can work again during an outage, and Book Service can accept deactivated accounts. Lost Redis data has the same risk until expiry. Writes that fail return 503. Retry logout or deactivation when Redis recovers. PostgreSQL and Redis writes are not atomic.
- When resetting the local users database, account IDs may be reused. Rotate the shared JWT secret in Vault and restart both services to invalidate outstanding tokens. Old user denylist keys expire within one hour under the new configuration.

## 📁 Project Structure

```
libraryHub/
├── user-service/
│   ├── src/main/java/az/libraryhub/user/
│   │   ├── controller/ service/ repository/ entity/
│   │   ├── model/{request,response,enums}/
│   │   ├── mapper/ security/ exception/ aop/ scheduler/ messaging/ config/
│   │   └── UserServiceApplication.java
│   ├── src/main/resources/{application.yaml, db/changelog/}
│   ├── src/test/groovy/...
│   ├── build.gradle
│   └── Dockerfile
├── book-service/
│   └── (same layout, package az.libraryhub.book)
└── docker-compose.yml
```