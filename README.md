# Fitness backend

Fitness is a Spring Boot modular monolith for strength training and remote coaching. Steps 0–2 establish the shared/auth foundation, the reference `user` module, and the `exercise` catalogue: common and personal exercises, translated cards, composable search, favourites, moderation submissions, JWT security, PostgreSQL migrations, and local infrastructure.

## Prerequisites

- JDK 26 (the Gradle toolchain selects it automatically)
- Docker Desktop or another Docker Engine with Compose v2
- No system Gradle installation is required

The checked-in credentials are development-only. Do not reuse them outside a local machine.

## Start from a clean checkout

1. Create the local environment file and change its passwords.

   PowerShell:

   ```powershell
   Copy-Item .env.example .env
   ```

   macOS/Linux:

   ```shell
   cp .env.example .env
   ```

2. Start the application. The `bootRun` task activates the `local` profile, and Spring Boot starts the services in `compose.yaml`.

   PowerShell:

   ```powershell
   .\gradlew.bat bootRun
   ```

   macOS/Linux:

   ```shell
   ./gradlew bootRun
   ```

3. Check the endpoints:

   - application health: <http://localhost:8080/actuator/health>
   - OpenAPI UI: <http://localhost:8080/swagger-ui.html>
   - Mailpit UI: <http://localhost:8025>
   - SeaweedFS S3 endpoint: <http://localhost:8333>
   - SeaweedFS master UI: <http://localhost:9333>

The first run downloads container images, initializes the `fitness` database, applies Flyway migrations, and creates the local `fitness-media` bucket. Subsequent starts retain data in named volumes.

## Generate the signing keys

Access tokens are signed with RS256 by this application; there is no external identity provider. Generate the pair once before the first start. The `keys/` directory is ignored by git and a private key must never be committed.

```shell
mkdir -p keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/app-private.pem
openssl rsa -in keys/app-private.pem -pubout -out keys/app-public.pem
```

Paths come from `app.auth.private-key-path` and `app.auth.public-key-path` (`AUTH_PRIVATE_KEY_PATH` and `AUTH_PUBLIC_KEY_PATH`). If the files are missing while the `local`, `dev` or `test` profile is active, the application generates a pair in memory and logs a warning: every token then becomes invalid at the next restart. Outside those profiles a missing key is a startup failure.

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

The complete free-exercise-db export and its images are intentionally not stored in this repository. Clone or download it separately, then run the profile-guarded importer explicitly. A normal `local`, `test`, or production startup never imports catalogue data.

PowerShell:

```powershell
$env:FITNESS_EXERCISE_SEED_SOURCE = 'C:\datasets\free-exercise-db\dist\exercises.json'
$env:FITNESS_EXERCISE_SEED_IMAGE_BASE = 'C:\datasets\free-exercise-db\exercises'
.\gradlew.bat bootRun --args='--spring.profiles.active=local,exercise-seed'
```

macOS/Linux:

```shell
FITNESS_EXERCISE_SEED_SOURCE=/opt/datasets/free-exercise-db/dist/exercises.json \
FITNESS_EXERCISE_SEED_IMAGE_BASE=/opt/datasets/free-exercise-db/exercises \
./gradlew bootRun --args='--spring.profiles.active=local,exercise-seed'
```

The source and image base may also be HTTP(S) URIs; no external API client or video service is used. The importer validates the complete JSON mapping before writes, rejects every unmapped reference value with a row report, sends images through `ExerciseMediaPort`, and keys rows by the dataset's stable `id`. A successful second run produces the same catalogue row count. Stop the application after the completion report is printed.

## Tests and build

Run the complete verification suite:

```powershell
.\gradlew.bat check
```

```shell
./gradlew check
```

`check` runs unit/web tests, Spring Modulith boundary verification, the authentication security suite (token tampering, expiry, foreign keys, audience and issuer, refresh rotation and replay, lockout, one-time links), seed parsing/idempotency checks, and the separate `integrationTest` suite. Integration tests require Docker and use a disposable PostgreSQL container; they verify migrations, private-catalogue isolation, translation fallback, and repeatable seed import without using local named volumes.

To build without starting local Compose services, use `build` or explicitly select a non-local profile. Only `bootRun` defaults to `local`.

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
- Product sources are preserved under `docs/`. Implementation clarifications and deviations are recorded in `docs/41-step-0-1-decisions.md`.
- Step 2 implementation choices and documentation ambiguities are recorded in `docs/42-step-2-decisions.md`.
