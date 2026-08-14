# Fitness backend

Fitness is a Spring Boot modular monolith for strength training and remote coaching. Step 0–1 establishes the shared/auth foundation and the reference `user` module: profile, settings, body-weight history, trainer profile, JWT security, PostgreSQL migrations, and local infrastructure.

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

## Tests and build

Run the complete verification suite:

```powershell
.\gradlew.bat check
```

```shell
./gradlew check
```

`check` runs unit/web tests, Spring Modulith boundary verification, and the separate `integrationTest` suite. Integration tests require Docker and use disposable PostgreSQL and Keycloak containers; they do not use local named volumes.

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
- SeaweedFS is local S3-compatible infrastructure only. Step 1 deliberately has no S3 SDK dependency and no production photo adapter.
- Product sources are preserved under `docs/`. Implementation clarifications and deviations are recorded in `docs/41-step-0-1-decisions.md`.
