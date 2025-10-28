#!/usr/bin/env bash
set -euo pipefail

REG_DIR=${REG_DIR:-/opt/whanos-registry}
ENV_FILE="$REG_DIR/.env"
COMPOSE_FILE="$REG_DIR/docker-compose.yml"

usage() {
  cat <<USAGE
Usage: $0 <start|stop|restart|status|logs|login> [options]

Commands:
  start          Start registry and UI via docker compose
  stop           Stop services
  restart        Restart services
  status         Show docker compose status
  logs           Tail docker compose logs
  login          docker login to the registry (use -u and -p)

Options (for start/login):
  -u USER        Registry username (default: value from .env or 'whanos')
  -p PASS        Registry password (default: value from .env)
USAGE
}

cmd=${1:-}
shift || true

USER_ARG=""
PASS_ARG=""
while getopts ":u:p:h" opt; do
  case $opt in
    u) USER_ARG="$OPTARG" ;;
    p) PASS_ARG="$OPTARG" ;;
    h) usage; exit 0 ;;
    *) usage; exit 1 ;;
  esac
done

require() {
  if [ ! -f "$COMPOSE_FILE" ]; then
    echo "docker-compose.yml not found in $REG_DIR" >&2
    exit 1
  fi
}

load_env() {
  if [ -f "$ENV_FILE" ]; then
    set -a
    source "$ENV_FILE"
    set +a
  fi
}

start() {
  require
  load_env
  docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" up -d
  echo "Registry running at ${REGISTRY_HOST:-localhost}:${REGISTRY_PORT:-5000}"
}

stop() {
  require
  docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" down
}

restart() {
  stop || true
  start
}

status() {
  require
  docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" ps
}

logs() {
  require
  docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" logs -f --tail=200
}

login() {
  load_env
  local REG_HOST="${REGISTRY_HOST:-localhost}:${REGISTRY_PORT:-5000}"
  local USERNAME="${USER_ARG:-${REGISTRY_USER:-whanos}}"
  local PASSWORD="${PASS_ARG:-${REGISTRY_PASSWORD:-}}"
  if [ -z "$PASSWORD" ]; then
    echo "Password required. Provide with -p or set REGISTRY_PASSWORD in $ENV_FILE" >&2
    exit 1
  fi
  echo "$PASSWORD" | docker login "$REG_HOST" -u "$USERNAME" --password-stdin
}

case "$cmd" in
  start) start ;;
  stop) stop ;;
  restart) restart ;;
  status) status ;;
  logs) logs ;;
  login) login ;;
  *) usage; exit 1 ;;
esac

