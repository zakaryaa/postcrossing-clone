#!/usr/bin/env bash
# stop-all.sh — Stop all Postcrossing Clone microservices and Docker containers
#
# Usage: ./scripts/stop-all.sh [--keep-docker]

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
LOG_DIR="$PROJECT_DIR/logs"

KEEP_DOCKER=false

for arg in "$@"; do
  case $arg in
    --keep-docker) KEEP_DOCKER=true ;;
    *) echo "Unknown option: $arg"; exit 1 ;;
  esac
done

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

info() { echo -e "${GREEN}[INFO]${NC}  $1"; }
warn() { echo -e "${YELLOW}[WARN]${NC}  $1"; }

# --- Stop Java services (reverse order) ---
SERVICES=(api-gateway user-service auth-service eureka-server config-server)

for svc in "${SERVICES[@]}"; do
  pid_file="$LOG_DIR/${svc}.pid"
  if [ -f "$pid_file" ]; then
    pid=$(cat "$pid_file")
    if kill -0 "$pid" 2>/dev/null; then
      info "Stopping $svc (PID $pid)..."
      kill "$pid"
      # Wait for graceful shutdown
      timeout 15 tail --pid="$pid" -f /dev/null 2>/dev/null || kill -9 "$pid" 2>/dev/null || true
      info "$svc stopped"
    else
      warn "$svc (PID $pid) is not running"
    fi
    rm -f "$pid_file"
  else
    # Try to find by port as fallback
    case $svc in
      config-server) port=8888 ;;
      eureka-server) port=8761 ;;
      auth-service)  port=8081 ;;
      user-service)  port=8082 ;;
      api-gateway)   port=8080 ;;
    esac
    pid=$(lsof -ti :$port 2>/dev/null || true)
    if [ -n "$pid" ]; then
      info "Stopping $svc (PID $pid, found by port $port)..."
      kill "$pid" 2>/dev/null || true
      info "$svc stopped"
    else
      warn "$svc is not running"
    fi
  fi
done

# --- Stop Docker Compose ---
if [ "$KEEP_DOCKER" = false ]; then
  info "Stopping Docker Compose containers..."
  docker-compose -f "$PROJECT_DIR/docker-compose.yml" down
  info "Docker containers stopped"
else
  warn "Keeping Docker containers running (--keep-docker)"
fi

echo ""
info "All services stopped."
