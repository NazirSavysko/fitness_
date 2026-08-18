#!/usr/bin/env bash
#
#  Первичная настройка проекта.
#  Генерирует все секреты, которые можно сгенерировать, и создаёт .env.
#  Запускать один раз на новой машине:  ./scripts/bootstrap.sh
#
set -euo pipefail

cd "$(dirname "$0")/.."

GREEN='\033[0;32m'; YELLOW='\033[1;33m'; RED='\033[0;31m'; NC='\033[0m'
say()  { echo -e "${GREEN}✓${NC} $1"; }
warn() { echo -e "${YELLOW}!${NC} $1"; }
die()  { echo -e "${RED}✗${NC} $1"; exit 1; }

command -v openssl >/dev/null || die "нужен openssl"
command -v docker  >/dev/null || die "нужен docker"

# ---------------------------------------------------------------
#  1. Ключи подписи токенов
# ---------------------------------------------------------------
mkdir -p keys
if [[ -f keys/app-private.pem ]]; then
  warn "keys/app-private.pem уже есть — пропускаю"
else
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \
          -out keys/app-private.pem 2>/dev/null
  openssl rsa -in keys/app-private.pem -pubout -out keys/app-public.pem 2>/dev/null
  chmod 600 keys/app-private.pem
  say "ключи подписи созданы в keys/"
fi

# ---------------------------------------------------------------
#  2. .env
# ---------------------------------------------------------------
if [[ -f .env ]]; then
  warn ".env уже существует — ничего не трогаю"
  warn "чтобы пересоздать: rm .env && ./scripts/bootstrap.sh"
  exit 0
fi

gen() { openssl rand -base64 "${1:-24}" | tr -d '\n=+/' | cut -c1-"${2:-24}"; }

DB_PASSWORD=$(gen 32 32)
STORAGE_ACCESS_KEY=$(gen 20 20)
STORAGE_SECRET_KEY=$(gen 40 40)

cat > .env <<EOF
# =============================================================
#  Создано ./scripts/bootstrap.sh — $(date +%Y-%m-%d)
#  Секреты сгенерированы автоматически. В git не попадает.
# =============================================================

# --- Приложение ---------------------------------------------
SPRING_PROFILES_ACTIVE=dev
APP_BASE_URL=http://localhost:8080
APP_FRONTEND_URL=http://localhost:5173
SERVER_PORT=8080

# --- База данных (сгенерировано) ----------------------------
DB_HOST=localhost
DB_PORT=5432
DB_NAME=fitness
DB_USER=fitness
DB_PASSWORD=${DB_PASSWORD}
DB_POOL_SIZE=10

# --- Авторизация --------------------------------------------
AUTH_ISSUER=fitness-app
AUTH_AUDIENCE=fitness-api
AUTH_ACCESS_TOKEN_TTL=15m
AUTH_REFRESH_TOKEN_TTL=30d
AUTH_PRIVATE_KEY_PATH=./keys/app-private.pem
AUTH_PUBLIC_KEY_PATH=./keys/app-public.pem
AUTH_DEV_AUTO_VERIFY_EMAIL=false

# --- Хранилище файлов (сгенерировано) -----------------------
STORAGE_ENDPOINT=http://localhost:9000
STORAGE_REGION=auto
STORAGE_BUCKET=fitness-media
STORAGE_ACCESS_KEY=${STORAGE_ACCESS_KEY}
STORAGE_SECRET_KEY=${STORAGE_SECRET_KEY}
STORAGE_PATH_STYLE=true

# --- Лимиты на медиа ----------------------------------------
MEDIA_VIDEO_MAX_DURATION_SEC=60
MEDIA_VIDEO_MAX_SIZE_MB=100
MEDIA_VIDEO_PER_WORKOUT=3
MEDIA_VIDEO_PER_MONTH=30
MEDIA_VIDEO_RETENTION_DAYS=90
MEDIA_IMAGE_MAX_SIZE_MB=10

# --- Безопасность и эксплуатация ----------------------------
CORS_ALLOWED_ORIGINS=http://localhost:5173
LOG_LEVEL=INFO
ACTUATOR_ENDPOINTS=health

# =============================================================
#  ПОЧТА
#
#  В разработке ничего заполнять не надо: письма ловит Mailpit,
#  смотреть их на http://localhost:8025
#
#  Для боевого запуска замени на настоящий SMTP. Это
#  ЕДИНСТВЕННОЕ, что нельзя сгенерировать — данные выдаёт
#  почтовый провайдер.
#
#    MAIL_HOST=smtp.gmail.com
#    MAIL_PORT=587
#    MAIL_USERNAME=твой@адрес
#    MAIL_PASSWORD=<пароль ПРИЛОЖЕНИЯ, не обычный пароль>
#    MAIL_AUTH=true
#    MAIL_STARTTLS=true
#
#  Для Gmail и Яндекса нужен «пароль приложения», он
#  выпускается в настройках безопасности аккаунта.
# =============================================================
MAIL_HOST=mailpit
MAIL_PORT=1025
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_FROM=noreply@fitness.local
MAIL_FROM_NAME=Fitness
MAIL_AUTH=false
MAIL_STARTTLS=false
MAIL_SSL=false
EOF

chmod 600 .env
say ".env создан, секреты сгенерированы"

echo
echo "Дальше:"
echo "  docker compose up -d"
echo "  ./gradlew bootRun"
echo
echo "  Swagger  http://localhost:8080/swagger-ui.html"
echo "  Письма   http://localhost:8025"
echo "  MinIO    http://localhost:9001"
echo
warn "Почту заполнять не нужно — в разработке письма ловит Mailpit."
