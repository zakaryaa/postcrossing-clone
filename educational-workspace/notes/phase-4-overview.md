# Phase 4: Auth Service - Spring Security & JWT Authentication

## Table of Contents
1. [Introduction](#introduction)
2. [Authentication vs Authorization](#authentication-vs-authorization)
3. [Why JWT?](#why-jwt)
4. [Spring Security Architecture](#spring-security-architecture)
5. [Auth Service Architecture](#auth-service-architecture)
6. [Security Patterns](#security-patterns)
7. [Build Configuration](#build-configuration)

---

## Introduction

Phase 4 implements the **Auth Service**, responsible for:
- User registration
- User login (authentication)
- JWT token generation
- Token validation for other services

This is the **security foundation** of our microservices architecture.

### What Does Auth Service Do?

```
┌──────────────────────────────────────────────────┐
│              Auth Service (:8081)                │
│                                                   │
│  Endpoints:                                      │
│  ┌────────────────────────────────────────────┐ │
│  │ POST /auth/register                        │ │
│  │   - Register new user                      │ │
│  │   - Hash password with BCrypt              │ │
│  │   - Store in PostgreSQL                    │ │
│  │   - Generate JWT token                     │ │
│  └────────────────────────────────────────────┘ │
│                                                   │
│  ┌────────────────────────────────────────────┐ │
│  │ POST /auth/login                           │ │
│  │   - Validate username/password             │ │
│  │   - Generate JWT token                     │ │
│  │   - Return token to client                 │ │
│  └────────────────────────────────────────────┘ │
│                                                   │
│  ┌────────────────────────────────────────────┐ │
│  │ POST /auth/validate                        │ │
│  │   - Validate JWT token                     │ │
│  │   - Extract user info                      │ │
│  │   - Used by API Gateway & other services   │ │
│  └────────────────────────────────────────────┘ │
│                                                   │
│  ┌────────────────────────────────────────────┐ │
│  │ GET /auth/health                           │ │
│  │   - Health check endpoint                  │ │
│  └────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────┘
```

---

## Authentication vs Authorization

### Authentication
**"Who are you?"**

Verifies the identity of a user.

**Examples**:
- Login with username/password
- OAuth (Google, Facebook login)
- Biometric authentication

**In Our System**:
```java
// User proves identity
POST /auth/login
{
  "username": "john_doe",
  "password": "SecurePass123"
}

// System validates and returns proof (JWT token)
Response:
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "username": "john_doe"
}
```

---

### Authorization
**"What are you allowed to do?"**

Determines what resources a user can access.

**Examples**:
- Admin can delete users
- Regular user can only edit their own profile
- Guest can only view public content

**In Our System**:
```java
@GetMapping("/users")
@PreAuthorize("hasRole('ADMIN')")  // Authorization check
public List<User> getAllUsers() {
    // Only admins can access
}

@GetMapping("/users/profile/{userId}")
public UserProfile getProfile(@PathVariable String userId) {
    // Check if user can access this profile
    if (!currentUser.isAdmin() && !currentUser.getId().equals(userId)) {
        throw new ForbiddenException();
    }
}
```

---

### The Flow

```
1. Authentication (Auth Service)
   User login → Validate credentials → Issue JWT token

2. Authorization (Each Service)
   Request with JWT → Validate token → Check permissions → Allow/Deny
```

**Example Scenario**:
```
User: "I want to view all users"

Authentication:
  ✅ Token is valid → User is "john_doe"

Authorization:
  ❌ john_doe has role "USER", not "ADMIN"
  → Access Denied (403 Forbidden)
```

---

## Why JWT?

### Traditional Session-Based Authentication

**How it works**:
```
1. User logs in
2. Server creates session, stores in memory/database
3. Server sends session ID cookie to client
4. Client sends cookie with each request
5. Server looks up session to verify user
```

**Architecture**:
```
┌─────────┐          ┌─────────────────────┐
│ Client  │          │  Server             │
│         │          │  ┌───────────────┐  │
│         │  Login   │  │ Session Store │  │
│         │─────────→│  │ - session123: │  │
│         │          │  │   {user: john}│  │
│         │          │  └───────────────┘  │
│         │←─────────│                     │
│         │ Cookie:  │                     │
│         │ session123                     │
│         │          │                     │
│         │  Request │                     │
│         │  + Cookie│                     │
│         │─────────→│  Lookup session123  │
│         │          │  → Find user: john  │
└─────────┘          └─────────────────────┘
```

**Problems in Microservices**:
1. **Shared Session Store**: All services need access to the same session database
2. **Scalability**: Session store becomes a bottleneck
3. **Tight Coupling**: Services depend on shared state
4. **Cross-Service Authentication**: How does user-service verify a session from auth-service?

---

### JWT (JSON Web Token)

**How it works**:
```
1. User logs in
2. Server creates JWT token (self-contained)
3. Server signs token with secret key
4. Client stores token (localStorage, cookie)
5. Client sends token with each request
6. Server verifies token signature (no database lookup)
```

**Architecture**:
```
┌─────────┐          ┌─────────────────────┐
│ Client  │          │  Auth Service       │
│         │  Login   │                     │
│         │─────────→│  Generate JWT       │
│         │          │  {                  │
│         │          │    "sub": "john",   │
│         │          │    "role": "USER"   │
│         │          │  }                  │
│         │←─────────│  Sign with secret   │
│         │ Token:   │                     │
│         │ eyJhbGc...│                     │
│         │          │                     │
│         │  Request │  ┌───────────────┐  │
│         │  + Token │  │ User Service  │  │
│         │──────────┼─→│               │  │
│         │          │  │ Verify token  │  │
│         │          │  │ (no DB call!) │  │
└─────────┘          │  └───────────────┘  │
                     └─────────────────────┘
```

**Benefits for Microservices**:
1. ✅ **Stateless**: No session store needed
2. ✅ **Scalable**: Services can verify tokens independently
3. ✅ **Decoupled**: Services don't share state
4. ✅ **Cross-Service**: All services can validate tokens with shared secret

---

### JWT Structure

A JWT has three parts (separated by `.`):

```
eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJqb2huX2RvZSIsInJvbGVzIjpbIlJPTEVfVVNFUiJdLCJpYXQiOjE3MDc0OTI2MDAsImV4cCI6MTcwNzU3OTAwMH0.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c
│                                     │                                                                                                                      │                                              │
│         Header (Base64)             │                                  Payload (Base64)                                                                    │           Signature (HMAC)                   │
```

#### 1. Header
```json
{
  "alg": "HS256",  // Algorithm: HMAC SHA-256
  "typ": "JWT"     // Type: JWT
}
```

#### 2. Payload (Claims)
```json
{
  "sub": "john_doe",                  // Subject (username)
  "roles": ["ROLE_USER"],             // User roles
  "iat": 1707492600,                  // Issued At (timestamp)
  "exp": 1707579000                   // Expiration (timestamp)
}
```

**Standard Claims**:
- `sub` (subject): User identifier
- `iat` (issued at): When token was created
- `exp` (expiration): When token expires
- `iss` (issuer): Who issued the token

**Custom Claims**:
- `roles`: User permissions
- `email`: User email
- Any application-specific data

#### 3. Signature
```
HMACSHA256(
  base64UrlEncode(header) + "." + base64UrlEncode(payload),
  secret_key
)
```

**Purpose**: Ensures token hasn't been tampered with.

**Verification**:
```java
// Client sends token
String token = "eyJhbGc...";

// Server verifies
String[] parts = token.split("\\.");
String header = parts[0];
String payload = parts[1];
String signature = parts[2];

String expectedSignature = HMACSHA256(header + "." + payload, SECRET_KEY);

if (signature.equals(expectedSignature)) {
    // ✅ Token is valid and untampered
} else {
    // ❌ Token has been modified
}
```

---

### JWT vs Session

| Feature | Session-Based | JWT |
|---------|---------------|-----|
| **Storage** | Server (session store) | Client (localStorage/cookie) |
| **Stateful** | Yes (server stores session) | No (token is self-contained) |
| **Scalability** | Requires shared session store | Each service validates independently |
| **Revocation** | Easy (delete session) | Hard (token valid until expiration) |
| **Database Lookups** | Yes (every request) | No (verify signature only) |
| **Size** | Small (session ID) | Large (~200-500 bytes) |
| **Best For** | Monoliths | Microservices, SPAs |

---

## Spring Security Architecture

### What is Spring Security?

**Spring Security** is a comprehensive security framework for Java applications. It provides:
- Authentication (login)
- Authorization (access control)
- Protection against attacks (CSRF, XSS, etc.)

### Core Concepts

#### 1. SecurityFilterChain

Spring Security uses a **chain of filters** to process requests:

```
HTTP Request
    ↓
┌─────────────────────────────────────────────┐
│        Security Filter Chain                │
│                                              │
│  ┌────────────────────────────────────────┐ │
│  │ UsernamePasswordAuthenticationFilter   │ │
│  │  - Intercepts /login                   │ │
│  │  - Extracts username/password          │ │
│  └───────────────┬────────────────────────┘ │
│                  ↓                           │
│  ┌────────────────────────────────────────┐ │
│  │ AuthenticationManager                  │ │
│  │  - Delegates to AuthenticationProvider │ │
│  └───────────────┬────────────────────────┘ │
│                  ↓                           │
│  ┌────────────────────────────────────────┐ │
│  │ DaoAuthenticationProvider              │ │
│  │  - Loads user from UserDetailsService  │ │
│  │  - Compares passwords                  │ │
│  └───────────────┬────────────────────────┘ │
│                  ↓                           │
│  ┌────────────────────────────────────────┐ │
│  │ FilterSecurityInterceptor              │ │
│  │  - Checks authorization (roles)        │ │
│  └────────────────────────────────────────┘ │
└────────────────┬────────────────────────────┘
                 ↓
         Controller Method
```

---

#### 2. Authentication

**Authentication** object represents the currently authenticated user.

```java
public interface Authentication {
    String getName();                    // Username
    Object getCredentials();             // Password (cleared after auth)
    Object getPrincipal();               // User object
    Collection<GrantedAuthority> getAuthorities();  // Roles
    boolean isAuthenticated();
}
```

**Example**:
```java
Authentication auth = SecurityContextHolder.getContext().getAuthentication();
String username = auth.getName();                // "john_doe"
Collection<GrantedAuthority> roles = auth.getAuthorities();  // [ROLE_USER]
```

---

#### 3. UserDetails

**UserDetails** represents a user in Spring Security.

```java
public interface UserDetails {
    String getUsername();
    String getPassword();
    Collection<? extends GrantedAuthority> getAuthorities();  // Roles
    boolean isAccountNonExpired();
    boolean isAccountNonLocked();
    boolean isCredentialsNonExpired();
    boolean isEnabled();
}
```

**Our Implementation** (User entity implements UserDetails):
```java
@Entity
public class User implements UserDetails {
    private String username;
    private String password;  // BCrypt hashed
    private Set<Role> roles;
    private boolean enabled;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream()
            .map(role -> new SimpleGrantedAuthority(role.name()))
            .collect(Collectors.toSet());
    }
}
```

---

#### 4. UserDetailsService

**UserDetailsService** loads user data from database.

```java
public interface UserDetailsService {
    UserDetails loadUserByUsername(String username) throws UsernameNotFoundException;
}
```

**Our Implementation**:
```java
@Service
public class CustomUserDetailsService implements UserDetailsService {
    @Autowired
    private UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String username) {
        return userRepository.findByUsername(username)
            .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }
}
```

---

#### 5. PasswordEncoder

**PasswordEncoder** hashes passwords.

```java
public interface PasswordEncoder {
    String encode(CharSequence rawPassword);              // Hash password
    boolean matches(CharSequence raw, String encoded);    // Verify password
}
```

**BCryptPasswordEncoder** (our choice):
```java
PasswordEncoder encoder = new BCryptPasswordEncoder();

// Registration
String hashed = encoder.encode("SecurePass123");
// $2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy

// Login
boolean matches = encoder.matches("SecurePass123", hashed);  // true
```

**Why BCrypt?**
- Adaptive hashing (configurable work factor)
- Automatically salts passwords
- Resistant to rainbow table attacks
- Industry standard

---

## Auth Service Architecture

### Component Diagram

```
┌─────────────────────────────────────────────────────────┐
│                   Auth Service                          │
│                                                          │
│  ┌────────────────────────────────────────────────────┐ │
│  │           Controllers                              │ │
│  │  ┌──────────────────────────────────────────────┐ │ │
│  │  │ AuthController                               │ │ │
│  │  │  - POST /auth/register                       │ │ │
│  │  │  - POST /auth/login                          │ │ │
│  │  │  - POST /auth/validate                       │ │ │
│  │  └────────────────┬─────────────────────────────┘ │ │
│  └─────────────────── ┤ ─────────────────────────────┘ │
│                       ↓                                 │
│  ┌────────────────────────────────────────────────────┐ │
│  │           Services                                 │ │
│  │  ┌──────────────────────────────────────────────┐ │ │
│  │  │ AuthService                                  │ │ │
│  │  │  - register(RegisterRequest)                 │ │ │
│  │  │  - login(LoginRequest)                       │ │ │
│  │  │  - validateToken(String token)               │ │ │
│  │  └────────────────┬─────────────────────────────┘ │ │
│  └─────────────────── ┤ ─────────────────────────────┘ │
│                       ↓                                 │
│  ┌────────────────────────────────────────────────────┐ │
│  │           Security                                 │ │
│  │  ┌──────────────────────────────────────────────┐ │ │
│  │  │ JwtUtil                                      │ │ │
│  │  │  - generateToken(UserDetails)                │ │ │
│  │  │  - validateToken(String token)               │ │ │
│  │  │  - extractUsername(String token)             │ │ │
│  │  └──────────────────────────────────────────────┘ │ │
│  │  ┌──────────────────────────────────────────────┐ │ │
│  │  │ CustomUserDetailsService                     │ │ │
│  │  │  - loadUserByUsername(String)                │ │ │
│  │  └────────────────┬─────────────────────────────┘ │ │
│  └─────────────────── ┤ ─────────────────────────────┘ │
│                       ↓                                 │
│  ┌────────────────────────────────────────────────────┐ │
│  │           Repository                               │ │
│  │  ┌──────────────────────────────────────────────┐ │ │
│  │  │ UserRepository                               │ │ │
│  │  │  - findByUsername(String)                    │ │ │
│  │  │  - existsByUsername(String)                  │ │ │
│  │  │  - save(User)                                │ │ │
│  │  └────────────────┬─────────────────────────────┘ │ │
│  └─────────────────── ┤ ─────────────────────────────┘ │
│                       ↓                                 │
│  ┌────────────────────────────────────────────────────┐ │
│  │           Database                                 │ │
│  │       PostgreSQL (auth_db)                         │ │
│  │  ┌──────────────────────────────────────────────┐ │ │
│  │  │ users table                                  │ │ │
│  │  │  - id, username, email, password, roles      │ │ │
│  │  └──────────────────────────────────────────────┘ │ │
│  └────────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────────┘
```

---

### Registration Flow

```
1. Client → POST /api/auth/register
   {
     "username": "john_doe",
     "email": "john@example.com",
     "password": "SecurePass123"
   }

2. AuthController receives request
   ↓
3. Validates input (@Valid annotation)
   ↓
4. AuthService.register()
   ↓
5. Check if username exists
   ↓
6. Hash password with BCrypt
   password: "SecurePass123"
   hashed: "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"
   ↓
7. Create User entity
   User user = new User();
   user.setUsername("john_doe");
   user.setEmail("john@example.com");
   user.setPassword(hashed);
   user.setRoles(Set.of(Role.ROLE_USER));
   user.setEnabled(true);
   ↓
8. Save to PostgreSQL
   userRepository.save(user);
   ↓
9. Generate JWT token
   JwtUtil.generateToken(user);
   ↓
10. Return response
    {
      "token": "eyJhbGc...",
      "username": "john_doe",
      "roles": ["ROLE_USER"]
    }
```

---

### Login Flow

```
1. Client → POST /api/auth/login
   {
     "username": "john_doe",
     "password": "SecurePass123"
   }

2. AuthController receives request
   ↓
3. AuthService.login()
   ↓
4. AuthenticationManager.authenticate()
   ↓
5. UserDetailsService loads user from database
   ↓
6. PasswordEncoder checks password
   BCrypt.matches("SecurePass123", "$2a$10$N9qo...")  → true
   ↓
7. Authentication successful
   ↓
8. JwtUtil generates token
   ↓
9. Return response
   {
     "token": "eyJhbGc...",
     "username": "john_doe",
     "roles": ["ROLE_USER"]
   }
```

---

### Token Validation Flow

```
1. API Gateway → POST /auth/validate
   {
     "token": "eyJhbGc..."
   }

2. AuthController receives request
   ↓
3. AuthService.validateToken()
   ↓
4. JwtUtil.validateToken(token)
   - Parse token
   - Verify signature
   - Check expiration
   ↓
5. Extract claims
   - Username: "john_doe"
   - Roles: ["ROLE_USER"]
   ↓
6. Return validation response
   {
     "valid": true,
     "username": "john_doe",
     "roles": ["ROLE_USER"]
   }
```

---

## Security Patterns

### 1. Password Hashing

**Never store plain-text passwords!**

```java
// ❌ WRONG
user.setPassword("SecurePass123");  // Plain text in database

// ✅ CORRECT
String hashed = passwordEncoder.encode("SecurePass123");
user.setPassword(hashed);  // Hashed in database
```

**BCrypt Output**:
```
$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy
│  │  │                                                      │
│  │  │                                                      └─ Hash
│  │  └─ Salt (random, unique per password)
│  └─ Cost factor (2^10 = 1024 rounds)
└─ Algorithm version (2a)
```

**Benefits**:
- Each password has unique salt (prevents rainbow tables)
- Adaptive cost (increase rounds as hardware improves)
- One-way hash (can't reverse to get original password)

---

### 2. JWT Expiration

**Tokens should expire to limit damage if stolen.**

```java
// Token expires in 24 hours
long expirationMs = 86400000;  // 24 * 60 * 60 * 1000

Claims claims = Jwts.claims().setSubject(username);
Date now = new Date();
Date expiry = new Date(now.getTime() + expirationMs);

String token = Jwts.builder()
    .setClaims(claims)
    .setIssuedAt(now)
    .setExpiration(expiry)  // Token expires in 24 hours
    .signWith(key, SignatureAlgorithm.HS256)
    .compact();
```

**Validation**:
```java
try {
    Claims claims = Jwts.parser()
        .setSigningKey(secret)
        .parseClaimsJws(token)
        .getBody();

    // Token is valid (not expired)
} catch (ExpiredJwtException e) {
    // Token has expired
}
```

---

### 3. Role-Based Access Control (RBAC)

```java
public enum Role {
    ROLE_USER,      // Regular user
    ROLE_ADMIN      // Administrator
}

@Entity
public class User {
    @ElementCollection(fetch = FetchType.EAGER)
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();
}
```

**Usage in Controllers**:
```java
@GetMapping("/users")
@PreAuthorize("hasRole('ADMIN')")  // Only admins
public List<User> getAllUsers() {
    return userService.getAllUsers();
}

@GetMapping("/users/profile")
@PreAuthorize("hasRole('USER')")  // Any authenticated user
public UserProfile getMyProfile() {
    return userService.getCurrentUserProfile();
}
```

---

### 4. HTTPS in Production

**Development**: HTTP is acceptable (localhost)

**Production**: HTTPS is mandatory

```yaml
# Production configuration
server:
  ssl:
    key-store: classpath:keystore.p12
    key-store-password: ${SSL_PASSWORD}
    key-store-type: PKCS12
    key-alias: tomcat
```

**Why HTTPS?**
- JWT tokens sent in Authorization header
- Without HTTPS, tokens can be intercepted (man-in-the-middle attack)
- HTTPS encrypts all traffic

---

## Build Configuration

**File**: [auth-service/build.gradle](../auth-service/build.gradle)

```groovy
dependencies {
    // Spring Boot Starters
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-security'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-validation'

    // Spring Cloud
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-client'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'

    // JWT Dependencies
    implementation 'io.jsonwebtoken:jjwt-api:0.12.3'
    runtimeOnly 'io.jsonwebtoken:jjwt-impl:0.12.3'
    runtimeOnly 'io.jsonwebtoken:jjwt-jackson:0.12.3'

    // PostgreSQL
    runtimeOnly 'org.postgresql:postgresql'

    // Lombok
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'

    // Testing
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
    testImplementation 'org.springframework.security:spring-security-test'
}
```

### Key Dependencies

1. **spring-boot-starter-security**: Spring Security framework
2. **spring-boot-starter-data-jpa**: JPA/Hibernate for database access
3. **jjwt-***: JWT library by Java JWT (JJWT)
4. **postgresql**: PostgreSQL JDBC driver

We'll dive into each dependency in detail in the following sections.

---

## Summary

Phase 4 implements authentication and authorization:

1. **Authentication**: User login with username/password
2. **JWT Tokens**: Stateless, self-contained tokens for microservices
3. **Spring Security**: Comprehensive security framework
4. **Password Hashing**: BCrypt for secure password storage
5. **Role-Based Access**: RBAC for authorization

**Key Components**:
- **AuthController**: REST endpoints for auth operations
- **AuthService**: Business logic for registration, login, validation
- **JwtUtil**: JWT token generation and validation
- **UserDetailsService**: Loads users from database
- **SecurityConfig**: Spring Security configuration

**Security Principles**:
- ✅ Never store plain-text passwords
- ✅ Use HTTPS in production
- ✅ Tokens should expire
- ✅ Implement role-based access control
- ✅ Validate all input

Next, we'll dive deep into:
- Phase 4.1: Domain Models & JPA (User, Role, Repository)
- Phase 4.2: JWT Authentication Implementation
- Phase 4.3: Spring Security Configuration
