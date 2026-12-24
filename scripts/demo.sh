#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ ! -e .env.demo ]]; then
  (
    umask 077
    set -C
    db=$(openssl rand -hex 24)
    jwt=$(openssl rand -base64 32)
    admin=$(openssl rand -hex 16)
    staff=$(openssl rand -hex 16)
    cat > .env.demo <<ENV
POSTGRES_PASSWORD=$db
JWT_SECRET=$jwt
ADMIN_EMAIL=admin@example.test
ADMIN_PASSWORD=$admin
DEMO_PASSWORD=$staff
POSTGRES_PORT=15432
BACKEND_PORT=18080
FRONTEND_PORT=18081
COOKIE_SECURE=false
ENV
  )
fi

# Локальные настройки обычного стенда не должны попасть в демопроект.
unset POSTGRES_PASSWORD POSTGRES_PORT POSTGRES_USER POSTGRES_DB JWT_SECRET ADMIN_EMAIL ADMIN_PASSWORD
unset DEMO_PASSWORD BACKEND_PORT FRONTEND_PORT COOKIE_SECURE
if [[ $# == 0 ]]; then
  set -- up --build -d --wait
fi
exec docker compose --env-file .env.demo -p room-demo -f compose.yaml -f compose.demo.yaml "$@"
