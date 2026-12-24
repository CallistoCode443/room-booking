#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."

# Не загружаем локальные .env и compose.override.yaml.
project="room-e2e-$(openssl rand -hex 10)"
export POSTGRES_PORT=0 BACKEND_PORT=0 FRONTEND_PORT=0
export POSTGRES_DB=room_test POSTGRES_USER=room_test COOKIE_SECURE=false
export ADMIN_EMAIL=admin@example.test
POSTGRES_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -base64 32)
ADMIN_PASSWORD=$(openssl rand -hex 20)
E2E_PASSWORD=$(openssl rand -hex 20)
export POSTGRES_PASSWORD JWT_SECRET ADMIN_PASSWORD E2E_PASSWORD
export E2E_SNAPSHOT
E2E_SNAPSHOT=$(mktemp)

stack() {
  docker compose -p "$project" --env-file /dev/null -f ../compose.yaml "$@"
}
cleanup() {
  rm -f "$E2E_SNAPSHOT"
  stack down --volumes
}
trap cleanup EXIT
check_ui() {
  local address
  address=$(stack port frontend 80)
  E2E_URL="http://$address" ./node_modules/.bin/playwright test "$1"
}

stack config -q
stack up --build --wait --wait-timeout 180
check_ui workflows.e2e.js
stack up --force-recreate --wait --wait-timeout 180
check_ui persistence.e2e.js
