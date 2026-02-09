# Postcrossing Clone - Complete Implementation Roadmap
**Tech Stack:** Java 21, Spring Boot 3.x, Gradle (Groovy), Microservices, PostgreSQL, RabbitMQ, Docker
**Target:** Mac M2, VS Code IDE, Monorepo Multi-Module Structure

---

## Phase 1: Prerequisites & Environment Setup

### 1.1 Verify Java Installation
- [x] **INSTALLED** - Java 21.0.2 LTS (Temurin) via SDKMAN
- [x] Verified: `java -version` shows OpenJDK 21.0.2 ✓
- [x] Verified: `javac -version` shows javac 21.0.2 ✓
- [x] Verified: `JAVA_HOME` = `/Users/teternity/.sdkman/candidates/java/current` ✓
- [x] SDKMAN configured in `~/.zshrc` ✓

### 1.2 Install Docker Desktop for Mac (Apple Silicon)
- [x] Docker Desktop installed (version 28.3.0)
- [ ] **START DOCKER** - Docker daemon is not currently running
  - Open Docker Desktop application from Applications folder
  - Wait for Docker icon in menu bar to show "Docker Desktop is running"
- [x] Verify: `docker --version` ✓ (28.3.0)
- [ ] Verify: `docker ps` works (after starting Docker)
- [ ] Allocate resources in Docker Desktop settings:
  - Memory: 8GB minimum (12GB recommended)
  - CPUs: 4 minimum (6 recommended)

### 1.3 Configure VS Code
- [ ] Install VS Code extensions (not all installed yet):
  - [ ] `Extension Pack for Java` (Microsoft)
  - [ ] `Spring Boot Extension Pack` (VMware)
  - [ ] `Gradle for Java` (Microsoft)
  - [ ] `Docker` (Microsoft)
  - [ ] `Remote - Containers` (Microsoft)
  - **Note:** Using Postman for API testing (no VS Code extension needed)
- [ ] Configure VS Code Java settings (after Java 21 is installed):
  - Open Command Palette (Cmd+Shift+P)
  - Type "Java: Configure Java Runtime"
  - Set Java 21 as default

### 1.4 Initialize Git Repository
- [x] Git repository initialized
- [x] On branch: `main`
- [x] `.gitignore` file created (untracked)
- [x] `TODO.md` file created (untracked)
- [ ] **NEXT STEP:** Make initial commit
  ```bash
  git add .gitignore TODO.md
  git commit -m "Initial project setup with TODO roadmap"
  ```
- [ ] Verify: `git log --oneline` shows commit

---

## Phase 2: Project Structure & Monorepo Setup

### 2.1 Create Root Project Directory Structure
```
postcrossing-clone/
├── build.gradle                  # Root build configuration
├── settings.gradle               # Module definitions
├── gradle.properties             # Shared properties
├── gradlew                       # Gradle wrapper script (Unix)
├── gradlew.bat                   # Gradle wrapper script (Windows)
├── gradle/                       # Gradle wrapper JAR
├── config-server/               # Configuration service
├── eureka-server/               # Service discovery
├── api-gateway/                 # API Gateway
├── auth-service/                # Authentication & Authorization
├── user-service/                # User management
├── common/                      # Shared libraries (DTOs, utilities)
├── docker-compose.yml           # Local development orchestration
└── README.md
```

### 2.2 Create Root Gradle Files
- [ ] Create `settings.gradle`:
```groovy
rootProject.name = 'postcrossing-clone'

include 'config-server'
include 'eureka-server'
include 'api-gateway'
include 'auth-service'
include 'user-service'
include 'common'
```

- [ ] Create root `build.gradle`:
```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '3.2.2' apply false
    id 'io.spring.dependency-management' version '1.1.4' apply false
}

ext {
    springBootVersion = '3.2.2'
    springCloudVersion = '2023.0.0'
    javaVersion = '21'
}

subprojects {
    apply plugin: 'java'
    apply plugin: 'org.springframework.boot'
    apply plugin: 'io.spring.dependency-management'

    group = 'com.postcrossing'
    version = '1.0.0-SNAPSHOT'

    java {
        sourceCompatibility = javaVersion
        targetCompatibility = javaVersion
    }

    repositories {
        mavenCentral()
    }

    dependencyManagement {
        imports {
            mavenBom "org.springframework.cloud:spring-cloud-dependencies:${springCloudVersion}"
        }
    }

    dependencies {
        implementation 'org.springframework.boot:spring-boot-starter'
        testImplementation 'org.springframework.boot:spring-boot-starter-test'
        compileOnly 'org.projectlombok:lombok'
        annotationProcessor 'org.projectlombok:lombok'
    }

    tasks.named('test') {
        useJUnitPlatform()
    }
}
```

- [ ] Create `gradle.properties`:
```properties
org.gradle.jvmargs=-Xmx2048m
org.gradle.caching=true
org.gradle.parallel=true
```

### 2.3 Initialize Gradle Wrapper
- [ ] Run: `gradle wrapper --gradle-version=8.5`
- [ ] Verify: `./gradlew --version`

### 2.4 Create Common Module
- [ ] Create `common/build.gradle`:
```groovy
dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
}

bootJar {
    enabled = false
}

jar {
    enabled = true
}
```

- [ ] Create common DTOs and utilities:
  - `common/src/main/java/com/postcrossing/common/dto/ErrorResponse.java`
  - `common/src/main/java/com/postcrossing/common/dto/ApiResponse.java`
  - `common/src/main/java/com/postcrossing/common/exception/GlobalExceptionHandler.java`

---

## Phase 3: Infrastructure Services

### 3.1 Config Server
- [ ] Create `config-server/build.gradle`:
```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-config-server'
}
```

- [ ] Create `config-server/src/main/java/com/postcrossing/config/ConfigServerApplication.java`:
  - Add `@SpringBootApplication`
  - Add `@EnableConfigServer`

- [ ] Create `config-server/src/main/resources/application.yml`:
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

- [ ] Create local config repository:
  - Create directory: `mkdir ~/config-repo`
  - Initialize git: `cd ~/config-repo && git init`
  - Create config files for each service (eureka-server.yml, api-gateway.yml, etc.)
  - Commit: `git add . && git commit -m "Initial configs"`

### 3.2 Eureka Server (Service Discovery)
- [ ] Create `eureka-server/build.gradle`:
```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'
}
```

- [ ] Create `eureka-server/src/main/java/com/postcrossing/eureka/EurekaServerApplication.java`:
  - Add `@SpringBootApplication`
  - Add `@EnableEurekaServer`

- [ ] Create `eureka-server/src/main/resources/application.yml`:
```yaml
server:
  port: 8761

spring:
  application:
    name: eureka-server
  cloud:
    config:
      uri: http://localhost:8888
      fail-fast: true

eureka:
  client:
    register-with-eureka: false
    fetch-registry: false
  server:
    enable-self-preservation: false
```

### 3.3 API Gateway
- [ ] Create `api-gateway/build.gradle`:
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

- [ ] Create `api-gateway/src/main/java/com/postcrossing/gateway/GatewayApplication.java`:
  - Add `@SpringBootApplication`

- [ ] Create `api-gateway/src/main/resources/application.yml`:
```yaml
server:
  port: 8080

spring:
  application:
    name: api-gateway
  cloud:
    config:
      uri: http://localhost:8888
      fail-fast: true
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

- [ ] Implement JWT authentication filter:
  - Create `api-gateway/src/main/java/com/postcrossing/gateway/filter/JwtAuthenticationFilter.java`
  - Validate JWT tokens for protected routes
  - Extract user info and roles from token
  - Add to request headers for downstream services

- [ ] Configure CORS:
  - Create `api-gateway/src/main/java/com/postcrossing/gateway/config/CorsConfig.java`
  - Allow localhost origins for development

---

## Phase 4: Auth Service (Security & Identity)

### 4.1 Create Auth Service Structure
- [ ] Create `auth-service/build.gradle`:
```groovy
dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-security'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-client'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'
    implementation 'io.jsonwebtoken:jjwt-api:0.12.3'
    runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.3'
    runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.3'
    runtimeOnly 'org.postgresql:postgresql'
}
```

- [ ] Create `auth-service/src/main/resources/application.yml`:
```yaml
server:
  port: 8081

spring:
  application:
    name: auth-service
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
  cloud:
    config:
      uri: http://localhost:8888
      fail-fast: false

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/

jwt:
  secret: ${JWT_SECRET:your-256-bit-secret-key-change-this-in-production}
  expiration: 86400000  # 24 hours in milliseconds
```

### 4.2 Implement Security Domain Models
- [ ] Create User entity:
  - `auth-service/src/main/java/com/postcrossing/auth/entity/User.java`
  - Fields: id, username, email, password (bcrypt), roles, enabled, createdAt

- [ ] Create Role entity/enum:
  - `auth-service/src/main/java/com/postcrossing/auth/entity/Role.java`
  - Values: ROLE_USER, ROLE_ADMIN

- [ ] Create repositories:
  - `auth-service/src/main/java/com/postcrossing/auth/repository/UserRepository.java`

### 4.3 Implement JWT Utilities
- [ ] Create JWT utility class:
  - `auth-service/src/main/java/com/postcrossing/auth/security/JwtUtil.java`
  - Methods: generateToken(), validateToken(), extractUsername(), extractRoles()

### 4.4 Implement Authentication Logic
- [ ] Create DTOs:
  - `auth-service/src/main/java/com/postcrossing/auth/dto/RegisterRequest.java`
  - `auth-service/src/main/java/com/postcrossing/auth/dto/LoginRequest.java`
  - `auth-service/src/main/java/com/postcrossing/auth/dto/AuthResponse.java`

- [ ] Create UserDetailsService implementation:
  - `auth-service/src/main/java/com/postcrossing/auth/security/CustomUserDetailsService.java`

- [ ] Create AuthService:
  - `auth-service/src/main/java/com/postcrossing/auth/service/AuthService.java`
  - Methods: register(), login(), validateToken()

- [ ] Create AuthController:
  - `auth-service/src/main/java/com/postcrossing/auth/controller/AuthController.java`
  - Endpoints:
    - POST /auth/register
    - POST /auth/login
    - POST /auth/validate (for gateway to validate tokens)

### 4.5 Configure Spring Security
- [ ] Create SecurityConfig:
  - `auth-service/src/main/java/com/postcrossing/auth/config/SecurityConfig.java`
  - Configure BCryptPasswordEncoder
  - Configure AuthenticationManager
  - Permit /auth/register and /auth/login endpoints
  - Secure other endpoints

---

## Phase 5: User Service

### 5.1 Create User Service Structure
- [ ] Create `user-service/build.gradle`:
```groovy
dependencies {
    implementation project(':common')
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-client'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'
    implementation 'org.springframework.boot:spring-boot-starter-amqp'
    runtimeOnly 'org.postgresql:postgresql'
}
```

- [ ] Create `user-service/src/main/resources/application.yml`:
```yaml
server:
  port: 8082

spring:
  application:
    name: user-service
  datasource:
    url: jdbc:postgresql://localhost:5432/user_db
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
  rabbitmq:
    host: localhost
    port: 5672
    username: guest
    password: guest
  cloud:
    config:
      uri: http://localhost:8888
      fail-fast: false

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
```

### 5.2 Implement User Domain Models
- [ ] Create UserProfile entity:
  - `user-service/src/main/java/com/postcrossing/user/entity/UserProfile.java`
  - Fields: id, userId (from auth service), firstName, lastName, country, city, address, postalCode, bio, memberSince, totalSent, totalReceived, profileImageUrl

- [ ] Create Address entity (embedded or separate):
  - If separate: `user-service/src/main/java/com/postcrossing/user/entity/Address.java`
  - Fields: street, city, state, postalCode, country

- [ ] Create repository:
  - `user-service/src/main/java/com/postcrossing/user/repository/UserProfileRepository.java`

### 5.3 Implement User Service Logic
- [ ] Create DTOs:
  - `user-service/src/main/java/com/postcrossing/user/dto/UserProfileRequest.java`
  - `user-service/src/main/java/com/postcrossing/user/dto/UserProfileResponse.java`

- [ ] Create UserService:
  - `user-service/src/main/java/com/postcrossing/user/service/UserService.java`
  - Methods: createProfile(), updateProfile(), getProfile(), getAllUsers(), deleteProfile()

- [ ] Create UserController:
  - `user-service/src/main/java/com/postcrossing/user/controller/UserController.java`
  - Endpoints:
    - POST /users/profile
    - GET /users/profile/{userId}
    - PUT /users/profile/{userId}
    - DELETE /users/profile/{userId}
    - GET /users (admin only)

### 5.4 Implement Role-Based Authorization
- [ ] Create AuthorizationFilter:
  - `user-service/src/main/java/com/postcrossing/user/security/AuthorizationFilter.java`
  - Read user ID and roles from headers (set by gateway)
  - Check if user can only access their own profile
  - Check if admin role for admin endpoints

---

## Phase 6: Docker Compose for Local Development

### 6.1 Create docker-compose.yml
- [ ] Create `docker-compose.yml` in root:
```yaml
version: '3.8'

services:
  # PostgreSQL for Auth Service
  auth-db:
    image: postgres:16-alpine
    container_name: auth-db
    environment:
      POSTGRES_DB: auth_db
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: postgres
    ports:
      - "5432:5432"
    volumes:
      - auth-db-data:/var/lib/postgresql/data
    networks:
      - postcrossing-network

  # PostgreSQL for User Service
  user-db:
    image: postgres:16-alpine
    container_name: user-db
    environment:
      POSTGRES_DB: user_db
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: postgres
    ports:
      - "5433:5432"
    volumes:
      - user-db-data:/var/lib/postgresql/data
    networks:
      - postcrossing-network

  # RabbitMQ Message Broker
  rabbitmq:
    image: rabbitmq:3.13-management-alpine
    container_name: rabbitmq
    environment:
      RABBITMQ_DEFAULT_USER: guest
      RABBITMQ_DEFAULT_PASS: guest
    ports:
      - "5672:5672"   # AMQP port
      - "15672:15672" # Management UI
    volumes:
      - rabbitmq-data:/var/lib/rabbitmq
    networks:
      - postcrossing-network

volumes:
  auth-db-data:
  user-db-data:
  rabbitmq-data:

networks:
  postcrossing-network:
    driver: bridge
```

- [ ] Create `.env` file (add to .gitignore):
```env
JWT_SECRET=your-super-secret-key-minimum-256-bits-change-in-production
POSTGRES_PASSWORD=postgres
```

### 6.2 Update application.yml files
- [ ] Update auth-service database URL to use environment variables
- [ ] Update user-service database URL to connect to port 5433

---

## Phase 7: Testing Setup

### 7.1 Configure Test Dependencies
- [ ] Add to root build.gradle (subprojects):
```groovy
testImplementation 'org.springframework.boot:spring-boot-starter-test'
testImplementation 'org.springframework.security:spring-security-test'
testImplementation 'org.testcontainers:testcontainers:1.19.3'
testImplementation 'org.testcontainers:postgresql:1.19.3'
testImplementation 'org.testcontainers:junit-jupiter:1.19.3'
```

### 7.2 Create Test Classes (for each service)
- [ ] Auth Service tests:
  - Unit tests: AuthServiceTest.java
  - Integration tests: AuthControllerIntegrationTest.java (with Testcontainers)

- [ ] User Service tests:
  - Unit tests: UserServiceTest.java
  - Integration tests: UserControllerIntegrationTest.java

### 7.3 Create Test Configuration
- [ ] Create test application.yml files with H2 or Testcontainers config

---

## Phase 8: Build & Run Locally

### 8.1 Build All Services
- [ ] Clean build: `./gradlew clean`
- [ ] Build all: `./gradlew build`
- [ ] Verify: Check build/libs/ in each service directory

### 8.2 Start Infrastructure
- [ ] Start Docker containers:
  ```bash
  docker-compose up -d
  ```
- [ ] Verify:
  - PostgreSQL (auth-db): `docker exec -it auth-db psql -U postgres -d auth_db`
  - PostgreSQL (user-db): `docker exec -it user-db psql -U postgres -d user_db`
  - RabbitMQ Management UI: http://localhost:15672 (guest/guest)

### 8.3 Start Microservices (in order)
- [ ] Start Config Server:
  ```bash
  ./gradlew :config-server:bootRun
  ```
  - Verify: http://localhost:8888/actuator/health

- [ ] Start Eureka Server:
  ```bash
  ./gradlew :eureka-server:bootRun
  ```
  - Verify: http://localhost:8761

- [ ] Start Auth Service:
  ```bash
  ./gradlew :auth-service:bootRun
  ```
  - Check Eureka dashboard for registration

- [ ] Start User Service:
  ```bash
  ./gradlew :user-service:bootRun
  ```
  - Check Eureka dashboard for registration

- [ ] Start API Gateway:
  ```bash
  ./gradlew :api-gateway:bootRun
  ```
  - Verify: http://localhost:8080/actuator/health

### 8.4 Test the API
- [ ] Test Auth endpoints:
  ```bash
  # Register a new user
  curl -X POST http://localhost:8080/api/auth/register \
    -H "Content-Type: application/json" \
    -d '{
      "username": "testuser",
      "email": "test@example.com",
      "password": "Test@1234"
    }'

  # Login
  curl -X POST http://localhost:8080/api/auth/login \
    -H "Content-Type: application/json" \
    -d '{
      "username": "testuser",
      "password": "Test@1234"
    }'
  ```

- [ ] Test User endpoints (with JWT token):
  ```bash
  # Create user profile
  curl -X POST http://localhost:8080/api/users/profile \
    -H "Content-Type: application/json" \
    -H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
    -d '{
      "firstName": "John",
      "lastName": "Doe",
      "country": "USA",
      "city": "New York",
      "postalCode": "10001"
    }'

  # Get user profile
  curl -X GET http://localhost:8080/api/users/profile/1 \
    -H "Authorization: Bearer <YOUR_JWT_TOKEN>"
  ```

---

## Phase 9: Development Workflow

### 9.1 Create Helper Scripts
- [ ] Create `scripts/start-all.sh`:
```bash
#!/bin/bash
echo "Starting infrastructure..."
docker-compose up -d

echo "Waiting for databases to be ready..."
sleep 10

echo "Starting Config Server..."
./gradlew :config-server:bootRun &

sleep 15

echo "Starting Eureka Server..."
./gradlew :eureka-server:bootRun &

sleep 15

echo "Starting Auth Service..."
./gradlew :auth-service:bootRun &

sleep 10

echo "Starting User Service..."
./gradlew :user-service:bootRun &

sleep 10

echo "Starting API Gateway..."
./gradlew :api-gateway:bootRun &

echo "All services started!"
```

- [ ] Make executable: `chmod +x scripts/start-all.sh`

- [ ] Create `scripts/stop-all.sh`:
```bash
#!/bin/bash
echo "Stopping all Spring Boot services..."
pkill -f "gradle.*bootRun"

echo "Stopping Docker containers..."
docker-compose down

echo "All services stopped!"
```

- [ ] Make executable: `chmod +x scripts/stop-all.sh`

### 9.2 VS Code Launch Configurations
- [ ] Create `.vscode/launch.json`:
```json
{
  "version": "0.2.0",
  "configurations": [
    {
      "type": "java",
      "name": "Config Server",
      "request": "launch",
      "mainClass": "com.postcrossing.config.ConfigServerApplication",
      "projectName": "config-server"
    },
    {
      "type": "java",
      "name": "Eureka Server",
      "request": "launch",
      "mainClass": "com.postcrossing.eureka.EurekaServerApplication",
      "projectName": "eureka-server"
    },
    {
      "type": "java",
      "name": "Auth Service",
      "request": "launch",
      "mainClass": "com.postcrossing.auth.AuthServiceApplication",
      "projectName": "auth-service"
    },
    {
      "type": "java",
      "name": "User Service",
      "request": "launch",
      "mainClass": "com.postcrossing.user.UserServiceApplication",
      "projectName": "user-service"
    },
    {
      "type": "java",
      "name": "API Gateway",
      "request": "launch",
      "mainClass": "com.postcrossing.gateway.GatewayApplication",
      "projectName": "api-gateway"
    }
  ],
  "compounds": [
    {
      "name": "All Services",
      "configurations": [
        "Config Server",
        "Eureka Server",
        "Auth Service",
        "User Service",
        "API Gateway"
      ]
    }
  ]
}
```

---

## Phase 10: Documentation & Next Steps

### 10.1 Create README.md
- [ ] Document project overview
- [ ] Document architecture diagram
- [ ] Document API endpoints
- [ ] Document how to run locally
- [ ] Document environment variables

### 10.2 Create API Documentation
- [ ] Add Springdoc OpenAPI dependency
- [ ] Configure Swagger UI
- [ ] Access at: http://localhost:8080/swagger-ui.html

### 10.3 Setup Logging & Monitoring
- [ ] Add Spring Boot Actuator to all services
- [ ] Configure logging levels
- [ ] Add health check endpoints

---

## Future Phases (Post-MVP)

### Phase 11: Postcard Service
- [ ] Design postcard entity and matching algorithm
- [ ] Implement postcard request/registration logic
- [ ] Integrate with User Service via OpenFeign
- [ ] Implement event publishing to RabbitMQ

### Phase 12: Statistics Service (Optional)
- [ ] Calculate travel distances and times
- [ ] Aggregate user statistics
- [ ] Listen to RabbitMQ events from Postcard Service

### Phase 13: Advanced Features
- [ ] Implement Resilience4j Circuit Breakers
- [ ] Add distributed tracing (Spring Cloud Sleuth + Zipkin)
- [ ] Add caching (Redis)
- [ ] Implement rate limiting

### Phase 14: AWS Deployment
- [ ] Create Dockerfiles for each service
- [ ] Setup AWS ECR repositories
- [ ] Deploy to AWS ECS/Fargate or EKS
- [ ] Setup RDS for PostgreSQL
- [ ] Setup Amazon MQ for RabbitMQ
- [ ] Configure ALB and Route53

### Phase 15: CI/CD Pipeline
- [ ] Create GitHub Actions workflows
- [ ] Automated testing on PR
- [ ] Automated deployment to AWS on merge to main

---

## Quick Reference

### Service Ports
- Config Server: 8888
- Eureka Server: 8761
- API Gateway: 8080
- Auth Service: 8081
- User Service: 8082
- PostgreSQL (auth-db): 5432
- PostgreSQL (user-db): 5433
- RabbitMQ: 5672
- RabbitMQ Management: 15672

### Useful Commands
```bash
# Build all services
./gradlew build

# Run specific service
./gradlew :service-name:bootRun

# Run tests
./gradlew test

# Check dependencies
./gradlew dependencies

# Start Docker
docker-compose up -d

# Stop Docker
docker-compose down

# View logs
docker-compose logs -f service-name

# Clean build
./gradlew clean build
```

### Default Credentials
- PostgreSQL: postgres / postgres
- RabbitMQ: guest / guest
- JWT Secret: (set in .env file)

---

## Troubleshooting

### Common Issues
1. **Port already in use**: Check and kill process using `lsof -i :PORT`
2. **Database connection refused**: Ensure Docker is running and databases are up
3. **Eureka registration failed**: Check Config Server is running first
4. **JWT validation failed**: Ensure JWT secret is consistent across services
5. **OutOfMemory errors**: Increase Docker Desktop memory allocation

### Logs Location
- Spring Boot logs: Console output or `logs/` directory
- Docker logs: `docker-compose logs service-name`

---

## Notes
- Start services in order: Config → Eureka → Auth/User → Gateway
- Always run Docker Compose before starting Spring Boot services
- Use Postman or Thunder Client for API testing
- Check Eureka dashboard to verify service registration
- JWT tokens expire after 24 hours (configurable)
