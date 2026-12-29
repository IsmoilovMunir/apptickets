#!/bin/bash
# Деплой на удалённый сервер (production)
set -e

cd "$(dirname "$0")"

echo "🚀 Production Deploy — App Ticket"
echo ""

# Проверка .env
if [ ! -f .env ]; then
    echo "❌ Файл .env не найден!"
    echo "   cp env.example .env"
    echo "   nano .env"
    exit 1
fi

# Образы, переданные CI, важнее значений из .env
CI_BACKEND="${BACKEND_IMAGE:-}"
CI_FRONTEND="${FRONTEND_IMAGE:-}"

# Загрузка .env
set -a
source .env
set +a

if [ -n "$CI_BACKEND" ]; then BACKEND_IMAGE="$CI_BACKEND"; fi
if [ -n "$CI_FRONTEND" ]; then FRONTEND_IMAGE="$CI_FRONTEND"; fi
export BACKEND_IMAGE FRONTEND_IMAGE

# Проверка обязательных переменных
if [ -z "$DB_PASSWORD" ] || [ "$DB_PASSWORD" = "your_secure_password_here" ] || [ "${#DB_PASSWORD}" -lt 16 ]; then
    echo "❌ DB_PASSWORD должен быть своим и не короче 16 символов"
    exit 1
fi
if [ -z "$JWT_SECRET" ] || [ "$JWT_SECRET" = "your_jwt_secret_key_here_min_32_chars" ] || [ "${#JWT_SECRET}" -lt 32 ]; then
    echo "❌ JWT_SECRET должен быть случайным и не короче 32 символов (openssl rand -base64 64)"
    exit 1
fi
if [ -z "$ADMIN_DEFAULT_PASSWORD" ] || [ "$ADMIN_DEFAULT_PASSWORD" = "change_me_12345" ] || [ "$ADMIN_DEFAULT_PASSWORD" = "12345" ] || [ "${#ADMIN_DEFAULT_PASSWORD}" -lt 12 ]; then
    echo "❌ ADMIN_DEFAULT_PASSWORD должен быть своим и не короче 12 символов"
    exit 1
fi

mkdir -p ssl data/uploads data/uploads-private

echo "📦 Загрузка образов и запуск..."
docker compose -f docker-compose.prod.yml pull
docker compose -f docker-compose.prod.yml up -d

echo ""
echo "✅ Деплой завершён!"
echo ""
echo "📊 Проверка:"
docker compose -f docker-compose.prod.yml ps
echo ""
echo "🌐 Сайт: http://apptickit.ru (или ваш домен)"
echo "📝 Логи: docker compose -f docker-compose.prod.yml logs -f"
echo ""
echo "🔒 Для HTTPS: получите сертификат Let's Encrypt, положите его в infrastructure/ssl/"
echo "   и в .env укажите NGINX_CONF=nginx.conf"
echo ""
