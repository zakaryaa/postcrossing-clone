# Phase 6: Docker Compose for Local Development

## Table of Contents
1. [Introduction](#introduction)
2. [Containers vs Virtual Machines](#containers-vs-virtual-machines)
3. [Docker Compose Anatomy](#docker-compose-anatomy)
4. [Database-per-Service in Practice](#database-per-service-in-practice)
5. [Health Checks](#health-checks)
6. [Networking](#networking)
7. [Volumes & Data Persistence](#volumes--data-persistence)
8. [Environment Variables & Secrets](#environment-variables--secrets)
9. [Common Commands](#common-commands)

---

## Introduction

Running a microservices application locally requires infrastructure: databases, message brokers, caches. Installing PostgreSQL and RabbitMQ natively on your machine creates version conflicts, clutters your system, and makes onboarding new developers painful.

**Docker Compose** solves this by defining all infrastructure as code in a single `docker-compose.yml` file:

```
Before Docker Compose:
  "Install PostgreSQL 16, create two databases, configure ports 5432 and 5433,
   install RabbitMQ, enable the management plugin, configure credentials..."

After Docker Compose:
  docker-compose up -d
```

### What Docker Compose Provides

| Benefit | Description |
|---------|-------------|
| **Reproducibility** | Same infrastructure on every developer's machine |
| **Isolation** | Containers don't conflict with locally installed software |
| **Declarative** | Infrastructure defined in YAML, version-controlled |
| **Disposable** | `docker-compose down` removes everything cleanly |
| **Multi-container** | Orchestrate multiple services with one command |

---

## Containers vs Virtual Machines

### Key Differences

```
┌─────────────────────────────────────────────────────────────┐
│                    Virtual Machines                           │
│                                                             │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐                 │
│  │   App A   │  │   App B   │  │   App C   │                │
│  │  Libs/Bins│  │  Libs/Bins│  │  Libs/Bins│                │
│  │ Guest OS  │  │ Guest OS  │  │ Guest OS  │  ← Full OS    │
│  └──────────┘  └──────────┘  └──────────┘     per VM       │
│  ┌─────────────────────────────────────────┐               │
│  │            Hypervisor                    │               │
│  └─────────────────────────────────────────┘               │
│  ┌─────────────────────────────────────────┐               │
│  │            Host OS                       │               │
│  └─────────────────────────────────────────┘               │
└─────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────┐
│                      Containers                              │
│                                                             │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐                 │
│  │   App A   │  │   App B   │  │   App C   │                │
│  │  Libs/Bins│  │  Libs/Bins│  │  Libs/Bins│  ← Shared     │
│  └──────────┘  └──────────┘  └──────────┘     kernel       │
│  ┌─────────────────────────────────────────┐               │
│  │         Container Runtime (Docker)       │               │
│  └─────────────────────────────────────────┘               │
│  ┌─────────────────────────────────────────┐               │
│  │            Host OS                       │               │
│  └─────────────────────────────────────────┘               │
└─────────────────────────────────────────────────────────────┘
```

| Aspect | Virtual Machine | Container |
|--------|----------------|-----------|
| **Startup time** | Minutes | Seconds |
| **Size** | GBs (full OS) | MBs (just app + libs) |
| **Isolation** | Full hardware-level | Process-level (shared kernel) |
| **Resource usage** | Heavy | Lightweight |
| **Use case** | Different OS requirements | Same OS, different apps |

### Docker Images & Layers

Docker images are built from **layers**. Each instruction in a Dockerfile adds a layer:

```
postgres:16-alpine image:
  ┌────────────────────────┐
  │  PostgreSQL 16 binaries │  ← Layer 3
  ├────────────────────────┤
  │  Required libraries     │  ← Layer 2
  ├────────────────────────┤
  │  Alpine Linux 3.x base  │  ← Layer 1 (minimal ~5MB)
  └────────────────────────┘
```

Alpine-based images are smaller because Alpine Linux is a minimal distribution (~5MB vs ~70MB for Debian).

---

## Docker Compose Anatomy

Our [docker-compose.yml](../../docker-compose.yml) defines three services:

### Service Definitions

```yaml
services:
  auth-db:
    image: postgres:16-alpine
    container_name: postcrossing-auth-db
    ports:
      - "5432:5432"                    # host:container
    environment:
      POSTGRES_DB: auth_db
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-postgres}
    volumes:
      - auth-db-data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U postgres"]
      interval: 10s
      timeout: 5s
      retries: 5
    networks:
      - postcrossing-network

  user-db:
    image: postgres:16-alpine
    container_name: postcrossing-user-db
    ports:
      - "5433:5432"                    # Different host port!
    environment:
      POSTGRES_DB: user_db
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-postgres}
    volumes:
      - user-db-data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U postgres"]
      interval: 10s
      timeout: 5s
      retries: 5
    networks:
      - postcrossing-network

  rabbitmq:
    image: rabbitmq:3.13-management-alpine
    container_name: postcrossing-rabbitmq
    ports:
      - "5672:5672"                    # AMQP protocol
      - "15672:15672"                  # Management UI
    environment:
      RABBITMQ_DEFAULT_USER: ${RABBITMQ_USER:-guest}
      RABBITMQ_DEFAULT_PASS: ${RABBITMQ_PASSWORD:-guest}
    volumes:
      - rabbitmq-data:/var/lib/rabbitmq
    healthcheck:
      test: ["CMD", "rabbitmq-diagnostics", "-q", "ping"]
      interval: 10s
      timeout: 5s
      retries: 5
    networks:
      - postcrossing-network
```

### Port Mapping

```
Host Machine                          Docker Containers
─────────────                         ─────────────────
localhost:5432  ──────────────────▶   auth-db:5432 (PostgreSQL)
localhost:5433  ──────────────────▶   user-db:5432 (PostgreSQL)
localhost:5672  ──────────────────▶   rabbitmq:5672 (AMQP)
localhost:15672 ──────────────────▶   rabbitmq:15672 (Management UI)
```

Notice that `user-db` maps host port **5433** to container port **5432**. Inside the container, PostgreSQL still listens on its default port (5432), but from the host machine, we access it on 5433 to avoid conflicts with `auth-db`.

---

## Database-per-Service in Practice

### Two PostgreSQL Instances

```
┌─────────────────────┐        ┌─────────────────────┐
│   auth-db            │        │   user-db            │
│   PostgreSQL 16      │        │   PostgreSQL 16      │
│                     │        │                     │
│   Database: auth_db  │        │   Database: user_db  │
│   Port: 5432         │        │   Port: 5433         │
│                     │        │                     │
│   Tables:           │        │   Tables:           │
│   • users           │        │   • user_profiles   │
│   • user_roles      │        │                     │
└─────────────────────┘        └─────────────────────┘
         │                              │
         ▼                              ▼
   Auth Service                  User Service
   (port 8081)                   (port 8082)
```

### Trade-offs

| Aspect | One DB for all | DB per service (our approach) |
|--------|---------------|------------------------------|
| **Resource usage** | Lower (1 instance) | Higher (2 instances) |
| **Isolation** | Shared — schema conflicts possible | Full — independent evolution |
| **Joins** | Easy cross-service joins | No cross-service joins |
| **Deployment** | Coupled — must coordinate schema changes | Independent — each service owns its schema |
| **Scaling** | One DB becomes bottleneck | Each DB scales independently |

For local development, running two PostgreSQL containers costs ~50MB extra RAM. In production, you might use managed databases (AWS RDS) where each service gets its own instance.

---

## Health Checks

Docker health checks tell Docker (and Compose) whether a container is actually ready to accept connections, not just running.

### PostgreSQL Health Check

```yaml
healthcheck:
  test: ["CMD-SHELL", "pg_isready -U postgres"]
  interval: 10s      # Check every 10 seconds
  timeout: 5s        # Wait up to 5 seconds for response
  retries: 5         # Fail after 5 consecutive failures
```

`pg_isready` is a PostgreSQL utility that checks if the server is accepting connections. It returns exit code 0 if ready.

### RabbitMQ Health Check

```yaml
healthcheck:
  test: ["CMD", "rabbitmq-diagnostics", "-q", "ping"]
  interval: 10s
  timeout: 5s
  retries: 5
```

`rabbitmq-diagnostics ping` verifies the RabbitMQ node is running and responsive.

### Container States

```
Container Lifecycle:
  created → starting → running → healthy
                                    │
                          health check passes
                          (pg_isready returns 0)
```

You can see health status with `docker-compose ps`:

```
NAME                      STATUS
postcrossing-auth-db      Up 2 minutes (healthy)
postcrossing-user-db      Up 2 minutes (healthy)
postcrossing-rabbitmq     Up 2 minutes (healthy)
```

---

## Networking

### Docker Bridge Network

All containers share a custom bridge network:

```yaml
networks:
  postcrossing-network:
    driver: bridge
```

```
┌─────────────────────────────────────────────┐
│           postcrossing-network               │
│           (Docker bridge network)            │
│                                             │
│  ┌──────────┐  ┌──────────┐  ┌───────────┐│
│  │ auth-db  │  │ user-db  │  │ rabbitmq  ││
│  │ .2       │  │ .3       │  │ .4        ││
│  └──────────┘  └──────────┘  └───────────┘│
│                                             │
│  Docker DNS: containers resolve by name     │
│  auth-db → 172.18.0.2                       │
│  user-db → 172.18.0.3                       │
│  rabbitmq → 172.18.0.4                      │
└─────────────────────────────────────────────┘
```

### DNS Resolution

Within the Docker network, containers can reach each other by **service name**. If our Spring Boot services were also containerized, they could connect to `auth-db:5432` instead of `localhost:5432`.

Since our Spring Boot services run on the host (not in Docker), they connect via `localhost` and the mapped ports.

---

## Volumes & Data Persistence

### Named Volumes

```yaml
volumes:
  auth-db-data:
  user-db-data:
  rabbitmq-data:
```

Without volumes, all data inside a container is lost when the container is removed. Named volumes persist data across container restarts and recreations.

```
Container removed & recreated:
  ┌──────────────┐
  │  auth-db     │──▶ /var/lib/postgresql/data ──▶ auth-db-data (volume)
  │  (ephemeral) │                                  (persistent)
  └──────────────┘

docker-compose down       → Container removed, volume stays
docker-compose down -v    → Container AND volume removed
```

### Named Volumes vs Bind Mounts

| Feature | Named Volume | Bind Mount |
|---------|-------------|------------|
| **Managed by** | Docker | You (file system path) |
| **Syntax** | `volume-name:/path` | `./local/path:/path` |
| **Portability** | Works everywhere | Path must exist on host |
| **Use case** | Database data, caches | Source code, config files |
| **Performance** | Optimized by Docker | OS-dependent |

Named volumes are the right choice for database data — Docker manages the storage location, and data survives container lifecycle.

---

## Environment Variables & Secrets

### The `.env` File

Docker Compose automatically reads a `.env` file in the same directory:

```env
# .env
POSTGRES_PASSWORD=postgres
JWT_SECRET=postcrossing-secret-key-change-this-in-production
RABBITMQ_USER=guest
RABBITMQ_PASSWORD=guest
```

### Variable Substitution

In `docker-compose.yml`, `${VARIABLE:-default}` syntax provides fallback values:

```yaml
POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-postgres}
#                  ↑                   ↑
#                  From .env file      Default if not set
```

### Security Considerations

- The `.env` file is listed in `.gitignore` — never commit secrets to version control
- In production, use proper secret management (AWS Secrets Manager, HashiCorp Vault)
- Default values (`:-postgres`) are only for local development convenience

---

## Common Commands

| Command | Description |
|---------|-------------|
| `docker-compose up -d` | Start all containers in detached mode |
| `docker-compose down` | Stop and remove containers (keeps volumes) |
| `docker-compose down -v` | Stop, remove containers AND volumes (data loss!) |
| `docker-compose ps` | List running containers with health status |
| `docker-compose logs -f auth-db` | Follow logs for a specific service |
| `docker-compose exec auth-db psql -U postgres -d auth_db` | Open psql shell |
| `docker-compose restart rabbitmq` | Restart a specific service |
| `docker-compose pull` | Pull latest images |

### Useful Debugging Commands

```bash
# Check if PostgreSQL is ready
docker-compose exec auth-db pg_isready -U postgres

# List databases in auth-db
docker-compose exec auth-db psql -U postgres -l

# Check RabbitMQ status
docker-compose exec rabbitmq rabbitmq-diagnostics status

# View container resource usage
docker stats
```

---

## Summary

Docker Compose provides the infrastructure layer for local development:

1. **Declarative infrastructure** — everything defined in `docker-compose.yml`
2. **Database-per-service** — two isolated PostgreSQL instances
3. **Health checks** — containers report readiness, not just running status
4. **Named volumes** — data persists across container restarts
5. **Custom networking** — containers communicate via DNS names
6. **Secret management** — `.env` file keeps credentials out of YAML

> The Spring Boot services themselves run on the host machine (not in Docker) during development. Containerizing the Java services with Dockerfiles is planned for Phase 14.
