# Postcrossing Clone - Implementation Roadmap
**Tech Stack:** Java 21, Spring Boot 3.x, Gradle (Groovy), Microservices, PostgreSQL, RabbitMQ, Docker
**Target:** Mac M2, VS Code IDE, Monorepo Multi-Module Structure

---

## Phase 1: Prerequisites & Environment Setup ✅ COMPLETE

### 1.1 Verify Java Installation ✅
- [x] Java 21.0.2 LTS (Temurin) installed via SDKMAN
- [x] Verified: `java -version` and `javac -version`
- [x] `JAVA_HOME` configured
- [x] SDKMAN configured in `~/.zshrc`

### 1.2 Install Docker Desktop ✅
- [x] Docker Desktop 28.3.0 installed
- [x] Docker daemon running
- [x] Verified: `docker --version` and `docker ps`
- [ ] Allocate resources (8GB RAM, 4+ CPUs recommended)

### 1.3 Configure VS Code ✅
- [x] Extensions installed:
  - Extension Pack for Java (Microsoft)
  - Spring Boot Extension Pack (VMware)
  - Gradle for Java (Microsoft)
  - Docker (Microsoft)
  - Remote - Containers (Microsoft)
- [ ] Configure Java Runtime (Cmd+Shift+P → "Java: Configure Java Runtime")
- **Note:** Using Postman for API testing

### 1.4 Initialize Git Repository ✅
- [x] Repository initialized on `main` branch
- [x] `.gitignore` created
- [x] Initial commit: `416770a Initial setup`

---

## Phase 2: Project Structure & Monorepo Setup ✅ COMPLETE

### 2.1 Create Root Directory Structure ✅
- [x] Created module directories: config-server, eureka-server, api-gateway, auth-service, user-service, common

### 2.2 Create Root Gradle Files ✅
- [x] `settings.gradle` - defines all 6 modules
- [x] `build.gradle` - Spring Boot 3.2.2, Spring Cloud 2023.0.0, Java 21
- [x] `gradle.properties` - JVM args, caching, parallel builds

### 2.3 Initialize Gradle Wrapper ✅
- [x] Gradle 8.5 wrapper installed
- [x] Verified with `./gradlew --version`

### 2.4 Create Common Module ✅
- [x] `common/build.gradle` - Spring Web, Validation dependencies
- [x] Configured as library (bootJar disabled, jar enabled)
- [x] Created DTOs: `ErrorResponse`, `ApiResponse`
- [x] Created `GlobalExceptionHandler` for centralized error handling
- [x] Build successful

---

## Phase 3: Infrastructure Services ✅ COMPLETE

### 3.1 Config Server ✅ (Port 8888)
- [x] `config-server/build.gradle` - Spring Cloud Config Server dependency
- [x] `ConfigServerApplication.java` with `@EnableConfigServer`
- [x] `application.yml` - points to Git-backed config repo
- [x] Created `~/config-repo` with service configurations:
  - eureka-server.yml
  - api-gateway.yml
  - auth-service.yml
  - user-service.yml
- [x] Build successful (2m 53s)

### 3.2 Eureka Server ✅ (Port 8761)
- [x] `eureka-server/build.gradle` - Netflix Eureka Server + Config Client
- [x] `EurekaServerApplication.java` with `@EnableEurekaServer`
- [x] `application.yml` - connects to Config Server
- [x] Build successful

### 3.3 API Gateway ✅ (Port 8080)
- [x] `api-gateway/build.gradle` - Spring Cloud Gateway, Eureka Client, JWT dependencies
- [x] `GatewayApplication.java`
- [x] `application.yml` - connects to Config Server
- [x] Routes configured in config repo:
  - `/api/auth/**` → auth-service
  - `/api/users/**` → user-service
- [x] `CorsConfig.java` - CORS for localhost:3000, localhost:4200
- [x] JWT authentication filter (`JwtAuthenticationFilter.java` - GlobalFilter)
- [x] Build successful

---

## Phase 4: Auth Service (Security & Identity) ✅ COMPLETE

### 4.1 Create Auth Service Structure (Port 8081) ✅
- [x] Create `auth-service/build.gradle` with dependencies:
  - Spring Web, Security, Data JPA, Validation
  - Eureka Client, Config Client
  - JWT (jjwt-api, jjwt-impl, jjwt-jackson)
  - PostgreSQL driver
- [x] Create `application.yml` - connects to Config Server
- [x] Config in `~/config-repo/auth-service.yml`:
  - PostgreSQL connection (localhost:5432/auth_db)
  - JPA/Hibernate settings
  - JWT secret and expiration (24 hours)

### 4.2 Implement Security Domain Models ✅
- [x] User entity (id, username, email, password, roles, enabled, createdAt)
- [x] Role enum (ROLE_USER, ROLE_ADMIN)
- [x] UserRepository interface

### 4.3 Implement JWT Utilities ✅
- [x] JwtUtil class (generateToken, validateToken, extractUsername, extractRoles)

### 4.4 Implement Authentication Logic ✅
- [x] DTOs: RegisterRequest, LoginRequest, AuthResponse, ValidateTokenRequest, ValidateTokenResponse
- [x] CustomUserDetailsService implementation
- [x] AuthService (register, login, validateToken)
- [x] AuthController with endpoints:
  - POST /auth/register
  - POST /auth/login
  - POST /auth/validate (for gateway)
  - GET /auth/health

### 4.5 Configure Spring Security ✅
- [x] SecurityConfig class
- [x] BCryptPasswordEncoder bean
- [x] AuthenticationManager configuration
- [x] Permit /auth/register and /auth/login
- [x] Secure all other endpoints
- [x] Build successful (72MB JAR generated)

---

## Phase 5: User Service ✅ COMPLETE

### 5.1 Create User Service Structure (Port 8082) ✅
- [x] Create `user-service/build.gradle` with dependencies:
  - Common module (project dependency)
  - Spring Web, Data JPA, Validation, AMQP
  - Eureka Client, Config Client
  - PostgreSQL driver
- [x] Create `application.yml` - connects to Config Server
- [x] Config in `~/config-repo/user-service.yml`:
  - PostgreSQL connection (localhost:5433/user_db)
  - RabbitMQ connection
  - JPA/Hibernate settings

### 5.2 Implement User Domain Models ✅
- [x] UserProfile entity (id, userId, firstName, lastName, country, city, address, postalCode, bio, memberSince, totalSent, totalReceived, profileImageUrl)
- [x] UserProfileRepository interface with findByUserId, existsByUserId, deleteByUserId

### 5.3 Implement User Service Logic ✅
- [x] DTOs: UserProfileRequest, UserProfileResponse
- [x] UserProfileService (createProfile, updateProfile, getProfileByUserId, getAllProfiles, deleteProfile)
- [x] UserProfileController with endpoints:
  - POST /users/profile
  - GET /users/profile/{userId}
  - PUT /users/profile/{userId}
  - DELETE /users/profile/{userId}
  - GET /users (admin only)
  - GET /users/health

### 5.4 Implement Role-Based Authorization ✅
- [x] AuthorizationHeaderFilter to log user ID and roles from headers
- [x] Controller-level authorization: users can only access their own profile
- [x] Admin role check for admin endpoints (GET /users)
- [x] Build successful (70MB JAR generated)

---

## Phase 6: Docker Compose for Local Development ✅ COMPLETE

### 6.1 Create docker-compose.yml ✅
- [x] PostgreSQL for Auth Service (port 5432) - postgres:16-alpine
- [x] PostgreSQL for User Service (port 5433) - postgres:16-alpine
- [x] RabbitMQ with management UI (ports 5672, 15672) - rabbitmq:3.13-management-alpine
- [x] Configure volumes (auth-db-data, user-db-data, rabbitmq-data)
- [x] Configure network (postcrossing-network)
- [x] Health checks for all services
- [x] Create `.env` file for secrets (JWT_SECRET, POSTGRES_PASSWORD, RABBITMQ credentials)

### 6.2 Update Application Configs ✅
- [x] Use environment variables for database passwords in auth-service.yml
- [x] Use environment variables for database passwords in user-service.yml
- [x] Use environment variables for RabbitMQ credentials in user-service.yml
- [x] Verified user-service connects to port 5433

---

## Phase 7: Testing Setup

### 7.1 Configure Test Dependencies
- [ ] Add to root build.gradle: Spring Boot Test, Security Test, Testcontainers (core, postgresql, junit-jupiter)

### 7.2 Create Test Classes
- [ ] Auth Service: Unit tests (AuthServiceTest), Integration tests (AuthControllerIntegrationTest)
- [ ] User Service: Unit tests (UserServiceTest), Integration tests (UserControllerIntegrationTest)

### 7.3 Create Test Configuration
- [ ] Test application.yml with H2 or Testcontainers config

---

## Phase 8: Build & Run Locally ✅ COMPLETE

### 8.1 Build All Services ✅
- [x] `./gradlew clean build` - BUILD SUCCESSFUL (all 6 modules)
- [x] Verify JARs in build/libs/ directories (config-server 38MB, eureka-server 52MB, api-gateway 52MB, auth-service 72MB, user-service 70MB)

### 8.2 Start Infrastructure ✅
- [x] `docker-compose up -d` - All containers healthy
- [x] Verify PostgreSQL databases are accessible (auth-db:5432, user-db:5433)
- [x] Verify RabbitMQ management UI: http://localhost:15672
- [x] **Fix:** Stopped local PostgreSQL@15 (port conflict with Docker on port 5432)

### 8.3 Start Microservices (in order) ✅
- [x] Config Server: `java -jar config-server.jar` → http://localhost:8888 ✅
- [x] Eureka Server: `java -jar eureka-server.jar` → http://localhost:8761 ✅
- [x] Auth Service: `java -jar auth-service.jar` → Registered in Eureka ✅
- [x] User Service: `java -jar user-service.jar` → Registered in Eureka ✅
- [x] API Gateway: `java -jar api-gateway.jar` → http://localhost:8080 ✅
- [x] All 3 business services registered in Eureka (API-GATEWAY, AUTH-SERVICE, USER-SERVICE)
- [x] **Fix:** Updated eureka-server & api-gateway application.yml to use `spring.config.import` (Spring Cloud 2023.x format)
- [x] **Fix:** Aligned JWT secret defaults across auth-service and api-gateway configs
- [x] **Fix:** Removed unused Redis dependency from api-gateway
- [x] **Added:** `JwtAuthenticationFilter.java` in api-gateway (extracts JWT claims, forwards X-User-Id/X-User-Roles headers)

### 8.4 Test the API with curl ✅
- [x] Registration: POST /api/auth/register → Returns JWT token + user info
- [x] Login: POST /api/auth/login → Returns JWT token
- [x] Create profile: POST /api/users/profile (with JWT) → 201 Created
- [x] Get profile: GET /api/users/profile/{userId} (with JWT) → 200 OK
- [x] Update profile: PUT /api/users/profile/{userId} (with JWT) → 200 OK
- [x] Unauthorized access: No token → 401 Unauthorized
- [x] Duplicate registration: → "Username already exists"
- [x] Wrong password: → "Invalid username or password"
- [ ] Test the API with Postman (manual)

---

## Phase 9: Development Workflow ✅ COMPLETE

### 9.1 Create Helper Scripts ✅
- [x] `scripts/start-all.sh` - Start infrastructure and all services (with `--skip-build`, `--skip-docker` flags)
- [x] `scripts/stop-all.sh` - Stop all services and Docker containers (with `--keep-docker` flag)
- [x] Make scripts executable: `chmod +x scripts/*.sh`
- [x] Scripts use PID files for reliable process management
- [x] Color-coded output with port readiness checks

### 9.2 VS Code Launch Configurations ✅
- [x] Create `.vscode/launch.json` with configurations for all 5 services
- [x] Create compound configuration "All Services" to launch all together
- [x] Each config uses `envFile` for `.env` variable injection

---

## Phase 10: Documentation & Next Steps ✅ COMPLETE

### 10.1 Create README.md ✅
- [x] Project overview and architecture (completed in Phase 8)
- [x] API endpoints documentation
- [x] Local development setup instructions
- [x] Environment variables reference
- [x] Updated with Phase 9/10 content (scripts, Swagger, Actuator)

### 10.2 Create API Documentation ✅
- [x] Added `springdoc-openapi-starter-webmvc-ui:2.3.0` to auth-service and user-service
- [x] Created `OpenApiConfig.java` with JWT Bearer security scheme in both services
- [x] Permitted Swagger UI paths in Spring Security (`/v3/api-docs/**`, `/swagger-ui/**`)
- [x] Auth Service Swagger UI: http://localhost:8081/swagger-ui.html
- [x] User Service Swagger UI: http://localhost:8082/swagger-ui.html

### 10.3 Setup Logging & Monitoring ✅
- [x] Added `spring-boot-starter-actuator` to auth-service, user-service, api-gateway
- [x] Configured Actuator endpoints in config repo: health, info, metrics, env
- [x] API Gateway also exposes `gateway` actuator endpoint for route inspection
- [x] Configured logging levels per service (DEBUG for app packages, INFO for frameworks)
- [x] Permitted `/actuator` paths through JWT filter in API Gateway
- [x] BUILD SUCCESSFUL with all changes

---

## Future Phases (Post-MVP)

### Phase 11: Postcard Service
- [ ] Design postcard entity and matching algorithm
- [ ] Implement postcard request/registration logic
- [ ] Integrate with User Service via OpenFeign
- [ ] Implement event publishing to RabbitMQ

### Phase 12: Statistics Service
- [ ] Calculate travel distances and times
- [ ] Aggregate user statistics
- [ ] Listen to RabbitMQ events

### Phase 13: Advanced Features
- [ ] Resilience4j Circuit Breakers
- [ ] Distributed tracing (Spring Cloud Sleuth + Zipkin)
- [ ] Redis caching
- [ ] Rate limiting

### Phase 14: AWS Deployment
- [ ] Create Dockerfiles for each service
- [ ] Setup AWS ECR repositories
- [ ] Deploy to ECS/Fargate or EKS
- [ ] Setup RDS for PostgreSQL
- [ ] Setup Amazon MQ for RabbitMQ
- [ ] Configure ALB and Route53

### Phase 15: CI/CD Pipeline
- [ ] GitHub Actions workflows
- [ ] Automated testing on PR
- [ ] Automated deployment on merge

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

### Key Commands
- Build all: `./gradlew build`
- Run service: `./gradlew :service-name:bootRun`
- Run tests: `./gradlew test`
- Start Docker: `docker-compose up -d`
- Stop Docker: `docker-compose down`
- View logs: `docker-compose logs -f service-name`

### Default Credentials
- PostgreSQL: postgres / postgres
- RabbitMQ: guest / guest

---

## Troubleshooting

### Common Issues
1. **Port already in use**: `lsof -i :PORT` to find and kill process
2. **Database connection refused**: Ensure Docker is running
3. **Eureka registration failed**: Start Config Server first
4. **JWT validation failed**: Check JWT secret consistency
5. **OutOfMemory errors**: Increase Docker Desktop memory

### Startup Order
Always start in this order:
1. Docker Compose (databases, RabbitMQ)
2. Config Server
3. Eureka Server
4. Auth Service & User Service
5. API Gateway

---

## Notes
- Use Postman for API testing
- Check Eureka dashboard (http://localhost:8761) to verify service registration
- JWT tokens expire after 24 hours (configurable)
- All configs are centralized in `~/config-repo`
