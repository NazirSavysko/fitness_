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
   - Keycloak realm: <http://localhost:8180/realms/fitness>
   - Keycloak admin console: <http://localhost:8180/admin/>
   - SeaweedFS S3 endpoint: <http://localhost:8333>
   - SeaweedFS master UI: <http://localhost:9333>

The first run downloads container images, initializes the `fitness` and `keycloak` databases, imports the realm, applies Flyway migrations, and creates the local `fitness-media` bucket. Subsequent starts retain data in named volumes.

## Local identities

| Identity | Username | Realm roles | Password source |
|---|---|---|---|
| User | `user@fitness.local` | `USER` | `FITNESS_DEV_USER_PASSWORD` |
| Trainer | `trainer@fitness.local` | `USER`, `TRAINER` | `FITNESS_DEV_TRAINER_PASSWORD` |
| Keycloak administrator | value of `KEYCLOAK_ADMIN_USERNAME` | realm administration | `KEYCLOAK_ADMIN_PASSWORD` |

Both application users are pre-verified. Newly self-registered accounts receive only `USER`; trainer onboarding is intentionally not part of this step.

## Obtain a local access token

The `fitness-cli` client has Direct Access Grants enabled only to make local and integration testing reproducible.

PowerShell:

```powershell
$password = (Get-Content .env | Where-Object { $_ -like 'FITNESS_DEV_USER_PASSWORD=*' }) -replace '^FITNESS_DEV_USER_PASSWORD=', ''
$tokenResponse = Invoke-RestMethod -Method Post `
  -Uri 'http://localhost:8180/realms/fitness/protocol/openid-connect/token' `
  -ContentType 'application/x-www-form-urlencoded' `
  -Body @{
    grant_type = 'password'
    client_id  = 'fitness-cli'
    username   = 'user@fitness.local'
    password   = $password
  }
$headers = @{ Authorization = "Bearer $($tokenResponse.access_token)" }
Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/me' -Headers $headers
```

macOS/Linux with `curl` and `jq`:

```shell
set -a
. ./.env
set +a
TOKEN=$(curl --fail --silent --request POST \
  'http://localhost:8180/realms/fitness/protocol/openid-connect/token' \
  --data-urlencode grant_type=password \
  --data-urlencode client_id=fitness-cli \
  --data-urlencode username=user@fitness.local \
  --data-urlencode password="$FITNESS_DEV_USER_PASSWORD" | jq -r .access_token)
curl --fail --silent -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/v1/me
```

Swagger uses the browser client and Authorization Code + PKCE rather than the development password flow.

## API conventions

- All application routes are below `/api/v1` and require a bearer token.
- PATCH endpoints consume `application/merge-patch+json`.
- Editable resources return an ETag; send it back in `If-Match` for PATCH, PUT, and DELETE.
- API failures use RFC 9457 Problem Details with stable `code` and `requestId` extensions.
- Collection endpoints use bounded cursor pagination and never expose Spring Data `Page` internals.
- Times use ISO-8601 offsets; stored timestamps are UTC. Weight and height are stored as kg and cm regardless of display settings.

The main routes are `/api/v1/me`, `/api/v1/me/profile`, `/api/v1/me/settings`, `/api/v1/me/profile/photo`, `/api/v1/me/weight-measurements`, `/api/v1/me/trainer-profile`, `/api/v1/trainers/{id}`, and `/api/v1/trainer-specializations`.

Exercise catalogue routes are grouped under `/api/v1/exercises`: paginated search and card reads, personal create/update/hide/restore/delete, and `/{exerciseId}/favorite`. Reference lists are `/api/v1/exercise-muscle-groups` and `/api/v1/exercise-equipment`; a user's moderation history is `/api/v1/me/exercise-submissions`. Administrator-only reference and review operations are under `/api/v1/admin`.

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

`check` runs unit/web tests, Spring Modulith boundary verification, seed parsing/idempotency checks, and the separate `integrationTest` suite. Integration tests require Docker and use disposable PostgreSQL and Keycloak containers; they verify exercise migrations, private-catalogue isolation, translation fallback, and repeatable seed import without using local named volumes.

To build without starting local Compose services, use `build` or explicitly select a non-local profile. Only `bootRun` defaults to `local`.

## Operate local infrastructure

Start the infrastructure without the application:

```shell
docker compose up -d --wait
```

Check it:

```shell
docker compose ps
docker compose logs keycloak
```

Stop containers while retaining data:

```shell
docker compose stop
```

The following command is destructive: it removes both named volumes, including all local application, Keycloak, and object-store data.

```shell
docker compose down --volumes
```

After changing imported realm JSON, use the destructive reset if the realm must be re-imported; Keycloak does not overwrite an existing realm during ordinary restart.

## Configuration notes

- CORS defaults to `http://localhost:5173`; set `FITNESS_CORS_ALLOWED_ORIGINS` to a comma-separated allowlist when needed.
- JWTs must have issuer `http://localhost:8180/realms/fitness` and audience `fitness-api` unless the corresponding environment variables are overridden.
- SeaweedFS is local S3-compatible infrastructure only. Steps 1–2 deliberately have no S3 SDK dependency and no production media adapter.
- Product sources are preserved under `docs/`. Implementation clarifications and deviations are recorded in `docs/41-step-0-1-decisions.md`.
- Step 2 implementation choices and documentation ambiguities are recorded in `docs/42-step-2-decisions.md`.
