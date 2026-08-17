# 26. Keycloak: ручная настройка по шагам

**Инструкция. Keycloak 26.7.x**

Настраиваем реалм руками через админку, потом экспортируем JSON. Делать строго по порядку — некоторые шаги зависят от предыдущих.

Всё, что не упомянуто в инструкции, **не трогаем**: значения по умолчанию правильные.

> Названия пунктов меню между версиями иногда чуть меняются. Если точной формулировки нет — ищи по смыслу, структура консоли стабильна с версии 19.

---

## Шаг 0. Запустить Keycloak

Создай `docker-compose.yml` в корне проекта:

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
    command: start-dev
    environment:
      KC_BOOTSTRAP_ADMIN_USERNAME: admin
      KC_BOOTSTRAP_ADMIN_PASSWORD: admin
      KC_DB: postgres
      KC_DB_URL: jdbc:postgresql://postgres:5432/keycloak
      KC_DB_USERNAME: fitness
      KC_DB_PASSWORD: fitness
    ports: ["8081:8080"]
    depends_on:
      postgres:
        condition: service_healthy

  mailpit:
    image: axllent/mailpit:latest
    ports: ["8025:8025", "1025:1025"]

volumes:
  pgdata:
```

И файл `docker/postgres/init/01-create-keycloak-db.sql`:

```sql
CREATE DATABASE keycloak;
GRANT ALL PRIVILEGES ON DATABASE keycloak TO fitness;
```

Запускай:

```bash
docker compose up -d
```

Обрати внимание: команда **`start-dev`** без `--import-realm` — мы настраиваем руками.

**Проверка:** `http://localhost:8081` открывается и просит логин.

---

## Шаг 1. Войти в админку

Адрес `http://localhost:8081`, логин `admin`, пароль `admin`.

Слева вверху выпадающий список реалмов — сейчас там только `master`.

> В `master` ничего не настраиваем. Это служебный реалм самого Keycloak.

---

## Шаг 2. Создать реалм

1. Выпадающий список реалмов слева вверху → **Create realm**.
2. **Realm name**: `fitness`
3. **Enabled**: включено.
4. **Create**.

После создания консоль сама переключится на новый реалм. **Убедись, что в выпадающем списке теперь написано `fitness`** — все дальнейшие шаги делаются внутри него. Настроить что-то в `master` по ошибке — самая частая потеря времени.

---

## Шаг 3. Настройки входа

**Realm settings** (левое меню, раздел Configure) → вкладка **Login**.

Выставь так:

| Настройка | Значение |
|---|---|
| User registration | **On** |
| Forgot password | **On** |
| Remember me | **On** |
| Email as username | **On** |
| Login with email | **On** |
| Duplicate emails | **Off** (заблокируется само, когда включён Login with email) |
| Verify email | **On** |
| Edit username | **Off** |

Изменения сохраняются сразу, кнопки «Save» на этой вкладке нет.

**Зачем:** логин по почте, потому что отдельное имя пользователя в фитнес-приложении не нужно. Подтверждение почты обязательно — от него зависит документ 02 §2.5.

---

## Шаг 4. Настроить почту

**Realm settings** → вкладка **Email**.

| Поле | Значение |
|---|---|
| From | `noreply@fitness.local` |
| From display name | `Fitness` |
| Host | `mailpit` |
| Port | `1025` |
| Enable SSL | Off |
| Enable StartTLS | Off |
| Authentication | Off |

**Save**.

Хост именно **`mailpit`**, а не `localhost` — Keycloak обращается изнутри сети Docker.

**Проверка:** кнопка **Test connection** рядом с настройками. Потом открой `http://localhost:8025` — там должно лежать тестовое письмо.

Кнопка Test connection может потребовать, чтобы у твоего админского пользователя был указан email. Если ругается — просто пропусти проверку, настоящую проверим при регистрации.

---

## Шаг 5. Время жизни токенов

**Realm settings** → вкладка **Sessions**:

| Настройка | Значение |
|---|---|
| SSO Session Idle | `30 minutes` |
| SSO Session Max | `10 hours` |

**Save**.

**Realm settings** → вкладка **Tokens**:

| Настройка | Значение |
|---|---|
| Access Token Lifespan | `5 minutes` |

**Save**.

**Зачем:** пять минут на токен доступа — стандарт. Короткий срок безопаснее, а обновление делает клиент автоматически.

---

## Шаг 6. Защита от перебора пароля

**Realm settings** → вкладка **Security defenses** → под-вкладка **Brute force detection**.

- **Brute Force Detection**: включить (режим *Lockout temporarily*).
- **Max login failures**: `10`
- Остальное по умолчанию.

**Save**.

---

## Шаг 7. Создать роли

**Realm roles** (левое меню, раздел Manage) → **Create role**.

Создай три роли по одной:

| Role name | Description |
|---|---|
| `USER` | Обычный пользователь |
| `TRAINER` | Тренер |
| `ADMIN` | Администратор. Назначается только вручную |

Имена **строго заглавными** — они попадут в токен и по ним будет проверять сервер.

**Проверка:** в списке ролей теперь пять штук — три твои плюс служебные `default-roles-fitness` и `offline_access`.

---

## Шаг 8. Роль по умолчанию

Чтобы каждый зарегистрировавшийся автоматически получал `USER`.

1. **Realm settings** → вкладка **User registration** → под-вкладка **Default roles**.
2. **Assign role**.
3. В фильтре сверху переключи на **Filter by realm roles**.
4. Отметь `USER` → **Assign**.

> Если вкладки **User registration** нет, зайди в **Realm roles** → `default-roles-fitness` → **Action** → **Add associated roles** и добавь `USER` там. Это то же самое, просто другой путь.

**`ADMIN` и `TRAINER` сюда не добавляем.** `TRAINER` человек включает сам в настройках приложения, `ADMIN` назначается только руками.

**Проверка:** в списке назначенных ролей по умолчанию есть `USER`.

---

## Шаг 9. Создать клиент

**Clients** (левое меню) → **Create client**.

### Экран 1 — General settings

| Поле | Значение |
|---|---|
| Client type | `OpenID Connect` |
| Client ID | `fitness-web` |
| Name | `Fitness Web` |

**Next**.

### Экран 2 — Capability config

| Настройка | Значение |
|---|---|
| Client authentication | **Off** ← важно, это делает клиент публичным |
| Authorization | Off |
| Standard flow | **On** |
| Direct access grants | **On** |
| Implicit flow | **Off** |
| Service accounts roles | Off |

**Next**.

> **Client authentication = Off** — обязательно. Фронтенд работает в браузере и не может хранить секрет. Если включить, ничего работать не будет.
>
> **Direct access grants = On** — позволит получать токен по логину и паролю одной командой, пока фронта нет. Это нужно для разработки. В боевой конфигурации потом выключить.

### Экран 3 — Login settings

| Поле | Значение |
|---|---|
| Root URL | `http://localhost:5173` |
| Home URL | `/` |
| Valid redirect URIs | `http://localhost:5173/*` <br> `http://localhost:8080/*` |
| Valid post logout redirect URIs | `http://localhost:5173/*` |
| Web origins | `http://localhost:5173` <br> `http://localhost:8080` |

**Save**.

Два адреса нужны потому, что `5173` — будущий фронт на Vite, а `8080` — Swagger UI нашего приложения, через который ты будешь дёргать API, пока фронта нет.

---

## Шаг 10. Включить PKCE

Остаёмся в клиенте `fitness-web` → вкладка **Advanced** → секция **Advanced settings**.

- **Proof Key for Code Exchange Code Challenge Method**: `S256`

**Save**.

**Зачем:** без PKCE публичный клиент уязвим к перехвату кода авторизации. Для SPA это обязательный минимум.

---

## Шаг 11. Мапper аудитории

Самый неочевидный шаг. Без него в токене не будет поля `aud`, и наш сервер не сможет проверить, что токен выписан именно для него.

1. Клиент `fitness-web` → вкладка **Client scopes**.
2. В списке нажми на **`fitness-web-dedicated`** (первая строка, помечена «Dedicated scope…»).
3. Вкладка **Mappers** → **Configure a new mapper** (или **Add mapper → By configuration**, если мапперы уже есть).
4. Из списка выбери **Audience**.
5. Заполни:

| Поле | Значение |
|---|---|
| Name | `audience-fitness-api` |
| Included Client Audience | **оставить пустым** |
| Included Custom Audience | `fitness-api` |
| Add to ID token | Off |
| Add to access token | **On** |
| Add to lightweight access token | Off |

**Save**.

> Заполняем именно **Included Custom Audience**, а не Included Client Audience. Второе поле требует существующий клиент; отдельный клиент под API нам не нужен, достаточно строки.

---

## Шаг 12. Тестовые пользователи

Понадобятся начиная с шага 6 разработки, где нужно связать двух человек. Создай трёх.

Для каждого: **Users** → **Add user**.

### Пользователь 1

| Поле | Значение |
|---|---|
| Email | `user@fitness.local` |
| Email verified | **On** |
| First name | `Тест` |
| Last name | `Пользователь` |

**Create**. Затем:

- вкладка **Credentials** → **Set password** → пароль `test`, **Temporary: Off** → **Save**;
- вкладка **Role mapping** → роль `USER` уже есть по умолчанию, ничего добавлять не нужно.

### Пользователь 2 — тренер

То же самое с `trainer@fitness.local`, имя `Тест Тренер`, пароль `test`.

Дополнительно: вкладка **Role mapping** → **Assign role** → переключить фильтр на **Filter by realm roles** → отметить `TRAINER` → **Assign**.

### Пользователь 3 — админ

То же самое с `admin@fitness.local`, имя `Тест Админ`, пароль `test`.

Дополнительно: назначить роль `ADMIN` тем же способом.

> Поле **Username** заполнять не нужно — при включённом «Email as username» оно подставится из почты автоматически. Если поле всё же показано и обязательно, впиши туда тот же адрес.

---

## Шаг 13. Проверить, что всё работает

Выполни в терминале:

```bash
curl -s -X POST \
  http://localhost:8081/realms/fitness/protocol/openid-connect/token \
  -d client_id=fitness-web \
  -d grant_type=password \
  -d username=trainer@fitness.local \
  -d password=test
```

Должен вернуться JSON с полем `access_token`. Скопируй его значение и вставь на `https://jwt.io`.

**В расшифрованном токене обязаны быть:**

| Поле | Что должно быть |
|---|---|
| `iss` | `http://localhost:8081/realms/fitness` |
| `sub` | длинный идентификатор — это и есть будущий id пользователя у нас |
| `aud` | содержит `fitness-api` |
| `realm_access.roles` | содержит `USER` и `TRAINER` |
| `email` | `trainer@fitness.local` |
| `email_verified` | `true` |

**Если что-то не сходится:**

| Проблема | Где искать |
|---|---|
| Ошибка `unauthorized_client` | Шаг 9: Direct access grants выключен |
| Ошибка `invalid_client` | Шаг 9: Client authentication включён, а должен быть выключен |
| Нет `aud` | Шаг 11: мапper аудитории |
| Нет ролей в `realm_access` | Шаг 8: роль по умолчанию |
| Нет `TRAINER` | Шаг 12: роль не назначена пользователю |

**Не иди дальше, пока все шесть полей не на месте.** Разбираться потом, когда сверху ляжет код, гораздо тяжелее.

---

## Шаг 14. Проверить регистрацию и почту

1. Открой `http://localhost:8081/realms/fitness/account`.
2. Нажми **Register**, зарегистрируй любой адрес.
3. Открой Mailpit: `http://localhost:8025` — там должно лежать письмо с подтверждением.
4. Перейди по ссылке из письма.

Это проверяет разом почту, регистрацию и подтверждение — три вещи, которые потом чинить дорого.

---

## Шаг 15. Экспортировать JSON

Способ, который сохраняет пользователей:

```bash
docker compose exec keycloak /opt/keycloak/bin/kc.sh export \
  --dir /tmp/export --realm fitness --users realm_file

docker compose cp \
  keycloak:/tmp/export/fitness-realm.json \
  ./docker/keycloak/import/fitness-realm.json
```

Первая команда работает около минуты и пишет много логов — это нормально.

**Альтернатива через админку** (быстрее, но **без пользователей**): **Realm settings** → выпадающий список **Action** справа вверху → **Partial export** → отметить *Include groups and roles* и *Include clients* → **Export**.

Потом положи файл в `docker/keycloak/import/` и добавь в `docker-compose.yml` к сервису keycloak:

```yaml
    command: start-dev --import-realm
    volumes:
      - ./docker/keycloak/import:/opt/keycloak/data/import:ro
```

Теперь на любой машине `docker compose up` развернёт всё то же самое.

---

## Чек-лист

- [ ] Реалм `fitness` создан
- [ ] Регистрация, вход по почте, подтверждение почты включены
- [ ] SMTP на Mailpit, письмо доходит
- [ ] Роли `USER`, `TRAINER`, `ADMIN` созданы
- [ ] `USER` выдаётся по умолчанию
- [ ] Клиент `fitness-web` — публичный, standard flow + direct access grants
- [ ] Redirect URI и Web origins содержат `5173` и `8080`
- [ ] PKCE `S256` включён
- [ ] Мапper аудитории отдаёт `fitness-api`
- [ ] Три тестовых пользователя с паролем `test`
- [ ] Токен получается через curl, все шесть полей на месте
- [ ] JSON экспортирован в `docker/keycloak/import/`

---

## Что прислать мне

Файл `fitness-realm.json` целиком. Я проверю:

- корректность всех настроек против документов 02 и 03;
- что `defaultRole` действительно содержит `USER`;
- что мапper аудитории на месте и настроен верно;
- что не попало лишнего — секретов, реальных адресов, служебных данных;
- что файл импортируется на чистой машине без ручных доделок.

Плюс сразу напишу под него конфигурацию `application.yml` и конвертер ролей для Spring Security.
