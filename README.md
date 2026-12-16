# LibraryHub 📚

A microservices-based library management system built with Spring Boot 4, developed as a final project for a Java
Backend course. LibraryHub manages a book catalog, user accounts, and borrowing operations across two independently
deployable services.

## Start here

- **First installation** — [Set up Vault and the service accounts](#start-vault-first).
- **Returning developer** — [Start the local stack](#daily-startup).
- **API
  clients** — [Pagination and errors](#pagination-and-errors) · [Postman collection](LibraryHub.postman_collection.json) · [Smoke test](#smoke-test).
-
**Operations** — [Event delivery and replay](book-service/OUTBOX.md) · [Logging and Kibana](infrastructure/observability/README.md).
- **Contributors** — [Configuration](#configuration) · [Testing](#testing) · [Scheduled jobs](#scheduled-jobs).

## Architecture

LibraryHub has two independent Gradle builds. User Service owns accounts, login, and a local copy of borrowing history.
Book Service owns the catalog, inventory, and authoritative loan records. Each service runs Liquibase against its own
PostgreSQL database.

```mermaid
flowchart LR
    Client --> User[User Service]
    Client --> Book[Book Service]
    Book --> BooksDB[(books_db and outbox)]
    BooksDB --> Publisher[Book Service outbox worker]
    Publisher --> MQ[RabbitMQ]
    MQ --> User
    User --> UsersDB[(users_db and history)]
    User --> Redis
    Book --> Redis
    User --> Vault
    Book --> Vault
```

Book Service verifies the JWT locally. Both services use Redis for revocation checks. Book Service also caches book
details. RabbitMQ carries borrowing events asynchronously, so history can briefly lag behind a successful borrow or
return. For logging, Filebeat forwards structured events to Logstash, which indexes selected fields in Elasticsearch for
Kibana.

| Service      | Port                                | Database                                         |
|--------------|-------------------------------------|--------------------------------------------------|
| user-service | 8081                                | `users_db` (Postgres, port 5432)                 |
| book-service | 8082                                | `books_db` (Postgres, port 5433)                 |
| RabbitMQ     | 5672 (AMQP) / 15672 (management UI) | —                                                |
| Redis        | 6379                                | JWT revocation in both services and book caching |

Both services use the servlet context path `/api` — every endpoint below is prefixed with it.

### Inter-service communication (RabbitMQ)

`book-service` is the producer, `user-service` is the consumer, on a shared topic exchange `library.events`:

| Routing key       | Published by | Consumed by  | Purpose                                  |
|-------------------|--------------|--------------|------------------------------------------|
| `borrow.created`  | book-service | user-service | New borrow → written to `borrow_history` |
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
- **Spock 2.5 (Groovy 5)** — unit tests, Spring context tests, MockMvc API checks and isolated database tests
- **Docker / Docker Compose**

## Getting started

Run these commands from the repository root with Docker Desktop or Docker Engine and the Compose plugin. Use a trusted
local machine. The applications obtain their credentials through Spring Cloud Vault.

### Start Vault first

Vault 2.2.2 runs as a single Raft node. Both services require an unsealed Vault. The default Compose group runs the
databases, broker and Redis. Start Vault explicitly before launching the Java processes.

```bash
docker compose up -d vault
docker compose exec vault vault status
```

A sealed Vault can return exit code 2 for `vault status`. Open [Vault UI](http://127.0.0.1:8200/ui/). The host port is
restricted to loopback. API TLS is disabled for trusted local development only. Other containers on the Compose network
can reach the API at http://vault:8200.

On a fresh volume, expect Initialized=false and Sealed=true. Docker reports unhealthy until Vault is unsealed because
the check measures readiness. For local learning, initialize once in the UI with three key shares and a threshold of
two. Save all shares separately and protect the initial root token in secure storage outside this repository. Never
share credentials in chat or screenshots. Losing the required shares can permanently lock you out.

After initialization or a restart, run the following command twice, entering a different share at each hidden prompt.

```bash
docker compose exec vault vault operator unseal
docker compose exec vault vault status
```

Verify Initialized=true and Sealed=false. Use `docker compose stop vault` to stop it. The vault-raft named volume
persists across container replacement. Do not delete volumes with `down -v`. Single-node storage provides no redundancy.

### One-time setup for a fresh installation

Use the Vault UI to enable KV v2 at `secret/`. Create the following entries as strings.

| Relative path                 | Keys                                                                                                       |
|-------------------------------|------------------------------------------------------------------------------------------------------------|
| libraryhub/local/user-service | spring.datasource.username, spring.datasource.password, spring.rabbitmq.username, spring.rabbitmq.password |
| libraryhub/local/book-service | Same four keys with independent credentials                                                                |
| libraryhub/local/shared       | jwt.secret                                                                                                 |

Use libraryhub_user and libraryhub_book respectively as the database and RabbitMQ usernames. Use distinct randomly
generated passwords. Generate a fresh shared HMAC key with `openssl rand -hex 64`. Replacing that key invalidates old
JWTs after restart.

Enable AppRole at approle/. Create one ACL policy per service named libraryhub-user-service or libraryhub-book-service.
Grant only read on the matching secret/data/libraryhub/local/<service> path and secret/data/libraryhub/local/shared.
Attach the corresponding policy to each role. For this development setup, token TTL is 30 minutes, maximum token TTL is
four hours and SecretID TTL is seven days. Issue replacement SecretIDs before expiry, update the relevant run
configurations and restart. Keep root tokens and unseal keys out of application settings.

On first initialization of empty PostgreSQL volumes supply distinct USERS_DB_ADMIN_PASSWORD and BOOKS_DB_ADMIN_PASSWORD
through your private shell environment. The postgres image ignores these settings on already initialized volumes. Use
interactive psql `\password postgres` to rotate an existing administrator password separately.

Start the dependencies after setting both administrator passwords.

```bash
docker compose up -d --wait postgres-users postgres-books rabbitmq redis
```

Provision matching accounts. For each fresh database, connect with
`docker compose exec postgres-users psql -U postgres -d users_db` or the equivalent postgres-books and books_db. For the
user database, run the following in psql. Substitute libraryhub_book in the book database.

```sql
CREATE ROLE libraryhub_user LOGIN;
\password libraryhub_user
GRANT USAGE, CREATE ON SCHEMA public TO libraryhub_user;
```

Enter the corresponding Vault database password at the prompt. For migrated databases, ensure the service role owns the
existing application and Liquibase tables. Each role manages its own schema for Liquibase.

In [RabbitMQ Management](http://localhost:15672) create the two users with the matching Vault broker passwords and no
admin tags. For vhost / set configure, write and read permissions to the matching expression.

- User service — `^(library\.events|user\.borrow\.queue(\.dl[qx])?)$`
- Book service — `^library\.events$`

These accounts persist in the database and RabbitMQ named volumes. Updating KV alone does not update account passwords.
Coordinate credential rotation and restart the affected service.

## Daily startup

Use this sequence when the accounts and volumes already exist. Start Docker, run `docker compose up -d vault` and check
`docker compose exec vault vault status`. If sealed, unseal the existing Vault with the required shares. Start the
infrastructure and choose one application launch method below.

### Hybrid development (default)

Install JDK 25. In IntelliJ, select it as both the project SDK and the Gradle JVM for each service. The services have
separate Gradle builds. Set USER_SERVICE_ROLE_ID and USER_SERVICE_SECRET_ID only on UserServiceApplication. Set
BOOK_SERVICE_ROLE_ID and BOOK_SERVICE_SECRET_ID only on BookServiceApplication. Keep IntelliJ run configurations
private. For bootRun, export the same pair in the corresponding shell.

```bash
docker compose up -d --wait
```

This starts two PostgreSQL instances, RabbitMQ and Redis. Start User Service first so its history migration and RabbitMQ
queue are ready before Book Service publishes events. Use IntelliJ or separate terminals.

```bash
(cd user-service && ./gradlew bootRun)
(cd book-service && ./gradlew bootRun)
```

Spring defaults to the local profile, which uses localhost and the published ports above.

### Full Docker environment

Stop any locally running Java services first to free ports 8081 and 8082. Supply all four AppRole environment variables
to Compose from a private shell. IntelliJ run variables do not propagate to Compose. Docker administrators can inspect
container environment variables. Use this method only for local development. Avoid printing expanded Compose
configuration.

```bash
docker compose up -d --wait postgres-users postgres-books rabbitmq redis
docker compose --profile apps up -d --build user-service
# Wait for UserServiceApplication to start and the queue to be declared.
docker compose --profile apps up -d --build book-service
docker compose --profile apps logs -f user-service book-service
```

The Compose apps profile adds the two Java containers. Each selects Spring's docker profile, which uses Compose service
names and internal ports. Both modes share the same database volumes. Shared settings are in application.yaml and
connection details are in application-local.yaml and application-docker.yaml.

After startup, open [User API](http://localhost:8081/api/swagger-ui/index.html)
and [Book API](http://localhost:8082/api/swagger-ui/index.html). To switch back to IntelliJ, run
`docker compose --profile apps stop user-service book-service`. To stop the local stack while preserving named volumes,
use `docker compose --profile apps --profile observability stop`. Stop IntelliJ processes separately.

### Optional centralized logging

Local JSON files and console output work without ELK. For a Vault-managed logging setup, run
`./infrastructure/observability/start.sh` after unsealing Vault. See
the [logging guide](infrastructure/observability/README.md) for first-time setup, the local-only alternative, TLS and
the [Kibana dashboard](https://localhost:5601).

## API reference

Both services expose Swagger UI at `/api/swagger-ui/index.html` and the OpenAPI schema at `/api/v3/api-docs`. Prefix
every path below with `/api`. For protected routes send `Authorization: Bearer <accessToken>`. In Swagger's
**Authorize** dialog paste only the token. Each service has its own Swagger session.

### user-service — `http://localhost:8081/api`

**Authentication**

| Method | Path             | Description                                                |
|--------|------------------|------------------------------------------------------------|
| POST   | `/auth/register` | Register a new user                                        |
| POST   | `/auth/login`    | Public login, returns a JWT valid for one hour by default  |
| POST   | `/auth/logout`   | Bearer JWT required. Revokes only this token. Returns 204. |

In Swagger, authorize with a fresh login token, call logout and clear the saved authorization. Postman clears the
collection token on 204. Log in again after expiry or when upgrading from tokens without a `jti`. There is no refresh
endpoint.

**Users**

| Method | Path                | Auth  | Description                       |
|--------|---------------------|-------|-----------------------------------|
| GET    | `/users/me`         | JWT   | Current user's profile            |
| PUT    | `/users/me`         | JWT   | Update profile (fullName, email)  |
| GET    | `/users/me/borrows` | JWT   | Current user's borrow history     |
| GET    | `/users/{id}`       | ADMIN | Any user's profile                |
| GET    | `/users`            | ADMIN | List all active users (paginated) |
| DELETE | `/users/{id}`       | ADMIN | Deactivate a user                 |

### book-service — `http://localhost:8082/api`

**Categories**

| Method | Path               | Auth   | Description         |
|--------|--------------------|--------|---------------------|
| GET    | `/categories`      | Public | List all categories |
| GET    | `/categories/{id}` | Public | Get category by id  |
| POST   | `/categories`      | ADMIN  | Create category     |
| PUT    | `/categories/{id}` | ADMIN  | Update category     |
| DELETE | `/categories/{id}` | ADMIN  | Delete category     |

**Books**

| Method | Path                           | Auth   | Description                      |
|--------|--------------------------------|--------|----------------------------------|
| GET    | `/books`                       | Public | List books (paginated, sortable) |
| GET    | `/books/{id}`                  | Public | Book details (cached)            |
| GET    | `/books/search?keyword=`       | Public | Search by title/author           |
| GET    | `/books/category/{categoryId}` | Public | Books in a category              |
| POST   | `/books`                       | ADMIN  | Create book                      |
| PUT    | `/books/{id}`                  | ADMIN  | Update book                      |
| DELETE | `/books/{id}`                  | ADMIN  | Soft-delete (deactivate) book    |

**Borrows**

| Method | Path                   | Auth  | Description                                                    |
|--------|------------------------|-------|----------------------------------------------------------------|
| POST   | `/borrows`             | JWT   | Borrow a book                                                  |
| POST   | `/borrows/{id}/return` | JWT   | Return a loan by borrowing ID as its owner or an administrator |
| GET    | `/borrows/my`          | JWT   | Current user's borrows (all statuses)                          |
| GET    | `/borrows/overdue`     | ADMIN | All overdue borrows                                            |
| GET    | `/borrows/{id}`        | ADMIN | Borrow details by id                                           |

### Pagination and errors

Paginated endpoints accept optional `page`, `size` and `sort` query parameters. Pages start at 0, default to 10 entries
and have a maximum size of 100. Repeat `sort` for multiple fields. The services append `id ASC` when the sort has no ID
tie-breaker. In Swagger, keep the generated defaults or omit sorting. A literal `sort=string` returns HTTP 400. Replace
the old `sortBy` and `direction` pair with `sort=field,direction`.

```bash
curl -i -H 'X-Correlation-ID: catalog-check-1' \
  'http://localhost:8082/api/books?page=0&size=10&sort=author,asc&sort=title,asc'
```

| Endpoint                                                  | Default sort      | Allowed fields                                                     |
|-----------------------------------------------------------|-------------------|--------------------------------------------------------------------|
| `/books`, `/books/search`, `/books/category/{categoryId}` | `createdAt,desc`  | `id`, `title`, `author`, `publishedYear`, `createdAt`              |
| `/borrows/my`                                             | `borrowedAt,desc` | `id`, `borrowedAt`, `dueDate`, `returnedAt`, `status`              |
| `/borrows/overdue`                                        | `dueDate,asc`     | Same as `/borrows/my`                                              |
| `/users`                                                  | `username,asc`    | `id`, `username`, `fullName`, `createdAt`                          |
| `/users/me/borrows`                                       | `borrowedAt,desc` | `id`, `bookTitle`, `borrowedAt`, `dueDate`, `returnedAt`, `status` |

Read `data.content` for the results and `data.pageNumber`, `data.pageSize`, `data.totalElements`, `data.totalPages` and
`data.last` for navigation. Search requires a nonblank keyword of at most 100 characters. IDs and copy counts must be
positive. A supplied publication year must fall between 1 and the current year. Update requests preserve omitted or null
fields.

A validation failure can include individual field messages. Display `message` to the user and use `errors` when present.
Match `correlationId` to the `X-Correlation-ID` response header and `correlation_id` in Kibana.

```json
{
  "status": 400,
  "message": "Validation failed.",
  "timestamp": "2026-12-16T07:25:19Z",
  "correlationId": "catalog-check-1",
  "errors": [
    {
      "field": "bookId",
      "message": "Book ID must be positive."
    }
  ]
}
```

| HTTP status | What to check                                                              |
|-------------|----------------------------------------------------------------------------|
| 400         | Request body, parameter types, validation or unsupported sort fields       |
| 401         | Missing, expired, invalid or revoked token, or invalid credentials         |
| 403         | Role or account restrictions                                               |
| 404         | Resource ID, availability or loan ownership                                |
| 409         | Duplicate record, inventory conflict, active loan or category still in use |
| 500         | Find the request by correlation ID and check `request.failed`              |
| 503         | A revocation write failed. Restore Redis and retry the operation           |

### Smoke test

Use a test account and a book you can safely borrow. The [Postman collection](LibraryHub.postman_collection.json) covers
all 26 operations. Keep exported tokens and credentials private.

1. Open [User Swagger](http://localhost:8081/api/swagger-ui/index.html). Register once with `username` (3–50
   characters), `email` (up to 100 characters) and `password` (at least 8 characters). Existing accounts can proceed
   directly to login.
2. Call `POST /auth/login`. Copy `data.accessToken` into **Authorize** in both User Swagger
   and [Book Swagger](http://localhost:8082/api/swagger-ui/index.html). Check `GET /users/me` returns 200.
3. Call `GET /books` with the defaults. If the catalog is empty, an administrator must create a category and book before
   continuing. Registration grants the USER role.
4. Call `POST /borrows` with `{"bookId": 1}`, substituting an available book ID. Expect 201. Save the returned `data.id`
   as the loan ID.
5. Verify `GET /borrows/my` and then `GET /users/me/borrows`. If history stays empty, follow
   the [event delivery guide](book-service/OUTBOX.md).
6. Call `POST /borrows/{id}/return` using the loan ID from step 4. Expect 200. Retrying the same return must leave the
   available count unchanged.
7. Call `POST /auth/logout`. Expect 204. With Redis healthy, reusing the same token on `GET /borrows/my` should
   return 401. Clear both Swagger authorizations.

## Configuration

`application.yaml` holds common settings. The `local` and `docker` profiles change network addresses. Both read the same
local Vault paths. Keep the JVM time zone consistent across processes, especially around midnight.

| Setting                                                   | Default                              | Scope                                            |
|-----------------------------------------------------------|--------------------------------------|--------------------------------------------------|
| `jwt.expiration`                                          | `1h`                                 | User Service token lifetime and deactivation TTL |
| `spring.cache.redis.time-to-live`                         | `10m`                                | Book detail cache                                |
| `app.borrowing.duration-days`                             | `14`                                 | New loans only                                   |
| `app.messaging.exchange`                                  | `library.events`                     | Both services                                    |
| `app.messaging.routing-keys.borrowed` / `returned`        | `borrow.created` / `borrow.returned` | Both services                                    |
| `app.messaging.queue`                                     | `user.borrow.queue`                  | User Service                                     |
| `app.outbox.batch-size` / `max-attempts`                  | `20` / `5`                           | Publisher batch and delivery limits              |
| `app.outbox.confirmation-timeout` / `initial-retry-delay` | `5s` / `5s`                          | Broker confirmation and retry backoff            |

Spring binds related values to validated records in `config/properties`. Invalid settings such as a zero borrowing
period prevent startup. Keep credentials in Vault and the AppRole credentials in private runtime settings. Restart the
affected service after a configuration change. When changing messaging names, update both services and broker
permissions together.

## Testing

Run from the repository root with JDK 25. The first build needs access to Gradle and dependency repositories. Add
`--offline` when dependencies are cached. The standard run includes Spock, MockMvc, configuration binding and generated
OpenAPI checks.

```bash
(cd user-service && ./gradlew clean test bootJar)
(cd book-service && ./gradlew clean test bootJar)
```

To include the Book Service PostgreSQL and Redis tests, start Docker and run the script below. It launches disposable
PostgreSQL 16 and Redis 7 containers on temporary loopback ports and stops them on exit. It uses a test context and a
mocked broker. Keep the script's test port variables separate from persistent databases.

```bash
./book-service/test-returns.sh
```

Open `build/reports/tests/test/index.html` inside each module. Check the skipped count. A successful standard build can
skip `ConcurrentReturnSpec` when the test ports are absent. Use the [smoke test](#smoke-test) to check the real Vault,
Redis, RabbitMQ and service connections.

## Scheduled jobs

Cron jobs use each JVM's default time zone. Book Service has two scheduler threads and User Service has one.

| Service | Default trigger                             | Setting                              | Work                                                                                                       |
|---------|---------------------------------------------|--------------------------------------|------------------------------------------------------------------------------------------------------------|
| Book    | Startup and hourly                          | `app.scheduling.overdue.cron`        | Mark open loans overdue when `due_date < today`. A failed startup check is logged and retried on schedule. |
| Book    | One second after the previous poll finishes | `app.outbox.poll-delay`              | Publish pending events                                                                                     |
| Book    | Hourly                                      | `app.outbox.cleanup-cron`            | Delete published events older than `app.outbox.retention-days` (7 days)                                    |
| User    | Mondays at 09:00                            | `app.scheduling.inactive-users.cron` | Count active accounts with no recent login using `app.scheduling.inactive-users.inactivity-days` (90 days) |

## 🗄️ Database Migrations

Liquibase runs automatically on startup for both services. Migration files live under:

```
{service}/src/main/resources/db/changelog/
```

Each change is a versioned, individually-numbered `.sql` file, grouped by release folder (`v1.0/`, `v1.1/`, …) and wired
together in `db.changelog-master.yaml`.

## 🔐 Security Notes

- Passwords are hashed with BCrypt.
- JWTs are signed with HMAC using a secret shared by both services (required so `book-service` can verify tokens issued
  by `user-service`).
- Both services check `auth:revoked:{jti}` in the same Redis database until JWT expiry. Deactivation updates PostgreSQL
  and writes `denylist:user:{id}` directly for one token lifetime. User Service also checks the account in PostgreSQL.
  RabbitMQ handles borrowing events only.
- Revocation reads fail open on Redis errors. A signed, unexpired logged-out token can work again during an outage, and
  Book Service can accept deactivated accounts. Lost Redis data has the same risk until expiry. Writes that fail
  return 503. Retry logout or deactivation when Redis recovers. PostgreSQL and Redis writes are not atomic.
- When resetting the local users database, account IDs may be reused. Rotate the shared JWT secret in Vault and restart
  both services to invalidate outstanding tokens. User denylist keys use the JWT lifetime configured when the account
  was deactivated.

## 📁 Project Structure

```
libraryHub/
├── user-service/
│   ├── src/main/java/az/libraryhub/user/
│   │   ├── controller/ service/ repository/ entity/
│   │   ├── model/{request,response,response/common,enums}/
│   │   ├── mapper/ security/ exception/ aop/ logging/ scheduler/ messaging/ config/properties/
│   │   └── UserServiceApplication.java
│   ├── src/main/resources/{application.yaml, db/changelog/}
│   ├── src/test/groovy/...
│   ├── build.gradle
│   └── Dockerfile
├── book-service/
│   └── (same layout, package az.libraryhub.book)
├── infrastructure/observability/
└── docker-compose.yml
```