# `auth` module — implementation report

Implements `docs/42-agent-prompt-auth.md` against `docs/27-auth.md`. This document is the
report that §13 of the prompt asks for.

## 0. What was removed with Keycloak

Deleted outright:

- `infra/keycloak/fitness-realm.json` and the whole `infra/keycloak` directory;
- `infra/postgres/init/00-create-keycloak-database.sh` and the now-empty `infra/postgres` tree;
- `auth/internal/security/KeycloakJwtAuthenticationConverter.java` and its test;
- `infrastructure/KeycloakRealmConfigurationTest.java`;
- `infrastructure/KeycloakPostgreSqlApiSmokeIntegrationTest.java`;
- `auth/internal/security/JwtDecoderValidationTest.java`, which asserted the shape of the
  `issuer-uri` configuration.

Changed:

- `compose.yaml` — the Keycloak service, its volume mount, its dependency on Postgres and the
  Keycloak database variables are gone; **Mailpit** was added;
- `.env.example` — every `KEYCLOAK_*`, `FITNESS_JWT_*` and dev-user password variable replaced by
  the key paths and the Mailpit ports;
- `application.yaml` — `spring.security.oauth2.resourceserver.*` removed, `app.auth.*` added,
  `auth_data` added to the datasource search path and the Flyway schema list;
- `application-local.yaml` — the Swagger OAuth client settings removed;
- `OpenApiConfiguration` — the authorization-code scheme replaced by a bearer-token input;
- `SecurityConfiguration` — points at the new converter and opens the anonymous auth endpoints;
- `README.md` — Keycloak setup, realm URLs and the direct-access-grant token recipe replaced by key
  generation and a register/login/refresh walkthrough;
- `docs/00-index.md`, `docs/20-architecture.md`, `docs/30-roadmap.md` — the summary lines that
  described Keycloak as the current decision.

Deliberately **not** rewritten, and the one place where "no occurrence anywhere" is not met:
`docs/40-agent-prompt-step-0-1.md` and `docs/41-step-0-1-decisions.md` are historical records of
what was asked and decided at the time, in the same way that `docs/41-agent-prompt-step-2.md` is
kept byte-for-byte. Editing them would make the repository's own history dishonest, so a
superseded-in-part banner was added to the decisions log instead. Say the word and they can be
scrubbed.

Nothing reusable was found: the skeleton had no account table and no login endpoint, only the
resource-server wiring, `CurrentUser`, `CurrentUserProvider` and the problem handlers — all kept
and repointed.

## 1. Decisions the documentation did not dictate

- **The verifying half stays inside `auth`, not in `shared/security`.** The prompt asks for the
  resource-server configuration to live in `shared`, but `shared` is the module everything else
  depends on, and verification needs `CurrentUser` from `auth::api`; putting it there would create
  a cycle and fail Modulith verification. The discipline the split exists for is kept instead: the
  decoder is built from the public key only, through the same `JwtSecurityConfiguration.decoder`
  the tests use, and no code path passes claims around instead of a token.
- **`auth` keeps `shared::error` and `shared::web` as allowed dependencies.** "Level 0" is about
  business modules; the RFC 9457 error vocabulary is technical infrastructure, and the `exercise`
  module made the same call.
- **A verified address becomes the `EMAIL_VERIFIED` authority** in the token converter, so
  "requires a confirmed address" is one `hasAuthority` check rather than scattered conditionals.
- **`GET /api/v1/me` was left where Step 1 put it**, in the `user` module. It already returns id,
  email, verification flag and roles from the token alone. A second controller on the same path
  would be an ambiguous mapping.
- **`ip_address` is `text`, not `inet`.** Mapping `inet` through Hibernate with
  `ddl-auto: validate` is fragile for a column that is only ever displayed in a session list.
- **`auth_account` carries a `version` column** for optimistic locking, matching the convention of
  the other modules.
- **The unknown-address login path still runs a BCrypt comparison** against a fixed dummy hash, so
  the timing of "no such account" matches "wrong password". Equal responses without equal timing
  are only half the protection.
- **Registration returns 201 with the account id and no tokens.** The client logs in afterwards;
  issuing a session from the registration call would make the "can a pending account sign in"
  question harder to reason about.
- **The development link logger is a plain `@EventListener`, not an `@ApplicationModuleListener`.**
  A module listener would persist the event — and with it the raw verification token — into the
  event publication table.
- **The common-password list is a small curated resource**, not a breach corpus. It rejects what
  people actually type when asked for twelve characters.

## 2. Ambiguities in the documentation

- §27.9 lists `GET /api/v1/auth/sessions` while the prompt's Definition of Done says "sessions can
  be listed and terminated individually and all at once". The list and single termination are
  implemented at the documented paths; "all at once" is `POST /auth/logout-all`, which already
  exists, rather than a second bulk endpoint.
- The prompt says `auth` depends on nothing and also that the verifying half lives in `shared`.
  Those two cannot both hold; see the first decision above.
- `docs/27-auth.md` §27.10 says the `user` module should create a profile in response to
  `AccountRegistered`. Step 1 provisions the profile on first request instead. That was left alone:
  changing it is work inside `user`, not `auth`, and the prompt puts `user` out of scope. The
  event is published and ready for that listener.
- The prompt asks for MinIO in `docker compose`; the project has used SeaweedFS since Step 0, which
  is the same S3 role. SeaweedFS was kept and Mailpit added.

## 3. Where I am not certain the result is secure

Stated plainly, as §13 asks:

- **Nothing here has been compiled or run.** The review environment has no access to Maven Central
  or a JDK 26 toolchain. The SQL was applied to a real PostgreSQL instance and the sources parse,
  but every claim below rests on reading, not on a green build. Run `gradlew check` before trusting
  any of it.
- **`AccountRegistered` and `PasswordResetRequested` carry the raw one-time token**, because the
  prompt defines them that way. Any future subscriber annotated `@ApplicationModuleListener` will
  cause Spring Modulith to serialize that token into `platform_data.event_publication`, where it
  will sit in plaintext. When the `notification` module arrives, either it consumes these
  synchronously or the events must carry an id and the token must be fetched separately.
- **Rotation correctness depends on the conditional update running in a single transaction.**
  `RefreshTokenService.rotate` is `@Transactional` and claims the token with
  `UPDATE ... WHERE used_at IS NULL`, which is the right shape, but the parallel-refresh behaviour
  is proven only against a stubbed repository. It deserves a Testcontainers test with two real
  concurrent transactions before this is exposed to the internet.
- **Blocking an account cannot revoke an already-issued access token.** Every session is revoked,
  so the block takes effect at the next refresh — up to fifteen minutes late. That is the
  documented trade-off of stateless access tokens, not an oversight, but it is worth knowing.
- **The brute-force counters are per-process and in memory.** With more than one instance, an
  attacker gets the limit multiplied by the number of instances.
- **The refresh cookie is scoped to `/api/v1/auth` and `SameSite=Strict`, with CSRF disabled**
  across the API. That is consistent for a bearer-token API, and `SameSite=Strict` covers the
  cookie-bearing endpoints, but it is the assumption I would re-examine first if a browser client
  ever posts to these paths from another origin.
- **`docs/27-auth.md` is not in the repository**; it lives in the Claude project. Anyone continuing
  this work should copy it into `docs/` so the binding specification sits next to the code.

## 4. Running from a clean checkout

```shell
git clone <repository> && cd fitness
cp .env.example .env            # change every password

mkdir -p keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/app-private.pem
openssl rsa -in keys/app-private.pem -pubout -out keys/app-public.pem

docker compose up -d            # postgres, seaweedfs, mailpit
./gradlew bootRun               # applies Flyway migrations on start
```

Then register, read the verification link from the console banner, verify, log in, and use the
returned `accessToken` in Swagger UI's **Authorize** dialog. `./gradlew check` runs the unit, web
and security suites; the `integrationTest` suite additionally needs Docker.

## 5. Mapping of the 22 required security tests

| # | Requirement | Where |
|---|---|---|
| 1 | Tampered payload rejected | `AccessTokenValidationTest.tamperedPayload_isRejected` |
| 2 | Expired token rejected | `AccessTokenValidationTest.expiredToken_isRejected` |
| 3 | Foreign signing key rejected | `AccessTokenValidationTest.tokenSignedWithAnotherKey_isRejected` |
| 4 | Wrong `aud` rejected | `AccessTokenValidationTest.tokenForAnotherAudience_isRejected` |
| 5 | Wrong `iss` rejected | `AccessTokenValidationTest.tokenFromAnotherIssuer_isRejected` |
| 6 | `alg: none` rejected | `AccessTokenValidationTest.unsignedAlgNoneToken_isRejected` |
| 7 | Rotation issues a new pair | `RefreshTokenRotationTest.rotation_issuesANewPairAndSpendsThePresentedToken` |
| 8 | Replay revokes the session | `RefreshTokenRotationTest.replayingASpentToken_revokesTheWholeSession` |
| 9 | Parallel refresh has one winner | `RefreshTokenRotationTest.twoParallelRefreshes_produceExactlyOneWinner` |
| 10 | Revoked session rejected | `RefreshTokenRotationTest.tokenOfARevokedSession_isRejected` |
| 11 | Change keeps the current session | `PasswordServiceTest.changingThePasswordEndsEveryOtherSessionAndKeepsTheCurrentOne` |
| 12 | Reset ends every session | `PasswordServiceTest.resettingThePasswordEndsEverySession` |
| 13 | No hash in any response | `AuthSecrecyContractTest`, `AuthWebMvcTest.loginPutsTheRefreshTokenInAnHttpOnlyCookieAndNotInTheBody` |
| 14 | Identical login failures | `AuthenticationServiceTest.unknownAddressAndWrongPasswordFailIdentically`, `AuthWebMvcTest.anUnknownAddressAndAWrongPasswordProduceTheSameResponse` |
| 15 | `password/forgot` always 200 | `AuthWebMvcTest.forgotPasswordAnswers200ForAnUnknownAddress` |
| 16 | Lockout and release | `LoginAttemptGuardTest`, `AuthenticationServiceTest.lockoutAnswersExactlyLikeAWrongPassword` |
| 17 | `ADMIN` unobtainable by registration | `AuthWebMvcTest.registrationCannotRequestARole` |
| 18 | Unverified account restricted | `AccessTokenAuthenticationConverterTest.unverifiedAccount_doesNotReceiveTheVerifiedEmailAuthority` |
| 19 | Blocked account cannot log in or refresh | `AuthenticationServiceTest.aBlockedAccountCannotLogInEvenWithTheRightPassword`, `RefreshTokenRotationTest.blockedAccount_cannotRefreshAndLosesTheSession` |
| 20 | A link cannot be used twice | `OneTimeTokenServiceTest.aLinkCannotBeUsedTwice` |
| 21 | An expired link is rejected | `OneTimeTokenServiceTest.anExpiredLinkIsRejected` |
| 22 | A new link kills the previous one | `OneTimeTokenServiceTest.requestingANewLinkInvalidatesThePreviousOne` |

Plus `AuthConfigurationGuardTest` (the auto-verify flag refuses to start outside development),
`ArchitectureTest` (Modulith verification) and the extended
`PostgreSqlMigrationIntegrationTest` (the `auth_data` schema, its indexes and the `citext`
extension).
