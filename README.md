# LibraryHub 📚

A microservices-based library management system built with Spring Boot 3, developed as a final project for a Java Backend course. LibraryHub manages a book catalog, user accounts, and borrowing operations across two independently deployable services.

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

- **Spring Boot 3.5.15**, **Java 21**, **Gradle** (Groovy DSL)
- **PostgreSQL** + **Spring Data JPA** + **Liquibase** (versioned migrations, one DB per service)
- **Spring Security** + **JWT** (JJWT 0.12.x, HS256, shared signing secret across both services)
- **RabbitMQ** (Spring AMQP) for async events
- **Redis** — response caching in `book-service` only
- **Spring AOP** — method-level service-layer logging
- **MapStruct** — entity/DTO mapping
- **Lombok**
- **Spock (Groovy 4.0)** — unit tests, built-in mocking, no Spring context
- **Docker / Docker Compose**

## 🚀 Getting Started

### Prerequisites

- **Java 21**
- **Docker & Docker Compose** (recommended — see below)
- If running services locally without Docker: **PostgreSQL 16**, **RabbitMQ**, **Redis** installed and running

### Option A — Run everything with Docker Compose (recommended)

This is the primary, tested way to run the project. It starts both Postgres instances, RabbitMQ, Redis, and both services, wired together automatically.

```bash
git clone https://github.com/ibrahim-957/libraryHub.git
cd libraryHub
docker-compose up --build
```

Wait for both services to report they've started (Postgres and RabbitMQ health checks gate service startup, so containers come up in the correct order automatically). Once running:

- user-service: `http://localhost:8081/api`
- book-service: `http://localhost:8082/api`

To stop everything:
```bash
docker-compose down
```

To also wipe the database volumes (fresh Liquibase migrations on next start):
```bash
docker-compose down -v
```

### Option B — Run a service locally without Docker

Since `user-service` and `book-service` are independent Gradle projects, each is built and run from **inside its own directory** — there is no root-level build.

```bash
cd user-service
./gradlew bootRun
```
```bash
cd book-service
./gradlew bootRun
```

For local runs you'll need Postgres, RabbitMQ, and (for book-service) Redis reachable at the hosts/ports configured in each service's `src/main/resources/application.yaml` (defaults to `localhost` with the ports in the table above).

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
| GET | `/borrows/my` | JWT | Current user's active borrows |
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

Each service is tested independently (Spock, Groovy):

```bash
cd user-service && ./gradlew test
cd book-service && ./gradlew test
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
- JWTs are signed with HS256 using a secret shared by both services (required so `book-service` can verify tokens issued by `user-service`).
- `book-service` has no local user store; it trusts the `userId`/`role` claims embedded in a validated JWT. A user deactivated via `DELETE /users/{id}` is immediately denylisted for `book-service` requests via a Redis-backed check (JWTs are otherwise stateless and can't be revoked instantly on their own).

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