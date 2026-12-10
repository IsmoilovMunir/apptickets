# Деплой на удалённый сервер (Production)

## Требования

- Docker и Docker Compose
- Домен (например appticket.ru), указывающий на IP сервера
- Порты 80 и 443 открыты в firewall. Порты 8080, 5432 и 6379 наружу не открывать: база, Redis и backend доступны только с самого сервера

---

## Шаг 1: Подключение к серверу

```bash
ssh user@ваш-сервер-ip
```

---

## Шаг 2: Установка Docker (если ещё не установлен)

```bash
# Ubuntu/Debian
sudo apt update
sudo apt install -y docker.io docker-compose-plugin
sudo usermod -aG docker $USER
# Перелогиньтесь или: newgrp docker
```

---

## Шаг 3: На сервере только infrastructure

```bash
sudo mkdir -p /opt/apptickets
sudo chown $USER /opt/apptickets
git clone --filter=blob:none --sparse git@github.com:IsmoilovMunir/apptickets.git /opt/apptickets
cd /opt/apptickets
git sparse-checkout set infrastructure
cd infrastructure
```

В рабочей копии остаётся только `infrastructure`. Исходники backend и frontend на сервер не попадают: их собирает GitHub Actions.

---

## Шаг 4: Настройка переменных окружения

```bash
cp env.example .env
nano .env
```

**Обязательно заполните:**

| Переменная | Описание |
|------------|----------|
| `DB_PASSWORD` | Свой пароль PostgreSQL, не короче 16 символов |
| `JWT_SECRET` | Случайная строка не короче 32 символов: `openssl rand -base64 64` |
| `ADMIN_DEFAULT_PASSWORD` | Пароль первого админа, не короче 12 символов |
| `TELEGRAM_BOT_TOKEN` | Токен бота @appticketbot |
| `TELEGRAM_CHAT_ID` | Ваш Chat ID (напишите боту /start) |
| `MAIL_PASSWORD` | Пароль от почты info@appticket.ru |

**Рекомендуется:**

```bash
# Сгенерировать JWT_SECRET
openssl rand -base64 64
```

---

## Шаг 5: Первый запуск

На сервере один раз войдите в реестр образов (токен GitHub с правом `read:packages`):

```bash
docker login ghcr.io
```

Дальше:

```bash
cd /opt/apptickets/infrastructure
chmod +x deploy-production.sh server-update.sh
./deploy-production.sh
```

Скрипт скачивает готовые образы и запускает `docker-compose.prod.yml`. Базу он не удаляет. Афиши лежат в `infrastructure/data/uploads`, этот каталог не попадает в git.

Повторное обновление с сервера:

```bash
cd /opt/apptickets/infrastructure
./server-update.sh
```

Он снова подтягивает только `infrastructure` и образы.

Автоматически это делает GitHub Actions после пуша в `master`. Чтобы он сам заходил на сервер, в репозитории задайте:

| Имя | Где | Значение |
| --- | --- | --- |
| `DEPLOY_HOST` | Variables | IP или домен сервера |
| `DEPLOY_USER` | Variables | пользователь SSH |
| `DEPLOY_PATH` | Variables | `/opt/apptickets` |
| `DEPLOY_SSH_KEY` | Secrets | приватный ключ SSH |

Пока `DEPLOY_HOST` пустой, Actions только собирает и публикует образы.

---

## Шаг 6: Проверка

```bash
# Статус контейнеров
docker compose ps

# Логи backend
docker compose logs -f backend

# Health check
curl http://localhost:8080/api/health
```

Откройте в браузере: `http://appticket.ru` (или IP сервера)

---

## Шаг 7: Настройка HTTPS (Let's Encrypt)

### 7.1 Временно остановите nginx

```bash
docker compose stop nginx
```

### 7.2 Получите сертификат

```bash
sudo apt install certbot
sudo certbot certonly --standalone -d appticket.ru -d www.appticket.ru
```

Сертификаты будут в `/etc/letsencrypt/live/appticket.ru/`

### 7.3 Скопируйте сертификаты

```bash
sudo mkdir -p infrastructure/ssl
sudo cp /etc/letsencrypt/live/appticket.ru/fullchain.pem infrastructure/ssl/cert.pem
sudo cp /etc/letsencrypt/live/appticket.ru/privkey.pem infrastructure/ssl/key.pem
sudo chown -R $USER:$USER infrastructure/ssl
```

### 7.4 Переключитесь на HTTPS

```bash
cd infrastructure
NGINX_CONF=nginx.conf docker compose up -d nginx
```

### 7.5 Автообновление сертификата (cron)

```bash
sudo crontab -e
# Добавьте:
0 3 * * * certbot renew --quiet && cp /etc/letsencrypt/live/appticket.ru/fullchain.pem /path/to/apptickit/infrastructure/ssl/cert.pem && cp /etc/letsencrypt/live/appticket.ru/privkey.pem /path/to/apptickit/infrastructure/ssl/key.pem && cd /path/to/apptickit/infrastructure && docker compose exec nginx nginx -s reload
```

---

## Шаг 8: Telegram Webhook

После деплоя установите webhook для бота:

```
https://api.telegram.org/bot<BOT_TOKEN>/setWebhook?url=https://appticket.ru/api/telegram/webhook
```

---

## Обновление проекта

Пуш в `master` запускает сборку образов. Если настроен SSH, сервер сам выполняет `infrastructure/server-update.sh`. Вручную на сервере:

```bash
cd /opt/apptickets/infrastructure
./server-update.sh
```

---

## Резервное копирование БД

```bash
docker compose exec postgres pg_dump -U ticket tickets > backup_$(date +%Y%m%d).sql
```

---

## Полезные команды

```bash
# Логи
docker compose logs -f

# Перезапуск backend
docker compose restart backend

# Остановка
docker compose down
```
