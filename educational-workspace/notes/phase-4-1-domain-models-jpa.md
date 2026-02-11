# Phase 4.1: Domain Models & JPA - User, Role, Repository

## Table of Contents
1. [Introduction to JPA](#introduction-to-jpa)
2. [Role Enum](#role-enum)
3. [User Entity](#user-entity)
4. [UserRepository](#userrepository)
5. [Database Schema](#database-schema)
6. [JPA Configuration](#jpa-configuration)

---

## Introduction to JPA

### What is JPA?

**JPA** (Java Persistence API) is a Java specification for object-relational mapping (ORM). It allows you to:
- Map Java objects to database tables
- Query databases using Java objects (not SQL)
- Manage relationships between entities

### JPA vs Hibernate

| JPA | Hibernate |
|-----|-----------|
| Specification (interface) | Implementation |
| Defines standard API | Actual ORM framework |
| Part of Jakarta EE | Independent project |

**Relationship**:
```
JPA (Specification)
    ↑ implements
Hibernate (Implementation)
```

Spring Boot uses Hibernate as the default JPA implementation.

---

### Key JPA Concepts

#### 1. Entity
A Java class mapped to a database table.

```java
@Entity  // Marks class as JPA entity
@Table(name = "users")  // Maps to 'users' table
public class User {
    @Id  // Primary key
    private Long id;
}
```

---

#### 2. Persistence Context
A managed set of entity instances. Hibernate tracks changes to entities and synchronizes them with the database.

```java
User user = new User();
user.setUsername("john");

entityManager.persist(user);  // Entity is now MANAGED
user.setEmail("john@example.com");  // Change is tracked

entityManager.flush();  // Hibernate executes UPDATE SQL
```

---

#### 3. Repository Pattern
Spring Data JPA provides repositories to abstract database operations.

```java
public interface UserRepository extends JpaRepository<User, Long> {
    // Spring Data generates implementation automatically!
    Optional<User> findByUsername(String username);
}
```

---

## Role Enum

**File**: [auth-service/src/main/java/com/postcrossing/auth/model/Role.java](../auth-service/src/main/java/com/postcrossing/auth/model/Role.java)

```java
package com.postcrossing.auth.model;

/**
 * Role enumeration for user authorization
 */
public enum Role {
    ROLE_USER,
    ROLE_ADMIN
}
```

---

### Why an Enum?

**Advantages of Enum over Strings**:

```java
// ❌ String-based roles (error-prone)
user.setRole("ROLE_USER");  // Typo: "ROLE_UESR" would compile!

// ✅ Enum-based roles (type-safe)
user.setRoles(Set.of(Role.ROLE_USER));  // Typo would be caught at compile time
```

**Benefits**:
1. **Type Safety**: Compiler catches typos
2. **IDE Support**: Auto-completion shows available roles
3. **Refactoring**: Easy to rename roles across codebase
4. **Documentation**: Self-documenting (see all possible roles)

---

### Naming Convention: ROLE_ Prefix

**Spring Security Convention**: Roles should start with `ROLE_`.

```java
// Spring Security checks roles with this prefix
@PreAuthorize("hasRole('USER')")  // Looks for "ROLE_USER"
public void someMethod() { }

// Without prefix, you need:
@PreAuthorize("hasAuthority('USER')")
```

**Why the convention?**
- Consistency with Spring Security
- Distinguishes roles from other authorities
- Works seamlessly with `@PreAuthorize("hasRole('...')")`

---

### Role Hierarchy (Future Enhancement)

In complex systems, you might implement role hierarchy:

```java
@Bean
public RoleHierarchy roleHierarchy() {
    RoleHierarchyImpl hierarchy = new RoleHierarchyImpl();
    hierarchy.setHierarchy("ROLE_ADMIN > ROLE_USER");
    return hierarchy;
}
```

**Effect**: Admins automatically have USER permissions.

```java
@PreAuthorize("hasRole('USER')")
public void viewProfile() {
    // Both ROLE_USER and ROLE_ADMIN can access
}
```

---

## User Entity

**File**: [auth-service/src/main/java/com/postcrossing/auth/model/User.java](../auth-service/src/main/java/com/postcrossing/auth/model/User.java)

```java
package com.postcrossing.auth.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * User entity for authentication and authorization
 */
@Entity
@Table(name = "users",
    uniqueConstraints = {
        @UniqueConstraint(columnNames = "username"),
        @UniqueConstraint(columnNames = "email")
    }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(min = 3, max = 50)
    @Column(nullable = false, unique = true)
    private String username;

    @NotBlank
    @Email
    @Size(max = 100)
    @Column(nullable = false, unique = true)
    private String email;

    @NotBlank
    @Size(min = 6, max = 255)
    @Column(nullable = false)
    private String password;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role")
    @Builder.Default
    private Set<Role> roles = new HashSet<>();

    @Column(nullable = false)
    @Builder.Default
    private Boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
```

---

### Class-Level Annotations

#### @Entity
```java
@Entity
public class User {
```

**Purpose**: Marks this class as a JPA entity.

**What Hibernate does**:
1. Creates a table (if `ddl-auto` is set to `create` or `update`)
2. Maps class fields to table columns
3. Manages lifecycle (persist, merge, remove)

**Without @Entity**: Hibernate ignores this class.

---

#### @Table
```java
@Table(name = "users",
    uniqueConstraints = {
        @UniqueConstraint(columnNames = "username"),
        @UniqueConstraint(columnNames = "email")
    }
)
```

**name = "users"**:
- Table name in database
- Default would be `user` (lowercase class name)
- We use `users` (plural) as convention

**uniqueConstraints**:
- Database-level unique constraints
- Enforced by database, not just application

**Generated SQL** (PostgreSQL):
```sql
CREATE TABLE users (
    ...
    CONSTRAINT uk_username UNIQUE (username),
    CONSTRAINT uk_email UNIQUE (email)
);
```

**Why unique constraints?**
- **Data Integrity**: Prevents duplicate usernames/emails at database level
- **Performance**: Database creates indexes for unique constraints
- **Error Handling**: Database throws exception if duplicate inserted

**Application-Level Check**:
```java
if (userRepository.existsByUsername(username)) {
    throw new IllegalArgumentException("Username already exists");
}
```

**Database-Level Enforcement**:
```java
userRepository.save(user);  // Throws DataIntegrityViolationException if duplicate
```

Both layers are needed:
- Application check: Better error messages
- Database check: Prevents race conditions

---

#### Lombok Annotations

```java
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {
```

**@Data**: Generates getters, setters, `toString()`, `equals()`, `hashCode()`

**@NoArgsConstructor**: Generates `User()` constructor
- **Required by JPA**: Hibernate needs no-args constructor to instantiate entities

**@AllArgsConstructor**: Generates constructor with all fields
- Useful for testing

**@Builder**: Generates builder pattern
```java
User user = User.builder()
    .username("john_doe")
    .email("john@example.com")
    .password("hashed")
    .roles(Set.of(Role.ROLE_USER))
    .enabled(true)
    .build();
```

---

### Field-Level Annotations

#### Primary Key: id

```java
@Id
@GeneratedValue(strategy = GenerationType.IDENTITY)
private Long id;
```

**@Id**: Marks this field as the primary key.

**@GeneratedValue(strategy = GenerationType.IDENTITY)**:
- **IDENTITY**: Database auto-generates values (AUTO_INCREMENT in MySQL, SERIAL in PostgreSQL)
- Alternative strategies:
  - `SEQUENCE`: Uses database sequences (default for PostgreSQL)
  - `TABLE`: Uses a separate table to generate IDs
  - `AUTO`: Hibernate chooses strategy based on database

**Generated SQL** (PostgreSQL):
```sql
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,  -- Auto-incrementing
    ...
);
```

**Usage**:
```java
User user = new User();
user.setId(null);  // Don't set ID manually

userRepository.save(user);  // Database generates ID

System.out.println(user.getId());  // Prints generated ID (e.g., 1, 2, 3)
```

**Why Long instead of Integer?**
- `Integer` max: 2,147,483,647 (2.1 billion)
- `Long` max: 9,223,372,036,854,775,807 (9.2 quintillion)
- Better for large-scale applications

---

#### Field: username

```java
@NotBlank
@Size(min = 3, max = 50)
@Column(nullable = false, unique = true)
private String username;
```

**@NotBlank** (Bean Validation):
- Must not be `null`
- Must not be empty string (`""`)
- Must not be whitespace only (`"   "`)

**Difference from @NotNull**:
```java
@NotNull String username;     // ✅ "", "   " allowed
@NotBlank String username;    // ❌ "", "   " rejected
```

**@Size(min = 3, max = 50)**:
- Minimum 3 characters
- Maximum 50 characters

**Validation Trigger**:
```java
@PostMapping("/register")
public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
    // @Valid triggers validation
    // If validation fails, MethodArgumentNotValidException is thrown
}
```

**@Column(nullable = false, unique = true)**:
- `nullable = false`: Database column is `NOT NULL`
- `unique = true`: Database column has UNIQUE constraint

**Generated SQL**:
```sql
username VARCHAR(50) NOT NULL UNIQUE
```

---

#### Field: email

```java
@NotBlank
@Email
@Size(max = 100)
@Column(nullable = false, unique = true)
private String email;
```

**@Email** (Bean Validation):
- Validates email format
- Uses regex pattern matching

**Valid Emails**:
- `john@example.com` ✅
- `user.name+tag@example.co.uk` ✅

**Invalid Emails**:
- `not-an-email` ❌
- `@example.com` ❌
- `user@` ❌

**Validation Library**: Hibernate Validator (default implementation)

**Generated SQL**:
```sql
email VARCHAR(100) NOT NULL UNIQUE
```

---

#### Field: password

```java
@NotBlank
@Size(min = 6, max = 255)
@Column(nullable = false)
private String password;
```

**@Size(min = 6, max = 255)**:
- `min = 6`: Minimum 6 characters (raw password validation)
- `max = 255`: Maximum 255 characters (allows for hashed passwords)

**Why max = 255?**
BCrypt hashes are 60 characters, but we allow 255 for:
- Future-proofing (different hashing algorithms)
- Additional metadata (salt, cost factor)

**BCrypt Hash Example**:
```
$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy
│                                                      │
└─ 60 characters                                     ─┘
```

**Security Note**: Password is hashed before storage.
```java
// Registration
String raw = "SecurePass123";  // 13 characters
String hashed = bcrypt.encode(raw);  // 60 characters
user.setPassword(hashed);  // Store hashed version
```

**Generated SQL**:
```sql
password VARCHAR(255) NOT NULL
```

---

#### Field: roles

```java
@ElementCollection(fetch = FetchType.EAGER)
@CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
@Enumerated(EnumType.STRING)
@Column(name = "role")
@Builder.Default
private Set<Role> roles = new HashSet<>();
```

**@ElementCollection**:
- Maps a collection of simple types (enums, strings) to a separate table
- Not an entity relationship (@OneToMany), but a value collection

**fetch = FetchType.EAGER**:
- Loads roles immediately when loading user
- Alternative: `LAZY` (loads roles on demand)

**Why EAGER?**
```java
User user = userRepository.findByUsername("john");
System.out.println(user.getRoles());  // Roles already loaded (no extra query)
```

**Why not LAZY?**
Spring Security needs roles immediately for authorization:
```java
UserDetails userDetails = customUserDetailsService.loadUserByUsername("john");
Collection<GrantedAuthority> authorities = userDetails.getAuthorities();
// If roles are LAZY, this would fail outside transaction context
```

**@CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))**:
- Separate table: `user_roles`
- Join column: `user_id` (foreign key to `users.id`)

**Generated Tables**:
```sql
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50),
    ...
);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role VARCHAR(255),
    FOREIGN KEY (user_id) REFERENCES users(id)
);
```

**@Enumerated(EnumType.STRING)**:
- Stores enum as string (`"ROLE_USER"`)
- Alternative: `EnumType.ORDINAL` (stores as integer: 0, 1, 2)

**Why STRING over ORDINAL?**
```java
// With ORDINAL
public enum Role {
    ROLE_USER,   // Stored as 0
    ROLE_ADMIN   // Stored as 1
}

// If you add a new role at the beginning:
public enum Role {
    ROLE_GUEST,  // Now 0 (breaks existing data!)
    ROLE_USER,   // Now 1 (was 0)
    ROLE_ADMIN   // Now 2 (was 1)
}
```

**With STRING**: Safe to reorder enums.

**Database Storage**:
```sql
-- EnumType.STRING (safe)
INSERT INTO user_roles (user_id, role) VALUES (1, 'ROLE_USER');

-- EnumType.ORDINAL (risky)
INSERT INTO user_roles (user_id, role) VALUES (1, 0);
```

**@Column(name = "role")**:
- Column name in `user_roles` table

**@Builder.Default**:
- Default value for builder pattern
```java
User user = User.builder()
    .username("john")
    .build();  // roles = new HashSet<>() (not null)
```

**Why Set<Role> instead of List<Role>?**
- No duplicates (a user shouldn't have `[ROLE_USER, ROLE_USER]`)
- Order doesn't matter for roles
- Better semantic fit

---

#### Field: enabled

```java
@Column(nullable = false)
@Builder.Default
private Boolean enabled = true;
```

**Purpose**: Soft delete / account activation.

**Use Cases**:
1. **Email Verification**:
   ```java
   User user = new User();
   user.setEnabled(false);  // Account disabled until email verified
   userRepository.save(user);

   // After email verification
   user.setEnabled(true);
   ```

2. **Account Suspension**:
   ```java
   user.setEnabled(false);  // Suspend account (don't delete)
   ```

3. **Soft Delete**:
   ```java
   // Instead of deleting user
   user.setEnabled(false);  // Keep data but prevent login
   ```

**Spring Security Integration**:
```java
// In CustomUserDetailsService
public class CustomUserDetails implements UserDetails {
    @Override
    public boolean isEnabled() {
        return user.getEnabled();  // Spring Security checks this
    }
}
```

**Login Attempt**:
```java
if (!user.isEnabled()) {
    throw new DisabledException("Account is disabled");
}
```

**Why Boolean instead of boolean?**
- `Boolean` (object): Can be `null`, `true`, `false`
- `boolean` (primitive): Only `true` or `false`

With nullable `Boolean`, you could have three states:
- `null`: Account status unknown
- `true`: Account enabled
- `false`: Account disabled

However, with `@Builder.Default`, we ensure it's never `null`.

---

#### Field: createdAt

```java
@Column(name = "created_at", nullable = false, updatable = false)
private LocalDateTime createdAt;
```

**name = "created_at"**:
- Column name in database (snake_case convention)

**nullable = false**:
- Must have a value

**updatable = false**:
- **Critical**: Once set, cannot be changed
- Prevents accidental updates

**Without updatable = false**:
```java
user.setUsername("new_username");
userRepository.save(user);  // Might also update createdAt to current time!
```

**Why LocalDateTime?**
- **Timezone-Naive**: Stores date and time without timezone (assumes server timezone)
- Alternative: `Instant` (UTC timestamp)

**Comparison**:
```java
LocalDateTime createdAt = LocalDateTime.now();  // 2024-02-09T14:30:00
Instant createdAt = Instant.now();              // 2024-02-09T19:30:00Z (UTC)
```

For audit fields, `Instant` is often better (consistent across timezones).

---

### Lifecycle Callback: @PrePersist

```java
@PrePersist
protected void onCreate() {
    createdAt = LocalDateTime.now();
}
```

**@PrePersist**: Executes before entity is persisted to database.

**When it runs**:
```java
User user = new User();
user.setUsername("john");

// createdAt is null

userRepository.save(user);  // Triggers @PrePersist

// onCreate() is called
// createdAt = LocalDateTime.now()

// Hibernate inserts row with createdAt value
```

**Other Lifecycle Callbacks**:
- `@PostPersist`: After insert
- `@PreUpdate`: Before update
- `@PostUpdate`: After update
- `@PreRemove`: Before delete
- `@PostRemove`: After delete
- `@PostLoad`: After entity loaded from database

**Example Use Cases**:
```java
@PreUpdate
protected void onUpdate() {
    updatedAt = LocalDateTime.now();  // Track last update time
}

@PreRemove
protected void onDelete() {
    if (hasActiveSubscription()) {
        throw new IllegalStateException("Cannot delete user with active subscription");
    }
}
```

---

## UserRepository

**File**: [auth-service/src/main/java/com/postcrossing/auth/repository/UserRepository.java](../auth-service/src/main/java/com/postcrossing/auth/repository/UserRepository.java)

```java
package com.postcrossing.auth.repository;

import com.postcrossing.auth.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository interface for User entity
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Find user by username
     * @param username the username
     * @return Optional containing the user if found
     */
    Optional<User> findByUsername(String username);

    /**
     * Find user by email
     * @param email the email address
     * @return Optional containing the user if found
     */
    Optional<User> findByEmail(String email);

    /**
     * Check if username exists
     * @param username the username
     * @return true if username exists
     */
    boolean existsByUsername(String username);

    /**
     * Check if email exists
     * @param email the email address
     * @return true if email exists
     */
    boolean existsByEmail(String email);
}
```

---

### Spring Data JPA Magic

**No Implementation Needed!**

Spring Data JPA generates implementations automatically based on method names.

**How it works**:
```java
Optional<User> findByUsername(String username);
                     │
                     └─ Parsed into SQL: SELECT * FROM users WHERE username = ?
```

---

### Method Name Query Derivation

Spring Data JPA follows naming conventions:

| Method Name | Generated SQL |
|-------------|---------------|
| `findByUsername(String username)` | `SELECT * FROM users WHERE username = ?` |
| `findByEmail(String email)` | `SELECT * FROM users WHERE email = ?` |
| `existsByUsername(String username)` | `SELECT COUNT(*) > 0 FROM users WHERE username = ?` |
| `findByUsernameAndEmail(String u, String e)` | `SELECT * FROM users WHERE username = ? AND email = ?` |
| `findByUsernameOrEmail(String u, String e)` | `SELECT * FROM users WHERE username = ? OR email = ?` |
| `findByCreatedAtAfter(LocalDateTime date)` | `SELECT * FROM users WHERE created_at > ?` |

**Query Keywords**:
- `findBy`, `getBy`, `queryBy`: SELECT query
- `existsBy`: COUNT query (returns boolean)
- `countBy`: COUNT query (returns long)
- `deleteBy`: DELETE query

**Operators**:
- `And`, `Or`
- `Between`, `LessThan`, `GreaterThan`
- `Like`, `NotLike`
- `IsNull`, `IsNotNull`
- `OrderBy`

---

### Extending JpaRepository

```java
public interface UserRepository extends JpaRepository<User, Long> {
                                                       │      │
                                                       │      └─ ID type (Long)
                                                       └─ Entity type (User)
```

**What JpaRepository provides**:

```java
// CRUD operations (from CrudRepository)
User save(User user);                    // Insert or update
Optional<User> findById(Long id);        // Find by ID
List<User> findAll();                    // Find all users
void deleteById(Long id);                // Delete by ID
long count();                            // Count all users

// Batch operations (from JpaRepository)
List<User> saveAll(Iterable<User> users);  // Batch insert/update
void flush();                              // Flush changes to database
User saveAndFlush(User user);             // Save and flush immediately

// Pagination and sorting (from PagingAndSortingRepository)
Page<User> findAll(Pageable pageable);    // Paginated results
List<User> findAll(Sort sort);           // Sorted results
```

---

### Custom Query Methods

#### 1. findByUsername

```java
Optional<User> findByUsername(String username);
```

**Generated SQL**:
```sql
SELECT * FROM users WHERE username = ?
```

**Usage**:
```java
Optional<User> userOpt = userRepository.findByUsername("john_doe");

if (userOpt.isPresent()) {
    User user = userOpt.get();
    // User found
} else {
    // User not found
}

// Or with lambda
userOpt.ifPresent(user -> {
    System.out.println("Found: " + user.getUsername());
});
```

**Why Optional?**
- Explicit handling of "not found" case
- Avoids `null` checks
- Functional programming style

**Alternative (not recommended)**:
```java
User findByUsername(String username);  // Returns null if not found
```

---

#### 2. findByEmail

```java
Optional<User> findByEmail(String email);
```

**Use Case**: Email-based login or password reset.

```java
// Password reset
Optional<User> userOpt = userRepository.findByEmail("john@example.com");
userOpt.ifPresent(user -> {
    String resetToken = generateResetToken();
    sendResetEmail(user.getEmail(), resetToken);
});
```

---

#### 3. existsByUsername

```java
boolean existsByUsername(String username);
```

**Generated SQL**:
```sql
SELECT COUNT(*) > 0 FROM users WHERE username = ?
```

**Optimization**: More efficient than `findByUsername()` when you only need to check existence.

```java
// ❌ Less efficient
Optional<User> userOpt = userRepository.findByUsername("john_doe");
boolean exists = userOpt.isPresent();  // Fetches entire User object

// ✅ More efficient
boolean exists = userRepository.existsByUsername("john_doe");  // Only checks existence
```

**Usage in Registration**:
```java
if (userRepository.existsByUsername(request.getUsername())) {
    throw new IllegalArgumentException("Username already taken");
}
```

---

#### 4. existsByEmail

```java
boolean existsByEmail(String email);
```

**Usage in Registration**:
```java
if (userRepository.existsByEmail(request.getEmail())) {
    throw new IllegalArgumentException("Email already registered");
}
```

---

### @Repository Annotation

```java
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
```

**Purpose**:
1. Marks this as a Spring bean (component)
2. Enables exception translation (converts database exceptions to Spring's DataAccessException)
3. Makes the repository discoverable by component scanning

**Actually Optional**: `@Repository` is optional because `JpaRepository` is a Spring-managed interface. Spring Data JPA automatically creates a proxy implementation.

**Best Practice**: Include it for clarity and consistency.

---

## Database Schema

### Generated Tables

Based on the User entity, Hibernate generates these tables:

#### 1. users Table

```sql
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX uk_users_username ON users(username);
CREATE UNIQUE INDEX uk_users_email ON users(email);
```

---

#### 2. user_roles Table

```sql
CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role VARCHAR(255) NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_user_roles_user_id ON user_roles(user_id);
```

**ON DELETE CASCADE**: If a user is deleted, their roles are automatically deleted.

---

### Example Data

**users Table**:
```
┌────┬───────────┬──────────────────┬──────────────────┬─────────┬─────────────────────┐
│ id │ username  │ email            │ password         │ enabled │ created_at          │
├────┼───────────┼──────────────────┼──────────────────┼─────────┼─────────────────────┤
│ 1  │ john_doe  │ john@example.com │ $2a$10$N9qo8... │ true    │ 2024-02-09 14:30:00 │
│ 2  │ jane_doe  │ jane@example.com │ $2a$10$P3qr9... │ true    │ 2024-02-09 15:00:00 │
│ 3  │ admin     │ admin@example.com│ $2a$10$Q4st0... │ true    │ 2024-02-09 10:00:00 │
└────┴───────────┴──────────────────┴──────────────────┴─────────┴─────────────────────┘
```

**user_roles Table**:
```
┌─────────┬────────────┐
│ user_id │ role       │
├─────────┼────────────┤
│ 1       │ ROLE_USER  │
│ 2       │ ROLE_USER  │
│ 3       │ ROLE_USER  │
│ 3       │ ROLE_ADMIN │
└─────────┴────────────┘
```

**Interpretation**:
- `john_doe` (ID 1): Has `ROLE_USER`
- `jane_doe` (ID 2): Has `ROLE_USER`
- `admin` (ID 3): Has both `ROLE_USER` and `ROLE_ADMIN`

---

## JPA Configuration

**File**: `~/config-repo/auth-service.yml`

```yaml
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
```

---

### datasource Configuration

#### url
```yaml
url: jdbc:postgresql://localhost:5432/auth_db
       │              │         │      │
       └─ JDBC driver └─ Host   └─Port └─ Database name
```

**Components**:
- `jdbc:postgresql`: PostgreSQL JDBC driver
- `localhost`: Database host (local development)
- `5432`: PostgreSQL default port
- `auth_db`: Database name

**Production**: Replace with actual database URL
```yaml
url: jdbc:postgresql://db.company.com:5432/auth_db_prod
```

---

#### username & password
```yaml
username: postgres
password: postgres
```

**Security Warning**: Never hardcode production credentials!

**Best Practice**: Use environment variables
```yaml
username: ${DB_USERNAME:postgres}  # Defaults to postgres if not set
password: ${DB_PASSWORD:postgres}
```

**Environment-specific**:
```bash
export DB_USERNAME=prod_user
export DB_PASSWORD=super_secret_password
```

---

#### driver-class-name
```yaml
driver-class-name: org.postgresql.Driver
```

**Purpose**: JDBC driver class.

**Auto-detection**: Spring Boot can detect this from the URL, so it's optional.

---

### JPA Configuration

#### ddl-auto
```yaml
hibernate:
  ddl-auto: update
```

**Options**:
- `create`: Drop and recreate schema on startup (loses data!)
- `create-drop`: Create on startup, drop on shutdown
- `update`: Update schema (add new tables/columns, never deletes)
- `validate`: Validate schema matches entities (read-only)
- `none`: Do nothing

**Development**: `update` (convenient, auto-creates tables)

**Production**: `validate` or `none` (use migration tools like Flyway/Liquibase)

**Why not `update` in production?**
- No rollback mechanism
- Can't handle complex migrations (rename column, split table)
- Risk of data loss

---

#### show-sql
```yaml
show-sql: true
```

**Purpose**: Logs SQL statements to console.

**Example Output**:
```sql
Hibernate: insert into users (created_at, email, enabled, password, username, id) values (?, ?, ?, ?, ?, ?)
Hibernate: insert into user_roles (user_id, role) values (?, ?)
```

**Production**: Set to `false` (too verbose)

---

#### dialect
```yaml
properties:
  hibernate:
    dialect: org.hibernate.dialect.PostgreSQLDialect
```

**Purpose**: Database-specific SQL dialect.

**Why needed?**
Different databases have different SQL syntax:
```sql
-- PostgreSQL
SELECT * FROM users LIMIT 10;

-- MySQL
SELECT * FROM users LIMIT 10;

-- Oracle
SELECT * FROM users WHERE ROWNUM <= 10;

-- SQL Server
SELECT TOP 10 * FROM users;
```

Hibernate uses the dialect to generate correct SQL for the target database.

---

#### format_sql
```yaml
format_sql: true
```

**Purpose**: Pretty-print SQL in logs.

**Without format_sql**:
```sql
Hibernate: select user0_.id as id1_0_, user0_.created_at as created_2_0_, user0_.email as email3_0_, user0_.enabled as enabled4_0_, user0_.password as password5_0_, user0_.username as username6_0_ from users user0_ where user0_.username=?
```

**With format_sql**:
```sql
Hibernate:
    select
        user0_.id as id1_0_,
        user0_.created_at as created_2_0_,
        user0_.email as email3_0_,
        user0_.enabled as enabled4_0_,
        user0_.password as password5_0_,
        user0_.username as username6_0_
    from
        users user0_
    where
        user0_.username=?
```

**Production**: Set to `false` (unnecessary overhead)

---

## Summary

Phase 4.1 implements the domain model for authentication:

1. **User Entity**: JPA entity mapped to `users` table
2. **Role Enum**: Type-safe role enumeration
3. **UserRepository**: Spring Data JPA repository with custom queries
4. **Database Schema**: Two tables (`users`, `user_roles`)

**Key Concepts**:
- **JPA Annotations**: `@Entity`, `@Table`, `@Column`, `@ElementCollection`
- **Bean Validation**: `@NotBlank`, `@Email`, `@Size`
- **Lifecycle Callbacks**: `@PrePersist` for automatic timestamp
- **Repository Pattern**: Spring Data JPA query derivation
- **Type Safety**: Enum for roles, Optional for nullable results

**Design Decisions**:
- ✅ Enum over String for roles (type safety)
- ✅ Set over List for roles (no duplicates)
- ✅ String storage for enums (safe refactoring)
- ✅ EAGER fetching for roles (needed by Spring Security)
- ✅ Separate table for roles (normalized design)
- ✅ Unique constraints on username and email
- ✅ Boolean for enabled (soft delete / account activation)

Next: **Phase 4.2 - JWT Authentication Deep Dive** (JwtUtil, token generation, validation)
