# Phase 10: Documentation & Monitoring

## Table of Contents
1. [Introduction](#introduction)
2. [Springdoc OpenAPI](#springdoc-openapi)
3. [Spring Boot Actuator](#spring-boot-actuator)
4. [Logging Configuration](#logging-configuration)
5. [Actuator Metrics & Micrometer](#actuator-metrics--micrometer)

---

## Introduction

In a monolithic application, you have one application to monitor, one set of logs to read, and one API to document. In a microservices architecture, these concerns multiply — every service needs its own documentation, health checks, and logging.

Phase 10 adds:

- **Springdoc OpenAPI** — interactive API documentation (Swagger UI) for each business service
- **Spring Boot Actuator** — production-ready health checks, metrics, and environment info
- **Logging configuration** — structured, per-service log levels

### Why Observability Matters

```
Monolith:                          Microservices:
─────────                          ──────────────
1 app to monitor                   5+ services to monitor
1 log file                         5+ log files
1 health check                     5+ health endpoints
"Where did it fail?"               "WHICH service failed? WHY?"
Simple                             Needs tooling
```

---

## Springdoc OpenAPI

### What is OpenAPI?

**OpenAPI** (formerly known as Swagger) is a specification for describing REST APIs. An OpenAPI document is a JSON or YAML file that describes:

- Available endpoints and HTTP methods
- Request/response schemas (DTOs)
- Authentication requirements
- Error responses

**Swagger UI** is a web interface that renders an OpenAPI document as interactive, browsable API documentation.

### Springdoc vs SpringFox

| Feature | SpringFox | Springdoc |
|---------|----------|-----------|
| **Spring Boot 3 support** | ❌ No | ✅ Yes |
| **Maintenance** | Abandoned since 2020 | Actively maintained |
| **Spec version** | OpenAPI 2.0 (Swagger) | OpenAPI 3.0+ |
| **Auto-configuration** | Manual setup | Spring Boot starter |
| **Dependency** | `springfox-boot-starter` | `springdoc-openapi-starter-webmvc-ui` |

SpringFox was the standard for Spring Boot 2.x but is not compatible with Spring Boot 3. Springdoc is the modern replacement.

### Dependency

```groovy
// auth-service/build.gradle and user-service/build.gradle
implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:2.3.0'
```

The `webmvc-ui` variant is for traditional Spring MVC services. For reactive services (like the API Gateway which uses Spring WebFlux), you would use `springdoc-openapi-starter-webflux-ui` instead.

### OpenAPI Configuration

Each service has an `OpenApiConfig.java` that defines API metadata and security:

```java
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI authServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Auth Service API")
                        .description("Authentication and identity management")
                        .version("1.0.0"))
                .addSecurityItem(new SecurityRequirement()
                        .addList("Bearer Authentication"))
                .components(new Components()
                        .addSecuritySchemes("Bearer Authentication",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .bearerFormat("JWT")
                                        .scheme("bearer")));
    }
}
```

### How Auto-Discovery Works

Springdoc automatically scans for:

1. `@RestController` classes → becomes API groups
2. `@GetMapping`, `@PostMapping`, etc. → becomes endpoints
3. `@RequestBody` DTOs → becomes request schemas
4. Return types → becomes response schemas
5. `@RequestParam`, `@PathVariable` → becomes parameters

```
Springdoc Auto-Discovery:

@RestController
@RequestMapping("/auth")           ──▶  Tag: "auth-controller"
class AuthController {

  @PostMapping("/register")        ──▶  POST /auth/register
  AuthResponse register(
    @RequestBody RegisterRequest   ──▶  Request body schema
  ) { ... }                        ──▶  Response schema: AuthResponse
}
```

### Spring Security Integration

Swagger UI endpoints must be permitted in Spring Security:

```java
// SecurityConfig.java
.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
```

Without this, Spring Security returns 401 for Swagger UI requests.

### Accessing Swagger UI

| Service | Swagger UI | OpenAPI JSON |
|---------|-----------|--------------|
| Auth Service | http://localhost:8081/swagger-ui.html | http://localhost:8081/v3/api-docs |
| User Service | http://localhost:8082/swagger-ui.html | http://localhost:8082/v3/api-docs |

### Using the JWT Lock Icon

The Swagger UI shows a lock icon because we configured `Bearer Authentication`:

```
1. Click the 🔓 "Authorize" button
2. Enter: Bearer eyJhbGciOi...  (your JWT token)
3. Click "Authorize"
4. All subsequent "Try it out" requests include the token
```

---

## Spring Boot Actuator

### What is Actuator?

**Spring Boot Actuator** adds production-ready features to your application — health checks, metrics, environment info — exposed as HTTP endpoints under `/actuator`.

```groovy
// All business services
implementation 'org.springframework.boot:spring-boot-starter-actuator'
```

### Available Endpoints

| Endpoint | Description | Enabled by Default |
|----------|-------------|-------------------|
| `/actuator/health` | Application health status | ✅ Yes |
| `/actuator/info` | Application info | ✅ Yes |
| `/actuator/metrics` | JVM, HTTP, DB metrics | Exposed only |
| `/actuator/env` | Environment properties | Exposed only |
| `/actuator/beans` | All Spring beans | No |
| `/actuator/mappings` | All @RequestMapping paths | No |
| `/actuator/gateway/routes` | Gateway route definitions | Gateway only |

### Configuration

Actuator endpoints are configured in the config repo:

```yaml
# ~/config-repo/auth-service.yml
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,env    # Which endpoints to expose
  endpoint:
    health:
      show-details: when-authorized          # Show component details for auth users
```

### Health Endpoint

```bash
curl http://localhost:8081/actuator/health
```

```json
{
  "status": "UP",
  "components": {
    "db": {
      "status": "UP",
      "details": {
        "database": "PostgreSQL",
        "validationQuery": "isValid()"
      }
    },
    "discoveryComposite": {
      "status": "UP",
      "components": {
        "eureka": { "status": "UP" }
      }
    },
    "diskSpace": {
      "status": "UP"
    }
  }
}
```

Actuator auto-detects components (database, Eureka, disk) and reports their health. If any component is `DOWN`, the overall status becomes `DOWN`.

### Health Indicator Architecture

```
/actuator/health
    │
    ├──▶ DataSourceHealthIndicator     → Checks DB connection
    ├──▶ DiskSpaceHealthIndicator      → Checks available disk space
    ├──▶ EurekaHealthIndicator         → Checks Eureka connection
    └──▶ (custom indicators)           → You can add your own
    │
    ▼
  Aggregate: ALL UP → "UP"
             ANY DOWN → "DOWN"
```

### Gateway-Specific Actuator

The API Gateway exposes a special actuator endpoint for route inspection:

```yaml
# ~/config-repo/api-gateway.yml
management:
  endpoint:
    gateway:
      enabled: true
```

```bash
curl http://localhost:8080/actuator/gateway/routes
```

This returns all configured routes, predicates, and filters — useful for debugging routing issues.

### JWT Filter Passthrough

The API Gateway's JWT filter is configured to allow actuator endpoints through without authentication:

```java
private static final List<String> OPEN_ENDPOINTS = List.of(
    "/auth/register",
    "/auth/login",
    "/auth/health",
    "/users/health",
    "/actuator"        // ← Actuator endpoints bypass JWT validation
);
```

---

## Logging Configuration

### SLF4J + Logback

Spring Boot uses **SLF4J** as the logging facade and **Logback** as the implementation. This is included automatically — no extra dependencies needed.

```
Application code
    │
    ▼
  SLF4J (facade / API)
    │
    ▼
  Logback (implementation)
    │
    ▼
  Console / File output
```

### Log Levels

| Level | Purpose | Example |
|-------|---------|---------|
| `TRACE` | Very detailed debugging | Method entry/exit |
| `DEBUG` | Debugging information | SQL queries, variable values |
| `INFO` | Normal operation | Service started, request processed |
| `WARN` | Potential issues | Deprecated API usage, retry attempts |
| `ERROR` | Failures | Database connection lost, unhandled exception |

Each level includes all levels above it: `DEBUG` includes `INFO`, `WARN`, and `ERROR`.

### Per-Package Configuration

Logging levels are configured in the config repo for each service:

```yaml
# ~/config-repo/auth-service.yml
logging:
  level:
    root: INFO                          # Default for all packages
    com.postcrossing.auth: DEBUG        # Our code: verbose
    org.springframework.security: INFO  # Security framework: normal
    org.hibernate.SQL: DEBUG            # Show SQL queries
```

### Why Different Levels for Different Packages?

| Package | Level | Reason |
|---------|-------|--------|
| `com.postcrossing.*` | DEBUG | See detailed app behavior during development |
| `org.springframework.*` | INFO | Framework internals are too verbose at DEBUG |
| `org.hibernate.SQL` | DEBUG | See actual SQL queries JPA generates |
| `root` | INFO | Catch-all for third-party libraries |

In production, you'd set everything to `INFO` or `WARN` to reduce log volume.

### Log Output Format

Spring Boot's default log format:

```
2024-01-15T10:23:45.123+00:00  INFO 12345 --- [auth-service] [main] c.p.auth.AuthServiceApplication : Started AuthServiceApplication in 5.2 seconds
│                                │    │        │               │      │                                  │
│                                │    │        │               │      │                                  └── Message
│                                │    │        │               │      └── Logger name (class)
│                                │    │        │               └── Thread name
│                                │    │        └── Application name
│                                │    └── Process ID
│                                └── Log level
└── Timestamp
```

---

## Actuator Metrics & Micrometer

### What is Micrometer?

**Micrometer** is the metrics facade for Spring Boot (similar to how SLF4J is the logging facade). It collects metrics and can export them to various monitoring systems.

```
Application
    │
    ▼
  Micrometer (facade)
    │
    ├──▶ Prometheus export
    ├──▶ Datadog export
    ├──▶ CloudWatch export
    └──▶ In-memory (Actuator)   ← Our current setup
```

### Built-in Metrics

Spring Boot automatically collects:

| Category | Example Metrics |
|----------|----------------|
| **JVM** | `jvm.memory.used`, `jvm.threads.live`, `jvm.gc.pause` |
| **HTTP** | `http.server.requests` (count, sum, max per endpoint) |
| **Database** | `hikaricp.connections.active`, `hikaricp.connections.idle` |
| **System** | `system.cpu.usage`, `process.uptime` |

### Querying Metrics

```bash
# List all available metrics
curl http://localhost:8081/actuator/metrics
# Returns: {"names": ["jvm.memory.used", "http.server.requests", ...]}

# Get a specific metric
curl http://localhost:8081/actuator/metrics/jvm.memory.used
# Returns: {"name":"jvm.memory.used","measurements":[{"statistic":"VALUE","value":1.234E8}]}

# Get HTTP request metrics with tags
curl 'http://localhost:8081/actuator/metrics/http.server.requests?tag=uri:/auth/login'
# Returns: count, total time, max time for login endpoint
```

### Metrics Architecture

```
HTTP Request
    │
    ▼
Spring MVC / WebFlux
    │
    ├──▶ Micrometer Timer     records: count, totalTime, max
    │     (auto-instrumented)
    ▼
Controller → Service → Repository → Database
                                        │
                                        ├──▶ HikariCP metrics  records: active, idle, pending
                                        │     (auto-instrumented)
                                        ▼
                                    JVM Runtime
                                        │
                                        └──▶ JVM metrics  records: memory, threads, GC
```

### Future: External Monitoring

Currently, metrics are only available via the `/actuator/metrics` endpoint. In production, you'd export metrics to a monitoring system:

- **Prometheus + Grafana** — add `micrometer-registry-prometheus` dependency
- **Datadog** — add `micrometer-registry-datadog`
- **AWS CloudWatch** — add `micrometer-registry-cloudwatch2`

This is planned for Phase 13 (Advanced Features).

---

## Summary

Phase 10 adds observability and documentation to the microservices:

1. **Springdoc OpenAPI** — auto-generated, interactive API docs with JWT support
2. **Spring Boot Actuator** — health checks, metrics, environment inspection
3. **Logging** — per-package log levels configured in the centralized config repo
4. **Micrometer metrics** — JVM, HTTP, and database metrics available via REST endpoints

These tools transform the system from "it works on my machine" to "I can see exactly what's happening in every service."
