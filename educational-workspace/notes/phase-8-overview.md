# Phase 8: Build & Run Locally

## Table of Contents
1. [Introduction](#introduction)
2. [Gradle Multi-Module Build](#gradle-multi-module-build)
3. [Spring Boot Executable JARs](#spring-boot-executable-jars)
4. [Startup Order & Dependencies](#startup-order--dependencies)
5. [End-to-End Testing](#end-to-end-testing)
6. [Verifying the System](#verifying-the-system)
7. [Troubleshooting Guide](#troubleshooting-guide)

---

## Introduction

Phase 8 is where everything comes together. After building individual services across phases 2–6, we now:

1. Build all modules into executable JARs
2. Start the infrastructure (Docker Compose)
3. Launch services in the correct dependency order
4. Test the full request flow from registration to profile management

This phase validates that all the pieces — Config Server, Eureka, Gateway, Auth, User — work as an integrated system.

---

## Gradle Multi-Module Build

### How Multi-Module Builds Work

The root `settings.gradle` declares all modules:

```groovy
include 'config-server', 'eureka-server', 'api-gateway',
        'auth-service', 'user-service', 'common'
```

When you run `./gradlew clean build`, Gradle:

1. Reads `settings.gradle` to discover all modules
2. Resolves inter-module dependencies (user-service depends on common)
3. Builds modules in dependency order
4. Compiles, tests, and packages each module

```
./gradlew clean build
    │
    ├──▶ :common:build        (built first — no dependencies)
    │
    ├──▶ :config-server:build  (parallel)
    ├──▶ :eureka-server:build  (parallel)
    ├──▶ :api-gateway:build    (parallel)
    ├──▶ :auth-service:build   (parallel)
    │
    └──▶ :user-service:build   (waits for :common)
```

### Build Flags

| Flag | Purpose |
|------|---------|
| `clean` | Delete all previous build outputs |
| `build` | Compile, test, and package |
| `-x test` | Skip tests (faster builds during development) |
| `--quiet` | Suppress non-essential output |
| `--parallel` | Build independent modules in parallel (enabled by default via `gradle.properties`) |

### Building a Single Module

```bash
# Build only auth-service (and its dependencies)
./gradlew :auth-service:build

# Run only auth-service
./gradlew :auth-service:bootRun
```

---

## Spring Boot Executable JARs

### Fat JAR (Uber JAR)

Spring Boot packages applications as **fat JARs** — self-contained archives that include the application code, all dependencies, and an embedded web server (Tomcat or Netty).

```
auth-service-1.0.0.jar (72MB)
  ├── BOOT-INF/
  │   ├── classes/          ← Your compiled code
  │   │   └── com/postcrossing/auth/...
  │   └── lib/              ← All dependency JARs
  │       ├── spring-boot-3.2.2.jar
  │       ├── spring-security-6.x.jar
  │       ├── postgresql-42.x.jar
  │       ├── jjwt-0.12.3.jar
  │       └── ... (~100 more JARs)
  ├── META-INF/
  │   └── MANIFEST.MF       ← Main-Class: org.springframework.boot.loader.JarLauncher
  └── org/springframework/boot/loader/
      └── JarLauncher.class  ← Spring Boot's custom class loader
```

### Running a Fat JAR

```bash
java -jar auth-service/build/libs/auth-service-1.0.0.jar
```

No need to install Tomcat, configure classpath, or manage dependencies — everything is in the JAR.

### JAR Sizes

| Module | JAR Size | Reason |
|--------|----------|--------|
| config-server | ~39MB | Spring Cloud Config + Git client |
| eureka-server | ~54MB | Netflix Eureka + web dashboard |
| api-gateway | ~48MB | Spring Cloud Gateway (Netty) + JWT |
| auth-service | ~75MB | Spring Security + JPA + JWT + PostgreSQL driver |
| user-service | ~73MB | JPA + AMQP + PostgreSQL driver + common module |

### Fat JAR vs Plain JAR

Each module also produces a `-plain.jar` which contains only the compiled classes (no dependencies). This is used for module dependencies (e.g., `common.jar` is used by `user-service`), not for running.

---

## Startup Order & Dependencies

### Why Order Matters

```
┌─────────────────┐
│  Config Server   │  ← Must start FIRST (other services fetch config from here)
│  :8888           │
└────────┬────────┘
         │ fetches config
         ▼
┌─────────────────┐
│  Eureka Server   │  ← Must start SECOND (services register here)
│  :8761           │
└────────┬────────┘
         │ registers
    ┌────┴────┐
    ▼         ▼
┌────────┐ ┌────────┐
│  Auth  │ │  User  │  ← Can start in PARALLEL (independent of each other)
│  :8081 │ │  :8082 │
└────────┘ └────────┘
    │         │
    └────┬────┘
         │ discovers via Eureka
         ▼
┌─────────────────┐
│   API Gateway    │  ← Start LAST (needs to discover services in Eureka)
│   :8080          │
└─────────────────┘
```

### What Happens If You Start Out of Order?

| Scenario | Result |
|----------|--------|
| Auth Service before Config Server | Falls back to local `application.yml` defaults (may work, but config won't be centralized) |
| Auth Service before Eureka | Logs warnings, retries registration every 30 seconds until Eureka is available |
| API Gateway before Auth Service | Gateway starts, but routes to auth-service return 503 (no instances available) |

Spring Cloud services are **resilient to startup order issues** — they retry connections. But starting in the correct order avoids unnecessary warnings and delays.

### Startup Sequence

```bash
# 1. Infrastructure (Docker Compose)
docker-compose up -d

# 2. Config Server — wait for port 8888
java -jar config-server/build/libs/config-server-1.0.0-SNAPSHOT.jar

# 3. Eureka Server — wait for port 8761
java -jar eureka-server/build/libs/eureka-server-1.0.0-SNAPSHOT.jar

# 4. Business services (can start simultaneously)
java -jar auth-service/build/libs/auth-service-1.0.0.jar &
java -jar user-service/build/libs/user-service-1.0.0.jar &

# 5. API Gateway — start after services are registered
java -jar api-gateway/build/libs/api-gateway-1.0.0-SNAPSHOT.jar
```

---

## End-to-End Testing

### Full API Flow with curl

```bash
# 1. Register a new user
curl -s -X POST http://localhost:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"johndoe","email":"john@example.com","password":"securepass123"}'

# Response:
# {"token":"eyJhbG...","userId":1,"username":"johndoe","roles":["ROLE_USER"]}

# 2. Save the token
TOKEN="eyJhbG..."

# 3. Create a profile
curl -s -X POST http://localhost:8080/api/users/profile \
  -H 'Content-Type: application/json' \
  -H "Authorization: Bearer $TOKEN" \
  -d '{"firstName":"John","lastName":"Doe","country":"Morocco","city":"Casablanca","bio":"Postcrossing lover"}'

# Response: 201 Created with profile details

# 4. Get the profile
curl -s http://localhost:8080/api/users/profile/1 \
  -H "Authorization: Bearer $TOKEN"

# 5. Update the profile
curl -s -X PUT http://localhost:8080/api/users/profile/1 \
  -H 'Content-Type: application/json' \
  -H "Authorization: Bearer $TOKEN" \
  -d '{"firstName":"John","lastName":"Doe","country":"Morocco","city":"Rabat","bio":"Updated bio"}'
```

### Testing Error Cases

```bash
# No token → 401 Unauthorized
curl -s http://localhost:8080/api/users/profile/1

# Duplicate registration → 400 Bad Request
curl -s -X POST http://localhost:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"johndoe","email":"john@example.com","password":"securepass123"}'
# Response: "Username already exists"

# Wrong password → 401
curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"johndoe","password":"wrongpassword"}'
# Response: "Invalid username or password"
```

---

## Verifying the System

### Health Checks

| Service | URL | Expected |
|---------|-----|----------|
| Config Server | http://localhost:8888/actuator/health | `{"status":"UP"}` |
| Eureka Dashboard | http://localhost:8761 | Web UI with registered services |
| Auth Service | http://localhost:8080/api/auth/health | `Auth Service is running` |
| User Service | http://localhost:8080/api/users/health | `User Service is running` |

### Config Server REST API

Verify that Config Server is serving configurations:

```bash
# Fetch auth-service config
curl http://localhost:8888/auth-service/default

# Response includes datasource URL, JWT config, Eureka settings
```

### Eureka Dashboard

Visit http://localhost:8761 — you should see three registered instances:

```
Application          Status
AUTH-SERVICE          UP (1) - 192.168.1.x:auth-service:8081
USER-SERVICE          UP (1) - 192.168.1.x:user-service:8082
API-GATEWAY           UP (1) - 192.168.1.x:api-gateway:8080
```

---

## Troubleshooting Guide

### Issue: Local PostgreSQL Conflicts with Docker

**Symptom**: `auth-service` connects to the wrong database, or Docker can't bind port 5432.

**Cause**: A locally installed PostgreSQL is already running on port 5432.

**Fix**:
```bash
# Check what's using port 5432
lsof -i :5432

# Stop local PostgreSQL (Homebrew)
brew services stop postgresql@15
```

### Issue: Spring Cloud Config Import Format

**Symptom**: `No spring.config.import property has been defined`

**Cause**: Spring Cloud 2023.x requires the new config import format.

**Fix**: Use `spring.config.import` instead of the deprecated `spring.cloud.config.uri`:

```yaml
# ✅ Correct (Spring Cloud 2023.x)
spring:
  config:
    import: "optional:configserver:http://localhost:8888"

# ❌ Deprecated (Spring Cloud 2021.x and earlier)
spring:
  cloud:
    config:
      uri: http://localhost:8888
```

### Issue: JWT Secret Mismatch

**Symptom**: API Gateway returns 401 for valid tokens.

**Cause**: Auth Service and API Gateway use different JWT secrets.

**Fix**: Ensure both `~/config-repo/auth-service.yml` and `~/config-repo/api-gateway.yml` use the same `jwt.secret` value.

### Issue: Bash Escaping with curl

**Symptom**: `JSON parse error` when sending curl requests.

**Cause**: Using double quotes with special characters (`!`) in bash causes variable expansion.

**Fix**: Use single-quoted JSON payloads:
```bash
# ✅ Single quotes (no bash expansion)
curl -d '{"username":"john","password":"pass123!"}'

# ❌ Double quotes (bash tries to expand !)
curl -d "{\"username\":\"john\",\"password\":\"pass123!\"}"
```

### Issue: Shell UID Conflict

**Symptom**: `UID: read-only variable` error in scripts.

**Cause**: `UID` is a read-only builtin variable in zsh.

**Fix**: Use a different variable name like `USER_ID`.

---

## Summary

Phase 8 validates the entire microservices architecture end-to-end:

1. **Gradle multi-module build** — all 6 modules compile and package successfully
2. **Fat JARs** — self-contained executables with embedded servers
3. **Startup order** — Config Server → Eureka → Business Services → Gateway
4. **Full API flow** — registration, authentication, profile CRUD all working through the gateway
5. **Troubleshooting** — common issues documented with clear solutions
