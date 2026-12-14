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
| Redis | 6379 | — (book-service only) |

Both services use the servlet context path `/api` — every endpoint below is prefixed with it.

### Inter-service communication (RabbitMQ)

`book-service` is the producer, `user-service` is the consumer, on a shared topic exchange `library.events`:

| Routing key | Published by | Consumed by | Purpose |
|---|---|---|---|
| `borrow.created` | book-service | user-service | New borrow → written to `borrow_history` |
| `borrow.returned` | book-service | user-service | Return → `borrow_history` status updated |
| `user.deactivated` | user-service | book-service | Deactivated user's JWT is denylisted in Redis until natural expiry |

## 🛠️ Technology Stack

- **Spring Boot 4.1.3**, **Java 25**, **Gradle 9.5.1** (Groovy DSL)
- **PostgreSQL** + **Spring Data JPA** + **Liquibase** (versioned migrations, one DB per service)
- **Spring Security** + **JWT** (JJWT 0.12.x, HMAC, shared signing secret across both services)
- **RabbitMQ** (Spring AMQP) for async events
- **Redis** — response caching in `book-service` only
- **Spring AOP** — method-level service-layer logging
- **MapStruct** — entity/DTO mapping
- **Lombok**
- **Spock 2.5 (Groovy 5)** — unit tests, built-in mocking, no Spring context
- **Docker / Docker Compose**

## 🚀 Getting Started

Run these commands from the repository root with Docker Desktop or Docker Engine and the Compose plugin. Use the included local credentials only in an isolated development environment.

### Hybrid development (default)

Install JDK 25. In IntelliJ, select it as both the project SDK and the Gradle JVM for each service. The services have separate Gradle builds.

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

Stop any locally running Java services first to free ports 8081 and 8082.

```bash
docker compose --profile apps up -d --build
docker compose --profile apps logs -f user-service book-service
```

The Compose apps profile adds the two Java containers. Each selects Spring's docker profile, which uses Compose service names and internal ports. Both modes share the same database volumes. Shared settings are in application.yaml and connection details are in application-local.yaml and application-docker.yaml.

After startup, open [User API](http://localhost:8081/api/swagger-ui/index.html) and [Book API](http://localhost:8082/api/swagger-ui/index.html). To switch back to IntelliJ, run `docker compose --profile apps stop user-service book-service`. To stop all services while preserving named volumes, run `docker compose --profile apps down`.

## 📚 API Reference

All endpoints are prefixed with `/api`. Authenticated endpoints require:
```
Authorization: Bearer <jwt_token>
```

### user-service — `http://localhost:8081/api`

**Auth (public)**
| Method | Path | Description |
|---|---|---|
| POST | `/auth/register` | Register a new user |
| POST | `/auth/login` | Login, returns JWT |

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

Run each build from the repository root. Only book-service currently contains tests.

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
- `book-service` has no local user store; it trusts the `userId`/`role` claims embedded in a validated JWT. A user deactivated via `DELETE /users/{id}` is denylisted after the RabbitMQ consumer writes the user ID to Redis. This check currently allows access if Redis is unavailable.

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