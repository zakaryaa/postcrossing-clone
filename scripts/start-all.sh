#!/usr/bin/env bash
# start-all.sh — Start all Postcrossing Clone microservices in the correct order
#
# Usage: ./scripts/start-all.sh [--skip-build] [--skip-docker]
#
# Services are started in dependency order:
#   1. Docker Compose (PostgreSQL x2, RabbitMQ)
#   2. Config Server   (port 8888)
#   3. Eureka Server   (port 8761)
#   4. Auth Service     (port 8081)
#   5. User Service     (port 8082)
#   6. API Gateway      (port 8080)

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
LOG_DIR="$PROJECT_DIR/logs"
mkdir -p "$LOG_DIR"

SKIP_BUILD=false
SKIP_DOCKER=false

for arg in "$@"; do
  case $arg in
    --skip-build) SKIP_BUILD=true ;;
    --skip-docker) SKIP_DOCKER=true ;;
    *) echo "Unknown option: $arg"; exit 1 ;;
  esac
done

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

info()  { echo -e "${GREEN}[INFO]${NC}  $1"; }
warn()  { echo -e "${YELLOW}[WARN]${NC}  $1"; }
error() { echo -e "${RED}[ERROR]${NC} $1"; }

wait_for_port() {
  local port=$1
  local name=$2
  local max_wait=${3:-60}
  local elapsed=0

  info "Waiting for $name on port $port..."
  while ! curl -sf "http://localhost:$port" > /dev/null 2>&1; do
    sleep 2
    elapsed=$((elapsed + 2))
    if [ $elapsed -ge $max_wait ]; then
      error "$name did not start within ${max_wait}s. Check $LOG_DIR/${name}.log"
      return 1
    fi
  done
  info "$name is ready (${elapsed}s)"
}

# --- Step 1: Docker Compose ---
if [ "$SKIP_DOCKER" = false ]; then
  info "Starting Docker Compose (PostgreSQL x2, RabbitMQ)..."
  docker-compose -f "$PROJECT_DIR/docker-compose.yml" up -d
  info "Waiting for containers to become healthy..."
  sleep 5

  # Wait for PostgreSQL ports
  for port in 5432 5433; do
    elapsed=0
    while ! docker-compose -f "$PROJECT_DIR/docker-compose.yml" exec -T auth-db pg_isready -U postgres > /dev/null 2>&1 && [ $port -eq 5432 ] || \
          ! docker-compose -f "$PROJECT_DIR/docker-compose.yml" exec -T user-db pg_isready -U postgres > /dev/null 2>&1 && [ $port -eq 5433 ]; do
      sleep 2
      elapsed=$((elapsed + 2))
      if [ $elapsed -ge 30 ]; then
        warn "Database on port $port may not be ready yet"
        break
      fi
    done
  done
  info "Docker infrastructure is up"
else
  warn "Skipping Docker Compose (--skip-docker)"
fi

# --- Step 2: Build (optional) ---
if [ "$SKIP_BUILD" = false ]; then
  info "Building all services..."
  "$PROJECT_DIR/gradlew" -p "$PROJECT_DIR" clean build -x test --quiet
  info "Build complete"
else
  warn "Skipping build (--skip-build)"
fi

# --- Step 3: Start services in order ---
declare -A SERVICES=(
  [config-server]="config-server-1.0.0-SNAPSHOT.jar:8888:90"
  [eureka-server]="eureka-server-1.0.0-SNAPSHOT.jar:8761:90"
  [auth-service]="auth-service-1.0.0.jar:8081:60"
  [user-service]="user-service-1.0.0.jar:8082:60"
  [api-gateway]="api-gateway-1.0.0-SNAPSHOT.jar:8080:60"
)

SERVICE_ORDER=(config-server eureka-server auth-service user-service api-gateway)

for svc in "${SERVICE_ORDER[@]}"; do
  IFS=':' read -r jar port timeout <<< "${SERVICES[$svc]}"
  jar_path="$PROJECT_DIR/$svc/build/libs/$jar"

  if [ ! -f "$jar_path" ]; then
    error "JAR not found: $jar_path"
    error "Run './gradlew clean build' first"
    exit 1
  fi

  info "Starting $svc..."
  java -jar "$jar_path" > "$LOG_DIR/${svc}.log" 2>&1 &
  echo $! > "$LOG_DIR/${svc}.pid"

  # Auth and User service can start in parallel
  if [ "$svc" = "auth-service" ]; then
    continue  # Don't wait — start user-service next
  fi

  wait_for_port "$port" "$svc" "$timeout"
done

# Wait for auth-service (which we skipped earlier)
wait_for_port 8081 "auth-service" 60

echo ""
info "All services are running!"
echo ""
echo "  Config Server:  http://localhost:8888"
echo "  Eureka Dashboard: http://localhost:8761"
echo "  API Gateway:    http://localhost:8080"
echo "  Auth Service:   http://localhost:8081"
echo "  User Service:   http://localhost:8082"
echo "  RabbitMQ UI:    http://localhost:15672"
echo ""
echo "  Logs: $LOG_DIR/"
echo "  Stop: ./scripts/stop-all.sh"
