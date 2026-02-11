# Phase 2.2: Common Module Deep Dive

## Table of Contents
1. [Purpose of the Common Module](#purpose-of-the-common-module)
2. [Build Configuration](#build-configuration)
3. [ErrorResponse DTO](#errorresponse-dto)
4. [ApiResponse DTO](#apiresponse-dto)
5. [GlobalExceptionHandler](#globalexceptionhandler)
6. [Using Common in Other Services](#using-common-in-other-services)

---

## Purpose of the Common Module

### What is a Common/Shared Module?

The `common` module is a **library module** that contains code shared across multiple microservices. It's a key pattern in microservice architectures to avoid code duplication.

### Why We Need It

In a microservices architecture, you often have code that needs to be identical across services:
- **DTOs** (Data Transfer Objects) for API responses
- **Exception handling** patterns
- **Validation annotations**
- **Utility classes**
- **Constants and enums**

### Without a Common Module

```java
// In auth-service/ErrorResponse.java
public class ErrorResponse {
    private LocalDateTime timestamp;
    private int status;
    // ... same code
}

// In user-service/ErrorResponse.java
public class ErrorResponse {
    private LocalDateTime timestamp;
    private int status;
    // ... duplicated code!
}
```

**Problems**:
- Code duplication
- Maintenance nightmare (change ErrorResponse in 5 places)
- Inconsistent error formats across services

### With a Common Module

```java
// In common/ErrorResponse.java (defined once)
public class ErrorResponse { /* ... */ }

// In auth-service and user-service
import com.postcrossing.common.dto.ErrorResponse;
// Use it directly!
```

**Benefits**:
- ✅ Single source of truth
- ✅ Consistent API contracts
- ✅ Easy to maintain
- ✅ Compile-time verification

---

## Build Configuration

**File**: [common/build.gradle](../common/build.gradle)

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

---

### Dependencies

#### 1. Spring Boot Web Starter
```groovy
implementation 'org.springframework.boot:spring-boot-starter-web'
```

**Why we need this**:
The common module uses Spring Web annotations and classes:
- `@RestControllerAdvice` (from `spring-web`)
- `ResponseEntity<T>` (from `spring-web`)
- `HttpStatus` (from `spring-web`)
- Jackson for JSON serialization (from `spring-boot-starter-json`)

**What it provides**:
- Spring MVC framework
- Jackson for JSON (object ↔ JSON conversion)
- Tomcat (not used in common, but part of the starter)
- Spring Web annotations

**Transitive Dependencies**:
```
spring-boot-starter-web
├── spring-web
├── spring-webmvc
├── spring-boot-starter-json
│   ├── jackson-databind
│   ├── jackson-core
│   └── jackson-annotations
└── spring-boot-starter-tomcat
```

---

#### 2. Spring Boot Validation Starter
```groovy
implementation 'org.springframework.boot:spring-boot-starter-validation'
```

**Why we need this**:
Provides Bean Validation (JSR-380) for request validation.

**What it provides**:
- `@Valid` annotation
- `@NotNull`, `@NotBlank`, `@Size`, `@Email`, etc.
- Hibernate Validator implementation
- `MethodArgumentNotValidException` handling

**Example Usage** (in other services):
```java
public class RegisterRequest {
    @NotBlank(message = "Username is required")
    @Size(min = 3, max = 20, message = "Username must be 3-20 characters")
    private String username;

    @Email(message = "Invalid email format")
    private String email;
}
```

When validation fails, our `GlobalExceptionHandler` catches it and formats the error.

---

### JAR Configuration

```groovy
bootJar {
    enabled = false
}

jar {
    enabled = true
}
```

**Critical Configuration**: This is what makes `common` a library instead of a runnable application.

#### Understanding Spring Boot JAR Types

Spring Boot has two JAR formats:

##### 1. bootJar (Executable JAR)
Created by the `bootJar` task (default for Spring Boot projects).

**Structure**:
```
auth-service.jar
├── BOOT-INF/
│   ├── classes/           # Your compiled code
│   └── lib/               # All dependencies (spring-*.jar, etc.)
├── META-INF/
│   └── MANIFEST.MF        # Main-Class: org.springframework.boot.loader.JarLauncher
└── org/springframework/boot/loader/  # Spring Boot launcher
```

**Characteristics**:
- Contains all dependencies (fat JAR)
- Can be run with `java -jar auth-service.jar`
- Size: 50-100 MB
- Used for deployable microservices

##### 2. jar (Regular JAR)
Created by the `jar` task (standard Java JAR).

**Structure**:
```
common.jar
├── com/postcrossing/common/
│   ├── dto/
│   │   ├── ErrorResponse.class
│   │   └── ApiResponse.class
│   └── exception/
│       └── GlobalExceptionHandler.class
└── META-INF/
    └── MANIFEST.MF
```

**Characteristics**:
- Contains only compiled code (no dependencies)
- Cannot be run standalone
- Size: ~10 KB
- Used as a library dependency

---

#### Why Disable bootJar for Common?

```groovy
bootJar {
    enabled = false  // Don't create executable JAR
}
```

**Reasons**:
1. **No Main Class**: Common module has no `main()` method or `@SpringBootApplication`
2. **Library Purpose**: It's meant to be a dependency, not a runnable application
3. **Avoid Confusion**: Prevent accidentally running `java -jar common.jar`

**What happens if we don't disable it?**
```bash
$ java -jar common-1.0.0-SNAPSHOT.jar
Error: no main manifest attribute, in common-1.0.0-SNAPSHOT.jar
```

---

#### Why Enable jar for Common?

```groovy
jar {
    enabled = true  // Create regular library JAR
}
```

**Default Behavior**:
When you apply the `spring-boot` plugin, it disables the regular `jar` task by default (assuming you want a `bootJar`).

**For common module**:
We need a regular JAR that other modules can depend on.

**Usage in other modules**:
```groovy
// In auth-service/build.gradle
dependencies {
    implementation project(':common')  // Uses common.jar
}
```

---

## ErrorResponse DTO

**File**: [common/src/main/java/com/postcrossing/common/dto/ErrorResponse.java](../common/src/main/java/com/postcrossing/common/dto/ErrorResponse.java)

### Purpose

Standardizes error responses across all microservices. Every error, whether from auth-service or user-service, has the same format.

### Complete Code

```java
package com.postcrossing.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {
    private LocalDateTime timestamp;
    private int status;
    private String error;
    private String message;
    private String path;
}
```

---

### Line-by-Line Explanation

#### Package Declaration
```java
package com.postcrossing.common.dto;
```

**Naming Convention**:
- `com.postcrossing`: Company/project domain
- `.common`: Module name
- `.dto`: Data Transfer Object layer

**Why DTO layer?**
- DTOs represent data structures sent over the network (JSON)
- Separated from domain entities (which represent database tables)

---

#### Imports
```java
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
```

**Lombok Annotations**:
- `@Data`: Generates getters, setters, `toString()`, `equals()`, `hashCode()`
- `@Builder`: Generates builder pattern
- `@NoArgsConstructor`: Generates no-argument constructor
- `@AllArgsConstructor`: Generates constructor with all fields

**Java Time API**:
- `LocalDateTime`: Date and time without timezone (e.g., `2024-02-09T10:30:00`)
- Better than `java.util.Date` (immutable, clearer API)

---

#### Class Declaration
```java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {
```

**@Data Annotation**:
Generates:
```java
// Getters
public LocalDateTime getTimestamp() { return timestamp; }
public int getStatus() { return status; }
// ... etc

// Setters
public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
public void setStatus(int status) { this.status = status; }
// ... etc

// toString()
public String toString() {
    return "ErrorResponse(timestamp=" + timestamp + ", status=" + status + ", ...)";
}

// equals() and hashCode()
public boolean equals(Object o) { /* implementation */ }
public int hashCode() { /* implementation */ }
```

**Without Lombok**, you'd write ~80 lines of boilerplate code.

---

**@Builder Annotation**:
Generates builder pattern for fluent object creation.

**Generated Code**:
```java
public static ErrorResponseBuilder builder() {
    return new ErrorResponseBuilder();
}

public static class ErrorResponseBuilder {
    private LocalDateTime timestamp;
    private int status;
    // ... etc

    public ErrorResponseBuilder timestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
        return this;
    }

    public ErrorResponseBuilder status(int status) {
        this.status = status;
        return this;
    }

    // ... etc

    public ErrorResponse build() {
        return new ErrorResponse(timestamp, status, error, message, path);
    }
}
```

**Usage**:
```java
ErrorResponse error = ErrorResponse.builder()
    .timestamp(LocalDateTime.now())
    .status(404)
    .error("Not Found")
    .message("User not found")
    .path("/api/users/123")
    .build();
```

**Why Builder Pattern?**
- Readable code (method names indicate purpose)
- Optional fields (don't need to provide all parameters)
- Immutability-friendly (can make fields final)

---

**@NoArgsConstructor**:
Generates:
```java
public ErrorResponse() {
}
```

**Why needed?**
- Required by Jackson (JSON deserialization)
- Required by Spring Data JPA (if this were an entity)
- Required by some testing frameworks

---

**@AllArgsConstructor**:
Generates:
```java
public ErrorResponse(LocalDateTime timestamp, int status, String error,
                     String message, String path) {
    this.timestamp = timestamp;
    this.status = status;
    this.error = error;
    this.message = message;
    this.path = path;
}
```

**Why needed?**
- Used by `@Builder` to construct the object
- Useful for testing (create objects directly)

---

#### Field: timestamp
```java
private LocalDateTime timestamp;
```

**Purpose**: When the error occurred.

**Type**: `LocalDateTime`
- ISO-8601 format: `2024-02-09T14:30:00`
- No timezone (assumes server timezone)

**JSON Output**:
```json
{
  "timestamp": "2024-02-09T14:30:00.123456"
}
```

**Alternative**: `Instant` for UTC timestamps
```java
private Instant timestamp;  // Always UTC
```

---

#### Field: status
```java
private int status;
```

**Purpose**: HTTP status code.

**Common Values**:
- `400`: Bad Request (validation errors)
- `401`: Unauthorized (authentication failed)
- `403`: Forbidden (authorization failed)
- `404`: Not Found
- `500`: Internal Server Error

**Example**:
```json
{
  "status": 400
}
```

**Type Choice**: `int` vs `HttpStatus` enum
- `int`: Simple, JSON-friendly
- `HttpStatus`: Type-safe, but serializes to string

---

#### Field: error
```java
private String error;
```

**Purpose**: Short error category (matches HTTP status).

**Examples**:
- `"Bad Request"`
- `"Unauthorized"`
- `"Not Found"`
- `"Internal Server Error"`

**JSON Output**:
```json
{
  "error": "Bad Request"
}
```

**Note**: Often redundant with `status`, but provides human-readable text.

---

#### Field: message
```java
private String message;
```

**Purpose**: Detailed error message for debugging.

**Examples**:
- `"Username must be between 3 and 20 characters"`
- `"Invalid JWT token"`
- `"User with id 123 not found"`

**JSON Output**:
```json
{
  "message": "Username must be between 3 and 20 characters"
}
```

**Best Practice**:
- **Development**: Include detailed messages and stack traces
- **Production**: Generic messages to avoid leaking internal details

---

#### Field: path
```java
private String path;
```

**Purpose**: The API endpoint that caused the error.

**Example Values**:
- `"/api/auth/register"`
- `"/api/users/profile/123"`

**JSON Output**:
```json
{
  "path": "/api/auth/register"
}
```

**Why useful?**
- Debugging (especially in logs)
- Frontend can show which endpoint failed
- Matches Spring Boot's default error format

---

### Example Error Response

**Scenario**: User tries to register with invalid data.

**JSON Response**:
```json
{
  "timestamp": "2024-02-09T14:30:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Username must be between 3 and 20 characters",
  "path": "/api/auth/register"
}
```

**HTTP Response**:
```http
HTTP/1.1 400 Bad Request
Content-Type: application/json

{
  "timestamp": "2024-02-09T14:30:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Username must be between 3 and 20 characters",
  "path": "/api/auth/register"
}
```

---

## ApiResponse DTO

**File**: [common/src/main/java/com/postcrossing/common/dto/ApiResponse.java](../common/src/main/java/com/postcrossing/common/dto/ApiResponse.java)

### Purpose

Standardizes successful API responses with a consistent wrapper format.

### Complete Code

```java
package com.postcrossing.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {
    private boolean success;
    private String message;
    private T data;

    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> error(String message) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .build();
    }
}
```

---

### Generic Type Parameter

```java
public class ApiResponse<T> {
    private T data;
}
```

**What is `<T>`?**
- `T` is a type parameter (generic)
- Allows `ApiResponse` to hold different data types

**Examples**:
```java
ApiResponse<User> userResponse;       // data is User
ApiResponse<List<Post>> postsResponse; // data is List<Post>
ApiResponse<String> messageResponse;   // data is String
```

**Why use generics?**
- Type safety (compile-time checking)
- Reusability (one class for all response types)
- No casting required

---

### Fields

#### success
```java
private boolean success;
```

**Purpose**: Indicates whether the operation succeeded.

**Values**:
- `true`: Operation successful
- `false`: Operation failed (business logic error, not exception)

**Example**:
```json
{
  "success": true
}
```

**Use Case**:
Useful for frontend to distinguish success/failure without checking status codes:
```javascript
if (response.data.success) {
    // Handle success
} else {
    // Handle error
}
```

---

#### message
```java
private String message;
```

**Purpose**: Optional message for context.

**Examples**:
- `"User registered successfully"`
- `"Profile updated"`
- `null` (if not needed)

**JSON Output**:
```json
{
  "success": true,
  "message": "User registered successfully"
}
```

---

#### data
```java
private T data;
```

**Purpose**: The actual response payload.

**Type**: Generic `T` (can be anything)

**Examples**:
```json
{
  "success": true,
  "data": {
    "id": "123",
    "username": "john_doe",
    "email": "john@example.com"
  }
}
```

---

### Static Factory Methods

These methods provide convenient ways to create `ApiResponse` objects.

#### Method 1: success(T data)
```java
public static <T> ApiResponse<T> success(T data) {
    return ApiResponse.<T>builder()
            .success(true)
            .data(data)
            .build();
}
```

**Purpose**: Create a success response with data (no message).

**Usage**:
```java
User user = userService.getUserById(123);
return ResponseEntity.ok(ApiResponse.success(user));
```

**JSON Response**:
```json
{
  "success": true,
  "message": null,
  "data": {
    "id": "123",
    "username": "john_doe"
  }
}
```

**Generic Method Syntax**:
```java
public static <T> ApiResponse<T> success(T data)
              ^^^                ^^^       ^^^
              Declares T         Return    Parameter
```

**Why `<T>` before return type?**
This is a **generic method**. The `<T>` declares the type parameter for this method.

---

#### Method 2: success(String message, T data)
```java
public static <T> ApiResponse<T> success(String message, T data) {
    return ApiResponse.<T>builder()
            .success(true)
            .message(message)
            .data(data)
            .build();
}
```

**Purpose**: Create a success response with both message and data.

**Usage**:
```java
User user = userService.registerUser(request);
return ResponseEntity.ok(
    ApiResponse.success("User registered successfully", user)
);
```

**JSON Response**:
```json
{
  "success": true,
  "message": "User registered successfully",
  "data": {
    "id": "123",
    "username": "john_doe"
  }
}
```

---

#### Method 3: error(String message)
```java
public static <T> ApiResponse<T> error(String message) {
    return ApiResponse.<T>builder()
            .success(false)
            .message(message)
            .build();
}
```

**Purpose**: Create an error response (business logic error, not exception).

**Usage**:
```java
if (userExists) {
    return ResponseEntity.badRequest()
        .body(ApiResponse.error("Username already exists"));
}
```

**JSON Response**:
```json
{
  "success": false,
  "message": "Username already exists",
  "data": null
}
```

**Note**: For exceptions, use `ErrorResponse` instead (handled by `GlobalExceptionHandler`).

---

### Real-World Example

**Controller Method**:
```java
@PostMapping("/register")
public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
    AuthResponse authResponse = authService.register(request);
    return ResponseEntity.ok(
        ApiResponse.success("Registration successful", authResponse)
    );
}
```

**JSON Response**:
```json
{
  "success": true,
  "message": "Registration successful",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "username": "john_doe",
    "roles": ["ROLE_USER"]
  }
}
```

---

## GlobalExceptionHandler

**File**: [common/src/main/java/com/postcrossing/common/exception/GlobalExceptionHandler.java](../common/src/main/java/com/postcrossing/common/exception/GlobalExceptionHandler.java)

### Purpose

Centralized exception handling for all microservices. Converts exceptions into standardized error responses.

### Complete Code

```java
package com.postcrossing.common.exception;

import com.postcrossing.common.dto.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(
            MethodArgumentNotValidException ex,
            WebRequest request) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("error", "Validation Failed");
        response.put("errors", errors);
        response.put("path", request.getDescription(false).replace("uri=", ""));

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGlobalException(
            Exception ex,
            WebRequest request) {
        ErrorResponse errorResponse = ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .error("Internal Server Error")
                .message(ex.getMessage())
                .path(request.getDescription(false).replace("uri=", ""))
                .build();

        return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgumentException(
            IllegalArgumentException ex,
            WebRequest request) {
        ErrorResponse errorResponse = ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(HttpStatus.BAD_REQUEST.value())
                .error("Bad Request")
                .message(ex.getMessage())
                .path(request.getDescription(false).replace("uri=", ""))
                .build();

        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }
}
```

---

### @RestControllerAdvice Annotation

```java
@RestControllerAdvice
public class GlobalExceptionHandler {
```

**What it does**:
- Marks this class as a global exception handler
- Applies to all `@RestController` classes in the application
- Automatically serializes return values to JSON

**How it works**:
1. Exception thrown in any controller
2. Spring catches the exception
3. Spring checks if any `@ExceptionHandler` matches
4. Calls the matching method
5. Converts return value to JSON

**Scope**:
- Applies globally across all controllers in the service
- Since this is in the `common` module, it works in auth-service, user-service, etc.

**Relation to @ControllerAdvice**:
- `@ControllerAdvice`: For traditional MVC (returns views)
- `@RestControllerAdvice`: For REST APIs (returns JSON)
- `@RestControllerAdvice = @ControllerAdvice + @ResponseBody`

---

### Handler 1: Validation Exceptions

```java
@ExceptionHandler(MethodArgumentNotValidException.class)
public ResponseEntity<Map<String, Object>> handleValidationExceptions(
        MethodArgumentNotValidException ex,
        WebRequest request) {
    // ...
}
```

**When is this called?**
When `@Valid` validation fails on a request body.

**Example Scenario**:
```java
@PostMapping("/register")
public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
    // If request is invalid, MethodArgumentNotValidException is thrown
}
```

**RegisterRequest**:
```java
public class RegisterRequest {
    @NotBlank(message = "Username is required")
    private String username;

    @Email(message = "Invalid email format")
    private String email;
}
```

**Invalid Request**:
```json
{
  "username": "",
  "email": "not-an-email"
}
```

---

**Handler Logic**:

##### Extract Field Errors
```java
Map<String, String> errors = new HashMap<>();
ex.getBindingResult().getAllErrors().forEach((error) -> {
    String fieldName = ((FieldError) error).getField();
    String errorMessage = error.getDefaultMessage();
    errors.put(fieldName, errorMessage);
});
```

**What this does**:
- `ex.getBindingResult()`: Gets validation results
- `.getAllErrors()`: Gets all validation failures
- For each error:
  - Extract field name (e.g., `"username"`)
  - Extract error message (e.g., `"Username is required"`)
  - Add to map

**Result**:
```java
{
  "username": "Username is required",
  "email": "Invalid email format"
}
```

---

##### Build Response
```java
Map<String, Object> response = new HashMap<>();
response.put("timestamp", LocalDateTime.now());
response.put("status", HttpStatus.BAD_REQUEST.value());  // 400
response.put("error", "Validation Failed");
response.put("errors", errors);
response.put("path", request.getDescription(false).replace("uri=", ""));

return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
```

**Final JSON Response**:
```json
{
  "timestamp": "2024-02-09T14:30:00",
  "status": 400,
  "error": "Validation Failed",
  "errors": {
    "username": "Username is required",
    "email": "Invalid email format"
  },
  "path": "/api/auth/register"
}
```

**Note**: We use `Map<String, Object>` instead of `ErrorResponse` because validation errors have a different structure (field-specific errors).

---

### Handler 2: Generic Exceptions

```java
@ExceptionHandler(Exception.class)
public ResponseEntity<ErrorResponse> handleGlobalException(
        Exception ex,
        WebRequest request) {
    ErrorResponse errorResponse = ErrorResponse.builder()
            .timestamp(LocalDateTime.now())
            .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
            .error("Internal Server Error")
            .message(ex.getMessage())
            .path(request.getDescription(false).replace("uri=", ""))
            .build();

    return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
}
```

**When is this called?**
Catches all exceptions not handled by other `@ExceptionHandler` methods.

**Why `Exception.class`?**
- `Exception` is the base class for all checked and unchecked exceptions
- Acts as a catch-all fallback

**Response**:
```json
{
  "timestamp": "2024-02-09T14:30:00",
  "status": 500,
  "error": "Internal Server Error",
  "message": "NullPointerException: Cannot invoke method on null object",
  "path": "/api/users/profile/123"
}
```

**Production Consideration**:
In production, you might want to hide the detailed message:
```java
.message("An unexpected error occurred")  // Generic message
// Log the actual error internally
log.error("Unexpected error", ex);
```

---

### Handler 3: IllegalArgumentException

```java
@ExceptionHandler(IllegalArgumentException.class)
public ResponseEntity<ErrorResponse> handleIllegalArgumentException(
        IllegalArgumentException ex,
        WebRequest request) {
    ErrorResponse errorResponse = ErrorResponse.builder()
            .timestamp(LocalDateTime.now())
            .status(HttpStatus.BAD_REQUEST.value())  // 400, not 500!
            .error("Bad Request")
            .message(ex.getMessage())
            .path(request.getDescription(false).replace("uri=", ""))
            .build();

    return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
}
```

**When is this called?**
When code throws `IllegalArgumentException` (invalid input).

**Example Scenario**:
```java
public User getUserById(String id) {
    if (id == null || id.isEmpty()) {
        throw new IllegalArgumentException("User ID cannot be empty");
    }
    // ...
}
```

**Response**:
```json
{
  "timestamp": "2024-02-09T14:30:00",
  "status": 400,
  "error": "Bad Request",
  "message": "User ID cannot be empty",
  "path": "/api/users/profile/"
}
```

**Why separate handler?**
- `IllegalArgumentException` is a client error (400), not a server error (500)
- More specific handling = better error responses

---

### Exception Handler Precedence

Spring evaluates `@ExceptionHandler` methods from **most specific to least specific**:

```
IllegalArgumentException
         ↓
    Exception (catch-all)
```

**Example**:
```java
throw new IllegalArgumentException("Invalid input");
```

Matches `handleIllegalArgumentException` (not `handleGlobalException`).

**Example**:
```java
throw new NullPointerException("Null value");
```

Matches `handleGlobalException` (no specific handler for `NullPointerException`).

---

## Using Common in Other Services

### Adding Dependency

**In any service's build.gradle**:
```groovy
dependencies {
    implementation project(':common')  // References common module
}
```

**What this does**:
- Adds `common.jar` to the classpath
- Makes all classes in `common` module available
- Gradle builds `common` before building the dependent service

---

### Import and Use

```java
// In auth-service or user-service
package com.postcrossing.auth.controller;

import com.postcrossing.common.dto.ApiResponse;
import com.postcrossing.common.dto.ErrorResponse;

@RestController
public class AuthController {

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse authResponse = authService.register(request);
        return ResponseEntity.ok(ApiResponse.success(authResponse));
    }
}
```

**Key Points**:
- Import from `com.postcrossing.common.*`
- Use exactly like any other class
- `GlobalExceptionHandler` is automatically active (Spring component scanning)

---

## Summary

The `common` module provides:

1. **ErrorResponse**: Standardized error format
2. **ApiResponse<T>**: Standardized success response wrapper
3. **GlobalExceptionHandler**: Centralized exception handling

**Benefits**:
- ✅ Consistency across all microservices
- ✅ DRY principle (no code duplication)
- ✅ Easy maintenance (change once, applies everywhere)
- ✅ Type safety (compile-time checks)

**Design Patterns Used**:
- **DTO Pattern**: Separate data transfer objects from domain entities
- **Builder Pattern**: Fluent object creation
- **Strategy Pattern**: Different handlers for different exceptions

Next, we'll explore **Phase 3: Infrastructure Services** (Config Server, Eureka, API Gateway).
