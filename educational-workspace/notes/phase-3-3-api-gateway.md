# Phase 3.3: API Gateway - Spring Cloud Gateway Explained

## Table of Contents
1. [What is an API Gateway?](#what-is-an-api-gateway)
2. [Spring Cloud Gateway vs Zuul](#spring-cloud-gateway-vs-zuul)
3. [Build Configuration](#build-configuration)
4. [Application Class](#application-class)
5. [Gateway Configuration](#gateway-configuration)
6. [CORS Configuration](#cors-configuration)
7. [How Gateway Works](#how-gateway-works)
8. [Advanced Features](#advanced-features)

---

## What is an API Gateway?

### The Problem: Distributed API Chaos

In a microservices architecture, each service exposes its own API:

```
Frontend → auth-service:8081/auth/register
Frontend → user-service:8082/users/profile
Frontend → postcard-service:8083/postcards/send
```

**Problems**:
1. **Multiple Endpoints**: Frontend must know all service URLs and ports
2. **CORS Complexity**: Each service must configure CORS for the frontend origin
3. **No Central Authentication**: Each service validates JWT tokens independently
4. **Tight Coupling**: Frontend knows internal microservices architecture
5. **No Rate Limiting**: Can't enforce global request limits
6. **Security Risk**: Exposing internal services directly to internet

---

### The Solution: API Gateway Pattern

```
┌──────────────────────────────────────────────────┐
│              Frontend (React/Angular)            │
└────────────────────┬─────────────────────────────┘
                     │ All requests to http://localhost:8080
                     ↓
┌──────────────────────────────────────────────────┐
│                  API Gateway                     │
│                  Port 8080                       │
│                                                   │
│  ┌────────────────────────────────────────────┐ │
│  │  Routing:                                  │ │
│  │  - /api/auth/** → auth-service            │ │
│  │  - /api/users/** → user-service           │ │
│  │  - /api/postcards/** → postcard-service   │ │
│  └────────────────────────────────────────────┘ │
│                                                   │
│  ┌────────────────────────────────────────────┐ │
│  │  Cross-Cutting Concerns:                  │ │
│  │  - CORS handling                          │ │
│  │  - JWT authentication (future)            │ │
│  │  - Rate limiting (future)                 │ │
│  │  - Request logging                        │ │
│  └────────────────────────────────────────────┘ │
└────────────┬─────────────────┬──────────────────┘
             │                 │
             ↓                 ↓
    ┌─────────────┐   ┌─────────────┐
    │Auth Service │   │User Service │
    │   :8081     │   │   :8082     │
    └─────────────┘   └─────────────┘
```

**Benefits**:
1. ✅ **Single Entry Point**: Frontend only knows one URL
2. ✅ **Centralized CORS**: Configure once in gateway
3. ✅ **Service Discovery**: Gateway uses Eureka to find services
4. ✅ **Load Balancing**: Automatically routes to healthy instances
5. ✅ **Decoupling**: Frontend doesn't know internal architecture
6. ✅ **Security**: Can add authentication before routing

---

### API Gateway Patterns

#### Pattern 1: Backend for Frontend (BFF)

Multiple gateways for different clients:
```
Web Gateway → Web-optimized APIs
Mobile Gateway → Mobile-optimized APIs
IoT Gateway → IoT-optimized APIs
```

**Our Approach**: Single gateway for all clients (simpler for MVP).

---

#### Pattern 2: Aggregation

Gateway combines multiple service calls:
```
GET /api/user-dashboard

Gateway:
  1. GET user-service/profile
  2. GET postcard-service/stats
  3. Combine responses → return aggregated JSON
```

**Our Approach**: Simple pass-through routing (no aggregation yet).

---

## Spring Cloud Gateway vs Zuul

### History

**Zuul 1** (Netflix OSS):
- Released 2013
- Synchronous, blocking I/O
- Servlet-based (Spring MVC)

**Spring Cloud Gateway**:
- Released 2017
- Asynchronous, non-blocking I/O
- Reactive, built on Spring WebFlux (Project Reactor)

**Zuul 2** (Netflix):
- Released 2018 (after Spring Cloud Gateway)
- Asynchronous, non-blocking
- Spring Cloud integration discontinued

---

### Comparison

| Feature | Spring Cloud Gateway | Zuul 1 | Zuul 2 |
|---------|----------------------|--------|--------|
| **Architecture** | Reactive (WebFlux) | Servlet (MVC) | Reactive |
| **Performance** | High throughput | Moderate | High throughput |
| **Blocking I/O** | No | Yes | No |
| **Spring Cloud** | First-class support | Deprecated | No support |
| **Active Development** | ✅ Yes | ❌ No | ⚠️ Netflix only |

**Our Choice**: Spring Cloud Gateway (modern, reactive, active support).

---

### Reactive vs Servlet

#### Servlet (Zuul 1 / Spring MVC)

**Thread Model**:
```
Request 1 → Thread 1 (blocks while waiting for auth-service)
Request 2 → Thread 2 (blocks while waiting for user-service)
Request 3 → Thread 3 (blocks)
...
Request 200 → Thread 200 (blocks)
Request 201 → REJECTED (thread pool exhausted)
```

**Limitation**: Thread-per-request model limits scalability.

---

#### Reactive (Spring Cloud Gateway / WebFlux)

**Event Loop Model**:
```
Request 1 → Event Loop (delegates to auth-service, frees up)
Request 2 → Event Loop (delegates to user-service, frees up)
Request 3 → Event Loop (delegates, frees up)
...
Request 1000 → Event Loop (still processing)
```

**Advantage**: Non-blocking I/O, handles more concurrent requests with fewer threads.

**Example**:
```java
// Servlet (blocking)
String response = restTemplate.getForObject("http://auth-service/validate", String.class);
// Thread blocks until response arrives

// Reactive (non-blocking)
Mono<String> response = webClient.get().uri("http://auth-service/validate").retrieve().bodyToMono(String.class);
// Returns immediately, response arrives asynchronously
```

---

## Build Configuration

**File**: [api-gateway/build.gradle](../api-gateway/build.gradle)

```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-gateway'
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-client'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'
    implementation 'org.springframework.boot:spring-boot-starter-data-redis-reactive'
    implementation 'io.jsonwebtoken:jjwt-api:0.12.3'
    runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.3'
    runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.3'
}
```

---

### Dependency 1: Spring Cloud Gateway

```groovy
implementation 'org.springframework.cloud:spring-cloud-starter-gateway'
```

**What it includes**:
```
spring-cloud-starter-gateway
├── spring-cloud-gateway-server       (Core gateway logic)
├── spring-boot-starter-webflux       (Reactive web framework)
├── spring-boot-starter-reactor-netty (Netty server, not Tomcat!)
├── spring-cloud-loadbalancer         (Client-side load balancing)
└── reactor-core                       (Reactive Streams implementation)
```

---

#### spring-cloud-gateway-server

**Key Components**:

1. **RouteLocator**: Defines routing rules
2. **RoutePredicateFactory**: Matches incoming requests (Path, Method, Header predicates)
3. **GatewayFilter**: Modifies requests/responses (StripPrefix, AddRequestHeader)
4. **GlobalFilter**: Applies to all routes (LoadBalancerFilter, NettyRoutingFilter)

---

#### spring-boot-starter-webflux

**Why WebFlux instead of Web (MVC)?**

Spring Cloud Gateway is built on reactive principles:
- Uses Reactor Netty (not Tomcat)
- Non-blocking I/O
- Handles backpressure

**Incompatibility Warning**:
```groovy
// DON'T include both!
implementation 'org.springframework.boot:spring-boot-starter-web'        // Servlet (Tomcat)
implementation 'org.springframework.cloud:spring-cloud-starter-gateway'  // Reactive (Netty)
// These are mutually exclusive!
```

If you include both, Spring Boot will fail to start:
```
Error: Both Spring MVC and WebFlux are present. Only one web framework is supported.
```

---

#### spring-cloud-loadbalancer

Replaces Netflix Ribbon (deprecated).

**What it does**:
- Resolves `lb://service-name` URIs to actual instances
- Round-robin load balancing (default)
- Integrates with Eureka for service discovery

**Example**:
```yaml
uri: lb://auth-service
```

Gateway asks Eureka: "Where is auth-service?"
Eureka responds: "Instances at 8081, 8091, 8092"
LoadBalancer picks: 8081 (round-robin)

---

### Dependency 2: Eureka Client

```groovy
implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-client'
```

**Purpose**: Gateway registers with Eureka and discovers other services.

**How it's used**:
```yaml
uri: lb://auth-service
```

`lb://` protocol triggers Eureka lookup:
1. Gateway has local Eureka registry cache
2. Looks up "auth-service" in cache
3. Finds instances: [localhost:8081, localhost:8091]
4. Load balances to one instance

---

### Dependency 3: Config Client

```groovy
implementation 'org.springframework.cloud:spring-cloud-starter-config'
```

**Purpose**: Gateway fetches configuration from Config Server.

**What it fetches**:
- Port (8080)
- Routes (`/api/auth/** → auth-service`)
- Eureka URL (http://localhost:8761)

---

### Dependency 4: Redis (Reactive)

```groovy
implementation 'org.springframework.boot:spring-boot-starter-data-redis-reactive'
```

**Purpose**: For future features (rate limiting, caching).

**Why Reactive?**
Spring Cloud Gateway is reactive, so we use the reactive Redis client (Lettuce, not Jedis).

**Future Use Cases**:
- **Rate Limiting**: Store request counts in Redis
- **Session Storage**: Distributed sessions
- **Caching**: Cache service responses

**Currently**: Not actively used in Phase 3, but added for future phases.

---

### Dependencies 5-7: JWT Libraries

```groovy
implementation 'io.jsonwebtoken:jjwt-api:0.12.3'
runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.3'
runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.3'
```

**Purpose**: JWT token validation (future feature).

**Future Use Case**:
```java
@Component
public class JwtAuthenticationFilter implements GlobalFilter {
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String token = extractToken(exchange);
        if (isValid(token)) {
            return chain.filter(exchange);  // Continue
        } else {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();  // Reject
        }
    }
}
```

**Currently**: Not implemented in Phase 3.

---

## Application Class

**File**: [api-gateway/src/main/java/com/postcrossing/gateway/GatewayApplication.java](../api-gateway/src/main/java/com/postcrossing/gateway/GatewayApplication.java)

```java
package com.postcrossing.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
```

---

### Minimal Application Class

**Why no @EnableGateway annotation?**

Spring Cloud Gateway uses **auto-configuration**:
1. Detects `spring-cloud-starter-gateway` on classpath
2. Auto-configures gateway beans
3. No explicit annotation needed

**What gets auto-configured**:
- `RouteLocator` (route definitions)
- `RoutePredicateFactory` beans
- `GatewayFilter` beans
- `GlobalFilter` beans
- Netty server

---

## Gateway Configuration

### Local Configuration

**File**: [api-gateway/src/main/resources/application.yml](../api-gateway/src/main/resources/application.yml)

```yaml
spring:
  application:
    name: api-gateway
  cloud:
    config:
      uri: http://localhost:8888
      fail-fast: false
```

**Standard configuration**: Name and Config Server URL.

---

### Remote Configuration

**File**: `~/config-repo/api-gateway.yml` (from Config Server)

```yaml
server:
  port: 8080

spring:
  cloud:
    gateway:
      routes:
        - id: auth-service
          uri: lb://auth-service
          predicates:
            - Path=/api/auth/**
          filters:
            - StripPrefix=1

        - id: user-service
          uri: lb://user-service
          predicates:
            - Path=/api/users/**
          filters:
            - StripPrefix=1

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
```

---

### Line-by-Line Explanation

#### Server Port
```yaml
server:
  port: 8080
```

**Purpose**: Gateway runs on port 8080 (standard HTTP port for applications).

**Why 8080?**
- Conventional port for development web services
- Easy for frontend to call (`http://localhost:8080`)

---

#### Gateway Routes

```yaml
spring:
  cloud:
    gateway:
      routes:
```

**Purpose**: Defines routing rules.

---

##### Route 1: Auth Service

```yaml
- id: auth-service
  uri: lb://auth-service
  predicates:
    - Path=/api/auth/**
  filters:
    - StripPrefix=1
```

**id: auth-service**:
- Unique identifier for this route
- Used in logs and debugging

**uri: lb://auth-service**:
- Destination for matched requests
- `lb://` = Load Balanced (via Eureka)
- `auth-service` = Service name in Eureka registry

**How `lb://` works**:
```
1. Gateway sees: uri: lb://auth-service
2. Gateway asks LoadBalancerFilter: "Resolve auth-service"
3. LoadBalancerFilter queries Eureka cache
4. Eureka cache returns: [localhost:8081, localhost:8091]
5. LoadBalancerFilter picks instance (round-robin)
6. Gateway forwards request to localhost:8081
```

**predicates: - Path=/api/auth/****:
- Matches incoming request path
- `**` is a wildcard (matches multiple path segments)

**Examples**:
```
✅ /api/auth/register → Matches
✅ /api/auth/login → Matches
✅ /api/auth/validate/token → Matches
❌ /api/users/profile → Doesn't match
```

**filters: - StripPrefix=1**:
- Removes the first path segment before forwarding
- `1` = Remove 1 segment

**Example**:
```
Incoming:  POST /api/auth/register
After StripPrefix=1: POST /auth/register
Forwarded to: http://localhost:8081/auth/register
```

**Why strip prefix?**
- Frontend uses `/api/auth/**` (knows it's an API call)
- auth-service doesn't need `/api` (it IS an API)
- Clean separation: `/api` is for gateway, not services

---

##### Route 2: User Service

```yaml
- id: user-service
  uri: lb://user-service
  predicates:
    - Path=/api/users/**
  filters:
    - StripPrefix=1
```

**Same pattern as auth-service**:
```
Incoming:  GET /api/users/profile/123
After StripPrefix=1: GET /users/profile/123
Forwarded to: http://localhost:8082/users/profile/123
```

---

#### Eureka Configuration

```yaml
eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
```

**Purpose**: Gateway registers with Eureka and fetches service registry.

**What Gateway does**:
1. On startup: Registers as "API-GATEWAY" service
2. Every 30s: Fetches updated registry (to discover new service instances)
3. Every 30s: Sends heartbeat to Eureka

---

## CORS Configuration

**File**: [api-gateway/src/main/java/com/postcrossing/gateway/config/CorsConfig.java](../api-gateway/src/main/java/com/postcrossing/gateway/config/CorsConfig.java)

```java
package com.postcrossing.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfig {

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration corsConfig = new CorsConfiguration();
        corsConfig.setAllowedOrigins(List.of("http://localhost:3000", "http://localhost:4200"));
        corsConfig.setMaxAge(3600L);
        corsConfig.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        corsConfig.setAllowedHeaders(List.of("*"));
        corsConfig.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfig);

        return new CorsWebFilter(source);
    }
}
```

---

### What is CORS?

**CORS** (Cross-Origin Resource Sharing) is a security mechanism that allows browsers to make cross-origin requests.

**The Same-Origin Policy**:
Browsers block requests from one origin to another:
```
Frontend: http://localhost:3000 (React)
API: http://localhost:8080 (Gateway)

❌ Browser blocks: Origins don't match (different ports)
```

**CORS Headers** allow cross-origin requests:
```http
# Browser sends preflight request
OPTIONS /api/auth/register HTTP/1.1
Origin: http://localhost:3000

# Server responds with CORS headers
HTTP/1.1 200 OK
Access-Control-Allow-Origin: http://localhost:3000
Access-Control-Allow-Methods: POST, GET, PUT, DELETE
Access-Control-Allow-Headers: *

# Browser allows actual request
POST /api/auth/register HTTP/1.1
```

---

### Line-by-Line Explanation

#### @Configuration
```java
@Configuration
public class CorsConfig {
```

**Purpose**: Marks this class as a Spring configuration class.

**What it does**: Spring scans for `@Bean` methods and registers returned objects as beans.

---

#### CorsWebFilter Bean
```java
@Bean
public CorsWebFilter corsWebFilter() {
```

**Purpose**: Creates a global CORS filter for all routes.

**Why CorsWebFilter (not CorsFilter)?**
- `CorsWebFilter`: Reactive (WebFlux)
- `CorsFilter`: Servlet (MVC)

Spring Cloud Gateway uses WebFlux, so we need the reactive version.

---

#### CorsConfiguration
```java
CorsConfiguration corsConfig = new CorsConfiguration();
```

**Purpose**: Configure CORS rules.

---

##### Allowed Origins
```java
corsConfig.setAllowedOrigins(List.of("http://localhost:3000", "http://localhost:4200"));
```

**Purpose**: Whitelist origins that can make requests.

**Allowed**:
- `http://localhost:3000`: React development server (default port)
- `http://localhost:4200`: Angular development server (default port)

**What this means**:
```
✅ Request from http://localhost:3000 → Allowed
✅ Request from http://localhost:4200 → Allowed
❌ Request from http://evil-site.com → Blocked
```

**Production**: Replace with actual frontend domains:
```java
corsConfig.setAllowedOrigins(List.of("https://postcrossing.com"));
```

**Wildcard** (not recommended for production):
```java
corsConfig.addAllowedOrigin("*");  // Allow all origins (insecure)
```

---

##### Max Age
```java
corsConfig.setMaxAge(3600L);
```

**Purpose**: Cache CORS preflight responses.

**Value**: 3600 seconds (1 hour)

**What it does**:
Browser caches the preflight response for 1 hour. Subsequent requests skip preflight (faster).

**Preflight Request**:
```http
OPTIONS /api/auth/register HTTP/1.1
Origin: http://localhost:3000
Access-Control-Request-Method: POST
Access-Control-Request-Headers: content-type
```

**Preflight Response**:
```http
HTTP/1.1 200 OK
Access-Control-Allow-Origin: http://localhost:3000
Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS
Access-Control-Max-Age: 3600
```

Browser caches this response. Next POST request doesn't send preflight (until 1 hour passes).

---

##### Allowed Methods
```java
corsConfig.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
```

**Purpose**: Whitelist HTTP methods.

**Allowed Methods**:
- GET: Read resources
- POST: Create resources
- PUT: Update resources
- DELETE: Delete resources
- OPTIONS: Preflight requests

**What happens if method not allowed**:
```http
PATCH /api/users/123 HTTP/1.1

HTTP/1.1 403 Forbidden
(PATCH not in allowed methods)
```

---

##### Allowed Headers
```java
corsConfig.setAllowedHeaders(List.of("*"));
```

**Purpose**: Whitelist request headers.

**Value**: `*` (all headers allowed)

**Common Headers**:
- `Content-Type`: application/json
- `Authorization`: Bearer <token>
- `X-Requested-With`: XMLHttpRequest

**More Restrictive** (production):
```java
corsConfig.setAllowedHeaders(List.of("Content-Type", "Authorization"));
```

---

##### Allow Credentials
```java
corsConfig.setAllowCredentials(true);
```

**Purpose**: Allow cookies and authorization headers.

**What it affects**:
- Cookies sent with requests
- Authorization headers with JWT tokens

**Frontend must also enable**:
```javascript
fetch('http://localhost:8080/api/auth/login', {
  method: 'POST',
  credentials: 'include',  // Send cookies
  headers: {
    'Authorization': 'Bearer token'
  }
})
```

**Security Note**:
If `allowCredentials: true`, you can't use `allowedOrigins: "*"`. Must specify exact origins.

---

#### URL-Based Source
```java
UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
source.registerCorsConfiguration("/**", corsConfig);
```

**Purpose**: Apply CORS config to all paths.

**Pattern**: `/**` (matches all routes)

**Example** (path-specific CORS):
```java
source.registerCorsConfiguration("/api/public/**", publicCorsConfig);
source.registerCorsConfiguration("/api/admin/**", restrictedCorsConfig);
```

---

#### Create Filter
```java
return new CorsWebFilter(source);
```

**Purpose**: Create the actual CORS filter bean.

**How it works**:
1. Every request passes through this filter
2. Filter checks CORS rules
3. Adds CORS headers to response
4. Continues to next filter (routing filter)

---

## How Gateway Works

### Complete Request Flow

**Scenario**: Frontend makes login request.

```javascript
// Frontend (React at http://localhost:3000)
fetch('http://localhost:8080/api/auth/login', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ username: 'john_doe', password: 'pass123' })
})
```

---

#### Step 1: Preflight Request (CORS)

**Browser automatically sends**:
```http
OPTIONS /api/auth/login HTTP/1.1
Host: localhost:8080
Origin: http://localhost:3000
Access-Control-Request-Method: POST
Access-Control-Request-Headers: content-type
```

**Gateway responds**:
```http
HTTP/1.1 200 OK
Access-Control-Allow-Origin: http://localhost:3000
Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS
Access-Control-Allow-Headers: *
Access-Control-Max-Age: 3600
```

**Browser approves** actual request.

---

#### Step 2: Actual Request

```http
POST /api/auth/login HTTP/1.1
Host: localhost:8080
Origin: http://localhost:3000
Content-Type: application/json

{"username":"john_doe","password":"pass123"}
```

---

#### Step 3: Route Matching

**Gateway checks routes**:
```yaml
routes:
  - id: auth-service
    predicates:
      - Path=/api/auth/**  ← MATCH!
```

✅ Path `/api/auth/login` matches `/api/auth/**`

---

#### Step 4: Filters Applied

**StripPrefix=1**:
```
Original: POST /api/auth/login
After: POST /auth/login
```

---

#### Step 5: Service Discovery

**LoadBalancer resolves `lb://auth-service`**:
```
1. Query local Eureka cache
2. Find instances: [localhost:8081, localhost:8091]
3. Round-robin pick: localhost:8081
```

---

#### Step 6: Forward Request

**Gateway forwards to auth-service**:
```http
POST http://localhost:8081/auth/login HTTP/1.1
Content-Type: application/json

{"username":"john_doe","password":"pass123"}
```

---

#### Step 7: auth-service Processes

```java
@PostMapping("/auth/login")
public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
    // Validate credentials, generate JWT, return response
}
```

---

#### Step 8: Response Flows Back

**auth-service → Gateway**:
```http
HTTP/1.1 200 OK
Content-Type: application/json

{"token":"eyJhbGc...","username":"john_doe"}
```

**Gateway → Frontend** (adds CORS headers):
```http
HTTP/1.1 200 OK
Access-Control-Allow-Origin: http://localhost:3000
Content-Type: application/json

{"token":"eyJhbGc...","username":"john_doe"}
```

---

## Advanced Features

### 1. Custom Filters

Create custom filters to modify requests/responses.

**Example**: Add custom header to all requests.

```java
@Component
public class AddRequestHeaderFilter implements GlobalFilter {
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        exchange.getRequest().mutate()
            .header("X-Gateway-Version", "1.0")
            .build();
        return chain.filter(exchange);
    }
}
```

---

### 2. Circuit Breaker (Future)

Use Resilience4j for fault tolerance.

**Configuration**:
```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: auth-service
          uri: lb://auth-service
          predicates:
            - Path=/api/auth/**
          filters:
            - name: CircuitBreaker
              args:
                name: authServiceCircuitBreaker
                fallbackUri: forward:/fallback/auth
```

**When auth-service is down**:
```
1. Request to /api/auth/login
2. Circuit breaker detects repeated failures
3. Opens circuit (stops forwarding)
4. Routes to fallback: /fallback/auth
5. Returns cached response or error message
```

---

### 3. Rate Limiting (Future)

Limit requests per user.

**Configuration**:
```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: auth-service
          filters:
            - name: RequestRateLimiter
              args:
                redis-rate-limiter.replenishRate: 10  # Requests per second
                redis-rate-limiter.burstCapacity: 20
```

**Behavior**:
```
User makes 15 requests/second
→ 10 allowed, 5 rejected with 429 Too Many Requests
```

---

### 4. JWT Authentication Filter (Future)

Validate JWT tokens before routing.

```java
@Component
public class JwtAuthenticationFilter implements GlobalFilter {
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String token = exchange.getRequest().getHeaders().getFirst("Authorization");

        if (token == null || !isValidToken(token)) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }

        return chain.filter(exchange);
    }
}
```

**Flow**:
```
1. Frontend sends: Authorization: Bearer <token>
2. Gateway validates token
3. If valid: Forward to service
4. If invalid: Return 401 Unauthorized (don't forward)
```

---

## Summary

API Gateway provides:

1. **Single Entry Point**: All API requests go through one URL (localhost:8080)
2. **Routing**: Routes requests to appropriate microservices
3. **Service Discovery**: Uses Eureka to find service instances
4. **Load Balancing**: Distributes requests across healthy instances
5. **CORS Handling**: Centralized CORS configuration
6. **Path Transformation**: StripPrefix removes `/api` before forwarding

**Key Components**:
- **Spring Cloud Gateway**: Reactive gateway built on WebFlux
- **RouteLocator**: Defines routing rules (predicates, filters, URIs)
- **LoadBalancer**: Resolves `lb://service-name` using Eureka
- **CorsWebFilter**: Handles CORS for all routes

**Configuration**:
- **Routes**: Define in Config Server (`~/config-repo/api-gateway.yml`)
- **CORS**: Define in Java config (`CorsConfig.java`)
- **Predicates**: Match requests (Path, Method, Header)
- **Filters**: Modify requests (StripPrefix, AddHeader)

**Benefits**:
- ✅ Decouples frontend from microservices
- ✅ Enables horizontal scaling (load balancing)
- ✅ Simplifies frontend (one URL, one CORS config)
- ✅ Foundation for cross-cutting concerns (auth, rate limiting)

Next, we'll explore **Phase 4: Auth Service** with Spring Security and JWT authentication.
