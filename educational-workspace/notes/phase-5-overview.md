# Phase 5: User Service — Profile Management & Inter-Service Trust

## Table of Contents
1. [Introduction](#introduction)
2. [Database-per-Service Pattern](#database-per-service-pattern)
3. [Entity Design](#entity-design)
4. [Header-Based Authorization](#header-based-authorization)
5. [Inter-Service Trust Model](#inter-service-trust-model)
6. [CRUD Operations](#crud-operations)
7. [Common Module Integration](#common-module-integration)
8. [RabbitMQ Readiness](#rabbitmq-readiness)

---

## Introduction

The **User Service** (port 8082) is responsible for managing user profiles — names, addresses, countries, bios, and postcrossing statistics. It is deliberately separate from the Auth Service because authentication (who you are) and profile management (what you share about yourself) are distinct concerns.

### Why Separate from Auth Service?

| Concern | Auth Service | User Service |
|---------|-------------|--------------|
| **Purpose** | Identity verification | Profile data management |
| **Data** | Credentials (username, password, roles) | Personal info (name, country, bio) |
| **Change frequency** | Rarely changes | Users update profiles often |
| **Security level** | Highest (password hashes, JWT secrets) | Standard (public-facing data) |
| **Scaling needs** | Low (login is infrequent) | Higher (profile views are frequent) |

By separating these concerns, each service can evolve, scale, and be secured independently.

---

## Database-per-Service Pattern

Each microservice owns its own database. The User Service uses a dedicated PostgreSQL instance:

```
Auth Service  ──owns──▶  auth_db (port 5432)
                          └── users table (credentials)
                          └── user_roles table

User Service  ──owns──▶  user_db (port 5433)
                          └── user_profiles table (profile data)
```

### Why Not One Shared Database?

A single shared database creates **tight coupling** at the data layer:

❌ **Shared database problems:**
- Schema changes in one service can break another
- Database performance issues affect all services
- Services can't be deployed independently
- Teams can't work on schema changes in isolation

✅ **Database-per-service benefits:**
- Each service can evolve its schema independently
- Performance isolation — one service's heavy queries don't impact another
- Technology freedom — one service could switch to MongoDB if needed
- Clear ownership boundaries

### The Trade-off

The downside is **data duplication** and **eventual consistency**. The `userId` field in `user_profiles` references a user in `auth_db`, but there's no foreign key constraint across databases. This is acceptable in microservices — we trade strict referential integrity for loose coupling.

---

## Entity Design

### UserProfile Entity

The `UserProfile` entity stores all profile-related data for a user:

```java
@Entity
@Table(name = "user_profiles")
public class UserProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long userId;          // Links to auth-service user ID

    @Column(nullable = false, length = 100)
    private String firstName;

    @Column(nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, length = 100)
    private String country;

    @Column(length = 100)
    private String city;

    @Column(length = 255)
    private String address;

    @Column(length = 20)
    private String postalCode;

    @Column(length = 500)
    private String bio;

    private LocalDateTime memberSince;

    @Column(columnDefinition = "integer default 0")
    private int totalSent;

    @Column(columnDefinition = "integer default 0")
    private int totalReceived;

    @Column(length = 255)
    private String profileImageUrl;

    private LocalDateTime updatedAt;
}
```

### JPA Lifecycle Callbacks

The entity uses lifecycle callbacks to automatically set timestamps:

```java
@PrePersist
protected void onCreate() {
    memberSince = LocalDateTime.now();
    updatedAt = LocalDateTime.now();
}

@PreUpdate
protected void onUpdate() {
    updatedAt = LocalDateTime.now();
}
```

**How lifecycle callbacks work:**

```
                     Entity Lifecycle
                     ================

  new UserProfile()  ──▶  persist()  ──▶  Database INSERT
                           │
                           ▼
                     @PrePersist fires
                     (sets memberSince,
                      updatedAt)

  find & modify      ──▶  merge()   ──▶  Database UPDATE
                           │
                           ▼
                     @PreUpdate fires
                     (updates updatedAt)
```

### Repository

```java
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    Optional<UserProfile> findByUserId(Long userId);
    boolean existsByUserId(Long userId);
    void deleteByUserId(Long userId);
}
```

Spring Data JPA generates the SQL queries from method names — no implementation needed.

---

## Header-Based Authorization

The User Service doesn't validate JWT tokens directly. Instead, it reads headers injected by the API Gateway.

### Request Flow

```
Client
  │  Authorization: Bearer eyJhbG...
  ▼
┌──────────────────────────────┐
│       API Gateway            │
│                              │
│  1. Validates JWT            │
│  2. Extracts userId & roles  │
│  3. Injects headers:        │
│     X-User-Id: 42            │
│     X-User-Roles: ROLE_USER  │
└──────────┬───────────────────┘
           │  (JWT removed, headers added)
           ▼
┌──────────────────────────────┐
│       User Service           │
│                              │
│  4. Reads X-User-Id header   │
│  5. Reads X-User-Roles header│
│  6. Enforces access control: │
│     - Own profile? ✅ Allow   │
│     - Other's profile? ❌ 403 │
│     - Admin? ✅ Allow all     │
└──────────────────────────────┘
```

### Controller Authorization Logic

```java
@GetMapping("/profile/{userId}")
public ResponseEntity<?> getProfile(
        @PathVariable Long userId,
        @RequestHeader("X-User-Id") Long requestingUserId,
        @RequestHeader("X-User-Roles") String roles) {

    // Users can only see their own profile (unless admin)
    if (!requestingUserId.equals(userId) && !roles.contains("ROLE_ADMIN")) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body("Access denied");
    }

    return ResponseEntity.ok(userProfileService.getProfileByUserId(userId));
}
```

The `@RequestHeader` annotation automatically extracts the gateway-injected headers.

---

## Inter-Service Trust Model

### The Trust Boundary

In this architecture, the **API Gateway is the trust boundary**. All external requests must pass through the gateway, which validates JWT tokens. Downstream services trust the headers because:

1. The gateway already validated the token
2. Services are not directly exposed to the internet
3. The internal network is trusted

```
┌─────────────────────────────────────────────────────────┐
│                    TRUST BOUNDARY                        │
│                                                         │
│  Internet  ──▶  API Gateway  ──▶  Internal Network     │
│                 (validates JWT)    (trusts headers)     │
│                                                         │
│  Untrusted      Trust boundary    Trusted zone          │
└─────────────────────────────────────────────────────────┘
```

### Why Not Validate JWT in Every Service?

| Approach | Pros | Cons |
|----------|------|------|
| **Gateway-only validation** | Simple, no JWT lib needed in each service, single point of token logic | Services must trust the network |
| **Every service validates** | Defense in depth, services work standalone | JWT secret must be shared everywhere, duplicated logic, more latency |

For this project, gateway-only validation is the right trade-off. In production, you'd also use network policies (Kubernetes NetworkPolicy, AWS Security Groups) to ensure services can't be reached directly from outside.

---

## CRUD Operations

The User Service exposes a standard REST API:

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| `POST` | `/users/profile` | JWT | Create profile for authenticated user |
| `GET` | `/users/profile/{userId}` | JWT | Get profile (own or admin) |
| `PUT` | `/users/profile/{userId}` | JWT | Update own profile |
| `DELETE` | `/users/profile/{userId}` | JWT | Delete own profile (or admin) |
| `GET` | `/users` | Admin | List all profiles |
| `GET` | `/users/health` | None | Health check |

### Service Layer

The `UserProfileService` handles business logic:

```java
public UserProfileResponse createProfile(UserProfileRequest request, Long userId) {
    if (userProfileRepository.existsByUserId(userId)) {
        throw new RuntimeException("Profile already exists for user " + userId);
    }

    UserProfile profile = new UserProfile();
    profile.setUserId(userId);
    profile.setFirstName(request.getFirstName());
    profile.setLastName(request.getLastName());
    profile.setCountry(request.getCountry());
    // ... set other fields

    UserProfile saved = userProfileRepository.save(profile);
    return mapToResponse(saved);
}
```

### DTO Pattern

Request and response DTOs separate the API contract from the internal entity:

```
Client Request                 Entity                    Client Response
(UserProfileRequest)    ──▶   (UserProfile)       ──▶   (UserProfileResponse)
                              @Entity                    (no internal IDs exposed)
firstName, lastName           id, userId,                firstName, lastName,
country, city, bio            firstName, ...             country, memberSince, ...
```

---

## Common Module Integration

The User Service depends on the `common` module:

```groovy
// user-service/build.gradle
dependencies {
    implementation project(':common')
}
```

This gives access to shared classes:

- **`ApiResponse<T>`** — wraps all responses in a consistent format
- **`ErrorResponse`** — standardized error payloads
- **`GlobalExceptionHandler`** — `@RestControllerAdvice` that catches exceptions and returns proper HTTP error responses

### How Gradle Resolves Module Dependencies

```
./gradlew :user-service:build
      │
      ▼
  Resolves project(':common')
      │
      ▼
  Builds common module first (common.jar)
      │
      ▼
  Adds common.jar to user-service classpath
      │
      ▼
  Builds user-service (with common classes available)
```

---

## RabbitMQ Readiness

The User Service includes `spring-boot-starter-amqp` in its dependencies:

```groovy
implementation 'org.springframework.boot:spring-boot-starter-amqp'
```

This dependency is not actively used yet, but it prepares the service for future event-driven features:

### Planned Event Flow

```
User Service                         RabbitMQ                       Stats Service
    │                                   │                               │
    │  postcard.sent event              │                               │
    │  ─────────────────────────▶       │                               │
    │                                   │  ─────────────────────────▶   │
    │                                   │       consume event           │
    │                                   │                               │
    │  totalSent++                      │                    calculate  │
    │                                   │                    distances  │
```

When the Postcard Service (future) registers a sent postcard, the User Service will consume the event and increment the `totalSent` / `totalReceived` counters.

> For more on RabbitMQ and event-driven architecture, see the Future Phases section in [TODO.md](../../TODO.md).

---

## Summary

The User Service demonstrates several key microservices patterns:

1. **Database-per-service** — dedicated PostgreSQL instance for profile data
2. **Header-based authorization** — trusting gateway-injected identity headers
3. **Trust boundaries** — gateway validates, services trust internal network
4. **DTO pattern** — separating API contracts from internal entities
5. **Module dependencies** — sharing code via Gradle's `project(':common')`
6. **Event-driven readiness** — AMQP dependency for future async communication
