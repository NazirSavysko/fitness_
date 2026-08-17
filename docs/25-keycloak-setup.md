# 25. Keycloak: настройка и импорт реалма

**Статус: инструкция. Версия 1.0. Keycloak 26.7.x**

Пошаговая настройка системы авторизации. Результат — файл `fitness-realm.json`, который лежит в репозитории и разворачивается автоматически при `docker compose up`.

---

## 25.1. Что хранит Keycloak, а что мы

Разделение жёсткое, нарушать нельзя.

| Данные | Где живут |
|---|---|
| Логин, пароль, подтверждение почты | **Keycloak** |
| Роли `USER`, `TRAINER`, `ADMIN` | **Keycloak** |
| Сессии, обновление токенов, выход | **Keycloak** |
| Имя, фамилия, фото, рост, вес, цель, настройки | **Наша база**, модуль `user` |
| Всё остальное | **Наша база** |

Связка одна: **идентификатор пользователя у нас = `sub` из токена Keycloak.** Никакой таблицы соответствия. При первом авторизованном запросе, если профиля нет — создаём пустой.

Пароли через наше приложение не проходят никогда, даже на мгновение.

---

## 25.2. Что настраиваем

| Объект | Значение |
|---|---|
| Реалм | `fitness` |
| Клиент | `fitness-web` — публичный, SPA, поток authorization code + PKCE |
| Аудитория токена | `fitness-api` — то, что проверяет наш сервер |
| Роли реалма | `USER`, `TRAINER`, `ADMIN` |
| Роль по умолчанию | `USER` — выдаётся автоматически при регистрации |
| Регистрация | Разрешена, логин = адрес почты |
| Подтверждение почты | Обязательно |
| Сброс пароля | Разрешён |
| Почта | Mailpit локально |

**`ADMIN` не выдаётся автоматически ни при каких условиях.** Назначается только вручную в админке Keycloak. Сервер дополнительно отклоняет любую попытку самоназначения (документ 31, решение 11).

---

## 25.3. Структура файлов

```
проект/
├── docker-compose.yml
└── docker/
    ├── postgres/init/01-create-keycloak-db.sql
    └── keycloak/import/fitness-realm.json     ← главный файл
```

---

## 25.4. Создание базы для Keycloak

`docker/postgres/init/01-create-keycloak-db.sql`:

```sql
CREATE DATABASE keycloak;
GRANT ALL PRIVILEGES ON DATABASE keycloak TO fitness;
```

Keycloak должен иметь **отдельную базу**, а не жить в памяти. Иначе тестовые пользователи и все ручные правки исчезают при каждой перезагрузке контейнера.

---

## 25.5. docker-compose.yml

```yaml
services:
  postgres:
    image: postgres:17-alpine
    environment:
      POSTGRES_USER: fitness
      POSTGRES_PASSWORD: fitness
      POSTGRES_DB: fitness
    ports: ["5432:5432"]
    volumes:
      - pgdata:/var/lib/postgresql/data
      - ./docker/postgres/init:/docker-entrypoint-initdb.d:ro
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U fitness"]
      interval: 5s
      retries: 10

  keycloak:
    image: quay.io/keycloak/keycloak:26.7.1
    command: start-dev --import-realm
    environment:
      KC_BOOTSTRAP_ADMIN_USERNAME: admin
      KC_BOOTSTRAP_ADMIN_PASSWORD: admin
      KC_DB: postgres
      KC_DB_URL: jdbc:postgresql://postgres:5432/keycloak
      KC_DB_USERNAME: fitness
      KC_DB_PASSWORD: fitness
      KC_HEALTH_ENABLED: "true"
    ports: ["8081:8080"]
    volumes:
      - ./docker/keycloak/import:/opt/keycloak/data/import:ro
    depends_on:
      postgres:
        condition: service_healthy

  mailpit:
    image: axllent/mailpit:latest
    ports: ["8025:8025", "1025:1025"]

  minio:
    image: minio/minio:latest
    command: server /data --console-address ":9001"
    environment:
      MINIO_ROOT_USER: fitness
      MINIO_ROOT_PASSWORD: fitness123
    ports: ["9000:9000", "9001:9001"]
    volumes:
      - miniodata:/data

volumes:
  pgdata:
  miniodata:
```

**Keycloak на порту 8081**, потому что 8080 занят Spring Boot.

**`KC_BOOTSTRAP_ADMIN_USERNAME`**, а не `KEYCLOAK_ADMIN` — переменные переименованы в версии 26. Старые примеры из интернета не сработают.

**`start-dev`** только для разработки: без HTTPS и с упрощённым кешированием.

---

## 25.6. Готовый файл реалма

`docker/keycloak/import/fitness-realm.json`. Импортируется автоматически при первом запуске.

```json
{
  "realm": "fitness",
  "displayName": "Fitness",
  "enabled": true,
  "sslRequired": "external",

  "registrationAllowed": true,
  "registrationEmailAsUsername": true,
  "loginWithEmailAllowed": true,
  "duplicateEmailsAllowed": false,
  "resetPasswordAllowed": true,
  "verifyEmail": true,
  "editUsernameAllowed": false,
  "rememberMe": true,

  "accessTokenLifespan": 300,
  "ssoSessionIdleTimeout": 1800,
  "ssoSessionMaxLifespan": 36000,
  "offlineSessionIdleTimeout": 2592000,
  "actionTokenGeneratedByUserLifespan": 900,

  "bruteForceProtected": true,
  "failureFactor": 10,
  "waitIncrementSeconds": 60,

  "smtpServer": {
    "host": "mailpit",
    "port": "1025",
    "from": "noreply@fitness.local",
    "fromDisplayName": "Fitness",
    "ssl": "false",
    "starttls": "false",
    "auth": "false"
  },

  "roles": {
    "realm": [
      { "name": "USER",    "description": "Обычный пользователь" },
      { "name": "TRAINER", "description": "Тренер" },
      { "name": "ADMIN",   "description": "Администратор. Только вручную" },
      {
        "name": "default-roles-fitness",
        "description": "Роли, выдаваемые при регистрации",
        "composite": true,
        "composites": {
          "realm": ["USER", "offline_access", "uma_authorization"],
          "client": { "account": ["view-profile", "manage-account"] }
        }
      }
    ]
  },

  "defaultRole": {
    "name": "default-roles-fitness",
    "composite": true,
    "clientRole": false,
    "containerId": "fitness"
  },

  "clients": [
    {
      "clientId": "fitness-web",
      "name": "Fitness Web",
      "enabled": true,
      "protocol": "openid-connect",
      "publicClient": true,
      "standardFlowEnabled": true,
      "implicitFlowEnabled": false,
      "directAccessGrantsEnabled": true,
      "serviceAccountsEnabled": false,
      "fullScopeAllowed": true,
      "rootUrl": "http://localhost:5173",
      "baseUrl": "/",
      "redirectUris": [
        "http://localhost:5173/*",
        "http://localhost:8080/*"
      ],
      "webOrigins": [
        "http://localhost:5173",
        "http://localhost:8080"
      ],
      "attributes": {
        "pkce.code.challenge.method": "S256",
        "post.logout.redirect.uris": "http://localhost:5173/*"
      },
      "protocolMappers": [
        {
          "name": "audience-fitness-api",
          "protocol": "openid-connect",
          "protocolMapper": "oidc-audience-mapper",
          "consentRequired": false,
          "config": {
            "included.custom.audience": "fitness-api",
            "access.token.claim": "true",
            "id.token.claim": "false"
          }
        }
      ]
    }
  ],

  "users": [
    {
      "username": "user@fitness.local",
      "email": "user@fitness.local",
      "firstName": "Тест",
      "lastName": "Пользователь",
      "enabled": true,
      "emailVerified": true,
      "credentials": [{ "type": "password", "value": "test", "temporary": false }],
      "realmRoles": ["USER"]
    },
    {
      "username": "trainer@fitness.local",
      "email": "trainer@fitness.local",
      "firstName": "Тест",
      "lastName": "Тренер",
      "enabled": true,
      "emailVerified": true,
      "credentials": [{ "type": "password", "value": "test", "temporary": false }],
      "realmRoles": ["USER", "TRAINER"]
    },
    {
      "username": "admin@fitness.local",
      "email": "admin@fitness.local",
      "firstName": "Тест",
      "lastName": "Админ",
      "enabled": true,
      "emailVerified": true,
      "credentials": [{ "type": "password", "value": "test", "temporary": false }],
      "realmRoles": ["USER", "ADMIN"]
    }
  ]
}
```

### Что здесь важно

**`directAccessGrantsEnabled: true`** — включает получение токена по логину и паролю одним запросом. Нужно, чтобы дёргать API из Swagger и curl, пока фронта нет. **В боевой конфигурации выключить.**

**Мапper аудитории.** Без него в токене нет поля `aud`, и наш сервер не сможет проверить, что токен выписан именно для него. Используется произвольная строка `fitness-api`, отдельный клиент под API заводить не нужно.

**`bruteForceProtected`** — защита от перебора пароля, включена сразу.

**Три тестовых пользователя** с паролем `test`: обычный, тренер, админ. Понадобятся на каждом шаге — например на шаге 6, где нужно связать двух людей.

**Подтверждение почты включено**, но письма уходят в Mailpit на `http://localhost:8025`, откуда их видно в браузере. Реальная почта не нужна.

---

## 25.7. Запуск и проверка

```bash
docker compose up -d
```

1. Админка Keycloak: `http://localhost:8081` — вход `admin` / `admin`.
2. Убедиться, что реалм `fitness` появился в списке слева.
3. Mailpit: `http://localhost:8025`.
4. MinIO: `http://localhost:9001`.

### Получить токен и посмотреть, что внутри

```bash
curl -s -X POST \
  http://localhost:8081/realms/fitness/protocol/openid-connect/token \
  -d client_id=fitness-web \
  -d grant_type=password \
  -d username=trainer@fitness.local \
  -d password=test | jq -r .access_token
```

Скопировать результат на `https://jwt.io` и проверить, что внутри есть:

- `sub` — идентификатор пользователя, он же наш;
- `aud` содержит `fitness-api`;
- `realm_access.roles` содержит `USER` и `TRAINER`;
- `email` и `email_verified`.

Если `aud` пустой — не сработал мапper аудитории. Если ролей нет — проблема в `defaultRole`.

---

## 25.8. Настройка Spring Boot

`application.yml`:

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:8081/realms/fitness
          audiences: fitness-api
```

Роли лежат в токене по пути `realm_access.roles` и не подхватываются автоматически — нужен конвертер, превращающий их в authorities с префиксом `ROLE_`. Он входит в задачу шага 0 (документ 40).

---

## 25.9. Как менять реалм дальше

Импорт при старте **пропускается, если реалм уже существует**. Просто поправить JSON и перезапустить контейнер недостаточно.

### Способ первый — правка через админку (обычный путь)

1. Меняешь что нужно в `http://localhost:8081`.
2. Экспортируешь: **Realm settings → Action → Partial export**.
3. Отмечаешь «Include groups and roles» и «Include clients».
4. Скачанный файл кладёшь вместо `docker/keycloak/import/fitness-realm.json`.
5. Коммитишь.

**Важно: частичный экспорт не содержит пользователей и секретов клиентов.** Для нас это не проблема — клиент публичный, секрета нет. Но блок `users` из файла пропадёт, и тестовые пользователи исчезнут. **Перенеси блок `users` вручную обратно** после экспорта, иначе на чистой машине их не будет.

### Способ второй — полный экспорт командой

```bash
docker compose exec keycloak /opt/keycloak/bin/kc.sh export \
  --dir /tmp/export --realm fitness --users realm_file

docker compose cp \
  keycloak:/tmp/export/fitness-realm.json \
  ./docker/keycloak/import/fitness-realm.json
```

`--users realm_file` кладёт пользователей в тот же файл — это как раз то, что нужно. Пароли при экспорте превращаются в хеши и остаются рабочими.

### Как заново применить изменённый файл

```bash
docker compose down -v      # удаляет тома вместе с базой Keycloak
docker compose up -d
```

Либо аккуратнее: удалить реалм `fitness` в админке и перезапустить контейнер Keycloak.

---

## 25.10. Подводные камни

| Симптом | Причина |
|---|---|
| Правки в JSON не применяются | Реалм уже существует, импорт пропущен. См. §25.9 |
| `Invalid parameter: redirect_uri` | Адрес фронта не в `redirectUris`. Проверить порт |
| CORS-ошибка в браузере | Адрес не в `webOrigins` |
| В токене нет `aud` | Не сработал мапper аудитории |
| В токене нет ролей | Не применился `defaultRole` |
| 401 при валидном токене | `issuer-uri` не совпадает с тем, что в токене. Внутри Docker это `http://keycloak:8080/...`, снаружи `http://localhost:8081/...` — они должны совпадать буквально |
| Тестовые пользователи пропали | Частичный экспорт затёр блок `users` |
| Письма не приходят | Проверить Mailpit на 8025; в контейнере хост `mailpit`, не `localhost` |
| `KEYCLOAK_ADMIN` не работает | Переменная переименована в `KC_BOOTSTRAP_ADMIN_USERNAME` начиная с версии 26 |

### Про `issuer-uri` — самая частая ловушка

Приложение, запущенное на хосте, обращается к `http://localhost:8081`. Приложение внутри Docker — к `http://keycloak:8080`. Токен содержит тот адрес, по которому его выписали, и проверка издателя сравнивает строки **буквально**.

Решение: пока разрабатываешь, запускай Spring Boot на хосте (не в контейнере) и везде используй `http://localhost:8081`. Когда дойдёт до контейнеризации приложения — задать `KC_HOSTNAME` и следить, чтобы адрес был один и тот же с обеих сторон.
