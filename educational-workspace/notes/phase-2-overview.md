# Phase 2: Monorepo Architecture & Gradle Multi-Module Setup

## Table of Contents
1. [Introduction](#introduction)
2. [Why Monorepo for Microservices?](#why-monorepo-for-microservices)
3. [Gradle vs Maven](#gradle-vs-maven)
4. [Architecture Overview](#architecture-overview)
5. [Key Concepts](#key-concepts)

---

## Introduction

Phase 2 establishes the foundational structure of our postcrossing-clone application using a **monorepo multi-module architecture** built with **Gradle** as the build tool. This phase is critical because it sets up the scaffolding that all microservices will build upon.

### What is a Monorepo?

A **monorepo** (monolithic repository) is a single Git repository that contains multiple projects or modules. In our case, it contains six distinct microservices:

```
postcrossing-clone/
├── config-server/      # Centralized configuration
├── eureka-server/      # Service discovery
├── api-gateway/        # API gateway & routing
├── auth-service/       # Authentication & authorization
├── user-service/       # User profile management
└── common/             # Shared utilities & DTOs
```

---

## Why Monorepo for Microservices?

### The Paradox: Microservices in a Monorepo?

At first glance, this seems contradictory. Microservices are meant to be independent, so why put them in one repository?

### Advantages of Monorepo Approach

#### 1. **Simplified Development Workflow**
   - **Single Clone**: Developers need only one `git clone` command to get the entire codebase
   - **Atomic Changes**: Cross-service changes can be committed atomically
   - **Consistent Versioning**: All services share the same version number initially

#### 2. **Shared Code Management**
   - **Common Module**: Shared DTOs, exceptions, and utilities live in the `common` module
   - **Dependency Management**: All services use the same Spring Boot and Spring Cloud versions
   - **Centralized Configuration**: Build configurations are defined once in the root `build.gradle`

#### 3. **Build Efficiency**
   - **Gradle Build Cache**: Shared cache across all modules
   - **Parallel Builds**: Gradle can build independent modules in parallel
   - **Incremental Builds**: Only changed modules are rebuilt

#### 4. **Developer Experience**
   - **Single IDE Project**: Open the entire monorepo in VS Code
   - **Unified Debugging**: Debug multiple services simultaneously
   - **Consistent Tooling**: Same linting, formatting, and testing standards

### Trade-offs

| Advantage | Disadvantage |
|-----------|--------------|
| Easy cross-service refactoring | Larger repository size |
| Simplified dependency management | Potential for tight coupling |
| Unified CI/CD pipeline | Longer initial clone time |
| Single source of truth | Requires discipline to maintain boundaries |

---

## Gradle vs Maven

### Why We Chose Gradle

#### 1. **Performance**
   - **Build Speed**: Gradle's incremental builds and caching make it 2-100x faster than Maven
   - **Parallel Execution**: Gradle executes independent tasks in parallel by default
   - **Build Cache**: Gradle caches task outputs across different machines

#### 2. **Flexibility**
   - **Groovy DSL**: More concise than Maven's XML (though Kotlin DSL is also available)
   - **Custom Tasks**: Easy to create custom build logic
   - **Multi-Module Support**: First-class support for complex project structures

#### 3. **Modern Features**
   - **Active Development**: Gradle is actively developed with modern Java features
   - **Dependency Locking**: Lock dependencies for reproducible builds
   - **Composite Builds**: Advanced multi-project build capabilities

### Maven Comparison

Maven is still a valid choice, especially for teams familiar with it:
- **Convention over Configuration**: Stricter project structure
- **XML-based**: Some teams prefer XML over Groovy
- **Widespread Adoption**: Larger ecosystem of plugins

For our project, Gradle's performance and flexibility make it the better choice for a modern microservices architecture.

---

## Architecture Overview

### Three-Layer Structure

Our monorepo has three conceptual layers:

```
┌─────────────────────────────────────────┐
│         Root Build Configuration        │
│    (build.gradle, settings.gradle)      │
│    - Defines plugins                    │
│    - Manages dependencies               │
│    - Sets Java version                  │
└─────────────────────────────────────────┘
                    ↓
┌─────────────────────────────────────────┐
│          Infrastructure Modules         │
│   (config-server, eureka-server,        │
│    api-gateway)                         │
│    - Enable microservices patterns      │
│    - Handle cross-cutting concerns      │
└─────────────────────────────────────────┘
                    ↓
┌─────────────────────────────────────────┐
│          Business Modules               │
│   (auth-service, user-service)          │
│    - Implement business logic           │
│    - Manage domain entities             │
└─────────────────────────────────────────┘
         ↑
┌────────┴────────┐
│  Common Module  │
│  - Shared code  │
└─────────────────┘
```

### Module Dependency Graph

```
                    common
                      ↑
         ┌────────────┼────────────┐
         │            │            │
    auth-service  user-service  api-gateway
         │            │            │
         └────────────┼────────────┘
                      ↓
                eureka-server
                      ↑
                config-server
```

**Key Insight**: All services depend on `config-server` for configuration and `eureka-server` for service discovery.

---

## Key Concepts

### 1. Gradle Build Lifecycle

Gradle builds go through three phases:

#### Initialization Phase
```
settings.gradle is evaluated
  ↓
Projects are identified and created
```

In our `settings.gradle`:
```groovy
rootProject.name = 'postcrossing-clone'
include 'config-server'
include 'eureka-server'
// ... etc
```

This tells Gradle: "This monorepo contains 6 sub-projects."

#### Configuration Phase
```
build.gradle files are evaluated
  ↓
Task dependency graph is built
```

Our root `build.gradle` configures all subprojects with:
- Java version (21)
- Spring Boot version (3.2.2)
- Spring Cloud version (2023.0.0)
- Common dependencies (Lombok, testing)

#### Execution Phase
```
Tasks are executed in dependency order
  ↓
Build artifacts are produced
```

### 2. Gradle Plugin System

Plugins add capabilities to your build. We use three essential plugins:

#### `java` Plugin
```groovy
apply plugin: 'java'
```
**What it does**:
- Adds tasks: `compileJava`, `test`, `jar`, `javadoc`
- Defines source sets: `src/main/java`, `src/test/java`
- Handles Java compilation and packaging

#### `org.springframework.boot` Plugin
```groovy
id 'org.springframework.boot' version '3.2.2'
```
**What it does**:
- Adds `bootJar` task: Creates an executable JAR with embedded Tomcat
- Adds `bootRun` task: Runs the Spring Boot application
- Manages Spring Boot dependencies
- Configures Spring Boot-specific packaging

**Why `apply false` at root level?**
```groovy
id 'org.springframework.boot' version '3.2.2' apply false
```
This declares the plugin version but doesn't apply it to the root project. Each subproject applies it individually, allowing us to:
- Skip Spring Boot packaging for the `common` library module
- Customize Spring Boot configuration per service

#### `io.spring.dependency-management` Plugin
```groovy
id 'io.spring.dependency-management' version '1.1.4'
```
**What it does**:
- Imports Spring Boot's dependency BOM (Bill of Materials)
- Manages transitive dependency versions automatically
- Ensures compatible dependency versions

### 3. Dependency Management

#### BOM (Bill of Materials) Pattern

Our root `build.gradle` uses Spring Cloud BOM:

```groovy
dependencyManagement {
    imports {
        mavenBom "org.springframework.cloud:spring-cloud-dependencies:${springCloudVersion}"
    }
}
```

**What this means**:
- When a subproject adds `spring-cloud-starter-netflix-eureka-client`, Gradle knows the correct version
- No version conflicts between Spring Cloud components
- Simplified dependency declarations (no version numbers needed)

#### Example: Dependency Without Version

In `eureka-server/build.gradle`:
```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server'
    // No version specified! It's managed by the BOM
}
```

Gradle resolves this to version `4.1.0` (compatible with Spring Cloud 2023.0.0).

### 4. Subproject Configuration

The `subprojects` block in root `build.gradle` applies configuration to ALL modules:

```groovy
subprojects {
    apply plugin: 'java'
    apply plugin: 'org.springframework.boot'
    apply plugin: 'io.spring.dependency-management'

    group = 'com.postcrossing'
    version = '1.0.0-SNAPSHOT'
    // ... common configuration
}
```

**Key Benefits**:
- **DRY Principle**: Configuration is defined once
- **Consistency**: All modules use the same Java version, group ID, and base dependencies
- **Maintainability**: Upgrading Spring Boot means changing one line

### 5. Gradle Performance Optimization

Our `gradle.properties` configures build performance:

```properties
org.gradle.jvmargs=-Xmx2048m
org.gradle.caching=true
org.gradle.parallel=true
```

#### `-Xmx2048m`: JVM Heap Size
- Allocates 2GB of RAM to the Gradle daemon
- Prevents OutOfMemory errors during large builds
- **Mac M2 Consideration**: Sufficient for our 6-module project

#### `org.gradle.caching=true`: Build Cache
- Caches task outputs (compiled classes, test results)
- Reuses cached outputs when inputs haven't changed
- **Example**: If you build, change one service, and rebuild, only that service recompiles

#### `org.gradle.parallel=true`: Parallel Execution
- Builds independent modules simultaneously
- **Example**: `config-server` and `eureka-server` can compile in parallel since they don't depend on each other
- **Mac M2 Advantage**: Utilizes multiple CPU cores efficiently

---

## Next Steps

In the following documents, we'll dive deep into:
1. **Root Build Configuration**: Line-by-line analysis of `build.gradle` and `settings.gradle`
2. **Common Module**: Shared utilities and why they matter
3. **Gradle Wrapper**: Reproducible builds across environments

---

## Summary

Phase 2 establishes:
- ✅ **Monorepo structure** for simplified development
- ✅ **Gradle build system** for performance and flexibility
- ✅ **Multi-module architecture** for code reuse and organization
- ✅ **Dependency management** via Spring Boot and Spring Cloud BOMs
- ✅ **Build optimization** for fast iteration

This foundation enables rapid development of microservices with consistent tooling and shared infrastructure.
