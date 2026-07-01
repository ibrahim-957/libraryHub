# LibraryHub 📚

A modern, microservices-based library management system built with Spring Boot 3. LibraryHub provides comprehensive book catalog management, user authentication, and borrowing operations with distributed architecture.

## Overview

LibraryHub is a scalable library management platform designed to handle:
- **Book Management**: Create, update, and manage book inventory with categories
- **User Management**: User registration, authentication, and profile management
- **Borrowing System**: Track book borrowing and return operations with overdue management
- **Real-time Updates**: Event-driven architecture using message queues
- **Performance**: Distributed caching and optimized database queries

## 🏗️ Architecture

LibraryHub follows a **microservices architecture** with two main services:

```
LibraryHub
├── book-service    - Book catalog and borrowing management
├── user-service    - User authentication and management
└── shared config   - Common configurations and utilities
```

## 🛠️ Technology Stack

### Core Framework
- **Spring Boot 3.5.15** - Web framework
- **Java 21** - Programming language
- **Gradle** - Build automation

### Database & Persistence
- **PostgreSQL** - Primary database
- **Spring Data JPA** - ORM framework
- **Liquibase** - Database migrations and versioning

### Security & Authentication
- **Spring Security** - Authentication and authorization
- **JWT (JSON Web Tokens)** - Token-based authentication using JJWT 0.12.6
- **BCrypt** - Secure password hashing

### Performance & Caching
- **Redis** - Distributed caching and session management
- **Spring Cache** - Caching abstraction layer

### Messaging & Events
- **RabbitMQ/AMQP** - Asynchronous message queue
- **Event-driven architecture** - For inter-service communication

### Code Quality & Utilities
- **Lombok** - Reduce boilerplate code
- **MapStruct** - Type-safe object mapping
- **Spring AOP** - Aspect-oriented programming for cross-cutting concerns

### Testing
- **JUnit 5** - Unit testing framework
- **Spock Framework** - BDD-style testing with Groovy
- **Spring Boot Test** - Integration testing support
- **Spring Security Test** - Security testing utilities

## 📋 Services

### Book Service (`book-service`)
Manages the library's book catalog and borrowing operations.

**Features:**
- Book CRUD operations
- Category management
- Borrow/return management
- Overdue tracking with scheduled tasks
- JWT-based authentication
- Redis caching for frequently accessed data
- Event publishing for borrowing activities

**Key Components:**
- `BookController` / `BookService` - Book management endpoints
- `BorrowController` / `BorrowService` - Borrowing operations
- `CategoryController` / `CategoryService` - Category management
- `OverdueBorrowScheduler` - Scheduled overdue tracking
- `JwtTokenProvider` - JWT token generation and validation
- `BorrowEventProducer` - Publishes borrowing events to message queue

**Database Entities:**
- `Book` - Book catalog information
- `Category` - Book categories
- `Borrow` - Borrowing transaction records

### User Service (`user-service`)
Handles user authentication, registration, and profile management.

## 🚀 Getting Started

### Prerequisites
- **Java 21** or higher
- **PostgreSQL 12** or higher
- **Redis** (optional, for caching)
- **RabbitMQ** (optional, for messaging)
- **Gradle** (included via gradlew)

### Installation

1. **Clone the repository:**
```bash
git clone https://github.com/ibrahim-957/idTechDINAssignments.git
cd libraryHub
```

2. **Configure environment variables:**
Create a `.env` file in the root directory or set the following environment variables:
```properties
# PostgreSQL
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/libraryhub
SPRING_DATASOURCE_USERNAME=postgres
SPRING_DATASOURCE_PASSWORD=your_password

# JWT
JWT_SECRET=your-secret-key-min-256-bits
JWT_EXPIRATION=86400000

# Redis (optional)
SPRING_REDIS_HOST=localhost
SPRING_REDIS_PORT=6379

# RabbitMQ (optional)
SPRING_RABBITMQ_HOST=localhost
SPRING_RABBITMQ_PORT=5672
SPRING_RABBITMQ_USERNAME=guest
SPRING_RABBITMQ_PASSWORD=guest
```

3. **Build the project:**
```bash
# Using Gradle wrapper
./gradlew clean build

# Or on Windows
gradlew.bat clean build
```

4. **Run the services:**

**Book Service:**
```bash
./gradlew :book-service:bootRun
```

**User Service:**
```bash
./gradlew :user-service:bootRun
```

The services will start at:
- Book Service: `http://localhost:8080`
- User Service: `http://localhost:8081`

## 📚 API Endpoints

### Book Service

#### Books
- `GET /api/books` - List all books with pagination
- `GET /api/books/{id}` - Get book details
- `POST /api/books` - Create new book
- `PUT /api/books/{id}` - Update book
- `DELETE /api/books/{id}` - Delete book

#### Categories
- `GET /api/categories` - List all categories
- `POST /api/categories` - Create new category
- `PUT /api/categories/{id}` - Update category
- `DELETE /api/categories/{id}` - Delete category

#### Borrowing
- `GET /api/borrows` - List borrowing records with pagination
- `GET /api/borrows/{id}` - Get borrowing details
- `POST /api/borrows` - Create borrowing record
- `PUT /api/borrows/{id}/return` - Return borrowed book

### User Service
- `POST /api/auth/register` - User registration
- `POST /api/auth/login` - User login
- `GET /api/users/{id}` - Get user profile
- `PUT /api/users/{id}` - Update user profile
- `POST /api/auth/refresh` - Refresh JWT token

## 🔐 Authentication

All protected endpoints require a JWT token in the Authorization header:
```
Authorization: Bearer <your_jwt_token>
```

Obtain a token by logging in:
```bash
curl -X POST http://localhost:8081/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"user","password":"password"}'
```

## 🧪 Testing

Run all tests:
```bash
./gradlew test
```

Run tests for a specific service:
```bash
./gradlew :book-service:test
./gradlew :user-service:test
```

Run tests with coverage:
```bash
./gradlew test --info
```

## 📊 Database Schema

The application uses **Liquibase** for database migrations. Migration scripts are located in:
- `book-service/src/main/resources/db/changelog/`
- `user-service/src/main/resources/db/changelog/`

Migrations run automatically on application startup.

## 🔄 Messaging & Events

The system uses **RabbitMQ** for asynchronous event communication:

**Published Events:**
- `borrow.created` - Published when a book is borrowed
- `borrow.returned` - Published when a book is returned
- `borrow.overdue` - Published when a borrow becomes overdue

These events enable:
- Real-time notifications
- Audit logging
- Analytics and reporting
- Email notifications to users

## 🎯 Key Features

### JWT Authentication
- Token-based stateless authentication
- Automatic token validation on protected endpoints
- Token refresh mechanism for extended sessions

### AOP Logging
- Automatic method-level logging
- Performance monitoring
- Audit trails for critical operations

### Redis Caching
- Book catalog caching
- Category caching
- User session caching
- Configurable TTL for cache entries

### Scheduled Tasks
- Overdue borrow detection and notification
- Database cleanup and maintenance
- Report generation (extensible)

### Input Validation
- JSR-303 Bean Validation
- Custom validation rules
- Comprehensive error messages

### Global Exception Handling
- Centralized error handling
- Consistent error response format
- Detailed error information for debugging

## 📁 Project Structure

```
libraryHub/
├── book-service/
│   ├── src/main/java/az/libraryhub/book/
│   │   ├── controller/          # REST controllers
│   │   ├── service/             # Business logic
│   │   ├── repository/          # Data access
│   │   ├── entity/              # JPA entities
│   │   ├── model/               # DTOs and request/response models
│   │   ├── mapper/              # MapStruct mappers
│   │   ├── security/            # JWT and security config
│   │   ├── exception/           # Custom exceptions
│   │   ├── messaging/           # Event publishing
│   │   ├── scheduler/           # Scheduled tasks
│   │   ├── config/              # Configuration classes
│   │   └── aop/                 # Aspect-oriented programming
│   ├── src/main/resources/
│   │   ├── db/changelog/        # Liquibase migrations
│   │   └── application.yml      # Configuration
│   └── build.gradle
├── user-service/
│   ├── src/main/java/az/libraryhub/user/
│   ├── src/main/resources/
│   └── build.gradle
└── README.md
```

## 🛡️ Security

### Authentication Flow
1. User registers with username and password
2. Password is hashed with bcrypt
3. User logs in and receives JWT token
4. Token is included in Authorization header for subsequent requests
5. Server validates token and authorizes access

### CORS
Configure CORS in `SecurityConfig` for cross-origin requests.

### HTTPS
Use HTTPS in production. Configure SSL/TLS in `application.yml`.

## 📈 Performance Optimization

- **Connection Pooling**: HikariCP for database connections
- **Query Optimization**: Custom JPA queries with pagination
- **Caching Strategy**: Redis for frequently accessed data
- **Lazy Loading**: Optimized entity relationships
- **Async Messaging**: Non-blocking inter-service communication

## 🚢 Deployment

### Docker
```bash
# Build Docker images
./gradlew bootBuildImage

# Run with Docker Compose
docker-compose up
```

### Cloud Platforms
- **AWS**: Deploy to ECS/EKS
- **Azure**: Deploy to App Service/AKS
- **Google Cloud**: Deploy to Cloud Run/GKE

## 📝 Environment Profiles

Run with different profiles:
```bash
./gradlew bootRun --args='--spring.profiles.active=dev'
./gradlew bootRun --args='--spring.profiles.active=prod'
```

Configuration files:
- `application.yml` - Default configuration
- `application-dev.yml` - Development configuration
- `application-prod.yml` - Production configuration

## 🐛 Troubleshooting

### Database Connection Issues
- Ensure PostgreSQL is running
- Verify connection credentials
- Check `SPRING_DATASOURCE_URL`

### JWT Token Errors
- Verify `JWT_SECRET` is set and consistent
- Check token expiration
- Ensure token format: `Bearer <token>`

### Redis Connection Issues
- Ensure Redis is running on configured host:port
- Check firewall settings
- Verify Redis credentials

### RabbitMQ Issues
- Ensure RabbitMQ is running
- Check user credentials
- Verify virtual host configuration

## 📚 Documentation

- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Spring Security](https://spring.io/projects/spring-security)
- [Spring Data JPA](https://spring.io/projects/spring-data-jpa)
- [JJWT Documentation](https://github.com/jwtk/jjwt)

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/your-feature`
3. Commit your changes: `git commit -am 'Add new feature'`
4. Push to the branch: `git push origin feature/your-feature`
5. Submit a pull request

## 📄 License

This project is licensed under the MIT License - see the LICENSE file for details.

## 👨‍💻 Author

**Ibrahim** - [GitHub](https://github.com/ibrahim-957)

## 📧 Contact

For questions or support, please open an issue in the GitHub repository.

---

**Last Updated:** June 2026
**Version:** 0.0.1-SNAPSHOT
**Java Version:** 21
**Spring Boot Version:** 3.5.15
