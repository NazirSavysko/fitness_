# Fitness backend

Fitness is a Spring Boot modular monolith for strength training and remote coaching. Eleven modules
with enforced boundaries, one PostgreSQL database with a schema per module, and its own
authentication — there is no external identity provider.

The backend is complete: every module of docs/30 §30.4 part one is built, including `notification`
and `admin`. What is not built is the frontend, which starts at step 12.

## Getting started

Three commands from a clean clone. You type no secrets at all.

```bash
git clone …
cd fitness
./scripts/bootstrap.sh
docker compose up -d
./gradlew bootRun --args='--spring.profiles.active=dev,exercise-seed'
```

`bootstrap.sh` generates the RSA signing key pair and every secret that can be generated — the
database password and the object-storage keys — and writes them to `.env`. It refuses to overwrite an
existing `.env`; pass `--force` if you mean it. `bootRun` reads `.env` for you, so there is nothing to
export by hand.

The `exercise-seed` profile imports the starter catalogue that ships in this repository — about forty
exercises across every muscle group and every kind of equipment. Without it the catalogue is empty,
the catalogue screen has nothing to show and the programme builder cannot be exercised, which
docs/30 §30.4 step 2 counts as not done. The import is idempotent, so leaving the profile on costs
nothing on later starts; drop it (`--args='--spring.profiles.active=dev'`) once the catalogue is in
place. It never runs on a production startup: no profile, no import.

For the full 800-exercise dataset with images, see
[Import the full exercise dataset](#import-the-full-exercise-dataset) below.

**On Windows**, Docker Desktop's `com.docker.service` is installed with manual start and starting it
needs elevation. Launch Docker Desktop before `docker compose up -d`, and accept the prompt if
Windows asks. `docker version` printing a server version is the check that it is ready.

Then:

| What | Where |
|---|---|
| Swagger UI | <http://localhost:8080/swagger-ui.html> |
| Health | <http://localhost:8080/actuator/health> |
| Mail (Mailpit) | <http://localhost:8025> |
| Object storage (SeaweedFS) | <http://localhost:9333> |

If port 8080 is taken, set `SERVER_PORT` and `APP_PUBLIC_URL` in `.env` to a free port.

## Mail

Mail is real. Registration sends a verification link, a forgotten password sends a reset link, and
every event of docs/12 §12.1 sends what that table says it sends.

Nothing to configure in development: Mailpit accepts anything and shows every message at
<http://localhost:8025>. Under the `dev` profile the same links are also written to the log under a
framed banner, which is useful when Mailpit is not running; that listener is off everywhere else.

For real delivery, change four variables in `.env` and restart — no code change, no rebuild:

```bash
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=you@example.com
MAIL_PASSWORD=<app password, not your normal one>
MAIL_AUTH=true
MAIL_STARTTLS=true
```

Gmail and Yandex require an **app password**, issued in the account's security settings.

Email leaves through a queue rather than during the request that caused it. A send is retried five
times at growing intervals and then marked undelivered with the error kept, so an SMTP server that is
down delays mail instead of losing it — and never rolls back the registration or the workout that
produced it. The queue drains once a minute (docs/21 §21.6).

Each person may switch off any optional notification at `PATCH /api/v1/me/notification-settings`, or
all of them at once, or ask for one daily summary instead. Security notifications — verification,
password reset, a block, a pending deletion — cannot be switched off, and asking to is rejected
rather than quietly ignored (docs/12 §12.2).

## Running the tests

```bash
./gradlew test        # unit, web slice, Modulith boundaries, security suite
./gradlew check       # the above plus the separate integrationTest suite
```

**Docker must be running.** `ApplicationStartsTest` boots the whole application against a real
PostgreSQL container and fails rather than skips when Docker is absent — a safety net that quietly
skips itself is not a safety net (docs/31 decision 60). The other integration tests do skip without
Docker.

On Windows, Docker Desktop's service starts manually and needs elevation; start Docker Desktop
before running the build, and give it a minute.

## Signing keys

Access tokens are signed RS256 by this application. `bootstrap.sh` generates the pair; by hand it is:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/app-private.pem
openssl rsa -in keys/app-private.pem -pubout -out keys/app-public.pem
```

`keys/`, `.env` and every `*.pem` are in `.gitignore`. A committed private key is the kind of mistake
that is hard to undo.

## Register and sign in

Registration takes an email address and a password of at least twelve characters, and nothing else — the account always receives `USER`. The verification link is emailed; under the `dev` profile it is also written to the application log under a framed banner. `AUTH_DEV_AUTO_VERIFY_EMAIL` is **false everywhere** and refuses to start under `prod`.

```shell
curl --fail --silent --request POST http://localhost:8080/api/v1/auth/register \
  --header 'Content-Type: application/json' \
  --data '{"email":"member@example.test","password":"correct horse battery staple"}'

TOKEN=$(curl --fail --silent --request POST http://localhost:8080/api/v1/auth/login \
  --header 'Content-Type: application/json' \
  --cookie-jar cookies.txt \
  --data '{"email":"member@example.test","password":"correct horse battery staple"}' | jq -r .accessToken)

curl --fail --silent -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me

# Rotate the pair. The refresh token lives only in the HttpOnly cookie.
curl --fail --silent --request POST http://localhost:8080/api/v1/auth/refresh \
  --cookie cookies.txt --cookie-jar cookies.txt | jq -r .accessToken
```

In Swagger UI, press **Authorize** and paste the `accessToken` value.

Access tokens last fifteen minutes and cannot be revoked; refresh tokens last thirty days, are stored only as a SHA-256 hash and are rotated on every use. Presenting a refresh token twice revokes the whole session, so if a client ever sees an unexpected 401 after a refresh, that is the theft detection firing rather than a bug.

## Administration

The `ADMIN` role cannot be obtained by registering, and no endpoint grants it — not even to another
administrator (docs/13 §13.5). It is assigned by hand:

```sql
INSERT INTO auth_data.auth_account_role (account_id, role)
SELECT id, 'ADMIN' FROM auth_data.auth_account WHERE email = 'you@example.test';
```

Then `/api/v1/admin/accounts`, `/api/v1/admin/audit-log`, `/api/v1/admin/metrics`, the common
catalogue under `/api/v1/admin/exercises`, the submissions under
`/api/v1/admin/exercise-submissions` and the reference data under `/api/v1/admin/muscle-groups`,
`/api/v1/admin/equipment` and `/api/v1/admin/specializations`.

Three things it deliberately cannot do (docs/13 §13.2):

- **read anything a user wrote** — no messages, no videos, no personal exercises, no programmes and
  no session contents. The account card carries counts: how many sessions, how many clients;
- **act on somebody's behalf.** There is no impersonation endpoint, no flag and no debug path;
- **edit the log.** Every administrative action is recorded — who, what, when, on what, why, from
  which address — and the database rejects an `UPDATE` or a `DELETE` on that table with a trigger,
  for the application's own role as much as for anybody else's.

Blocking requires a reason. It ends every session immediately, the blocked person is emailed the
reason and reads it again at login, and their collaboration with a trainer is **suspended rather
than ended** — unblocking restores it (docs/21 §21.2).

## Import the full exercise dataset

The starter catalogue in `src/main/resources/exercise-seed/starter-catalogue.json` is imported by
default under the `exercise-seed` profile and needs no download. It carries no images, which is why
`FITNESS_EXERCISE_SEED_FAIL_ON_MISSING_IMAGE` defaults to `false` under that profile.

The complete free-exercise-db export and its images are intentionally not stored in this repository. Clone or download it separately, then run the profile-guarded importer explicitly, pointing it away from the starter set and turning the missing-image check back on — that check exists to catch a half-finished download. A normal `dev`, `test` or production startup never imports catalogue data.

PowerShell:

```powershell
$env:FITNESS_EXERCISE_SEED_SOURCE = 'C:\datasets\free-exercise-db\dist\exercises.json'
$env:FITNESS_EXERCISE_SEED_IMAGE_BASE = 'C:\datasets\free-exercise-db\exercises'
$env:FITNESS_EXERCISE_SEED_FAIL_ON_MISSING_IMAGE = 'true'
.\gradlew.bat bootRun --args='--spring.profiles.active=dev,exercise-seed'
```

macOS/Linux:

```shell
FITNESS_EXERCISE_SEED_SOURCE=/opt/datasets/free-exercise-db/dist/exercises.json \
FITNESS_EXERCISE_SEED_IMAGE_BASE=/opt/datasets/free-exercise-db/exercises \
FITNESS_EXERCISE_SEED_FAIL_ON_MISSING_IMAGE=true \
./gradlew bootRun --args='--spring.profiles.active=dev,exercise-seed'
```

The source and image base may also be HTTP(S) URIs; no external API client or video service is used. The importer validates the complete JSON mapping before writes, rejects every unmapped reference value with a row report, sends images through `ExerciseMediaPort`, and keys rows by the dataset's stable `id`. A successful second run produces the same catalogue row count. Stop the application after the completion report is printed.

## Operate local infrastructure

Start the infrastructure without the application:

```shell
docker compose up -d --wait
```

Check it:

```shell
docker compose ps
```

Stop containers while retaining data:

```shell
docker compose stop
```

The following command is destructive: it removes both named volumes, including all local application and object-store data.

```shell
docker compose down --volumes
```


## Configuration notes

- CORS defaults to `http://localhost:5173`; set `FITNESS_CORS_ALLOWED_ORIGINS` to a comma-separated allowlist when needed.
- Access tokens are RS256, issued and verified by this application. They must carry issuer `fitness-app` and audience `fitness-api` unless `app.auth.issuer` and `app.auth.audience` are overridden.
- SeaweedFS is local S3-compatible infrastructure only. Steps 1–2 deliberately have no S3 SDK dependency and no production media adapter.
- Product sources are preserved under `docs/`. Implementation clarifications and deviations are recorded in `docs/decisions/step-0-1.md`.
- Step 2 implementation choices and documentation ambiguities are recorded in `docs/decisions/step-2.md`.
- Mail settings come from `app.mail.*` only; there is no second `spring.mail.*` copy to disagree with it. The notification limits of docs/12 §12.5 are `NOTIFICATION_*` in `.env.example`.
- What the last two modules decided, and what they deliberately did not build, is in `docs/decisions/notification.md` and `docs/decisions/admin.md`.
