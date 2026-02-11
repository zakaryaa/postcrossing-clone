# Phase 3: Infrastructure Services & Spring Cloud

## Table of Contents
1. [Introduction](#introduction)
2. [What is Spring Cloud?](#what-is-spring-cloud)
3. [The 12-Factor App Methodology](#the-12-factor-app-methodology)
4. [Infrastructure Services Overview](#infrastructure-services-overview)
5. [Service Interaction Flow](#service-interaction-flow)
6. [Why These Three Services?](#why-these-three-services)

---

## Introduction

Phase 3 implements the **infrastructure layer** of our microservices architecture. These are not business services (they don't handle users or postcards), but rather **enabling services** that make the microservices architecture work.

### The Three Infrastructure Services

1. **Config Server** (Port 8888): Centralized configuration management
2. **Eureka Server** (Port 8761): Service discovery and registration
3. **API Gateway** (Port 8080): Single entry point and routing

These three services form the backbone of our microservices ecosystem.

---

## What is Spring Cloud?

### Definition

**Spring Cloud** is a suite of tools for building distributed systems and microservices. It provides solutions to common patterns in distributed systems:

- Configuration management
- Service discovery
- Circuit breakers
- Distributed tracing
- API gateways

### Spring Cloud vs Spring Boot

| Spring Boot | Spring Cloud |
|-------------|--------------|
| Framework for building **individual** applications | Framework for building **distributed** systems |
| Focuses on auto-configuration and convention | Focuses on microservices patterns |
| Examples: Web servers, databases, security | Examples: Service discovery, config servers, load balancing |
| Independent applications | Coordinated applications |

### Spring Cloud Netflix

Our project uses **Spring Cloud Netflix** components:

- **Eureka**: Service discovery (originally built by Netflix)
- **Ribbon**: Client-side load balancing (deprecated, replaced by Spring Cloud LoadBalancer)
- **Hystrix**: Circuit breaker (deprecated, replaced by Resilience4j)

**Historical Context**:
Netflix pioneered microservices architecture and open-sourced their tools. Spring Cloud integrated these tools into the Spring ecosystem.

### Spring Cloud Version

```groovy
springCloudVersion = '2023.0.0'  // Codename: "Leyton"
```

**Spring Cloud Release Train**:
Spring Cloud uses codenames (London, 2020.0.x → Leyton, 2023.0.x) to manage compatibility across multiple projects.

---

## The 12-Factor App Methodology

Before diving into implementation, it's important to understand the principles guiding our architecture.

### What is 12-Factor?

Created by Heroku, the **12-Factor App** is a methodology for building software-as-a-service applications that:
- Use declarative formats for setup automation
- Have a clean contract with the underlying operating system
- Are suitable for deployment on modern cloud platforms
- Minimize divergence between development and production
- Can scale up without significant changes

### Relevant Factors for Our Infrastructure

#### Factor III: Config
**"Store config in the environment"**

**Problem**: Hardcoded configuration makes apps inflexible.

**Solution**: Config Server
- Stores configuration in Git (external to code)
- Different configs for dev, staging, production
- Update config without redeploying code

**Example**:
```yaml
# auth-service.yml (in Config Server)
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/auth_db  # Dev
    # Production would use different URL
```

---

#### Factor IV: Backing Services
**"Treat backing services as attached resources"**

**Problem**: Tightly coupled to specific databases or message queues.

**Solution**: Service Discovery (Eureka)
- Services discover dependencies dynamically
- Easy to swap PostgreSQL instances
- Location transparency (don't hardcode URLs)

**Example**:
```java
// Instead of: http://localhost:8081/auth/validate
// Use: http://auth-service/auth/validate
// Eureka resolves 'auth-service' to actual IP:port
```

---

#### Factor VII: Port Binding
**"Export services via port binding"**

**Implementation**: Each service binds to its own port
- Config Server: 8888
- Eureka: 8761
- API Gateway: 8080
- Auth Service: 8081
- User Service: 8082

**Why it matters**:
- Services are self-contained (embedded Tomcat)
- No external web server needed
- Easy to run multiple instances on different ports

---

#### Factor VIII: Concurrency
**"Scale out via the process model"**

**Problem**: Vertical scaling (bigger server) has limits.

**Solution**: Horizontal scaling (more instances)
- Run multiple instances of auth-service
- Eureka tracks all instances
- API Gateway load-balances across them

**Example**:
```bash
# Start 3 instances of auth-service
./gradlew :auth-service:bootRun --args='--server.port=8081'
./gradlew :auth-service:bootRun --args='--server.port=8091'
./gradlew :auth-service:bootRun --args='--server.port=8092'

# Eureka sees all 3, Gateway routes to any of them
```

---

## Infrastructure Services Overview

### Architecture Diagram

```
┌─────────────────────────────────────────────────────────┐
│                     Client (Frontend)                    │
│              (React, Angular, Mobile App)                │
└────────────────────┬────────────────────────────────────┘
                     │ HTTP Requests
                     │ (POST /api/auth/login)
                     ↓
┌─────────────────────────────────────────────────────────┐
│                    API Gateway :8080                     │
│  - Single entry point                                    │
│  - Routes requests to services                           │
│  - CORS handling                                         │
│  - (Future: JWT validation, rate limiting)               │
└────────────┬────────────────┬───────────────────────────┘
             │                │
             │ Discovers      │ Routes to
             │ services       │ services
             ↓                ↓
┌───────────────────┐  ┌──────────────────┐
│  Eureka Server    │  │  Auth Service    │
│      :8761        │←─│      :8081       │
│  - Service        │  │  User Service    │
│    Registry       │←─│      :8082       │
└────────┬──────────┘  └────────┬─────────┘
         │                      │
         │ Registers            │ Fetches config
         │                      ↓
         │             ┌──────────────────┐
         └────────────→│  Config Server   │
                       │      :8888       │
                       │  - Centralized   │
                       │    Configuration │
                       └────────┬─────────┘
                                │
                                │ Reads from
                                ↓
                       ┌──────────────────┐
                       │   Git Repository │
                       │  ~/config-repo/  │
                       │  - eureka.yml    │
                       │  - auth.yml      │
                       │  - gateway.yml   │
                       └──────────────────┘
```

---

### Startup Sequence (Critical!)

The order in which services start matters:

```
1. Config Server (8888)
   ↓ (must be running first)
2. Eureka Server (8761)
   ↓ (fetches config from Config Server)
3. Business Services (auth, user)
   ↓ (fetch config and register with Eureka)
4. API Gateway (8080)
   ↓ (fetches config, registers with Eureka, discovers services)
5. System Ready
```

**Why this order?**

**Config Server First**:
- All other services fetch configuration from it
- If Config Server is down, other services can't start

**Eureka Second**:
- Needs to be running before services try to register
- API Gateway needs Eureka to discover services

**Business Services Third**:
- Can now register with Eureka
- Don't serve requests until registered

**API Gateway Last**:
- Needs to discover services before routing
- Acts as the entry point, should start last

---

## Service Interaction Flow

Let's walk through a complete request flow.

### Scenario: User Registration

**Request**: `POST /api/auth/register`

```json
{
  "username": "john_doe",
  "email": "john@example.com",
  "password": "SecurePass123"
}
```

### Step-by-Step Flow

#### 1. Client Sends Request
```
Frontend → API Gateway (localhost:8080)
POST /api/auth/register
```

**Why not directly to auth-service?**
- Client doesn't know auth-service's port (8081)
- API Gateway provides a single entry point
- Enables CORS, future authentication, rate limiting

---

#### 2. API Gateway Routes Request

**Gateway Logic**:
```yaml
# In gateway configuration
routes:
  - id: auth-service
    uri: lb://auth-service  # 'lb' = load balanced
    predicates:
      - Path=/api/auth/**
```

**What happens**:
1. Gateway sees path `/api/auth/register`
2. Matches predicate `Path=/api/auth/**`
3. Routes to `lb://auth-service`
4. `lb://` triggers Eureka lookup

---

#### 3. Service Discovery

**Gateway asks Eureka**:
```
Gateway → Eureka: "Where is 'auth-service'?"
Eureka → Gateway: "auth-service is at localhost:8081"
```

**Eureka's Registry**:
```json
{
  "applications": {
    "auth-service": [
      {"instanceId": "localhost:auth-service:8081", "status": "UP"}
    ],
    "user-service": [
      {"instanceId": "localhost:user-service:8082", "status": "UP"}
    ]
  }
}
```

---

#### 4. Gateway Forwards Request

```
API Gateway → Auth Service (localhost:8081)
POST /auth/register  (note: /api removed)
```

**Path Transformation**:
- Client sends: `/api/auth/register`
- Gateway routes to: `/auth/register`
- The `/api` prefix is for the gateway; services don't see it

---

#### 5. Auth Service Processes Request

```java
@PostMapping("/auth/register")
public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
    // 1. Validate input (Spring Validation)
    // 2. Check if username exists
    // 3. Hash password (BCrypt)
    // 4. Save user to PostgreSQL
    // 5. Generate JWT token
    // 6. Return response
}
```

---

#### 6. Response Flows Back

```
Auth Service → API Gateway
{
  "success": true,
  "message": "Registration successful",
  "data": {
    "token": "eyJhbGc...",
    "username": "john_doe"
  }
}

API Gateway → Client
(same response, with CORS headers added)
```

---

### Configuration Fetch Flow

When **auth-service** starts:

```
1. Auth Service starts
   ↓
2. Reads application.yml
   spring:
     config:
       import: optional:configserver:http://localhost:8888
   ↓
3. Connects to Config Server (8888)
   ↓
4. Config Server reads ~/config-repo/auth-service.yml
   ↓
5. Returns configuration (database URL, JWT secret, etc.)
   ↓
6. Auth Service applies configuration
   ↓
7. Registers with Eureka
   eureka:
     client:
       service-url:
         defaultZone: http://localhost:8761/eureka
   ↓
8. Auth Service is ready
```

---

## Why These Three Services?

### Problem: Distributed System Complexity

Microservices solve scalability but introduce complexity:

| Challenge | Without Infrastructure | With Infrastructure |
|-----------|------------------------|---------------------|
| **Configuration** | Hardcoded in each service, inconsistent | Config Server: centralized, versioned |
| **Service Location** | Hardcoded IPs/ports, brittle | Eureka: dynamic discovery |
| **API Chaos** | Clients know all service endpoints | API Gateway: single entry point |
| **Scaling** | Manual load balancing | Eureka + Gateway: automatic load balancing |
| **Monitoring** | Per-service health checks | Eureka: centralized service health |

---

### 1. Config Server: Why?

**Problem**: Each service has different configs for dev, staging, production.

**Without Config Server**:
```yaml
# auth-service/src/main/resources/application-dev.yml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/auth_db

# auth-service/src/main/resources/application-prod.yml
spring:
  datasource:
    url: jdbc:postgresql://prod-db.company.com:5432/auth_db
```

**Issues**:
- Config bundled in JAR (need rebuild to change)
- Secrets in source code (security risk)
- No config versioning
- Can't update config dynamically

**With Config Server**:
```yaml
# Git repo: config-repo/auth-service-dev.yml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/auth_db

# Git repo: config-repo/auth-service-prod.yml
spring:
  datasource:
    url: jdbc:postgresql://prod-db.company.com:5432/auth_db
```

**Benefits**:
- ✅ Config separate from code
- ✅ Git history (audit trail)
- ✅ Refresh config without restart (with `/actuator/refresh`)
- ✅ Encrypt secrets (Spring Cloud Config encryption)

---

### 2. Eureka Server: Why?

**Problem**: Services need to find each other.

**Without Eureka**:
```java
// Gateway has hardcoded URLs
String authServiceUrl = "http://localhost:8081";
restTemplate.postForEntity(authServiceUrl + "/auth/register", request, Response.class);
```

**Issues**:
- Can't scale (what if we run 3 instances of auth-service?)
- Hardcoded ports (what if port 8081 is unavailable?)
- No health checking (what if auth-service crashes?)
- Manual load balancing

**With Eureka**:
```java
// Gateway uses service name
String authServiceUrl = "http://auth-service";  // Eureka resolves this
restTemplate.postForEntity(authServiceUrl + "/auth/register", request, Response.class);
```

**Benefits**:
- ✅ Dynamic service discovery
- ✅ Automatic load balancing (if multiple instances)
- ✅ Health checking (removes dead instances)
- ✅ Location transparency (service name, not IP/port)

---

### 3. API Gateway: Why?

**Problem**: Clients need a single, stable entry point.

**Without API Gateway**:
```javascript
// Frontend has to know all service ports
fetch('http://localhost:8081/auth/register')  // Auth
fetch('http://localhost:8082/users/profile')  // User
fetch('http://localhost:8083/postcards')      // Postcard
```

**Issues**:
- Multiple origins (CORS complexity)
- Client knows internal architecture (coupling)
- No central authentication (each service validates JWT)
- Hard to add cross-cutting concerns (logging, rate limiting)

**With API Gateway**:
```javascript
// Frontend only knows gateway
fetch('http://localhost:8080/api/auth/register')
fetch('http://localhost:8080/api/users/profile')
fetch('http://localhost:8080/api/postcards')
```

**Benefits**:
- ✅ Single entry point
- ✅ Centralized CORS
- ✅ Future: JWT validation once (not per service)
- ✅ Routing logic hidden from clients
- ✅ Easy to add rate limiting, caching, etc.

---

## The Netflix Stack (Historical Context)

### Why Netflix?

In the early 2010s, Netflix migrated from a monolithic application to microservices. They open-sourced their tools, which became **Spring Cloud Netflix**.

### Netflix OSS Components

| Component | Purpose | Status |
|-----------|---------|--------|
| Eureka | Service discovery | ✅ Active |
| Ribbon | Client-side load balancing | ❌ Deprecated (Spring Cloud LoadBalancer) |
| Hystrix | Circuit breaker | ❌ Deprecated (Resilience4j) |
| Zuul | API Gateway | ❌ Deprecated (Spring Cloud Gateway) |

**Our Choices**:
- ✅ Eureka: Still the best service discovery solution
- ✅ Spring Cloud Gateway: Modern replacement for Zuul
- Future: Resilience4j for circuit breakers (not Hystrix)

---

## Design Decisions

### 1. Why Git-Backed Config Server?

**Alternatives**:
- File system
- Database
- Vault (HashiCorp)

**Why Git?**
- ✅ Version control (see config history)
- ✅ Familiar workflow (git commit, git push)
- ✅ Collaboration (pull requests for config changes)
- ✅ Rollback (git revert)
- ✅ Branching (feature/config-update)

---

### 2. Why Eureka Over Consul or Zookeeper?

| Feature | Eureka | Consul | Zookeeper |
|---------|--------|--------|-----------|
| Spring Integration | Native | Requires adapter | Requires adapter |
| AP vs CP | AP (Availability) | CP (Consistency) | CP (Consistency) |
| Health Checks | Built-in | Built-in | Manual |
| Learning Curve | Easy | Medium | Hard |

**CAP Theorem**:
- **Eureka (AP)**: Prefers availability over consistency (service registry might be slightly stale, but always available)
- **Consul/Zookeeper (CP)**: Prefer consistency (service registry is always accurate, but might be unavailable during network partitions)

**For our use case**: Eureka's AP model is better (it's okay if service registry is slightly out of date).

---

### 3. Why Spring Cloud Gateway Over Zuul?

| Feature | Spring Cloud Gateway | Zuul 1 |
|---------|----------------------|--------|
| Reactive | Yes (WebFlux) | No (Servlet) |
| Non-blocking | Yes | No |
| Performance | Higher throughput | Lower throughput |
| Modern | Active development | Deprecated |

**Spring Cloud Gateway** uses **Spring WebFlux** (reactive, non-blocking), making it more efficient for high-traffic scenarios.

---

## Common Patterns

### Pattern 1: Client-Side Service Discovery

```
Client → Eureka: "Where is auth-service?"
Eureka → Client: "localhost:8081"
Client → Auth Service (localhost:8081)
```

**Advantages**:
- Client controls load balancing
- No extra network hop

**Disadvantages**:
- Client must implement service discovery logic

---

### Pattern 2: Server-Side Service Discovery (Our Approach)

```
Client → API Gateway
API Gateway → Eureka: "Where is auth-service?"
Eureka → API Gateway: "localhost:8081"
API Gateway → Auth Service (localhost:8081)
```

**Advantages**:
- Client is simple (just calls gateway)
- Centralized routing logic

**Disadvantages**:
- Extra network hop (gateway)

**Our choice**: Server-side discovery via API Gateway for simplicity.

---

## Summary

Phase 3 builds the infrastructure foundation:

1. **Config Server**: Centralized, versioned configuration in Git
2. **Eureka Server**: Dynamic service discovery and health monitoring
3. **API Gateway**: Single entry point with routing and CORS

**Key Concepts**:
- 12-Factor App principles
- Service discovery (client-side vs server-side)
- Spring Cloud Netflix
- CAP theorem (AP vs CP)

**Benefits**:
- ✅ Scalability (easy to add service instances)
- ✅ Resilience (health checks, automatic failover)
- ✅ Maintainability (centralized config, clear architecture)
- ✅ Developer experience (simple client integration)

Next, we'll dive deep into each infrastructure service:
- Phase 3.1: Config Server implementation
- Phase 3.2: Eureka Server implementation
- Phase 3.3: API Gateway implementation
