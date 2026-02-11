# Phase 3.1: Config Server Explained

## Table of Contents
1. [What is Spring Cloud Config Server?](#what-is-spring-cloud-config-server)
2. [Build Configuration](#build-configuration)
3. [Application Class](#application-class)
4. [Application Configuration](#application-configuration)
5. [Git Repository Structure](#git-repository-structure)
6. [How Config Server Works](#how-config-server-works)
7. [Client Integration](#client-integration)
8. [Advanced Features](#advanced-features)

---

## What is Spring Cloud Config Server?

### The Configuration Problem

In microservices, you have multiple services across multiple environments:

```
auth-service:
  - development (localhost database)
  - staging (staging database)
  - production (production database)

user-service:
  - development
  - staging
  - production

postcard-service:
  - development
  - staging
  - production
```

**Without centralized config**:
- Each service has 3+ `application-{env}.yml` files
- Configuration is bundled in JAR (requires rebuild to change)
- No audit trail (who changed what config?)
- Secrets in source code
- Inconsistent configs across environments

**With Config Server**:
- Centralized configuration in a Git repository
- External to application code
- Version controlled (Git history)
- Runtime configuration updates
- Encrypted secrets

---

### Spring Cloud Config Architecture

```
┌─────────────────────────────────────────────────────┐
│                 Git Repository                      │
│               ~/config-repo/                        │
│  ├── eureka-server.yml                             │
│  ├── api-gateway.yml                               │
│  ├── auth-service.yml                              │
│  └── user-service.yml                              │
└────────────────┬────────────────────────────────────┘
                 │
                 │ Git Clone/Pull
                 ↓
┌─────────────────────────────────────────────────────┐
│           Config Server (:8888)                     │
│  - Reads configurations from Git                    │
│  - Serves configs via REST API                      │
│  - Caches configs in memory                         │
└────────────────┬────────────────────────────────────┘
                 │
                 │ HTTP GET /auth-service/default
                 ↓
┌─────────────────────────────────────────────────────┐
│         Client Services                             │
│  - auth-service                                     │
│  - user-service                                     │
│  - eureka-server                                    │
│  - api-gateway                                      │
│                                                      │
│  Fetch config on startup                            │
└─────────────────────────────────────────────────────┘
```

---

## Build Configuration

**File**: [config-server/build.gradle](../config-server/build.gradle)

```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-config-server'
}
```

### Dependency: spring-cloud-config-server

```groovy
implementation 'org.springframework.cloud:spring-cloud-config-server'
```

**What it includes**:
```
spring-cloud-config-server
├── spring-cloud-config-client (for Config Server's own config)
├── spring-boot-starter-web (REST endpoints)
├── spring-boot-starter-actuator (health endpoints)
├── jgit (Java Git implementation)
└── jackson-databind (JSON serialization)
```

**Key Components**:

#### 1. JGit Library
- Pure Java implementation of Git
- Allows Config Server to clone and read Git repositories
- No need for system `git` command

#### 2. REST API
Config Server exposes REST endpoints:
```
GET /{application}/{profile}
GET /{application}/{profile}/{label}
GET /{application}-{profile}.yml
GET /{application}-{profile}.properties
```

**Examples**:
```bash
# Get config for auth-service, default profile
curl http://localhost:8888/auth-service/default

# Get config for auth-service, production profile
curl http://localhost:8888/auth-service/production

# Get config as YAML
curl http://localhost:8888/auth-service-default.yml

# Get config from specific Git branch
curl http://localhost:8888/auth-service/default/feature-branch
```

#### 3. Actuator Endpoints
```bash
# Health check
curl http://localhost:8888/actuator/health

# Configuration server info
curl http://localhost:8888/actuator/info
```

**Why no version number?**
The version is managed by Spring Cloud BOM:
```groovy
dependencyManagement {
    imports {
        mavenBom "org.springframework.cloud:spring-cloud-dependencies:2023.0.0"
    }
}
```

This resolves `spring-cloud-config-server` to version `4.1.0` (compatible with Spring Cloud 2023.0.0).

---

## Application Class

**File**: [config-server/src/main/java/com/postcrossing/config/ConfigServerApplication.java](../config-server/src/main/java/com/postcrossing/config/ConfigServerApplication.java)

```java
package com.postcrossing.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;

@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServerApplication.class, args);
    }
}
```

---

### Line-by-Line Explanation

#### Package Declaration
```java
package com.postcrossing.config;
```

**Naming Convention**:
- `com.postcrossing`: Project domain
- `.config`: Module name (matches `config-server` module)

---

#### Imports

```java
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;
```

**SpringApplication**:
- Bootstrap class for Spring Boot applications
- Handles application startup

**@SpringBootApplication**:
- Meta-annotation combining:
  - `@Configuration`: Marks class as source of bean definitions
  - `@EnableAutoConfiguration`: Enables Spring Boot's auto-configuration
  - `@ComponentScan`: Scans for Spring components in this package and subpackages

**@EnableConfigServer**:
- Spring Cloud-specific annotation
- Enables Config Server functionality
- Triggers auto-configuration for Config Server beans

---

#### Class Annotation: @SpringBootApplication

```java
@SpringBootApplication
public class ConfigServerApplication {
```

**What @SpringBootApplication does**:

1. **@Configuration**: Marks this class as a configuration class
   ```java
   // Equivalent to:
   @Configuration
   public class ConfigServerApplication {
   ```

2. **@EnableAutoConfiguration**: Auto-configures Spring Boot
   - Reads `META-INF/spring.factories` from dependencies
   - Applies relevant auto-configurations based on classpath
   - Example: Since `spring-boot-starter-web` is on classpath, configures embedded Tomcat

3. **@ComponentScan**: Scans for components
   - Default: Scans `com.postcrossing.config` and subpackages
   - Finds `@Component`, `@Service`, `@Repository`, `@Controller` classes
   - Registers them as Spring beans

**What would happen without @SpringBootApplication?**
You'd manually configure:
```java
@Configuration
@EnableAutoConfiguration
@ComponentScan(basePackages = "com.postcrossing.config")
public class ConfigServerApplication {
```

---

#### Class Annotation: @EnableConfigServer

```java
@EnableConfigServer
public class ConfigServerApplication {
```

**This is the magic annotation!**

**What it does**:
1. Imports `ConfigServerConfiguration` class
2. Registers Config Server beans:
   - `EnvironmentRepository`: Reads config from Git
   - `EnvironmentController`: Exposes REST endpoints
   - `ResourceController`: Serves configuration files
3. Enables Config Server REST API

**How it works** (simplified internals):
```java
@Import(ConfigServerConfiguration.class)
public @interface EnableConfigServer {
}

@Configuration
public class ConfigServerConfiguration {
    @Bean
    public EnvironmentRepository environmentRepository() {
        // Returns Git-based repository
    }

    @Bean
    public EnvironmentController environmentController() {
        // Exposes GET /{app}/{profile} endpoints
    }
}
```

**Without @EnableConfigServer**:
Config Server would be a regular Spring Boot app (no config server functionality).

---

#### Main Method

```java
public static void main(String[] args) {
    SpringApplication.run(ConfigServerApplication.class, args);
}
```

**Purpose**: Entry point for the application.

**What SpringApplication.run() does**:

1. **Create ApplicationContext**
   ```java
   ApplicationContext context = new AnnotationConfigApplicationContext();
   ```

2. **Register Configuration Class**
   ```java
   context.register(ConfigServerApplication.class);
   ```

3. **Scan for Components**
   - Finds all `@Component`, `@Service`, etc.
   - Registers beans in the context

4. **Apply Auto-Configuration**
   - Configures embedded Tomcat (port 8888)
   - Sets up Config Server beans

5. **Start Embedded Web Server**
   ```java
   tomcat.start();  // Simplified
   ```

6. **Application Ready**
   - Config Server is running on port 8888
   - REST API is accessible

**Startup Logs**:
```
  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/
 :: Spring Boot ::                (v3.2.2)

... ConfigServerApplication : Started ConfigServerApplication in 3.5 seconds
... Tomcat started on port(s): 8888 (http)
```

---

## Application Configuration

**File**: [config-server/src/main/resources/application.yml](../config-server/src/main/resources/application.yml)

```yaml
server:
  port: 8888

spring:
  application:
    name: config-server
  cloud:
    config:
      server:
        git:
          uri: file://${user.home}/config-repo
          default-label: main
```

---

### Line-by-Line Explanation

#### Server Port
```yaml
server:
  port: 8888
```

**Purpose**: Configures the embedded Tomcat server to run on port 8888.

**Default**: Spring Boot's default is 8080, but we override it.

**Why 8888?**
- Convention for Config Server (Spring Cloud docs use 8888)
- Avoids conflict with API Gateway (8080)
- Easy to remember

**How it works**:
Spring Boot auto-configuration reads this property and passes it to Tomcat:
```java
// Simplified internal code
ServerProperties props = new ServerProperties();
props.setPort(8888);
tomcat.setPort(props.getPort());
```

---

#### Application Name
```yaml
spring:
  application:
    name: config-server
```

**Purpose**: Sets the application name.

**Uses**:
1. **Service Discovery**: If config-server registered with Eureka, this would be its service name
2. **Logging**: Appears in log outputs
3. **Actuator**: Appears in `/actuator/info`

**For Config Server**: Mostly for identification purposes (it doesn't register with Eureka).

---

#### Git Configuration

```yaml
spring:
  cloud:
    config:
      server:
        git:
          uri: file://${user.home}/config-repo
          default-label: main
```

This is the **core configuration** for Config Server.

---

##### Git URI
```yaml
uri: file://${user.home}/config-repo
```

**Purpose**: Location of the Git repository containing configuration files.

**Syntax**: `file://<absolute-path>`

**Property Expansion**: `${user.home}`
- Spring Boot property placeholder
- Resolves to user's home directory
- Mac: `/Users/teternity`
- Linux: `/home/username`
- Windows: `C:\Users\username`

**Full Path** (on your Mac):
```
file:///Users/teternity/config-repo
```

**Why file:// protocol?**
Config Server supports multiple Git backends:

| Protocol | Example | Use Case |
|----------|---------|----------|
| `file://` | `file:///Users/you/config-repo` | Local development |
| `http://` | `http://github.com/you/config-repo` | Public GitHub repo |
| `https://` | `https://github.com/you/config-repo` | Public/private GitHub |
| `ssh://` | `git@github.com:you/config-repo.git` | Private repo with SSH key |

**For Production**:
You'd use a remote Git repository:
```yaml
uri: https://github.com/yourcompany/config-repo
username: ${GIT_USERNAME}
password: ${GIT_PASSWORD}
```

Or with SSH:
```yaml
uri: git@github.com:yourcompany/config-repo.git
```

---

##### Default Label
```yaml
default-label: main
```

**Purpose**: Specifies which Git branch to read configurations from.

**What is a "label"?**
In Config Server terminology:
- **Label**: Git branch or tag
- Default: `master` (old Git default)
- We use: `main` (new Git default)

**Why specify this?**
Older versions of Git used `master` as the default branch. Newer versions use `main`. This ensures Config Server looks at the correct branch.

**How it works**:
When a client requests config:
```
GET http://localhost:8888/auth-service/default
```

Config Server:
1. Clones/pulls `~/config-repo` (if not cached)
2. Checks out `main` branch
3. Reads `auth-service.yml`
4. Returns configuration as JSON

**Advanced: Multiple Branches**
```yaml
# Development uses 'develop' branch
GET http://localhost:8888/auth-service/default/develop

# Production uses 'main' branch
GET http://localhost:8888/auth-service/production/main
```

---

## Git Repository Structure

**Location**: `~/config-repo/`

### Current Structure

```
~/config-repo/
├── .git/                    # Git metadata
├── eureka-server.yml        # Config for Eureka Server
├── api-gateway.yml          # Config for API Gateway
├── auth-service.yml         # Config for Auth Service
└── user-service.yml         # Config for User Service
```

### File Naming Convention

Config Server uses a specific naming pattern to match configuration files to applications:

**Pattern**: `{application-name}.yml` or `{application-name}-{profile}.yml`

**Examples**:
```
auth-service.yml          → Matches application.name=auth-service, profile=default
auth-service-dev.yml      → Matches application.name=auth-service, profile=dev
auth-service-prod.yml     → Matches application.name=auth-service, profile=prod
application.yml           → Matches ALL applications (shared config)
```

---

### Example: eureka-server.yml

**File**: `~/config-repo/eureka-server.yml`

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

**What this configures**:
- **port: 8761**: Eureka Server runs on port 8761
- **register-with-eureka: false**: Eureka Server doesn't register itself
- **fetch-registry: false**: Eureka Server doesn't fetch registry from itself
- **enable-self-preservation: false**: Disabled for development (we'll cover this in Eureka section)

---

### Example: auth-service.yml

**File**: `~/config-repo/auth-service.yml`

```yaml
server:
  port: 8081

spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/auth_db
    username: postgres
    password: postgres
    driver-class-name: org.postgresql.Driver
  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true
    properties:
      hibernate:
        dialect: org.hibernate.dialect.PostgreSQLDialect
        format_sql: true

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true

jwt:
  secret: ${JWT_SECRET:your-256-bit-secret-key-change-this-in-production}
  expiration: 86400000
```

**What this configures**:
- **Port**: 8081
- **Database**: PostgreSQL connection details
- **JPA**: Hibernate settings
- **Eureka**: Service registration
- **JWT**: Secret key and token expiration (24 hours)

**Environment Variable** (`${JWT_SECRET:default-value}`):
- Tries to read `JWT_SECRET` environment variable
- Falls back to `your-256-bit-secret-key-change-this-in-production` if not set
- **Production**: Set `JWT_SECRET` environment variable on server

---

### Shared Configuration: application.yml

You can create an `application.yml` file that applies to **all services**:

**File**: `~/config-repo/application.yml` (not created yet)

```yaml
# Common configuration for all services
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics

logging:
  level:
    org.springframework: INFO
    com.postcrossing: DEBUG
```

**Merge Behavior**:
When auth-service requests config, Config Server merges:
1. `application.yml` (shared)
2. `auth-service.yml` (service-specific)

Service-specific values override shared values.

---

## How Config Server Works

### 1. Startup Process

```
1. Config Server starts
   ↓
2. Reads application.yml
   - port: 8888
   - git.uri: file:///Users/teternity/config-repo
   ↓
3. Clones Git repository (if not cached)
   - JGit clones ~/config-repo to temp directory
   - Checks out 'main' branch
   ↓
4. Starts embedded Tomcat on port 8888
   ↓
5. Exposes REST endpoints
   - GET /{application}/{profile}
   - GET /{application}-{profile}.yml
   ↓
6. Ready to serve configurations
```

---

### 2. Client Request Flow

**Scenario**: auth-service starts and fetches configuration.

#### Step 1: auth-service Starts

**auth-service/application.yml**:
```yaml
spring:
  application:
    name: auth-service
  config:
    import: optional:configserver:http://localhost:8888
```

**What happens**:
- Spring Boot sees `config.import`
- Knows it needs to fetch config from Config Server
- Makes HTTP request to Config Server

---

#### Step 2: HTTP Request

```http
GET http://localhost:8888/auth-service/default HTTP/1.1
Accept: application/json
```

**URL Breakdown**:
- `auth-service`: Application name (from `spring.application.name`)
- `default`: Profile (default if not specified)

---

#### Step 3: Config Server Processes Request

```
1. EnvironmentController receives request
   ↓
2. Calls EnvironmentRepository.findOne("auth-service", "default", "main")
   ↓
3. JGit reads ~/config-repo/auth-service.yml
   ↓
4. Parses YAML into PropertySource
   ↓
5. Returns Environment object
```

---

#### Step 4: Response

**JSON Response**:
```json
{
  "name": "auth-service",
  "profiles": ["default"],
  "label": "main",
  "version": "a1b2c3d4e5f6...",
  "state": null,
  "propertySources": [
    {
      "name": "file:///Users/teternity/config-repo/auth-service.yml",
      "source": {
        "server.port": 8081,
        "spring.datasource.url": "jdbc:postgresql://localhost:5432/auth_db",
        "spring.datasource.username": "postgres",
        "eureka.client.service-url.defaultZone": "http://localhost:8761/eureka/",
        "jwt.secret": "your-256-bit-secret-key-change-this-in-production",
        "jwt.expiration": 86400000
      }
    }
  ]
}
```

**Fields**:
- **name**: Application name
- **profiles**: Active profiles
- **label**: Git branch
- **version**: Git commit hash
- **propertySources**: Configuration key-value pairs

---

#### Step 5: auth-service Applies Configuration

```java
// Simplified internal process
Map<String, Object> config = fetchConfigFromServer();

Environment env = new Environment();
env.setProperty("server.port", config.get("server.port"));
env.setProperty("spring.datasource.url", config.get("spring.datasource.url"));
// ... etc

// Spring Boot uses these properties to configure beans
```

---

### 3. Caching

Config Server caches the Git repository locally:

**Cache Location** (default):
```
/var/folders/xx/xxxxx/T/config-repo-1234567890/
```

**Cache Behavior**:
1. First request: Clones repository
2. Subsequent requests: Uses cached clone
3. Periodic refresh: Pulls latest changes from Git

**Force Refresh**:
```bash
# Restart Config Server
# Or use Spring Cloud Bus (advanced feature)
```

---

## Client Integration

### How Services Connect to Config Server

**Example**: auth-service

**File**: `auth-service/src/main/resources/application.yml`

```yaml
spring:
  application:
    name: auth-service
  config:
    import: optional:configserver:http://localhost:8888
```

---

### Explanation

#### Application Name
```yaml
spring:
  application:
    name: auth-service
```

**Purpose**: Tells Config Server which configuration file to fetch.

**Mapping**:
- `auth-service` → fetches `~/config-repo/auth-service.yml`
- `user-service` → fetches `~/config-repo/user-service.yml`

---

#### Config Import
```yaml
spring:
  config:
    import: optional:configserver:http://localhost:8888
```

**Purpose**: Instructs Spring Boot to fetch configuration from Config Server.

**Syntax**: `optional:configserver:<url>`

**Components**:
- **optional**: If Config Server is unavailable, use local configuration (don't fail startup)
- **configserver**: Protocol/scheme for Config Server
- **http://localhost:8888**: Config Server URL

**How it works**:
1. Spring Boot starts
2. Sees `config.import`
3. Makes HTTP request: `GET http://localhost:8888/auth-service/default`
4. Receives configuration
5. Merges with local `application.yml`

**Merge Priority** (highest to lowest):
1. Command-line arguments (`--server.port=9999`)
2. Environment variables (`SERVER_PORT=9999`)
3. Config Server properties
4. Local `application.yml`
5. Default values

---

### Why "optional"?

```yaml
import: optional:configserver:http://localhost:8888
```

**Without "optional"**:
- If Config Server is down, service fails to start
- Error: "Could not resolve config server"

**With "optional"**:
- If Config Server is down, service uses local configuration
- Warning logged, but service starts

**Best Practice**:
- **Development**: Use `optional` (Config Server might not be running)
- **Production**: Remove `optional` (enforce centralized config)

---

## Advanced Features

### 1. Profiles

Config Server supports Spring profiles for environment-specific configuration.

**Git Repository**:
```
~/config-repo/
├── auth-service.yml          # Default profile
├── auth-service-dev.yml      # Development profile
├── auth-service-prod.yml     # Production profile
```

**auth-service-prod.yml**:
```yaml
spring:
  datasource:
    url: jdbc:postgresql://prod-db.company.com:5432/auth_db
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}

jwt:
  secret: ${JWT_SECRET}  # Must be set in environment
```

**Activate Profile**:
```bash
# Development
./gradlew :auth-service:bootRun --args='--spring.profiles.active=dev'

# Production
java -jar auth-service.jar --spring.profiles.active=prod
```

**Config Server Request**:
```
GET http://localhost:8888/auth-service/prod
```

---

### 2. Encryption

Config Server can encrypt sensitive values.

**Setup**:
```yaml
# Config Server application.yml
encrypt:
  key: my-secret-encryption-key
```

**Encrypt a Value**:
```bash
curl http://localhost:8888/encrypt -d "postgres_password"
# Returns: {cipher}AQA2F3R...encrypted-value...
```

**Use in Configuration**:
```yaml
# auth-service.yml
spring:
  datasource:
    password: '{cipher}AQA2F3R...encrypted-value...'
```

**Decryption**:
Config Server decrypts before sending to clients.

---

### 3. Refresh Scope

Reload configuration without restarting services.

**Enable Actuator**:
```yaml
# auth-service.yml
management:
  endpoints:
    web:
      exposure:
        include: refresh
```

**Refresh Configuration**:
```bash
# Update config in Git
git commit -am "Update database URL"

# Trigger refresh
curl -X POST http://localhost:8081/actuator/refresh
```

**Limitation**: Only `@RefreshScope` beans are reloaded.

```java
@Service
@RefreshScope  // Enables refresh
public class AuthService {
    @Value("${jwt.expiration}")
    private long jwtExpiration;
}
```

---

### 4. Multiple Repositories

Config Server can serve configs from multiple Git repos.

**Configuration**:
```yaml
spring:
  cloud:
    config:
      server:
        git:
          uri: file://${user.home}/config-repo
          repos:
            team-a:
              pattern: team-a-*
              uri: https://github.com/team-a/config
            team-b:
              pattern: team-b-*
              uri: https://github.com/team-b/config
```

**Usage**:
- `team-a-service` → fetches from `team-a` repo
- `team-b-service` → fetches from `team-b` repo
- Other services → fetch from default repo

---

## Summary

Spring Cloud Config Server provides:

1. **Centralized Configuration**: All service configs in one place
2. **Version Control**: Git-backed configuration with history
3. **Environment-Specific**: Profiles for dev, staging, production
4. **Dynamic Updates**: Refresh configuration without restart
5. **Security**: Encryption for sensitive values

**Key Components**:
- **@EnableConfigServer**: Enables Config Server functionality
- **Git Repository**: Stores configuration files
- **REST API**: Serves configuration via HTTP
- **Client Integration**: Services fetch config on startup

**Build.gradle**: Single dependency (`spring-cloud-config-server`)

**Application Class**: Minimal (just `@EnableConfigServer`)

**Configuration**: Points to Git repository

Next, we'll explore **Eureka Server** for service discovery.
