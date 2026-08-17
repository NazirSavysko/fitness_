# Step 0–1 implementation decisions

> **Superseded in part.** Every decision below that concerns Keycloak was reversed:
> authentication is now issued and verified by the application itself. See `docs/27-auth.md`
> and `docs/44-auth-decisions.md`. The text is kept unchanged as a record of what was decided
> at the time.


**Status:** accepted for the Step 0–1 baseline  
**Date:** 2026-08-14

This file records implementation choices that clarify or intentionally depart from the supplied product documents and agent prompt. The source documents in this directory are preserved unchanged.

## Requirement precedence

When two sources disagree, the implementation follows this order:

1. explicit decisions in the approved implementation plan;
2. the Step 0–1 agent prompt;
3. the product and architecture documents.

The prompt says “nine modules” but names ten business modules. Step 0–1 implements only `auth`, `shared`, and `user`; no empty packages for future modules are created.

## Platform and infrastructure

- The project uses Spring Boot 4.1.0, Java 26, Gradle 9.5.1 with Kotlin DSL, Spring Modulith 2.1.0, and springdoc 3.0.3.
- Lombok is not included. Java records and explicit constructors keep the initial codebase small without an annotation processor that is not yet needed.
- PostgreSQL 17.10 and Keycloak 26.7.0 are pinned in Compose.
- SeaweedFS 4.29 replaces local MinIO. The MinIO Community repository was archived and no longer provides a maintained prebuilt development image. SeaweedFS exposes the same kind of local S3-compatible boundary and creates `fitness-media` during `weed mini` startup.
- The Step 1 application does not call S3. The local/test profile-photo adapter accepts a media UUID; a non-local deployment must provide the real media adapter later.
- Docker ports bind to `127.0.0.1`. Named volumes retain database and object-store data across ordinary restarts.

## Authentication and roles

- Keycloak owns credentials, email verification, sessions, and realm roles. The application stores no password and does not duplicate email in `user_data`.
- Self-registration grants only `USER`. Trainer role assignment/onboarding is deferred to a later `auth` step. `ADMIN` is never a default or self-assignable role.
- `fitness-web` uses Authorization Code with mandatory PKCE S256. `fitness-cli` enables the password grant only for local development and integration testing.
- Access tokens must have issuer `fitness` and audience `fitness-api`. Only the `USER`, `TRAINER`, and `ADMIN` realm roles are mapped to application authorities.
- The checked-in dev users are already email-verified; their passwords are substituted from environment variables at realm import.

## API and user-domain contracts

- API version `1` is resolved from the second path segment in `/api/{version}/…` using Spring Framework API versioning. No additional version header is accepted.
- PATCH uses RFC 7396 JSON Merge Patch (`application/merge-patch+json`). An absent property is unchanged; explicit `null` clears a nullable property; arrays replace the previous value.
- Editable aggregates expose a strong ETag derived from their numeric optimistic-lock version. Mutation requires `If-Match`; missing and stale preconditions map to `428` and `412` respectively.
- Empty profiles and settings are provisioned idempotently on the first authenticated API request. Defaults are `en`, `UTC`, `KG`, `CM`, sound enabled, and vibration enabled.
- A public trainer profile requires an existing local trainer profile and a verified email. Exact-id reads remain available when `acceptingClients=false`; that flag controls future directory/search inclusion only.
- Removing `TRAINER` outside the application is not yet synchronized with an existing public trainer profile. That lifecycle is part of the future trainer onboarding/auth work.
- Body weight is append-only, stored in kilograms, and ordered by `(measured_at DESC, id DESC)`. Height is stored in centimetres.
- The trainer specialization catalog temporarily belongs to `user_data`; it can move behind a public owner facade when the exercise domain is implemented.
- Profile photo identifiers are logical references only. There is deliberately no foreign key to a future media schema.

## Persistence and module boundaries

- Spring Modulith’s official module-aware Flyway layout is used: root migrations are under `db/migration/__root`, user migrations under `db/migration/user`, and each module receives an independent Flyway history.
- `platform_data` owns the Spring Modulith JDBC event-publication registry. `user_data` owns every user/profile/trainer table and all local foreign keys.
- JPA uses schema validation only. Migrations are the schema source of truth and become immutable once committed.
- Java package-private visibility is used where possible. Public Java visibility required across internal subpackages does not make a type part of a module API; Modulith named interfaces remain the architectural boundary.
- Domain events contain identifiers and timestamps, not personal data. A future `AccountDeleted` event is the only cross-module trigger for personal-data removal; no profile-deletion REST endpoint is introduced in this step.

## Deferred work

SMTP delivery, production trainer-role assignment, session management, delayed account deletion, real media storage, trainer directory search, frontend code, and all other fitness business modules are outside Step 0–1.
