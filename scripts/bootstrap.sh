#!/usr/bin/env bash
#
#  First-time setup. Generates every secret that can be generated and writes .env.
#  Run once on a new machine:  ./scripts/bootstrap.sh
#
#  Only SMTP credentials are left for a human, because only a mail provider can issue them —
#  and in development even those are unnecessary: Mailpit accepts anything.
#
set -euo pipefail
cd "$(dirname "$0")/.."

GREEN='\033[0;32m'; YELLOW='\033[1;33m'; RED='\033[0;31m'; NC='\033[0m'
say()  { echo -e "${GREEN}OK${NC}   $1"; }
warn() { echo -e "${YELLOW}!${NC}    $1"; }
die()  { echo -e "${RED}FAIL${NC} $1"; exit 1; }

command -v openssl >/dev/null || die "openssl is required but was not found on PATH"
command -v docker  >/dev/null || die "docker is required but was not found on PATH"

FORCE=no
[[ "${1:-}" == "--force" ]] && FORCE=yes

# ---------------------------------------------------------------
#  1. Token signing keys
# ---------------------------------------------------------------
mkdir -p keys
if [[ -f keys/app-private.pem ]]; then
  warn "keys/app-private.pem already exists - keeping it"
else
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/app-private.pem 2>/dev/null
  openssl rsa -in keys/app-private.pem -pubout -out keys/app-public.pem 2>/dev/null
  chmod 600 keys/app-private.pem
  say "RSA signing key pair created in keys/"
fi

# ---------------------------------------------------------------
#  2. .env
# ---------------------------------------------------------------
if [[ -f .env && "$FORCE" == "no" ]]; then
  warn ".env already exists - leaving it untouched"
  warn "to regenerate it:  ./scripts/bootstrap.sh --force"
  exit 0
fi

# Alphanumeric only: these values travel through YAML, URLs and shell without quoting.
gen() { openssl rand -base64 "$((${1:-24} * 2))" | tr -dc 'A-Za-z0-9' | cut -c1-"${1:-24}"; }

DB_PASSWORD=$(gen 32)
S3_ACCESS_KEY=$(gen 20)
S3_SECRET_KEY=$(gen 40)

cat > .env <<EOF
# =============================================================
#  Written by ./scripts/bootstrap.sh on $(date +%Y-%m-%d).
#  Secrets are generated. This file is in .gitignore and must stay there.
#  Every variable here is one the code actually reads - see docs/28-configuration.md
# =============================================================

# --- Application ---------------------------------------------
SPRING_PROFILES_ACTIVE=dev
SERVER_PORT=8080
APP_PUBLIC_URL=http://localhost:8080
APP_FRONTEND_URL=http://localhost:5173
FITNESS_CORS_ALLOWED_ORIGINS=http://localhost:5173

# --- Database (generated) ------------------------------------
FITNESS_DB_HOST=127.0.0.1
FITNESS_DB_PORT=5432
FITNESS_DB_NAME=fitness
FITNESS_DB_USER=fitness
FITNESS_DB_PASSWORD=${DB_PASSWORD}

# --- Authentication ------------------------------------------
AUTH_ISSUER=fitness-app
AUTH_AUDIENCE=fitness-api
AUTH_ACCESS_TOKEN_TTL=15m
AUTH_REFRESH_TOKEN_TTL=30d
AUTH_PRIVATE_KEY_PATH=./keys/app-private.pem
AUTH_PUBLIC_KEY_PATH=./keys/app-public.pem
# Only dev. Under prod, switching this on stops the application.
AUTH_DEV_AUTO_VERIFY_EMAIL=false

# --- Object storage (generated) ------------------------------
S3_ENDPOINT=http://127.0.0.1:8333
S3_REGION=us-east-1
S3_BUCKET=fitness-media
S3_ACCESS_KEY=${S3_ACCESS_KEY}
S3_SECRET_KEY=${S3_SECRET_KEY}
S3_PATH_STYLE=true
SEAWEEDFS_S3_PORT=8333
SEAWEEDFS_MASTER_PORT=9333

# --- Media limits (docs/11 §11.3) ----------------------------
MEDIA_VIDEO_MAX_DURATION_SEC=60
MEDIA_VIDEO_MAX_SIZE_MB=100
MEDIA_VIDEO_PER_WORKOUT=3
MEDIA_VIDEO_PER_MONTH=30
MEDIA_VIDEO_RETENTION_DAYS=90
MEDIA_IMAGE_MAX_SIZE_MB=10

# --- Operations ----------------------------------------------
LOG_LEVEL_ROOT=WARN
LOG_LEVEL_APP=INFO
ACTUATOR_ENDPOINTS=health

# =============================================================
#  MAIL
#
#  In development nothing needs filling in: Mailpit catches every message
#  and shows it at http://localhost:8025
#
#    MAIL_HOST=127.0.0.1
#    MAIL_PORT=1025
#    MAIL_USERNAME=
#    MAIL_PASSWORD=
#    MAIL_AUTH=false
#    MAIL_STARTTLS=false
#
#  For real delivery, use a provider. This is the ONE thing that cannot be
#  generated, because only the provider can issue it. Gmail and Yandex need an
#  APP password from the account security settings, not the normal one.
# =============================================================
MAIL_HOST=127.0.0.1
MAIL_PORT=1025
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_FROM=noreply@fitness.local
MAIL_FROM_NAME=Fitness
MAIL_AUTH=false
MAIL_STARTTLS=false
MAILPIT_SMTP_PORT=1025
MAILPIT_UI_PORT=8025
EOF

chmod 600 .env
say ".env written with generated secrets"

echo
echo "Next:"
echo "  docker compose up -d"
echo "  ./gradlew bootRun"
echo
echo "  Swagger   http://localhost:8080/swagger-ui.html"
echo "  Mail      http://localhost:8025"
echo "  Storage   http://localhost:9333"
echo
warn "Mail needs no setup in development - Mailpit catches everything."
