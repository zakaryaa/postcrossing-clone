# Postcrossing Clone — Microservices with Spring Boot

A full-stack microservices application inspired by [Postcrossing](https://www.postcrossing.com/), built from the ground up with **Spring Boot 3**, **Spring Cloud**, and **Java 21**. This project demonstrates a production-grade distributed architecture with service discovery, centralized configuration, API gateway routing, JWT-based authentication, and inter-service communication.

---

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────────────┐
│                            Client (Browser / curl / Postman)            │
└────────────────────────────────────┬────────────────────────────────────┘
                                     │
                                     ▼
                          ┌─────────────────────┐
                          │    API Gateway       │
                          │    (Port 8080)       │
                          │  Spring Cloud Gateway│
                          │  JWT Filter          │
                          │  Load Balancing      │
                          └──────┬───────┬───────┘
                                 │       │
                    ┌────────────┘       └────────────┐
                    ▼                                  ▼
          ┌──────────────────┐              ┌──────────────────┐
          │   Auth Service   │              │   User Service   │
          │   (Port 8081)    │              │   (Port 8082)    │
          │                  │              │                  │
          │ • Registration   │              │ • Profile CRUD   │
          │ • Login (JWT)    │              │ • Role-based     │
          │ • Token Validate │              │   authorization  │
          │ • Spring Security│              │ • RabbitMQ ready │
          └────────┬─────────┘              └────────┬─────────┘
                   │                                  │
                   ▼                                  ▼
          ┌──────────────────┐              ┌──────────────────┐
          │  PostgreSQL      │              │  PostgreSQL      │
          │  auth_db (:5432) │              │  user_db (:5433) │
          └──────────────────┘              └──────────────────┘

    ┌────────────────────────────────────────────────────────────────┐
    │                    Infrastructure Layer                        │
    │                                                                │
    │  ┌─────────────────┐    ┌─────────────────┐   ┌────────────┐ │
    │  │  Config Server   │    │  Eureka Server   │   │  RabbitMQ  │ │
    │  │  (Port 8888)     │    │  (Port 8761)     │   │  (:5672)   │ │
    │  │  Git-backed      │    │  Service Registry│   │  (:15672)  │ │
    │  │  centralized     │    │  Heartbeat       │   │  AMQP      │ │
    │  │  configuration   │    │  monitoring      │   │  messaging │ │
    │  └─────────────────┘    └─────────────────┘   └────────────┘ │
    └────────────────────────────────────────────────────────────────┘
```

### Request Flow

Every request follows this path through the system:

```
Client
  │
  ▼
API Gateway (:8080)
  │  1. Receives request (e.g., POST /api/auth/register)
  │  2. JwtAuthenticationFilter checks if route requires auth
  │  3. If protected: validates JWT, extracts userId & roles,
  │     injects X-User-Id and X-User-Roles headers
  │  4. Route predicate matches path (e.g., /api/auth/**)
  │  5. StripPrefix filter removes /api prefix
  │  6. Eureka lookup resolves service name to IP:port
  │  7. Load-balanced forwarding to target service
  │
  ▼
Auth Service / User Service
  │  8. Processes request using injected headers
  │  9. Interacts with its own dedicated database
  │ 10. Returns response back through the gateway
  │
  ▼
Client receives response
```

> For a deeper look at how Spring Cloud Gateway routes requests, predicates, and filters work, see [Phase 3.3: API Gateway](educational-workspace/notes/phase-3-3-api-gateway.md).

---

## Tech Stack

| Layer | Technology | Purpose |
|-------|-----------|---------|
| **Language** | Java 21 LTS (Temurin) | Long-term support, virtual threads ready |
| **Framework** | Spring Boot 3.2.2 | Convention over configuration |
| **Cloud** | Spring Cloud 2023.0.0 | Distributed systems toolkit |
| **Service Discovery** | Netflix Eureka | Dynamic service registration and lookup |
| **Configuration** | Spring Cloud Config Server | Git-backed externalized configuration |
| **Gateway** | Spring Cloud Gateway | Reactive API routing, filtering, load balancing |
| **Security** | Spring Security + JWT | Stateless authentication and authorization |
| **Data** | Spring Data JPA + Hibernate | ORM with PostgreSQL dialect |
| **Database** | PostgreSQL 16 | Relational data store (1 per service) |
| **Messaging** | RabbitMQ 3.13 | Async event-driven communication |
| **API Docs** | Springdoc OpenAPI 2.3.0 | Swagger UI for interactive API exploration |
| **Monitoring** | Spring Boot Actuator | Health checks, metrics, environment info |
| **Build** | Gradle 8.5 (Groovy) | Multi-module monorepo build |
| **Containers** | Docker Compose | Local infrastructure orchestration |

---

## Microservices Design Principles

This project follows several key principles from distributed systems architecture:

### Database per Service

Each microservice owns its data. The Auth Service and User Service each have a dedicated PostgreSQL instance. This prevents tight coupling at the data layer and allows each service to evolve its schema independently.

```
Auth Service  ──owns──▶  auth_db (port 5432)
User Service  ──owns──▶  user_db (port 5433)
```

### Externalized Configuration (12-Factor App)

All service configurations live outside the codebase in a Git-backed config repository (`~/config-repo`). The Config Server serves these configurations to each service at startup. This means the same JAR artifact can run in development, staging, or production — only the config changes.

> For a deep dive into 12-Factor methodology and how it applies here, see [Phase 3: Infrastructure Overview](educational-workspace/notes/phase-3-overview.md).

### Service Discovery with Eureka

Services don't hardcode each other's addresses. Instead, each service registers itself with Eureka on startup, and consumers look up service locations dynamically. This enables horizontal scaling — spin up multiple instances of a service and Eureka handles the registry.

```
                    ┌─────────────────┐
                    │  Eureka Server   │
                    │   (Registry)     │
                    └────┬───────┬────┘
             register    │       │    register
              ┌──────────┘       └──────────┐
              ▼                              ▼
     ┌─────────────────┐          ┌─────────────────┐
     │  Auth Service    │          │  User Service    │
     │  Instance 1      │          │  Instance 1      │
     └─────────────────┘          └─────────────────┘
```

> Eureka's architecture, heartbeat mechanism, and CAP theorem trade-offs are explained in [Phase 3.2: Eureka Server](educational-workspace/notes/phase-3-2-eureka-server.md).

### Stateless Authentication with JWT

Instead of server-side sessions, this project uses JSON Web Tokens (JWT). After login, the client receives a signed token containing the user's identity and roles. On subsequent requests, the API Gateway validates the token and forwards user info as headers to downstream services — no shared session store needed.

```
JWT Structure:
┌──────────────────────────────────────────┐
│  Header     │  Payload      │  Signature │
│  (alg,typ)  │  (sub,userId, │  HMAC-SHA  │
│             │   roles,exp)  │  signed    │
└──────────────────────────────────────────┘
```

> For a detailed breakdown of JWT structure, Spring Security filter chain, and how tokens flow through the system, see [Phase 4: Auth Overview](educational-workspace/notes/phase-4-overview.md).

---

## Project Structure

```
postcrossing-clone/                   # Root (Gradle multi-module monorepo)
├── settings.gradle                   # Module declarations
├── build.gradle                      # Shared plugins, dependencies, Java 21
├── gradle.properties                 # JVM args, caching, parallel builds
├── docker-compose.yml                # PostgreSQL x2, RabbitMQ
├── .env                              # Environment variables (secrets)
├── scripts/
│   ├── start-all.sh                 # Start Docker + all services
│   └── stop-all.sh                  # Stop all services + Docker
├── .vscode/launch.json              # VS Code debug configurations
│
├── config-server/                    # Spring Cloud Config Server
│   └── src/main/
│       ├── java/.../ConfigServerApplication.java
│       └── resources/application.yml # Points to ~/config-repo (Git)
│
├── eureka-server/                    # Netflix Eureka Service Registry
│   └── src/main/
│       ├── java/.../EurekaServerApplication.java
│       └── resources/application.yml
│
├── api-gateway/                      # Spring Cloud Gateway (Reactive)
│   └── src/main/java/.../
│       ├── GatewayApplication.java
│       ├── config/CorsConfig.java
│       └── filter/JwtAuthenticationFilter.java
│
├── auth-service/                     # Authentication & Identity
│   └── src/main/java/.../
│       ├── model/User.java, Role.java
│       ├── repository/UserRepository.java
│       ├── security/JwtUtil.java
│       ├── config/SecurityConfig.java, OpenApiConfig.java
│       ├── service/AuthService.java
│       ├── controller/AuthController.java
│       └── dto/RegisterRequest, LoginRequest, AuthResponse...
│
├── user-service/                     # User Profile Management
│   └── src/main/java/.../
│       ├── model/UserProfile.java
│       ├── repository/UserProfileRepository.java
│       ├── service/UserProfileService.java
│       ├── controller/UserProfileController.java
│       └── dto/UserProfileRequest, UserProfileResponse
│
├── common/                           # Shared library module
│   └── src/main/java/.../
│       ├── dto/ErrorResponse.java, ApiResponse.java
│       └── exception/GlobalExceptionHandler.java
│
└── educational-workspace/notes/           # Educational deep-dive notes
```

> The monorepo structure, Gradle multi-module setup, and build configuration are explained in [Phase 2: Monorepo Architecture](educational-workspace/notes/phase-2-overview.md) and [Phase 2.1: Root Build Configuration](educational-workspace/notes/phase-2-1-root-build-configuration.md).

---

## API Endpoints

### Auth Service (`/api/auth`)

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/api/auth/register` | No | Register a new user |
| `POST` | `/api/auth/login` | No | Authenticate and receive JWT |
| `POST` | `/api/auth/validate` | Yes | Validate a JWT token |
| `GET` | `/api/auth/health` | No | Health check |

### User Service (`/api/users`)

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/api/users/profile` | Yes | Create user profile |
| `GET` | `/api/users/profile/{userId}` | Yes | Get profile (own or admin) |
| `PUT` | `/api/users/profile/{userId}` | Yes | Update own profile |
| `DELETE` | `/api/users/profile/{userId}` | Yes | Delete own profile (or admin) |
| `GET` | `/api/users` | Admin | List all profiles |
| `GET` | `/api/users/health` | No | Health check |

### Example: Full API Flow with curl

```bash
# 1. Register
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"johndoe","email":"john@example.com","password":"securepass123"}'

# Response: {"token":"eyJhbG...","userId":1,"username":"johndoe","roles":["ROLE_USER"]}

# 2. Login
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"johndoe","password":"securepass123"}'

# Save the token
TOKEN="eyJhbG..."

# 3. Create Profile
curl -X POST http://localhost:8080/api/users/profile \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d '{"firstName":"John","lastName":"Doe","country":"Morocco","city":"Casablanca","bio":"Postcrossing lover"}'

# 4. Get Profile
curl http://localhost:8080/api/users/profile/1 \
  -H "Authorization: Bearer $TOKEN"

# 5. Update Profile
curl -X PUT http://localhost:8080/api/users/profile/1 \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d '{"firstName":"John","lastName":"Doe","country":"Morocco","city":"Rabat","bio":"Updated bio"}'
```

---

## Data Model

### Auth Service — `auth_db`

```sql
┌─────────────────────────────────────────────────────────┐
│                        users                             │
├──────────────┬──────────────┬────────────────────────────┤
│ id           │ BIGSERIAL    │ PRIMARY KEY (auto-incr.)   │
│ username     │ VARCHAR(50)  │ NOT NULL, UNIQUE           │
│ email        │ VARCHAR(100) │ NOT NULL, UNIQUE           │
│ password     │ VARCHAR(255) │ NOT NULL (BCrypt hashed)   │
│ enabled      │ BOOLEAN      │ NOT NULL, DEFAULT true     │
│ created_at   │ TIMESTAMP    │ NOT NULL, immutable        │
└──────────────┴──────────────┴────────────────────────────┘
        │
        │ 1:N
        ▼
┌─────────────────────────────────────────────────────────┐
│                     user_roles                           │
├──────────────┬──────────────┬────────────────────────────┤
│ user_id      │ BIGINT       │ FK → users.id              │
│ role         │ VARCHAR(255) │ ROLE_USER / ROLE_ADMIN      │
└──────────────┴──────────────┴────────────────────────────┘
```

### User Service — `user_db`

```sql
┌─────────────────────────────────────────────────────────┐
│                    user_profiles                         │
├───────────────────┬──────────────┬───────────────────────┤
│ id                │ BIGSERIAL    │ PRIMARY KEY            │
│ user_id           │ BIGINT       │ UNIQUE (FK to auth)    │
│ first_name        │ VARCHAR(100) │ NOT NULL               │
│ last_name         │ VARCHAR(100) │ NOT NULL               │
│ country           │ VARCHAR(100) │ NOT NULL               │
│ city              │ VARCHAR(100) │                        │
│ address           │ VARCHAR(255) │                        │
│ postal_code       │ VARCHAR(20)  │                        │
│ bio               │ VARCHAR(500) │                        │
│ member_since      │ TIMESTAMP    │ auto-set on creation   │
│ total_sent        │ INTEGER      │ default 0              │
│ total_received    │ INTEGER      │ default 0              │
│ profile_image_url │ VARCHAR(255) │                        │
│ updated_at        │ TIMESTAMP    │ auto-updated           │
└───────────────────┴──────────────┴───────────────────────┘
```

> For a comprehensive walkthrough of JPA annotations, entity mapping, lifecycle callbacks, and repository pattern used here, see [Phase 4.1: Domain Models & JPA](educational-workspace/notes/phase-4-1-domain-models-jpa.md).

---

## Getting Started

### Prerequisites

- **Java 21** (recommended: install via [SDKMAN](https://sdkman.io/))
- **Docker Desktop** (for PostgreSQL and RabbitMQ)
- **Git** (for the config repository)

### 1. Clone & Setup Config Repository

```bash
# Clone the project
git clone <repository-url>
cd postcrossing-clone

# Create the externalized config repository
mkdir -p ~/config-repo && cd ~/config-repo && git init

# The config files (auth-service.yml, user-service.yml, eureka-server.yml,
# api-gateway.yml) should already exist. If not, copy from the project's
# educational-workspace/configs directory.
git add -A && git commit -m "Initial config"
```

### 2. Start Infrastructure

```bash
# Start PostgreSQL (x2) and RabbitMQ
docker-compose up -d

# Verify everything is healthy
docker-compose ps
```

| Service | Port | Credentials | Dashboard |
|---------|------|-------------|-----------|
| auth-db (PostgreSQL) | 5432 | postgres/postgres | — |
| user-db (PostgreSQL) | 5433 | postgres/postgres | — |
| RabbitMQ | 5672 / 15672 | guest/guest | http://localhost:15672 |

### 3. Build All Services

```bash
./gradlew clean build
```

### 4. Start Services

**Option A: Helper script (recommended)**

```bash
# Start everything (Docker + build + all services in order)
./scripts/start-all.sh

# Skip the build if you've already built
./scripts/start-all.sh --skip-build

# Skip Docker if containers are already running
./scripts/start-all.sh --skip-docker --skip-build

# Stop everything
./scripts/stop-all.sh

# Stop services but keep Docker containers running
./scripts/stop-all.sh --keep-docker
```

**Option B: Manual startup (5 terminals)**

The startup order matters — each service depends on the one before it:

```bash
# Terminal 1: Config Server (must start first)
java -jar config-server/build/libs/config-server-1.0.0-SNAPSHOT.jar

# Terminal 2: Eureka Server (fetches config from Config Server)
java -jar eureka-server/build/libs/eureka-server-1.0.0-SNAPSHOT.jar

# Terminal 3: Auth Service (registers with Eureka)
java -jar auth-service/build/libs/auth-service-1.0.0.jar

# Terminal 4: User Service (registers with Eureka)
java -jar user-service/build/libs/user-service-1.0.0.jar

# Terminal 5: API Gateway (discovers services via Eureka)
java -jar api-gateway/build/libs/api-gateway-1.0.0-SNAPSHOT.jar
```

**Option C: VS Code launch** — Open the Run and Debug panel and select "All Services" to launch all 5 services with breakpoint support.

### 5. Verify

| Check | URL | Expected |
|-------|-----|----------|
| Config Server | http://localhost:8888/auth-service/default | JSON config |
| Eureka Dashboard | http://localhost:8761 | 3 services registered |
| Gateway → Auth | http://localhost:8080/api/auth/health | `Auth Service is running` |
| Gateway → User | http://localhost:8080/api/users/health | `User Service is running` |
| Auth Swagger UI | http://localhost:8081/swagger-ui.html | Interactive API docs |
| User Swagger UI | http://localhost:8082/swagger-ui.html | Interactive API docs |

---

## Service Ports Quick Reference

| Service | Port | Protocol |
|---------|------|----------|
| Config Server | 8888 | HTTP |
| Eureka Server | 8761 | HTTP |
| API Gateway | 8080 | HTTP |
| Auth Service | 8081 | HTTP |
| User Service | 8082 | HTTP |
| PostgreSQL (auth) | 5432 | TCP |
| PostgreSQL (user) | 5433 | TCP |
| RabbitMQ | 5672 | AMQP |
| RabbitMQ UI | 15672 | HTTP |

---

## Key Implementation Details

### JWT Authentication Filter (API Gateway)

The gateway uses a `GlobalFilter` to intercept every request. Open endpoints (register, login, health) bypass the filter. Protected endpoints require a valid JWT — the filter extracts `userId` and `roles` from the token claims and injects them as `X-User-Id` and `X-User-Roles` headers before forwarding to downstream services.

```
Request with Bearer token
        │
        ▼
┌──────────────────────────┐
│  JwtAuthenticationFilter  │
│                          │
│  1. Is path open?        │──▶ Yes → pass through
│  2. Has Bearer token?    │──▶ No  → 401 Unauthorized
│  3. Token valid?         │──▶ No  → 401 Unauthorized
│  4. Extract claims       │
│  5. Add X-User-Id header │
│  6. Add X-User-Roles     │
│  7. Forward to service   │
└──────────────────────────┘
```

### Role-Based Access Control

The User Service reads the `X-User-Id` and `X-User-Roles` headers (injected by the gateway) to enforce authorization:

- **Users** can only access and modify their own profile
- **Admins** (`ROLE_ADMIN`) can access any profile and the list-all endpoint
- Unauthorized access returns `403 Forbidden`

### Spring Cloud Config (Git-backed)

All service configurations are stored in a local Git repository (`~/config-repo`). The Config Server exposes these as REST endpoints. When a service starts, it fetches its config from the Config Server using the `spring.config.import` mechanism introduced in Spring Cloud 2023.x.

> For how the Config Server works internally (JGit, REST API, property resolution), see [Phase 3.1: Config Server](educational-workspace/notes/phase-3-1-config-server.md).

### Common Module

The `common` module is a shared library (not a bootable application) containing:
- **ApiResponse\<T\>** — generic wrapper for consistent API responses
- **ErrorResponse** — standardized error payload
- **GlobalExceptionHandler** — `@RestControllerAdvice` for centralized exception handling

> See [Phase 2.2: Common Module](educational-workspace/notes/phase-2-2-common-module.md) for the design rationale.

### API Documentation (Swagger UI)

Both business services expose interactive API documentation via Springdoc OpenAPI:

| Service | Swagger UI | OpenAPI JSON |
|---------|-----------|--------------|
| Auth Service | http://localhost:8081/swagger-ui.html | http://localhost:8081/v3/api-docs |
| User Service | http://localhost:8082/swagger-ui.html | http://localhost:8082/v3/api-docs |

The Swagger UI includes a "Bearer Authentication" scheme — click the lock icon, paste your JWT token, and all subsequent requests will include the `Authorization` header automatically.

### Monitoring (Actuator)

All services expose Spring Boot Actuator endpoints for monitoring and observability:

| Endpoint | Description |
|----------|-------------|
| `/actuator/health` | Service health status |
| `/actuator/info` | Application info |
| `/actuator/metrics` | JVM, HTTP, and custom metrics |
| `/actuator/env` | Environment properties (auth required) |
| `/actuator/gateway/routes` | Gateway route definitions (API Gateway only) |

```bash
# Check auth-service health
curl http://localhost:8081/actuator/health

# List available metrics
curl http://localhost:8082/actuator/metrics

# Inspect a specific metric
curl http://localhost:8081/actuator/metrics/jvm.memory.used

# View gateway routes
curl http://localhost:8080/actuator/gateway/routes
```

> For a deep dive into Actuator architecture and Springdoc OpenAPI configuration, see [Phase 10: Documentation & Monitoring](educational-workspace/notes/phase-10-overview.md).

---

## Educational Notes

The `educational-workspace/notes/` directory contains detailed, annotated explanations of every component:

| Note | Topics Covered |
|------|---------------|
| [Phase 2: Overview](educational-workspace/notes/phase-2-overview.md) | Monorepo vs polyrepo, Gradle multi-module, 12-Factor App |
| [Phase 2.1: Build Config](educational-workspace/notes/phase-2-1-root-build-configuration.md) | settings.gradle, BOM pattern, plugin management, dependency resolution |
| [Phase 2.2: Common Module](educational-workspace/notes/phase-2-2-common-module.md) | Shared DTOs, @RestControllerAdvice, exception handling patterns |
| [Phase 3: Overview](educational-workspace/notes/phase-3-overview.md) | 12-Factor methodology, infrastructure services, CAP theorem |
| [Phase 3.1: Config Server](educational-workspace/notes/phase-3-1-config-server.md) | Spring Cloud Config, Git backend, REST config endpoints, JGit |
| [Phase 3.2: Eureka Server](educational-workspace/notes/phase-3-2-eureka-server.md) | Service discovery, heartbeat, self-preservation, AP system |
| [Phase 3.3: API Gateway](educational-workspace/notes/phase-3-3-api-gateway.md) | Reactive Gateway vs Zuul, predicates, filters, load balancing |
| [Phase 4: Overview](educational-workspace/notes/phase-4-overview.md) | JWT deep dive, Spring Security filter chain, BCrypt |
| [Phase 4.1: Domain Models](educational-workspace/notes/phase-4-1-domain-models-jpa.md) | JPA annotations, entity lifecycle, @ElementCollection, repository pattern |
| [Phase 5: User Service](educational-workspace/notes/phase-5-overview.md) | Profile CRUD, header-based auth, role-based access, inter-service trust |
| [Phase 6: Docker Compose](educational-workspace/notes/phase-6-overview.md) | Container orchestration, database-per-service, health checks, networking |
| [Phase 8: Build & Run](educational-workspace/notes/phase-8-overview.md) | JAR packaging, startup order, end-to-end testing, troubleshooting |
| [Phase 9: Dev Workflow](educational-workspace/notes/phase-9-overview.md) | Helper scripts, VS Code launch configs, process management |
| [Phase 10: Docs & Monitoring](educational-workspace/notes/phase-10-overview.md) | Springdoc OpenAPI, Swagger UI, Actuator, logging configuration |

---

## Troubleshooting

| Problem | Solution |
|---------|----------|
| `Port already in use` | `lsof -i :<port>` → kill the process |
| `role "postgres" does not exist` | A local PostgreSQL is conflicting with Docker. Stop it: `brew services stop postgresql@15` |
| `No spring.config.import property` | Use `spring.config.import: optional:configserver:http://localhost:8888` in application.yml |
| `Eureka registration failed` | Start Config Server first, then Eureka, then business services |
| `JWT validation failed` | Ensure the same `jwt.secret` is configured in auth-service and api-gateway configs |
| `Connection refused (DB)` | Run `docker-compose up -d` and verify with `docker-compose ps` |

---

## Future Roadmap

- **Postcard Service** — matching algorithm, postcard lifecycle management
- **Statistics Service** — travel distances, aggregated user stats via RabbitMQ events
- **Resilience** — Circuit breakers (Resilience4j), retry patterns
- **Observability** — Distributed tracing (Micrometer + Zipkin), centralized logging
- **Caching** — Redis for frequently accessed profiles
- **Containerization** — Dockerfiles for each service, Docker Compose for full stack
- **CI/CD** — GitHub Actions for automated testing and deployment
- **Cloud Deployment** — AWS ECS/EKS, RDS, Amazon MQ

---

## License

This project is for educational and portfolio purposes.
