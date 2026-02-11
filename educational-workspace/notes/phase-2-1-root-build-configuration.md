# Phase 2.1: Root Build Configuration Deep Dive

## Table of Contents
1. [settings.gradle - Project Structure](#settingsgradle---project-structure)
2. [build.gradle - Build Logic](#buildgradle---build-logic)
3. [gradle.properties - Build Performance](#gradleproperties---build-performance)
4. [Gradle Wrapper - Build Reproducibility](#gradle-wrapper---build-reproducibility)

---

## settings.gradle - Project Structure

**File Location**: `/postcrossing-clone/settings.gradle`

This file is the entry point for Gradle's build system. It's evaluated during the **Initialization Phase** before any build logic runs.

### Complete File Content

```groovy
rootProject.name = 'postcrossing-clone'

include 'config-server'
include 'eureka-server'
include 'api-gateway'
include 'auth-service'
include 'user-service'
include 'common'
```

### Line-by-Line Explanation

#### Line 1: Root Project Name
```groovy
rootProject.name = 'postcrossing-clone'
```

**Purpose**: Defines the name of the root project.

**What happens**:
- Gradle creates a project object with this name
- The root project acts as a container for all subprojects
- This name appears in build outputs and Gradle task listings

**Example Output**:
```bash
$ ./gradlew projects
Root project 'postcrossing-clone'
+--- Project ':api-gateway'
+--- Project ':auth-service'
...
```

**Why it matters**:
- Provides a clear identifier in multi-project builds
- Used by IDEs to name the project
- Appears in published artifacts if you deploy to Maven Central

---

#### Lines 3-8: Module Inclusion
```groovy
include 'config-server'
include 'eureka-server'
include 'api-gateway'
include 'auth-service'
include 'user-service'
include 'common'
```

**Purpose**: Declares which directories are subprojects (modules) in this build.

**What happens for each `include` statement**:
1. Gradle looks for a directory with that name
2. Gradle creates a project object for it (e.g., `:config-server`)
3. Gradle evaluates that module's `build.gradle` file

**Directory Mapping**:
```
include 'config-server' → /postcrossing-clone/config-server/
include 'eureka-server' → /postcrossing-clone/eureka-server/
include 'api-gateway'   → /postcrossing-clone/api-gateway/
include 'auth-service'  → /postcrossing-clone/auth-service/
include 'user-service'  → /postcrossing-clone/user-service/
include 'common'        → /postcrossing-clone/common/
```

**Project References**:
In Gradle, you reference projects using their path:
- Root project: `:`
- Subproject: `:config-server`, `:auth-service`, etc.

**Example Usage** (in another module's `build.gradle`):
```groovy
dependencies {
    implementation project(':common')  // Depend on the common module
}
```

**Order Significance**:
The order of `include` statements determines the default build order for parallel builds. However, Gradle ultimately builds based on dependency relationships.

---

### Alternative Syntax

You could also write this as:
```groovy
include(
    'config-server',
    'eureka-server',
    'api-gateway',
    'auth-service',
    'user-service',
    'common'
)
```

Both are equivalent. We use the single-line syntax for clarity.

---

## build.gradle - Build Logic

**File Location**: `/postcrossing-clone/build.gradle`

This file defines the build configuration for the root project and all subprojects. It's evaluated during Gradle's **Configuration Phase**.

### Complete File Content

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

---

### Section 1: Plugin Declarations

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '3.2.2' apply false
    id 'io.spring.dependency-management' version '1.1.4' apply false
}
```

#### Line 2: Java Plugin
```groovy
id 'java'
```

**Purpose**: Applies the core Java plugin to the root project.

**What it provides**:
- Tasks: `compileJava`, `processResources`, `classes`, `jar`, `test`
- Conventions: `src/main/java`, `src/test/java` directory structure
- Dependency configurations: `implementation`, `testImplementation`, `compileOnly`

**Why at root level?**
The root project doesn't contain Java code, but declaring it here makes it available for all subprojects.

---

#### Line 3: Spring Boot Plugin
```groovy
id 'org.springframework.boot' version '3.2.2' apply false
```

**Purpose**: Declares the Spring Boot plugin version without applying it to the root project.

**Key Phrase**: `apply false`

**What this means**:
- ✅ Registers the plugin version (3.2.2) for the entire build
- ❌ Does NOT apply the plugin to the root project
- ✅ Allows subprojects to apply it without specifying a version

**Why `apply false`?**
1. **Version Centralization**: Define the version once in the root
2. **Selective Application**: Not all modules need Spring Boot packaging
   - `common` module is a library, not a runnable application
   - We apply it only to service modules

**Subproject Usage**:
```groovy
// In eureka-server/build.gradle or auth-service/build.gradle
apply plugin: 'org.springframework.boot'  // No version needed!
```

**What Spring Boot Plugin Does**:
- Adds `bootJar` task: Creates an executable "fat JAR" (includes all dependencies)
- Adds `bootRun` task: Runs the application using `./gradlew :service-name:bootRun`
- Manages Spring Boot dependencies via the `spring-boot-dependencies` BOM
- Configures packaging to use Spring Boot's launcher

---

#### Line 4: Dependency Management Plugin
```groovy
id 'io.spring.dependency-management' version '1.1.4' apply false
```

**Purpose**: Enables Maven-style dependency management in Gradle.

**What it provides**:
- `dependencyManagement` DSL block
- Ability to import BOM (Bill of Materials) files
- Automatic version resolution for managed dependencies

**Why we need this**:
Spring Cloud uses a BOM to manage compatible versions of all its components. Without this plugin, we'd have to specify versions for every Spring Cloud dependency.

**Example Without This Plugin**:
```groovy
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server:4.1.0'
    implementation 'org.springframework.cloud:spring-cloud-starter-config:4.1.0'
    implementation 'org.springframework.cloud:spring-cloud-starter-gateway:4.1.0'
    // Version numbers everywhere! Risk of conflicts!
}
```

**Example With This Plugin**:
```groovy
dependencyManagement {
    imports {
        mavenBom "org.springframework.cloud:spring-cloud-dependencies:2023.0.0"
    }
}

dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server'
    implementation 'org.springframework.cloud:spring-cloud-starter-config'
    implementation 'org.springframework.cloud:spring-cloud-starter-gateway'
    // No versions! They're managed by the BOM
}
```

---

### Section 2: Extra Properties

```groovy
ext {
    springBootVersion = '3.2.2'
    springCloudVersion = '2023.0.0'
    javaVersion = '21'
}
```

**Purpose**: Defines custom properties accessible throughout the build.

**Syntax**: `ext` (short for "extra properties") is a Gradle DSL for defining variables.

#### Line 8: Spring Boot Version
```groovy
springBootVersion = '3.2.2'
```

**What it is**:
- Spring Boot 3.2.2 released January 2024
- Part of Spring Framework 6.x (major version)
- Requires Java 17 minimum (we're using Java 21)

**Why 3.2.2 specifically?**
- Stable release with critical bug fixes from 3.2.0
- Compatible with Spring Cloud 2023.0.0
- Production-ready at the time of project creation

**Note**: This variable is defined but not currently used. It's here for documentation and potential future use (e.g., in custom tasks).

---

#### Line 9: Spring Cloud Version
```groovy
springCloudVersion = '2023.0.0'
```

**What it is**:
- Spring Cloud 2023.0.0 (codename "Leyton")
- Released December 2023
- First major release compatible with Spring Boot 3.2.x

**Why Spring Cloud?**
Spring Cloud provides tools for building microservices:
- Service discovery (Eureka)
- Configuration management (Config Server)
- API gateway (Spring Cloud Gateway)
- Circuit breakers (Resilience4j)
- Distributed tracing (Micrometer)

**Usage**: This variable is used in the `dependencyManagement` block:
```groovy
mavenBom "org.springframework.cloud:spring-cloud-dependencies:${springCloudVersion}"
```

**Version Compatibility Matrix**:
| Spring Boot | Spring Cloud | Java  |
|-------------|--------------|-------|
| 3.2.x       | 2023.0.x     | 17-21 |
| 3.1.x       | 2022.0.x     | 17-21 |
| 2.7.x       | 2021.0.x     | 8-17  |

---

#### Line 10: Java Version
```groovy
javaVersion = '21'
```

**What it is**:
- Java 21 LTS (Long Term Support)
- Released September 2023
- Supported until September 2031

**Why Java 21?**
1. **Virtual Threads (Project Loom)**: Lightweight concurrency (not used yet, but available)
2. **Pattern Matching**: Enhanced `switch` expressions and record patterns
3. **Record Patterns**: Cleaner data extraction from records
4. **Sequenced Collections**: New interfaces for ordered collections
5. **LTS Release**: Production-ready with long-term support

**Usage**: This variable sets source and target compatibility:
```groovy
java {
    sourceCompatibility = javaVersion  // Java 21 source code
    targetCompatibility = javaVersion  // Java 21 bytecode
}
```

**Mac M2 Consideration**:
Java 21 has excellent support for Apple Silicon (ARM64), providing native performance without Rosetta 2.

---

### Section 3: Subprojects Configuration

```groovy
subprojects {
    // Configuration applied to ALL subprojects
}
```

**Purpose**: This block applies configuration to every module defined in `settings.gradle`.

**Execution**: Runs for each of the 6 modules: config-server, eureka-server, api-gateway, auth-service, user-service, common.

---

#### Plugin Application

```groovy
apply plugin: 'java'
apply plugin: 'org.springframework.boot'
apply plugin: 'io.spring.dependency-management'
```

**What this does**:
1. Every subproject gets the Java plugin
2. Every subproject gets Spring Boot capabilities
3. Every subproject can use Spring Cloud BOM

**Exception for `common` module**:
The `common` module overrides this in its own `build.gradle`:
```groovy
// common/build.gradle
bootJar {
    enabled = false  // Don't create an executable JAR
}

jar {
    enabled = true   // Create a regular library JAR
}
```

This is because `common` is a library, not a runnable service.

---

#### Group and Version

```groovy
group = 'com.postcrossing'
version = '1.0.0-SNAPSHOT'
```

**Purpose**: Sets Maven coordinates for all modules.

**`group = 'com.postcrossing'`**:
- Defines the base package structure
- Used for Maven publication (if deployed to a repository)
- Typically matches the reverse domain name convention

**`version = '1.0.0-SNAPSHOT'`**:
- `1.0.0`: Major.Minor.Patch semantic versioning
- `SNAPSHOT`: Indicates a development version (not production-ready)

**Full Maven Coordinates** (example for auth-service):
```xml
<dependency>
    <groupId>com.postcrossing</groupId>
    <artifactId>auth-service</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

**Build Artifacts**:
When you run `./gradlew build`, JARs are named:
- `auth-service-1.0.0-SNAPSHOT.jar`
- `eureka-server-1.0.0-SNAPSHOT.jar`
- etc.

---

#### Java Compatibility

```groovy
java {
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion
}
```

**Purpose**: Specifies which Java version to use for compilation.

**`sourceCompatibility = javaVersion` (Java 21)**:
- Tells the compiler to accept Java 21 syntax
- Allows using Java 21 language features (pattern matching, records, etc.)
- Code like `record User(String name, String email) {}` is allowed

**`targetCompatibility = javaVersion` (Java 21)**:
- Tells the compiler to generate Java 21 bytecode
- Ensures the compiled `.class` files require Java 21 to run
- Optimizes for Java 21 JVM features

**Why both are needed**:
- You can write Java 21 code but target Java 17 bytecode (for compatibility)
- We're targeting Java 21 for both to use all modern features

**Example**:
```java
// This works because sourceCompatibility = 21
public sealed interface Shape permits Circle, Square {}

public record Circle(double radius) implements Shape {}
public record Square(double side) implements Shape {}
```

---

#### Repository Configuration

```groovy
repositories {
    mavenCentral()
}
```

**Purpose**: Tells Gradle where to download dependencies from.

**`mavenCentral()`**:
- Maven Central Repository (https://repo.maven.apache.org/maven2/)
- The primary public repository for Java libraries
- Contains Spring Boot, Spring Cloud, and virtually all popular Java libraries

**How it works**:
When you declare a dependency like:
```groovy
implementation 'org.springframework.boot:spring-boot-starter-web:3.2.2'
```

Gradle:
1. Checks its local cache (`~/.gradle/caches/`)
2. If not found, downloads from Maven Central
3. Caches it locally for future builds

**Alternative Repositories**:
```groovy
repositories {
    mavenCentral()             // Primary
    google()                   // For Android libraries
    maven {                    // Custom repository
        url 'https://repo.spring.io/milestone'
    }
}
```

For our project, Maven Central provides everything we need.

---

#### Dependency Management

```groovy
dependencyManagement {
    imports {
        mavenBom "org.springframework.cloud:spring-cloud-dependencies:${springCloudVersion}"
    }
}
```

**Purpose**: Imports the Spring Cloud BOM to manage dependency versions.

**What is a BOM?**
- BOM = Bill of Materials
- An XML file that lists compatible versions of related libraries
- Ensures all Spring Cloud components work together

**The Spring Cloud BOM includes**:
- `spring-cloud-starter-netflix-eureka-server:4.1.0`
- `spring-cloud-starter-config:4.1.0`
- `spring-cloud-starter-gateway:4.1.1`
- 100+ other Spring Cloud libraries

**How it works**:
```groovy
// In subproject build.gradle
dependencies {
    implementation 'org.springframework.cloud:spring-cloud-starter-netflix-eureka-server'
    // No version specified
}
```

Gradle resolves this to version `4.1.0` because the BOM declares:
```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-netflix-eureka-server</artifactId>
    <version>4.1.0</version>
</dependency>
```

**Benefits**:
1. **No Version Conflicts**: All Spring Cloud components are tested together
2. **Simplified Syntax**: No version numbers in dependency declarations
3. **Easy Upgrades**: Change one variable to upgrade all Spring Cloud components

---

#### Common Dependencies

```groovy
dependencies {
    implementation 'org.springframework.boot:spring-boot-starter'
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'
}
```

**Purpose**: Adds dependencies that EVERY module needs.

##### 1. Spring Boot Starter
```groovy
implementation 'org.springframework.boot:spring-boot-starter'
```

**What it includes**:
- `spring-core`: Core Spring Framework
- `spring-boot`: Spring Boot runtime
- `spring-boot-autoconfigure`: Auto-configuration magic
- `spring-boot-starter-logging`: Logback logging (SLF4J)
- `snakeyaml`: YAML configuration support

**Why every module needs this**:
- Provides the foundation for Spring Boot applications
- Enables auto-configuration
- Sets up logging

**Configuration scope**: `implementation`
- Included in the JAR
- Available at runtime
- Transitive (consumers of this module get it too)

---

##### 2. Spring Boot Test
```groovy
testImplementation 'org.springframework.boot:spring-boot-starter-test'
```

**What it includes**:
- JUnit 5 (Jupiter)
- Mockito (mocking framework)
- AssertJ (fluent assertions)
- Hamcrest (matchers)
- Spring Test & Spring Boot Test

**Why we need this**:
- Unit testing with JUnit 5
- Integration testing with `@SpringBootTest`
- Mocking with `@MockBean`

**Configuration scope**: `testImplementation`
- Only available in test code (`src/test/java`)
- Not included in production JAR
- Reduces JAR size

**Example Usage**:
```java
@SpringBootTest
class AuthServiceTest {
    @Autowired
    private AuthService authService;

    @Test
    void testRegistration() {
        // Test code
    }
}
```

---

##### 3. Lombok (Compile-Only)
```groovy
compileOnly 'org.projectlombok:lombok'
```

**What Lombok does**:
- Generates boilerplate code at compile time
- Reduces code verbosity

**Common Lombok Annotations**:
```java
@Data                    // Generates getters, setters, toString, equals, hashCode
@NoArgsConstructor       // Generates no-argument constructor
@AllArgsConstructor      // Generates constructor with all fields
@Builder                 // Generates builder pattern
@Slf4j                   // Generates logger field
```

**Example**:
```java
@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {
    private String username;
    private String email;
    private String password;
}
```

This generates ~50 lines of code automatically.

**Configuration scope**: `compileOnly`
- Available during compilation
- NOT included in the JAR
- Lombok is a compile-time tool; runtime doesn't need it

---

##### 4. Lombok (Annotation Processor)
```groovy
annotationProcessor 'org.projectlombok:lombok'
```

**Purpose**: Registers Lombok as an annotation processor.

**What happens during compilation**:
1. Java compiler sees `@Data` annotation
2. Invokes Lombok annotation processor
3. Lombok generates getter/setter methods
4. Generated code is compiled into `.class` files

**Why separate from `compileOnly`?**
- `compileOnly`: Adds Lombok classes to classpath
- `annotationProcessor`: Tells the compiler to run Lombok's code generator

Both are needed for Lombok to work correctly.

---

#### Test Configuration

```groovy
tasks.named('test') {
    useJUnitPlatform()
}
```

**Purpose**: Configures the `test` task to use JUnit 5.

**What `useJUnitPlatform()` does**:
- Enables JUnit 5 (Jupiter) test engine
- Allows `@Test` annotations from `org.junit.jupiter.api.Test`
- Supports modern JUnit 5 features (parameterized tests, nested tests, etc.)

**Without this line**:
Gradle would use JUnit 4, and tests would fail to run.

**Example Test**:
```java
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class UserServiceTest {
    @Test
    void shouldCreateUser() {
        // JUnit 5 test
        assertThat(true).isTrue();
    }
}
```

---

## gradle.properties - Build Performance

**File Location**: `/postcrossing-clone/gradle.properties`

### Complete File Content

```properties
org.gradle.jvmargs=-Xmx2048m
org.gradle.caching=true
org.gradle.parallel=true
```

---

#### Line 1: JVM Arguments
```properties
org.gradle.jvmargs=-Xmx2048m
```

**Purpose**: Configures the Gradle daemon's JVM.

**`-Xmx2048m`**:
- Sets maximum heap size to 2048 MB (2 GB)
- Prevents OutOfMemoryError during large builds
- Default is typically 512 MB, which is too small for multi-module projects

**Why 2 GB?**
- Our project has 6 modules
- Spring Boot builds are memory-intensive (auto-configuration scanning)
- 2 GB is a safe middle ground for development

**Mac M2 Consideration**:
- M2 Macs have 8-16 GB RAM typically
- 2 GB for Gradle leaves plenty for IDE, browser, etc.

**Symptom of insufficient heap**:
```
> Expiring Daemon because JVM heap space is exhausted
> OutOfMemoryError: Java heap space
```

---

#### Line 2: Build Caching
```properties
org.gradle.caching=true
```

**Purpose**: Enables Gradle's build cache.

**How it works**:
1. Gradle computes a hash of task inputs (source files, dependencies)
2. Before running a task, checks if output is in cache
3. If found, reuses cached output instead of re-running task

**Example Scenario**:
```bash
# First build
$ ./gradlew build
> Task :auth-service:compileJava (5 seconds)
> Task :eureka-server:compileJava (4 seconds)

# Make a change in auth-service only
# Second build
$ ./gradlew build
> Task :auth-service:compileJava (5 seconds)
> Task :eureka-server:compileJava FROM-CACHE (instant)
```

**Cache Location**:
- Local: `~/.gradle/caches/build-cache-1/`
- Can also use remote cache for team sharing

**Benefits**:
- Faster incremental builds
- Avoid recompiling unchanged code
- Essential for large projects

---

#### Line 3: Parallel Execution
```properties
org.gradle.parallel=true
```

**Purpose**: Enables parallel execution of independent tasks.

**How it works**:
Gradle analyzes task dependencies and runs independent tasks simultaneously.

**Example**:
```
config-server:compileJava  ┐
                            ├─ Run in parallel (no dependencies)
eureka-server:compileJava  ┘

auth-service:compileJava   ┐
                            ├─ Run in parallel (both depend on common)
user-service:compileJava   ┘
```

**Mac M2 Advantage**:
- M2 has 8 cores (4 performance + 4 efficiency)
- Gradle can utilize multiple cores simultaneously
- Can reduce build time by 50%+ on multi-module projects

**Trade-offs**:
- Increased memory usage (more tasks in memory)
- Potential for flaky tests if tests aren't isolated
- Our 2 GB heap is sufficient for parallel builds

---

## Gradle Wrapper - Build Reproducibility

### What is the Gradle Wrapper?

The Gradle Wrapper is a set of files that allow you to run Gradle builds without installing Gradle globally.

### Wrapper Files

```
postcrossing-clone/
├── gradlew           # Unix/Mac executable script
├── gradlew.bat       # Windows executable script
└── gradle/
    └── wrapper/
        ├── gradle-wrapper.jar        # Wrapper executable JAR
        └── gradle-wrapper.properties # Wrapper configuration
```

### gradle-wrapper.properties

```properties
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-8.5-bin.zip
networkTimeout=10000
validateDistributionUrl=true
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
```

**Key Line**:
```properties
distributionUrl=https\://services.gradle.org/distributions/gradle-8.5-bin.zip
```

This locks the project to Gradle 8.5.

### Why Use the Wrapper?

1. **Reproducible Builds**: Everyone uses the same Gradle version
2. **No Installation Required**: New developers just run `./gradlew`
3. **Version Locking**: Protects against Gradle version drift
4. **CI/CD Friendly**: CI servers don't need Gradle pre-installed

### How It Works

```bash
# First time running ./gradlew
$ ./gradlew build

Downloading https://services.gradle.org/distributions/gradle-8.5-bin.zip
Unzipping to /Users/you/.gradle/wrapper/dists/gradle-8.5-bin/...

# Subsequent runs
$ ./gradlew build
# Uses cached Gradle 8.5
```

---

## Summary

This phase establishes:

1. **settings.gradle**: Defines the 6-module structure
2. **build.gradle**: Configures Spring Boot 3.2.2, Spring Cloud 2023.0.0, Java 21
3. **gradle.properties**: Optimizes builds with 2GB heap, caching, and parallel execution
4. **Gradle Wrapper**: Ensures reproducible builds with Gradle 8.5

Every line of configuration serves a purpose:
- Performance optimization
- Dependency management
- Build reproducibility
- Developer experience

Next, we'll explore the **Common Module** and understand shared code patterns.
