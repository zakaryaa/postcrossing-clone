# Phase 9: Development Workflow

## Table of Contents
1. [Introduction](#introduction)
2. [Helper Scripts](#helper-scripts)
3. [VS Code Launch Configurations](#vs-code-launch-configurations)
4. [Process Management](#process-management)
5. [Development Tips](#development-tips)

---

## Introduction

Running 5 microservices locally means managing 5 Java processes, 3 Docker containers, a config repository, and a specific startup order. Without automation, this becomes tedious and error-prone.

Phase 9 introduces developer tooling that reduces friction:

- **Shell scripts** — one-command startup and shutdown
- **VS Code launch configs** — IDE-integrated debugging with breakpoints
- **Process management** — PID files for reliable service tracking

### The Developer Experience Problem

```
Without automation:                     With automation:
──────────────────                     ──────────────────
1. docker-compose up -d                ./scripts/start-all.sh
2. Wait for containers...             (everything happens automatically)
3. ./gradlew build
4. Open Terminal 1 → java -jar config-server...
5. Wait for Config Server...
6. Open Terminal 2 → java -jar eureka-server...
7. Wait for Eureka...
8. Open Terminal 3 → java -jar auth-service...
9. Open Terminal 4 → java -jar user-service...
10. Open Terminal 5 → java -jar api-gateway...
```

---

## Helper Scripts

### start-all.sh

The [scripts/start-all.sh](../../scripts/start-all.sh) script automates the entire startup process:

```bash
./scripts/start-all.sh              # Full startup: Docker + build + services
./scripts/start-all.sh --skip-build # Skip Gradle build (already built)
./scripts/start-all.sh --skip-docker # Skip Docker Compose (already running)
```

#### Key Implementation Details

**1. Strict error handling:**
```bash
set -euo pipefail
```

| Flag | Meaning |
|------|---------|
| `-e` | Exit immediately if any command fails |
| `-u` | Treat unset variables as errors |
| `-o pipefail` | Fail if any command in a pipe chain fails |

These flags prevent silent failures — if Docker Compose fails, the script stops instead of trying to start services without databases.

**2. Port readiness checks:**

```bash
wait_for_port() {
  local port=$1
  local name=$2
  local max_wait=${3:-60}
  local elapsed=0

  while ! curl -sf "http://localhost:$port" > /dev/null 2>&1; do
    sleep 2
    elapsed=$((elapsed + 2))
    if [ $elapsed -ge $max_wait ]; then
      error "$name did not start within ${max_wait}s"
      return 1
    fi
  done
}
```

This function polls a port until the service responds. Without this, you'd start the Eureka Server before Config Server is ready, leading to connection errors and retry storms.

**3. Associative arrays for service metadata:**

```bash
declare -A SERVICES=(
  [config-server]="config-server-1.0.0-SNAPSHOT.jar:8888:90"
  [eureka-server]="eureka-server-1.0.0-SNAPSHOT.jar:8761:90"
  [auth-service]="auth-service-1.0.0.jar:8081:60"
  [user-service]="user-service-1.0.0.jar:8082:60"
  [api-gateway]="api-gateway-1.0.0-SNAPSHOT.jar:8080:60"
)
```

Each entry packs the JAR filename, port, and timeout into a single colon-separated string. This avoids repetitive code for each service.

**4. PID file management:**

```bash
java -jar "$jar_path" > "$LOG_DIR/${svc}.log" 2>&1 &
echo $! > "$LOG_DIR/${svc}.pid"
```

- `&` backgrounds the Java process
- `$!` captures the PID of the last background process
- The PID is saved to a file for later shutdown

### stop-all.sh

The [scripts/stop-all.sh](../../scripts/stop-all.sh) reverses the startup:

```bash
./scripts/stop-all.sh              # Stop services + Docker
./scripts/stop-all.sh --keep-docker # Stop services, keep Docker running
```

#### Graceful Shutdown

```bash
kill "$pid"                        # Send SIGTERM (graceful)
timeout 15 tail --pid="$pid" ...   # Wait up to 15 seconds
kill -9 "$pid" 2>/dev/null         # Force kill if still running
```

Spring Boot handles `SIGTERM` gracefully — it:
1. Stops accepting new requests
2. Waits for in-flight requests to complete
3. Closes database connections
4. Shuts down the embedded server
5. Exits cleanly

#### Fallback Port Detection

If PID files are missing (e.g., services were started manually), the script falls back to port-based detection:

```bash
pid=$(lsof -ti :$port 2>/dev/null || true)
if [ -n "$pid" ]; then
  kill "$pid"
fi
```

---

## VS Code Launch Configurations

The [.vscode/launch.json](../../.vscode/launch.json) file configures VS Code's Run and Debug panel for all services.

### Individual Service Configs

```json
{
  "type": "java",
  "name": "Auth Service",
  "request": "launch",
  "mainClass": "com.postcrossing.auth.AuthServiceApplication",
  "projectName": "auth-service",
  "envFile": "${workspaceFolder}/.env"
}
```

| Field | Purpose |
|-------|---------|
| `type: "java"` | Uses VS Code's Java debugger |
| `mainClass` | The class with `public static void main(String[] args)` |
| `projectName` | Matches the Gradle module name |
| `envFile` | Loads `.env` variables (database passwords, JWT secret) |

### Compound Configuration

```json
{
  "name": "All Services",
  "configurations": [
    "Config Server",
    "Eureka Server",
    "Auth Service",
    "User Service",
    "API Gateway"
  ],
  "stopAll": true
}
```

Selecting "All Services" launches all 5 services simultaneously. `stopAll: true` means stopping any one service stops all of them.

### Benefits Over Shell Scripts

| Feature | Shell Scripts | VS Code Launch |
|---------|-------------|----------------|
| **Breakpoints** | No | Yes |
| **Variable inspection** | No (print debugging) | Yes (hover, watch) |
| **Hot reload** | No | Yes (with devtools) |
| **Log integration** | Separate log files | Integrated DEBUG CONSOLE |
| **Stop individual services** | Kill by PID | Click stop button |
| **Startup order** | Enforced by script | Manual (launch individually) |

Use **shell scripts** for quick full-stack testing. Use **VS Code launch** when you need to debug a specific service with breakpoints.

---

## Process Management

### PID Files

A PID file stores the process ID of a running service:

```
logs/
├── config-server.pid    # Contains: 12345
├── config-server.log    # stdout + stderr
├── eureka-server.pid    # Contains: 12346
├── eureka-server.log
├── auth-service.pid
├── auth-service.log
├── user-service.pid
├── user-service.log
├── api-gateway.pid
└── api-gateway.log
```

### Spring Boot Graceful Shutdown

When a Spring Boot application receives SIGTERM:

```
SIGTERM received
    │
    ▼
Stop accepting new connections
    │
    ▼
Wait for active requests to complete (default: 30s)
    │
    ▼
Close DataSource connections
    │
    ▼
Deregister from Eureka
    │
    ▼
Shutdown complete (exit code 0)
```

This is why `stop-all.sh` uses `kill` (SIGTERM) first and only falls back to `kill -9` (SIGKILL) after a timeout — to give Spring Boot time to clean up.

---

## Development Tips

### 1. Only Restart What Changed

If you modified code in `auth-service`, you don't need to restart `config-server`, `eureka-server`, or `user-service`:

```bash
# Rebuild and restart just auth-service
./gradlew :auth-service:build -x test
# Kill and restart auth-service only
```

### 2. Keep Docker Running

Docker containers (databases, RabbitMQ) rarely need restarting. Use `--skip-docker` when restarting services:

```bash
./scripts/start-all.sh --skip-docker --skip-build
```

Or when stopping:

```bash
./scripts/stop-all.sh --keep-docker
```

### 3. Check Logs

Service logs are in the `logs/` directory:

```bash
# Follow auth-service logs in real-time
tail -f logs/auth-service.log

# Search for errors
grep ERROR logs/auth-service.log

# Check all services for errors
grep ERROR logs/*.log
```

### 4. Verify Service Registration

After startup, check http://localhost:8761 to confirm all services are registered in Eureka. Missing services mean startup failures — check the corresponding log file.

### 5. Use bootRun for Single-Service Development

When working on one service, `bootRun` is faster than building a JAR:

```bash
# Run directly from source (no JAR packaging)
./gradlew :auth-service:bootRun
```

This skips the JAR packaging step and runs the service directly from compiled classes.

---

## Summary

Phase 9 improves the developer experience:

1. **start-all.sh** — one-command startup with dependency ordering, port checks, and PID tracking
2. **stop-all.sh** — graceful shutdown with fallback port detection
3. **VS Code launch.json** — IDE-integrated debugging with breakpoints and hot reload
4. **Process management** — PID files, log files, and graceful shutdown patterns
5. **Development tips** — efficient workflows for day-to-day microservices development
