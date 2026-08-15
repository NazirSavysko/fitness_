# Agent Prompt — `auth` module (Spring Security, no Keycloak)

**Version 1.1**

> Standalone task. Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: the project skeleton exists (Spring Boot, Spring Modulith, Flyway, PostgreSQL, error handling, Swagger UI).

---

## 0. FIRST: REMOVE THE KEYCLOAK WIRING

The skeleton was built when authentication was still planned on Keycloak. **That decision has been reversed** — see `docs/27-auth.md` and `docs/31-decisions.md` item 9. There will be no external identity provider.

Before implementing anything, find and remove every trace of it. Do not leave dead code "just in case" — a half-removed identity provider is worse than either option.

**Search the codebase for:** `keycloak`, `KEYCLOAK`, `realm`, `issuer-uri`, `jwk-set-uri`, `oidc`, `realm_access`, `KC_`.

**Remove:**

- the Keycloak service from `docker-compose.yml`, its volumes, its dependency on Postgres, and the `keycloak` database from any Postgres init script;
- any realm JSON file and its import mount;
- `spring.security.oauth2.resourceserver.jwt.issuer-uri` and any Keycloak URL from every configuration file and profile;
- any Keycloak-specific dependency from the build file;
- any adapter, config class or role converter written against Keycloak's token shape;
- any test container, fixture or helper that starts Keycloak;
- any README section describing Keycloak setup.

**Keep:**

- `spring-boot-starter-oauth2-resource-server` — we still validate JWTs, we just issue them ourselves;
- `spring-boot-starter-security`;
- the `SecurityFilterChain` skeleton, the `CurrentUser` abstraction and the error-handling wiring — these are ours and stay, they only need repointing;
- Postgres, MinIO. **Add Mailpit** if it is not already there.

**Then report, before writing new code:** what you found, what you removed, and anything you were unsure about. If the skeleton already contains a partial user/account table or login endpoint, list it — some of it may be reusable, and I would rather adapt than have you delete work silently.

After that, implement everything below.

---

## ROLE

You are a senior Java backend engineer. Implement the **`auth` module** of a modular monolith fitness application: registration, login, JWT issuing and verification, refresh tokens, sessions, email verification and password reset — **using Spring Security, with no external identity provider**.

`docs/27-auth.md` is the binding specification. Read it in full before writing code. This prompt adds implementation guidance, it does not replace that document.

---

## 1. THE ONE THING THAT MATTERS MOST

This is hand-rolled authentication. It is the only part of the system where a subtle mistake is both invisible and serious.

So: **use Spring Security's own components. Do not write cryptography, do not write your own token format, do not hand-roll password hashing.**

Specifically, these classes do the work — your job is wiring, not invention:

| Concern | Use this |
|---|---|
| Issue JWT | `NimbusJwtEncoder` over `ImmutableJWKSet` |
| Verify JWT | `NimbusJwtDecoder.withPublicKey(...)` |
| Validators | `JwtValidators`, `JwtIssuerValidator`, `JwtClaimValidator` |
| Roles → authorities | `JwtAuthenticationConverter` |
| Password hashing | `PasswordEncoderFactories.createDelegatingPasswordEncoder()` |
| Random tokens | `SecureRandom`, base64url encoded |
| Filter chain | `SecurityFilterChain` with `oauth2ResourceServer(o -> o.jwt(...))` |

If you find yourself importing a crypto library directly or writing a `hash()` helper for passwords, stop — you have gone off the path.

---

## 2. ARCHITECTURE — this stays even though it is simple

The module is at **level 0**: it depends on nothing.

```
auth/
├── package-info.java     @ApplicationModule + @NullMarked
├── api/                  AuthFacade, AccountSummary, events
├── web/                  controllers, request/response records
├── internal/
│   ├── domain/           Account, Session, RefreshToken, OneTimeToken
│   ├── repository/
│   ├── service/          registration, login, tokens, password reset
│   ├── token/            JwtIssuer, RefreshTokenService, OneTimeTokenService
│   └── security/         key loading, encoder/decoder beans
└── (no spi — depends on nothing)
```

### Two halves that must not know each other

The **issuing** half lives in `auth/internal/token`. The **verifying** half is an ordinary resource-server configuration in `shared/security`.

They share exactly one thing: the key pair. Nothing else.

> Do not shortcut validation because the issuing code is in the same process. Do not pass a claims object around instead of a token. The verifying half must be written as though somebody else issued the token — that is what makes a later move to Keycloak a configuration change instead of a rewrite.

### What `auth` knows and does not know

**Knows:** account id, email, password hash, roles, status, sessions.

**Does not know:** name, photo, height, weight, goals — anything from a profile. If you are tempted to add a `firstName` column here, the field belongs in `user`.

**Sends no email.** It publishes `AccountRegistered` and `PasswordResetRequested`. The `notification` module does not exist yet — provide a development listener that logs the link (see §7).

---

## 3. PUBLIC API

Minimal, because everything here becomes permanent:

```java
public interface AuthFacade {
    Optional<AccountSummary> findById(UUID accountId);
    boolean hasRole(UUID accountId, Role role);
    void grantTrainerRole(UUID accountId);
    void revokeTrainerRole(UUID accountId);
    void block(UUID accountId, String reason);   // called by admin later
    void unblock(UUID accountId);
}
```

`AccountSummary`: id, email, emailVerified, roles, status. Nothing else.

Events published: `AccountRegistered(accountId, email, verificationToken)`, `AccountEmailVerified(accountId)`, `PasswordResetRequested(accountId, email, resetToken)`, `AccountBlocked(accountId, reason)`, `AccountUnblocked(accountId)`, `AccountDeletionRequested(accountId)`.

---

## 4. KEYS

RSA 2048, RS256. Generated once:

```bash
mkdir -p keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/app-private.pem
openssl rsa -in keys/app-private.pem -pubout -out keys/app-public.pem
```

- Paths from configuration.
- **Add `keys/` to `.gitignore` in the same commit** that introduces key loading. A committed private key is the kind of mistake that is hard to undo.
- If the files are absent in the development profile: generate an in-memory pair, log a loud warning that tokens will not survive a restart. **Never do this outside the development profile — fail to start instead.**
- Document the openssl commands in the README.

Do not build key rotation, a key table, or a JWKS endpoint. `docs/27-auth.md` §27.1 lists them as deliberately removed. If an external verifier ever appears, a JWKS endpoint is three lines.

---

## 5. TOKENS

### Access token

JWT, RS256, 15 minutes. Claims exactly as in `docs/27-auth.md` §27.3: `iss`, `sub`, `aud`, `exp`, `iat`, `jti`, `email`, `email_verified`, `roles`.

`sub` is our own account UUID. `roles` is a flat array of strings.

**Nothing from the profile goes into the token.**

### Refresh token

- 32 bytes from `SecureRandom`, base64url encoded. Not a JWT.
- Stored as a **SHA-256 hash**. The raw value exists only in the response and the client's cookie.
- 30 days.
- Belongs to a session row.
- **Rotated on every use**: the presented token is marked used and a new one is issued in the same transaction.
- **If a token that is already marked used is presented, revoke the entire session** and return 401. This is theft detection: either the thief or the owner will present it second.
- Delivered as a cookie: `HttpOnly`, `SameSite=Strict`, `Secure` outside development, `Path=/api/v1/auth`.

Handle the rotation race honestly: two parallel refreshes with the same token must not both succeed. Use a conditional update (`UPDATE ... WHERE used_at IS NULL`) and treat "zero rows affected" as reuse.

---

## 6. ENDPOINTS

All from `docs/27-auth.md` §27.9. Rules that apply across them:

- Registration accepts **email and password only**. No role parameter exists in the request record at all — not ignored, absent. `USER` is assigned by the service.
- Login returns the access token in the body and sets the refresh cookie.
- **Login and password errors are always identical**: same status, same code, same message, whether the email is unknown or the password is wrong.
- `password/forgot` **always returns 200**, whether or not the address exists.
- Account status is checked on every login and every refresh: `BLOCKED` and `DELETION_REQUESTED` cannot log in, and `BLOCKED` returns the block reason.
- `PENDING_VERIFICATION` **can** log in, but a `@PreAuthorize`-style check restricts what it can reach — per `docs/02-roles-and-access.md` §2.5, only the catalogue and profile editing. Implement this as an authority derived from `email_verified`, not as scattered `if` statements.

---

## 7. EMAIL BEFORE `notification` EXISTS

`auth` publishes events and nothing else. Provide, in the development profile only:

1. A listener that logs the verification and reset links at INFO, clearly framed so they are easy to find in the console.
2. A configuration flag `app.auth.dev-auto-verify-email`, **default false**, that marks the email verified on registration.

The flag must be impossible to enable outside the development profile — assert this at startup and refuse to start otherwise. A flag like this reaching production is a full authentication bypass.

---

## 8. BRUTE FORCE

In-memory, expiring cache (Caffeine, or a plain `ConcurrentHashMap` with timestamps — do not add a dependency just for this).

- Per account: 10 consecutive failures → login blocked for 15 minutes.
- Per source address: 30 failures in 15 minutes → temporary block.
- Successful login resets the account counter.
- Counters do not survive a restart. That is accepted; do not add a table.

---

## 9. CODE STYLE — same as the rest of the project

Unchanged from earlier modules, repeated because drift starts here.

**Immutability:** every field `final` unless JPA forbids it. Constructor injection only, never `@Autowired` on fields. Records for all DTOs, events and value objects.

**Lombok — use:** `@RequiredArgsConstructor` on beans, `@Getter` on entities, `@Slf4j`, `@Builder` on test fixtures.

**Lombok — do not use:** `@Data`, `@Setter` on entities, `@EqualsAndHashCode` / `@ToString` on JPA entities, `@SneakyThrows`, anything on a record.

Entities mutate through intention-revealing methods: `verifyEmail()`, `block(reason)`, `changePassword(hash)`, `revoke()` — never `setStatus(...)`.

**Validation:** three levels as established in the `exercise` module. Custom constraints needed here:

- `@StrongPassword` — minimum 12 characters, rejected if present in the common-password list. Message key, not a hard-coded string.
- `@ValidEmail` — stricter than `@Email`, normalises case, rejects addresses over 254 characters.

**Java 26:** records for DTOs; `sealed interface` for the outcome of a refresh attempt (`Rotated` / `Reused` / `Expired`) with exhaustive `switch` and **no `default` branch**; pattern matching; `Optional` from repositories.

---

## 10. SECURITY TESTS — mandatory

The build does not pass without these. Every one of them corresponds to a real way hand-rolled auth fails.

**Token validation**

1. A token with a tampered payload is rejected.
2. An expired token is rejected.
3. A token signed with a different key is rejected.
4. A token with the wrong `aud` is rejected.
5. A token with the wrong `iss` is rejected.
6. `alg: none` is rejected.

**Refresh**

7. Rotation issues a new pair and invalidates the old token.
8. **Replaying a spent refresh token revokes the whole session.**
9. Two parallel refreshes with the same token: exactly one succeeds.
10. A refresh token belonging to a revoked session is rejected.

**Passwords and sessions**

11. After a password change, other sessions stop working and the current one survives.
12. After a password reset, every session stops working.
13. Password hashes are never returned by any endpoint.

**Enumeration and abuse**

14. Unknown email and wrong password produce identical responses.
15. `password/forgot` returns 200 for a non-existent address.
16. Brute-force lockout triggers after the configured number of failures and releases after the window.

**Authorisation**

17. `ADMIN` cannot be obtained through registration under any request payload.
18. An account in `PENDING_VERIFICATION` cannot reach endpoints that require a verified email.
19. A `BLOCKED` account cannot log in and cannot refresh.

**One-time tokens**

20. A verification link cannot be used twice.
21. An expired link is rejected.
22. Requesting a new link invalidates the previous one.

Plus the standard set: Modulith verification, domain unit tests, integration tests on Testcontainers with real PostgreSQL, a Flyway migration test.

---

## 11. DEFINITION OF DONE

- [ ] No occurrence of `keycloak`, `realm`, `issuer-uri`, `jwk-set-uri` or `KC_` remains anywhere in the repository, including `docker-compose.yml`, configuration files, tests and the README.
- [ ] `docker compose up` starts PostgreSQL, MinIO and Mailpit — and nothing else.
- [ ] Migrations create schema `auth_data` with the five tables from `docs/27-auth.md` §27.8 and the listed indexes.
- [ ] Register → verify email → login → call a protected endpoint → refresh → logout works end to end through Swagger UI.
- [ ] `GET /api/v1/me` returns id, email and roles; 401 without a token.
- [ ] Sessions can be listed and terminated individually and all at once.
- [ ] Password reset works end to end using the link from the log.
- [ ] Swagger UI has a working bearer-token input.
- [ ] `keys/` is in `.gitignore`; the README documents key generation.
- [ ] All 22 security tests pass, plus the standard set.
- [ ] Modulith verification passes; `auth` depends on nothing.
- [ ] No password, token or hash appears in any log at any level.

---

## 12. ANTI-GOALS

- No Keycloak, no Spring Authorization Server.
- No HS256 or any shared secret.
- No JWKS endpoint, no key table, no key rotation.
- No login-attempt table.
- No refresh-token family tree — revoking the session is enough.
- No profile fields in `auth`, no profile claims in the token.
- No long-lived access tokens.
- No skipped validation because the issuer is in-process.
- No dependency on any module: `auth` is level 0.
- No email-change flow — deferred, see `docs/32-open-questions.md`.

---

## 13. ON FINISHING

Report:

0. What Keycloak-related code and configuration you removed in §0, and anything you were unsure whether to delete.
1. Decisions not dictated by `docs/27-auth.md`.
2. Anything ambiguous or contradictory in the documentation.
3. **Anything you were unsure was secure.** Say so plainly rather than hoping. This is the one module where an unreported doubt is worse than a bug.
4. The exact steps to run the project from a clean checkout, including key generation.
