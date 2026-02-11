# Phase 3.2: Eureka Server - Service Discovery Explained

## Table of Contents
1. [What is Service Discovery?](#what-is-service-discovery)
2. [Netflix Eureka](#netflix-eureka)
3. [Build Configuration](#build-configuration)
4. [Application Class](#application-class)
5. [Application Configuration](#application-configuration)
6. [Eureka Server Configuration](#eureka-server-configuration)
7. [How Eureka Works](#how-eureka-works)
8. [Eureka Dashboard](#eureka-dashboard)
9. [Client Registration](#client-registration)

---

## What is Service Discovery?

### The Problem: Dynamic Service Locations

In a microservices architecture, services need to communicate with each other. But how does one service find another?

**Traditional Approach** (Hardcoded URLs):
```java
// In API Gateway
String authServiceUrl = "http://localhost:8081";
restTemplate.get(authServiceUrl + "/auth/validate");
```

**Problems**:
1. **Static Configuration**: Port 8081 is hardcoded
2. **No Scalability**: What if we run 3 instances of auth-service?
3. **No Failover**: If port 8081 crashes, gateway doesn't know about backup instances
4. **Manual Load Balancing**: Need to manually distribute requests
5. **Environment-Specific**: Different URLs for dev/staging/prod

---

### The Solution: Service Discovery

**Service Discovery** is a pattern where services:
1. **Register** themselves with a central registry on startup
2. **Discover** other services by querying the registry
3. **Deregister** themselves on shutdown

```
┌─────────────────────────────────────────────────┐
│            Service Registry                     │
│              (Eureka Server)                    │
│                                                  │
│  auth-service:                                  │
│    - Instance 1: localhost:8081 (UP)           │
│    - Instance 2: localhost:8091 (UP)           │
│    - Instance 3: localhost:8092 (DOWN)         │
│                                                  │
│  user-service:                                  │
│    - Instance 1: localhost:8082 (UP)           │
└────────┬────────────────────────┬───────────────┘
         ↑ Register               ↓ Discover
    ┌────┴─────┐           ┌──────┴──────┐
    │  Auth    │           │ API Gateway │
    │ Service  │           │             │
    └──────────┘           └─────────────┘
```

---

### Service Discovery Patterns

#### 1. Client-Side Discovery

```
Client → Service Registry: "Where is auth-service?"
Service Registry → Client: "auth-service is at 8081, 8091"
Client → Auth Service (8081): Make request
```

**Advantages**:
- Client controls load balancing strategy
- No additional network hop

**Disadvantages**:
- Client must implement discovery logic
- More complex client code

---

#### 2. Server-Side Discovery (Our Approach)

```
Client → Load Balancer/Gateway
Gateway → Service Registry: "Where is auth-service?"
Service Registry → Gateway: "auth-service is at 8081, 8091"
Gateway → Auth Service (8081): Forward request
```

**Advantages**:
- Simple client (just calls gateway)
- Centralized load balancing logic

**Disadvantages**:
- Extra network hop through gateway

**Our Implementation**: API Gateway uses Eureka for server-side discovery.

---

## Netflix Eureka

### What is Eureka?

**Eureka** is a REST-based service registry developed by Netflix for resilient mid-tier load balancing and failover.

### History

- **2012**: Netflix open-sourced Eureka as part of Netflix OSS
- **Purpose**: Handle AWS EC2 instance failures gracefully
- **Design**: Optimized for AWS cloud (handles frequent instance churn)
- **Spring Integration**: Spring Cloud Netflix integrated Eureka into Spring ecosystem

### Eureka vs Alternatives

| Feature | Eureka | Consul | Zookeeper | Kubernetes DNS |
|---------|--------|--------|-----------|----------------|
| **CAP Theorem** | AP (Available) | CP (Consistent) | CP (Consistent) | AP (Available) |
| **Health Checks** | Heartbeat | HTTP/TCP/Script | Session-based | Readiness probes |
| **Language** | Java | Go | Java | N/A (K8s native) |
| **Spring Integration** | Native | Adapter | Adapter | External |
| **Learning Curve** | Easy | Medium | Hard | Medium |

**CAP Theorem**:
- **CP (Consistency + Partition Tolerance)**: Always accurate, but might be unavailable during network issues
- **AP (Availability + Partition Tolerance)**: Always available, but might serve stale data

**Why Eureka (AP)?**
- It's okay if service registry is slightly out of date (stale service instances)
- More important that service registry is always available
- Eureka prefers availability over consistency

**Example**:
If Eureka's instances lose connection, each continues serving requests with its cached registry (eventual consistency).

---

### Eureka Architecture

```
┌──────────────────────────────────────────────────────┐
│                  Eureka Server                       │
│                                                       │
│  ┌────────────────────────────────────────────────┐ │
│  │            Service Registry                    │ │
│  │  {                                             │ │
│  │    "auth-service": [                           │ │
│  │      {                                         │ │
│  │        "instanceId": "localhost:8081",        │ │
│  │        "status": "UP",                        │ │
│  │        "lastHeartbeat": "2024-02-09 14:30"   │ │
│  │      }                                         │ │
│  │    ],                                          │ │
│  │    "user-service": [...]                       │ │
│  │  }                                             │ │
│  └────────────────────────────────────────────────┘ │
│                                                       │
│  ┌────────────────────────────────────────────────┐ │
│  │           Dashboard (Web UI)                   │ │
│  │     http://localhost:8761                      │ │
│  └────────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────────┘
         ↑                    ↑                    ↓
         │                    │                    │
    Register            Heartbeat             Fetch Registry
    (on startup)        (every 30s)           (for discovery)
         │                    │                    │
    ┌────┴──────┐      ┌──────┴──────┐     ┌──────┴─────┐
    │   Auth    │      │    User     │     │   API      │
    │  Service  │      │   Service   │     │  Gateway   │
    │  :8081    │      │    :8082    │     │   :8080    │
    └───────────┘      └─────────────┘     └────────────┘
```

---

## Build Configuration

**File**: [eureka-server/build.gradle](../eureka-server/build.gradle)

```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'
}
```

---

### Dependency 1: Eureka Server

```groovy
implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server'
```

**What it includes**:
```
spring-cloud-starter-netflix-eureka-server
├── eureka-core                       (Core Eureka logic)
├── eureka-client                     (Client for Eureka-to-Eureka communication)
├── spring-boot-starter-web           (REST API)
├── spring-boot-starter-actuator      (Health endpoints)
├── spring-security-rsa                (Security utilities)
└── jackson-databind                   (JSON serialization)
```

#### eureka-core
The heart of Eureka Server.

**Key Classes**:
```java
// Service registry (in-memory storage)
com.netflix.eureka.registry.PeerAwareInstanceRegistry

// Handles service registration
com.netflix.eureka.resources.ApplicationResource

// Manages instance lifecycle
com.netflix.eureka.lease.LeaseManager
```

**What it provides**:
- Service registration API
- Service discovery API
- Heartbeat management
- Instance eviction (removes dead instances)

---

#### eureka-client
Even the Eureka Server needs a Eureka client (for peer-to-peer replication in clustered setups).

**Why needed?**
In production, you'd run multiple Eureka servers for high availability. They need to replicate registry data to each other.

**Our Setup**: Single Eureka instance (no peer replication).

---

#### spring-boot-starter-web
Provides:
- Embedded Tomcat
- REST endpoints for registration/discovery
- Eureka Dashboard (web UI)

---

#### spring-boot-starter-actuator
Provides:
- `/actuator/health`: Eureka Server health check
- `/actuator/info`: Eureka Server info

---

### Dependency 2: Config Client

```groovy
implementation 'org.springframework.cloud:spring-cloud-starter-config'
```

**Purpose**: Eureka Server fetches its configuration from Config Server.

**What it includes**:
```
spring-cloud-starter-config
├── spring-cloud-config-client  (Config Server client)
└── spring-boot-starter-web      (REST client for fetching config)
```

**Why Eureka needs Config Client**:
Eureka's configuration (port, self-preservation settings) is stored in Config Server (`~/config-repo/eureka-server.yml`), not in Eureka's local `application.yml`.

**Startup Flow**:
```
1. Eureka starts
2. Reads application.yml (minimal config)
3. Connects to Config Server (http://localhost:8888)
4. Fetches ~/config-repo/eureka-server.yml
5. Applies configuration (port 8761, etc.)
6. Starts Eureka Server
```

---

## Application Class

**File**: [eureka-server/src/main/java/com/postcrossing/eureka/EurekaServerApplication.java](../eureka-server/src/main/java/com/postcrossing/eureka/EurekaServerApplication.java)

```java
package com.postcrossing.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

@SpringBootApplication
@EnableEurekaServer
public class EurekaServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(EurekaServerApplication.class, args);
    }
}
```

---

### Line-by-Line Explanation

#### Package Declaration
```java
package com.postcrossing.eureka;
```

**Naming Convention**:
- `com.postcrossing`: Project domain
- `.eureka`: Module name (matches `eureka-server`)

---

#### Imports

```java
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;
```

**@EnableEurekaServer**:
The key import that enables Eureka Server functionality.

---

#### Annotation: @SpringBootApplication

```java
@SpringBootApplication
public class EurekaServerApplication {
```

**What it does** (as covered in Config Server):
- `@Configuration`: Marks as configuration class
- `@EnableAutoConfiguration`: Enables Spring Boot auto-configuration
- `@ComponentScan`: Scans for components in this package

---

#### Annotation: @EnableEurekaServer

```java
@EnableEurekaServer
public class EurekaServerApplication {
```

**This is the magic annotation!**

**What it does**:
1. Imports `EurekaServerConfiguration` class
2. Registers Eureka Server beans:
   - `PeerAwareInstanceRegistry`: Service registry
   - `EurekaServerContext`: Server context
   - `EurekaController`: Dashboard UI controller
3. Enables Eureka Server REST API

**How it works** (simplified internals):
```java
@Import(EurekaServerMarkerConfiguration.class)
public @interface EnableEurekaServer {
}

@Configuration
public class EurekaServerAutoConfiguration {
    @Bean
    public PeerAwareInstanceRegistry peerAwareInstanceRegistry() {
        // In-memory service registry
        return new InstanceRegistry();
    }

    @Bean
    public EurekaServerContext eurekaServerContext() {
        // Server context and lifecycle management
    }

    @Bean
    public EurekaController eurekaController() {
        // Dashboard UI at http://localhost:8761
    }
}
```

**Without @EnableEurekaServer**:
Eureka Server would just be a regular Spring Boot app (no service registry functionality).

---

#### Main Method

```java
public static void main(String[] args) {
    SpringApplication.run(EurekaServerApplication.class, args);
}
```

**Startup Process**:
1. Create Spring Application Context
2. Load configuration from Config Server
3. Register Eureka Server beans
4. Start embedded Tomcat on port 8761
5. Eureka Server is ready

**Startup Logs**:
```
  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/
 :: Spring Boot ::                (v3.2.2)

... EurekaServerApplication : Started EurekaServerApplication in 4.2 seconds
... Tomcat started on port(s): 8761 (http)
... Eureka server started
```

---

## Application Configuration

**File**: [eureka-server/src/main/resources/application.yml](../eureka-server/src/main/resources/application.yml)

```yaml
spring:
  application:
    name: eureka-server
  cloud:
    config:
      uri: http://localhost:8888
      fail-fast: true
```

---

### Line-by-Line Explanation

#### Application Name
```yaml
spring:
  application:
    name: eureka-server
```

**Purpose**: Identifies this application.

**Uses**:
1. Config Server uses this to fetch configuration (`~/config-repo/eureka-server.yml`)
2. Appears in logs and Actuator endpoints
3. If Eureka registered with another Eureka (peer replication), this would be the service name

---

#### Config Server URI
```yaml
spring:
  cloud:
    config:
      uri: http://localhost:8888
```

**Purpose**: Location of Config Server.

**How it works**:
1. Eureka starts
2. Reads this property
3. Makes HTTP request: `GET http://localhost:8888/eureka-server/default`
4. Receives configuration from `~/config-repo/eureka-server.yml`
5. Applies configuration

**Note**: This is an older syntax. In newer versions, you can use:
```yaml
spring:
  config:
    import: optional:configserver:http://localhost:8888
```

Both work; our project uses the older syntax.

---

#### Fail Fast
```yaml
fail-fast: true
```

**Purpose**: Controls behavior when Config Server is unavailable.

**Options**:
- `true`: If Config Server is down, Eureka fails to start (throws exception)
- `false`: If Config Server is down, Eureka uses local configuration

**Why `true` for Eureka?**
Eureka's configuration is critical (port, self-preservation settings). We want to ensure Config Server is running before Eureka starts.

**Production Consideration**:
In production with multiple Eureka instances, you might set `fail-fast: false` to allow Eureka to start with default config if Config Server is temporarily down.

---

## Eureka Server Configuration

**File**: `~/config-repo/eureka-server.yml` (from Config Server)

```yaml
server:
  port: 8761

eureka:
  client:
    register-with-eureka: false
    fetch-registry: false
  server:
    enable-self-preservation: false
```

This is the **actual configuration** that Eureka uses (fetched from Config Server).

---

### Line-by-Line Explanation

#### Server Port
```yaml
server:
  port: 8761
```

**Purpose**: Eureka Server runs on port 8761.

**Why 8761?**
- Convention (Spring Cloud docs use 8761)
- Easy to remember
- Netflix's original choice

---

#### Eureka Client Configuration

```yaml
eureka:
  client:
    register-with-eureka: false
    fetch-registry: false
```

**Wait, Eureka Server has a client?**
Yes! Eureka Server includes an embedded Eureka client for:
1. Registering itself with peer Eureka servers (for high availability)
2. Fetching registry from peer Eureka servers

**Our Setup**: Standalone Eureka (no peers), so we disable client features.

---

##### register-with-eureka: false
```yaml
register-with-eureka: false
```

**Purpose**: Prevents Eureka Server from registering itself in its own registry.

**What happens if `true`**:
```
Eureka Server Registry:
  eureka-server:
    - Instance: localhost:8761 (UP)
```

Eureka would register itself as a service, which is unnecessary for a standalone setup.

**When to set `true`**:
In a clustered setup with multiple Eureka instances:
```
Eureka Server 1 (8761) ← registers with → Eureka Server 2 (8762)
Eureka Server 2 (8762) ← registers with → Eureka Server 1 (8761)
```

---

##### fetch-registry: false
```yaml
fetch-registry: false
```

**Purpose**: Prevents Eureka Server from fetching registry from peers.

**What is "fetching registry"?**
Eureka clients periodically fetch the list of all registered services from Eureka Server.

**For Eureka Server**:
- In standalone mode: No need to fetch (it IS the registry)
- In clustered mode: Set `true` to sync registry from peers

**When to set `true`**:
In a clustered setup, Eureka servers fetch registry from each other for synchronization.

---

#### Eureka Server Configuration

```yaml
eureka:
  server:
    enable-self-preservation: false
```

**Critical Setting**: Self-preservation mode.

---

##### Self-Preservation Mode

**What is self-preservation?**
A safety mechanism where Eureka stops evicting instances when it detects a network partition.

**The Problem**:
```
Scenario: Network issue causes all services to miss heartbeats.

Without Self-Preservation:
  Eureka thinks: "All services are down!"
  Eureka evicts: All services removed from registry
  Result: Total service outage (even though services are actually UP)

With Self-Preservation:
  Eureka thinks: "This might be a network issue, not a service issue."
  Eureka keeps: All services remain in registry (even if stale)
  Result: Service discovery still works (might route to some dead instances, but better than total outage)
```

**How it works**:
1. Eureka tracks expected heartbeats per minute
2. If < 85% of heartbeats arrive, triggers self-preservation
3. Stops evicting instances until heartbeat rate recovers

**Production Behavior** (enable-self-preservation: true):
```
Expected heartbeats: 100/min
Actual heartbeats: 50/min (< 85%)
→ EMERGENCY! SELF PRESERVATION MODE ACTIVATED
→ Renews are lesser than threshold. Hence not evicting instances.
```

**Why Disabled for Development** (our setting):
```yaml
enable-self-preservation: false
```

**Reasons**:
1. **Faster Feedback**: Dead instances are evicted quickly (easier to test)
2. **No False Alarms**: Avoid self-preservation warnings in local development
3. **Simpler Debugging**: Registry always reflects actual service state

**Production**: Set `enable-self-preservation: true` for resilience.

---

## How Eureka Works

### 1. Service Registration Flow

**Scenario**: auth-service starts and registers with Eureka.

#### Step 1: auth-service Starts

**auth-service configuration** (from Config Server):
```yaml
eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true
```

**What this means**:
- **defaultZone**: Eureka Server location
- **prefer-ip-address**: Use IP address instead of hostname

---

#### Step 2: Registration HTTP Request

```http
POST http://localhost:8761/eureka/apps/AUTH-SERVICE HTTP/1.1
Content-Type: application/json

{
  "instance": {
    "instanceId": "localhost:auth-service:8081",
    "app": "AUTH-SERVICE",
    "ipAddr": "127.0.0.1",
    "port": {
      "": 8081,
      "enabled": true
    },
    "status": "UP",
    "healthCheckUrl": "http://localhost:8081/actuator/health",
    "homePageUrl": "http://localhost:8081/",
    "metadata": {}
  }
}
```

**Key Fields**:
- **instanceId**: Unique identifier (`localhost:auth-service:8081`)
- **app**: Service name (uppercase `AUTH-SERVICE`)
- **ipAddr**: IP address
- **port**: Port number
- **status**: Initial status (`UP`)
- **healthCheckUrl**: Health check endpoint

---

#### Step 3: Eureka Stores Instance

**Eureka's In-Memory Registry**:
```java
Map<String, Map<String, Lease<InstanceInfo>>> registry;

// Simplified:
registry = {
  "AUTH-SERVICE": {
    "localhost:auth-service:8081": {
      "instanceInfo": { /* instance details */ },
      "lastHeartbeat": "2024-02-09T14:30:00",
      "evictionTimestamp": null
    }
  }
}
```

---

#### Step 4: Registration Response

```http
HTTP/1.1 204 No Content
```

**Status 204**: Registration successful (no response body).

---

### 2. Heartbeat Flow

Once registered, services send heartbeats to prove they're alive.

#### Heartbeat Schedule
```
Every 30 seconds (default):
  auth-service → Eureka Server: "I'm still alive!"
```

#### Heartbeat HTTP Request

```http
PUT http://localhost:8761/eureka/apps/AUTH-SERVICE/localhost:auth-service:8081 HTTP/1.1
```

**What Eureka does**:
1. Finds instance in registry
2. Updates `lastHeartbeat` timestamp
3. Resets eviction timer

**Response**:
```http
HTTP/1.1 200 OK
```

---

#### Heartbeat Miss

If Eureka doesn't receive a heartbeat within **90 seconds** (3 missed heartbeats):

```
1. Eureka marks instance as expired
2. Eureka evicts instance from registry
3. Other services no longer discover this instance
```

**Eviction Timeline**:
```
t=0s:   Heartbeat received
t=30s:  Heartbeat received
t=60s:  Heartbeat received
t=90s:  Heartbeat MISSED
t=120s: Heartbeat MISSED
t=150s: Heartbeat MISSED
t=180s: Eureka evicts instance (90s timeout + 90s grace period)
```

**Configuration** (adjustable):
```yaml
eureka:
  instance:
    lease-renewal-interval-in-seconds: 30  # Heartbeat interval
    lease-expiration-duration-in-seconds: 90  # Timeout before eviction
```

---

### 3. Service Discovery Flow

**Scenario**: API Gateway needs to find auth-service.

#### Step 1: Gateway Fetches Registry

```http
GET http://localhost:8761/eureka/apps HTTP/1.1
Accept: application/json
```

**Response**:
```json
{
  "applications": {
    "application": [
      {
        "name": "AUTH-SERVICE",
        "instance": [
          {
            "instanceId": "localhost:auth-service:8081",
            "app": "AUTH-SERVICE",
            "ipAddr": "127.0.0.1",
            "port": {
              "": 8081
            },
            "status": "UP"
          }
        ]
      },
      {
        "name": "USER-SERVICE",
        "instance": [
          {
            "instanceId": "localhost:user-service:8082",
            "status": "UP"
          }
        ]
      }
    ]
  }
}
```

---

#### Step 2: Gateway Caches Registry

**Gateway's Local Cache**:
```java
Map<String, List<ServiceInstance>> localCache;

localCache = {
  "auth-service": [
    { "host": "localhost", "port": 8081, "status": "UP" }
  ],
  "user-service": [
    { "host": "localhost", "port": 8082, "status": "UP" }
  ]
}
```

**Cache Refresh**: Every 30 seconds (default).

---

#### Step 3: Gateway Routes Request

```java
// Gateway sees incoming request: POST /api/auth/register

// 1. Match route
Route route = findRoute("/api/auth/**");  // Matches auth-service

// 2. Look up in local cache
List<ServiceInstance> instances = localCache.get("auth-service");

// 3. Load balance (if multiple instances)
ServiceInstance instance = loadBalance(instances);  // Returns localhost:8081

// 4. Forward request
restTemplate.post("http://localhost:8081/auth/register", request);
```

---

### 4. Deregistration Flow

When a service shuts down gracefully:

```
1. Service calls: DELETE /eureka/apps/AUTH-SERVICE/instance-id
2. Eureka removes instance from registry
3. Other services stop routing to this instance
```

**Graceful Shutdown**:
```bash
# SIGTERM (graceful)
kill <pid>

# Spring Boot shutdown hook:
@PreDestroy
public void onShutdown() {
    eurekaClient.shutdown();  // Deregisters from Eureka
}
```

**Ungraceful Shutdown**:
```bash
# SIGKILL (immediate)
kill -9 <pid>

# No deregistration! Eureka must wait 90s to evict.
```

---

## Eureka Dashboard

### Accessing the Dashboard

```
URL: http://localhost:8761
```

### Dashboard Sections

#### 1. System Status
```
Environment: test
Data center: default
Current time: 2024-02-09 14:30:00
Uptime: 00:15:32
Renews threshold: 2
Renews (last min): 4
```

**Key Metrics**:
- **Renews threshold**: Minimum heartbeats expected per minute (for self-preservation)
- **Renews (last min)**: Actual heartbeats received

**Self-Preservation Indicator**:
```
EMERGENCY! EUREKA MAY BE INCORRECTLY CLAIMING INSTANCES ARE UP WHEN THEY'RE NOT.
RENEWALS ARE LESSER THAN THRESHOLD AND HENCE THE INSTANCES ARE NOT BEING EXPIRED
JUST TO BE SAFE.
```

(Only appears if self-preservation is enabled and triggered)

---

#### 2. Instances Currently Registered

```
Application          AMIs        Availability Zones    Status
AUTH-SERVICE         n/a         (1) (1)               UP (1) - localhost:auth-service:8081
USER-SERVICE         n/a         (1) (1)               UP (1) - localhost:user-service:8082
```

**Fields**:
- **Application**: Service name
- **AMIs**: Amazon Machine Images (for AWS, shows "n/a" for local)
- **Availability Zones**: AWS zones (shows count for local)
- **Status**: Instance status with details

**Instance Details** (click on instance):
```
Instance Info
  Instance ID: localhost:auth-service:8081
  Status: UP
  IP Address: 127.0.0.1
  Port: 8081
  Health Check URL: http://localhost:8081/actuator/health
  Home Page URL: http://localhost:8081/
```

---

#### 3. General Info
```
total-avail-memory: 8192mb
environment: test
num-of-cpus: 8
current-memory-usage: 512mb
server-uptime: 00:15:32
```

**System Information**: Memory, CPU, uptime.

---

#### 4. Instance Info
```
registered-replicas: none
unavailable-replicas: none
available-replicas: none
```

**Replica Information** (for clustered Eureka setups).

---

## Client Registration

### Configuring a Service to Register with Eureka

**Example**: auth-service

#### 1. Add Dependency

**auth-service/build.gradle**:
```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-client'
}
```

**What it includes**:
- `eureka-client`: Client library for service registration/discovery
- Auto-configuration for Eureka integration

---

#### 2. Configure Eureka Client

**~/config-repo/auth-service.yml**:
```yaml
eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true
```

**defaultZone**:
- Eureka Server URL
- Can specify multiple for redundancy: `http://eureka1:8761/eureka/,http://eureka2:8762/eureka/`

**prefer-ip-address**:
- `true`: Use IP address (127.0.0.1) in registration
- `false`: Use hostname (localhost) in registration

**Why IP address?**
- More reliable in cloud environments (hostnames might not resolve)
- Simpler for local development

---

#### 3. Enable Eureka Client (Optional)

**In Spring Boot 2.x and earlier**, you needed:
```java
@EnableEurekaClient
public class AuthServiceApplication {
```

**In Spring Boot 3.x** (our version):
Auto-configuration detects `eureka-client` dependency and enables it automatically. No annotation needed!

---

#### 4. Service Name

```yaml
spring:
  application:
    name: auth-service
```

This becomes the service name in Eureka (converted to uppercase: `AUTH-SERVICE`).

---

### Verifying Registration

#### 1. Check Logs

**auth-service logs**:
```
DiscoveryClient: Registering application AUTH-SERVICE with eureka server
DiscoveryClient: Completed registration with Eureka server
Registering application AUTH-SERVICE with eureka with status UP
```

---

#### 2. Check Eureka Dashboard

```
http://localhost:8761

Instances currently registered with Eureka:
  AUTH-SERVICE: UP (1) - localhost:auth-service:8081
```

---

#### 3. Query Eureka API

```bash
curl http://localhost:8761/eureka/apps/AUTH-SERVICE | jq

{
  "application": {
    "name": "AUTH-SERVICE",
    "instance": [
      {
        "instanceId": "localhost:auth-service:8081",
        "status": "UP",
        "ipAddr": "127.0.0.1",
        "port": {
          "": 8081
        }
      }
    ]
  }
}
```

---

## Summary

Eureka Server provides:

1. **Service Registry**: Centralized registry of all service instances
2. **Service Discovery**: Services can find each other by name
3. **Health Monitoring**: Heartbeat mechanism detects dead instances
4. **Load Balancing**: Multiple instances are automatically load-balanced
5. **Failover**: Dead instances are evicted; requests route to healthy instances

**Key Concepts**:
- **Service Registration**: Services register on startup
- **Heartbeat**: Services send heartbeats every 30 seconds
- **Eviction**: Dead instances removed after 90 seconds
- **Self-Preservation**: Safety mode during network issues
- **CAP Theorem**: Eureka prefers availability (AP)

**Configuration**:
- **@EnableEurekaServer**: Enables Eureka Server
- **register-with-eureka: false**: Standalone Eureka doesn't register itself
- **fetch-registry: false**: Standalone Eureka doesn't fetch from peers
- **enable-self-preservation: false**: Disabled for development (enable in production)

**Dashboard**:
- URL: http://localhost:8761
- Shows registered instances, health status, system info

Next, we'll explore **API Gateway** and how it uses Eureka for service discovery and routing.
