# Fitness backend

Fitness is a Spring Boot modular monolith for strength training and remote coaching. Nine modules
with enforced boundaries, one PostgreSQL database with a schema per module, and its own
authentication — there is no external identity provider.

## Getting started

Three commands from a clean clone. You type no secrets at all.

```bash
git clone …
cd fitness
./scripts/bootstrap.sh
docker compose up -d
./gradlew bootRun
```

`bootstrap.sh` generates the RSA signing key pair and every secret that can be generated — the
database password and the object-storage keys — and writes them to `.env`. It refuses to overwrite an
existing `.env`; pass `--force` if you mean it. `bootRun` reads `.env` for you, so there is nothing to
export by hand.

Then:

| What | Where |
|---|---|
| Swagger UI | <http://localhost:8080/swagger-ui.html> |
| Health | <http://localhost:8080/actuator/health> |
| Mail (Mailpit) | <http://localhost:8025> |
| Object storage (SeaweedFS) | <http://localhost:9333> |

If port 8080 is taken, set `SERVER_PORT` and `APP_PUBLIC_URL` in `.env` to a free port.

## Mail

Nothing to configure in development: Mailpit accepts anything and shows every message at
<http://localhost:8025>.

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

Note that until the `notification` module is built (step 10 of docs/30), the application sends no
mail at all: verification and password-reset links are written to the log instead, framed so they are
easy to find. That is docs/27 §27.10 and is expected.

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

Registration takes an email address and a password of at least twelve characters, and nothing else — the account always receives `USER`. Until the `notification` module exists, the verification and reset links are written to the application log under a framed banner; `app.auth.dev-auto-verify-email` can mark the address verified on registration, but only while a development profile is active.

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

## Import the exercise starter catalogue

The complete free-exercise-db export and its images are intentionally not stored in this repository. Clone or download it separately, then run the profile-guarded importer explicitly. A normal `dev`, `test` or production startup never imports catalogue data.

PowerShell:

```powershell
$env:FITNESS_EXERCISE_SEED_SOURCE = 'C:\datasets\free-exercise-db\dist\exercises.json'
$env:FITNESS_EXERCISE_SEED_IMAGE_BASE = 'C:\datasets\free-exercise-db\exercises'
.\gradlew.bat bootRun --args='--spring.profiles.active=dev,exercise-seed'
```

macOS/Linux:

```shell
FITNESS_EXERCISE_SEED_SOURCE=/opt/datasets/free-exercise-db/dist/exercises.json \
FITNESS_EXERCISE_SEED_IMAGE_BASE=/opt/datasets/free-exercise-db/exercises \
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
