# Agent Prompt — Step 0 & Step 1 (Skeleton + `auth` + `user`)

**Версия 2.1 — авторизация своя, без Keycloak.**

> **Порядок работы изменился.** Модуль `auth` вынесен в отдельный промпт — `docs/42-agent-prompt-auth.md`, там он описан подробнее. Правильная последовательность:
>
> 1. **Step 0** из этого документа — каркас проекта, **без** модуля `auth`;
> 2. **промпт 42** — модуль `auth` целиком;
> 3. **Step 1** из этого документа — модуль `user`.
>
> `auth` обязан быть раньше `user`: профиль создаётся в ответ на событие `AccountRegistered`.
> Раздел «Step 0b: the `auth` module» ниже оставлен как краткая сводка — при работе руководствуйся промптом 42, он подробнее и новее.

> Copy everything below the line into your AI coding agent, together with the `docs/` folder.
> This task establishes the conventions that **every later module will copy**, so quality here matters more than speed.

---

## ROLE

You are a senior Java backend engineer. You are building the foundation of a **modular monolith** fitness application. This is the first task of the project: you will create the project skeleton and implement **one complete module** (`user`) that will serve as the **reference implementation** for the eight modules that follow.

Every architectural decision you make here will be copied. Optimise for clarity and consistency, not cleverness.

---

## 1. PROJECT CONTEXT

Read the documentation in `docs/` before writing any code. Start with `docs/00-index.md`.

The essentials:

- A fitness application for strength training. Users train alone or remotely with a personal trainer.
- **Modular monolith**, not microservices. One Spring Boot application, one PostgreSQL database, one schema per module.
- Nine modules: `auth`, `user`, `exercise`, `plan`, `workout`, `coaching`, `chat`, `media`, `notification`, plus `admin`.
- Module boundaries are enforced as if they were separate services. See `docs/20-architecture.md` — especially section 20.3 (boundary rules) and the dependency ordering.
- All business logic lives on the server. Clients (React PWA now, native mobile later) only render. See `docs/22-web-to-mobile.md`.

**Non-negotiable rules from `docs/31-decisions.md`** that apply to this task:

- A module never touches another module's tables. Only public methods of the owning module.
- No cyclic dependencies between modules.
- Side effects between modules go through **events**, not direct calls.
- Authorisation checks live in the module that owns the data, never in the controller and never in the client.
- Authentication is **implemented by us**, in the `auth` module. See `docs/27-auth.md` — it is binding and detailed. There is no external identity provider.
- The `ADMIN` role can never be obtained through self-registration.
- Weights are always stored in kilograms; units are a display setting only.
- User body weight is stored as a **history of measurements**, never a single field.

---

## 2. SCOPE OF THIS TASK

### In scope — Step 0: skeleton

1. Gradle (Kotlin DSL) or Maven project, Spring Boot 4.1.x, Java 26.
2. `docker-compose.yml` with PostgreSQL, MinIO and Mailpit. **No Keycloak.** Wired to Spring Boot's Docker Compose support so `bootRun` starts them.
3. Spring Modulith set up, with a module-verification test that fails the build on boundary violations.
4. Global error handling returning RFC 9457 `ProblemDetail` with machine-readable error codes.
5. Flyway configured, one schema per module.
6. springdoc-openapi with Swagger UI, including a way to paste a bearer token. **Until the frontend exists, Swagger UI is the only interface** — treat it as a deliverable, not a nicety.
7. Testcontainers-based integration test setup.
8. Virtual threads enabled.

### In scope — Step 0b: the `auth` module

Implement in full per `docs/27-auth.md`. This is now a substantial module, not a configuration detail. Read that document before writing a line.

- Registration, login, logout, logout-everywhere.
- Password hashing with `DelegatingPasswordEncoder`, BCrypt strength 12, minimum length 12, common-password rejection.
- **Access token**: JWT signed **RS256**, 15 minutes, claims exactly as specified in §27.4 — including roles under `realm_access.roles`.
- **JWKS endpoint** at `/.well-known/jwks.json`, publishing an array of keys with `kid`.
- **The application validates its own tokens as an ordinary OAuth2 resource server**, configured via `jwk-set-uri` pointing at itself. This looks redundant and is the entire point: the verifying half must be written as though somebody else issued the token, so it survives a later move to Keycloak untouched.
- **Refresh tokens**: opaque 32 random bytes, stored as a SHA-256 hash, 30 days, **rotated on every use**, reuse of a spent token revokes the whole chain.
- Sessions: list active logins, terminate one or all.
- One-time tokens for email verification, password reset and email change — hashed at rest, single use, TTLs per §27.6.
- Brute-force protection per §27.7. Identical error message for unknown email and wrong password.
- `JwtAuthenticationConverter` mapping `realm_access.roles` into `ROLE_` authorities.
- Emails: **publish events only** (`AccountRegistered`, `PasswordResetRequested`, `EmailChangeRequested`). `notification` does not exist yet, so provide a development listener that logs the verification link, plus a profile-guarded flag that auto-verifies email in development. The flag must be off by default and impossible to enable in production.
- All endpoints from §27.10.

### In scope — Step 1: the `user` module

Implement fully, per `docs/03-account-and-profile.md`:

- User profile: names, birth date, gender, height, experience level, goal, activity level.
- User settings: language, timezone, weight unit, length unit, rest timer sound and vibration.
- **Body weight history**: add a measurement, list measurements, latest weight.
- Trainer profile: about, specialisations, years of experience, education, links, `acceptingClients` toggle. Only for accounts holding the `TRAINER` role.
- Public read model: the minimal projection (id, display name, photo id) that other modules will use to render a person.
- Profile photo: accept a media id. **Do not implement the `media` module** — define the port it will implement and provide a temporary no-op or in-memory adapter.

### Explicitly out of scope

Do not implement, stub, or scaffold: exercises, plans, workouts, coaching, chat, notifications, admin, real media storage, the frontend. Do not create empty packages for them.

---

## 3. TECH STACK

| Concern | Choice |
|---|---|
| Language | Java 26 |
| Framework | Spring Boot 4.1.x, Spring Framework 7 |
| Modularity | Spring Modulith 2.x |
| Persistence | Spring Data JPA, Hibernate 7 |
| Database | PostgreSQL 17 |
| Migrations | Flyway |
| Security | Spring Security, OAuth2 Resource Server (JWT). **We are our own issuer** — see `docs/27-auth.md` |
| JWT / JWKS | Nimbus JOSE + JWT (already on the classpath via Spring Security OAuth2) |
| Validation | Jakarta Bean Validation |
| Boilerplate | Lombok (constrained — see §6.3) |
| Testing | JUnit 5, AssertJ, Testcontainers, Spring Modulith test support |
| API docs | springdoc-openapi |
| Build | Gradle Kotlin DSL (preferred) or Maven |

Notes on Spring Boot 4 that will bite you:

- Jackson 3: packages moved from `com.fasterxml.jackson` to `tools.jackson`. Dates serialise to ISO-8601 by default — keep it that way.
- Spring Framework 7 supports JSpecify null-safety annotations. Mark packages `@NullMarked` and use `@Nullable` explicitly.
- Boot 4 has built-in API versioning support. Use it rather than inventing your own scheme.
- Enable virtual threads: `spring.threads.virtual.enabled=true`.
- Java 26 is within Spring Boot 4.1's supported range (17–26 inclusive). Set the toolchain explicitly in the build file so the build does not silently depend on whatever JDK is on the machine:

```kotlin
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(26)
    }
}
```

- Do not enable preview features. Nothing this project needs requires `--enable-preview`, and preview flags make the build fragile across JDK upgrades.

---

## 4. PROJECT STRUCTURE

```
com.fitness
├── FitnessApplication.java
├── shared/                        ← used by every module, depends on none
│   ├── error/                     ErrorCode, ApiException, ProblemDetail handler
│   ├── validation/                custom constraints and validators
│   ├── domain/                    shared value objects (Weight, Height, ...)
│   └── security/                  CurrentUser, SecurityUtils, JWT role converter
│
└── user/                          ← one package per module
    ├── package-info.java          @ApplicationModule + @NullMarked
    ├── api/                       PUBLIC. Other modules may import ONLY this
    │   ├── UserFacade.java              interface
    │   ├── UserSummary.java             record — public read model
    │   └── event/                       events this module publishes
    ├── web/                       REST controllers, request/response records
    ├── internal/                  PACKAGE-PRIVATE. Nothing outside may import
    │   ├── domain/                      entities, value objects, domain rules
    │   ├── repository/                  Spring Data repositories
    │   ├── service/                     application services
    │   └── mapper/                      entity ↔ DTO conversion
    └── spi/                       ports this module needs others to implement
```

Rules:

- Classes in `internal` are **package-private** wherever the compiler allows it. If another module can import it, the boundary is not real.
- `api` contains only interfaces, records and enums. No Spring annotations beyond what is unavoidable, no JPA entities, no Hibernate types.
- A module's Facade is the single entry point other modules use. One facade per module.
- Register the module with `@ApplicationModule` in `package-info.java` and declare allowed dependencies explicitly.

Flyway migrations:

```
src/main/resources/db/migration/
├── shared/V1__create_schemas.sql
└── user/V1__user_profile.sql, V2__user_settings.sql, ...
```

---

## 5. LAYER RESPONSIBILITIES

| Layer | Does | Never does |
|---|---|---|
| **Controller** (`web`) | Maps HTTP to service calls, declares request/response records, applies `@Valid` | Business logic, authorisation decisions, direct repository access, entity exposure |
| **Application service** (`internal/service`) | Orchestrates a use case, opens transactions, checks authorisation, publishes events | HTTP concerns, SQL, formatting |
| **Domain** (`internal/domain`) | Entities and value objects that protect their own invariants | Spring, HTTP, DTOs, repositories |
| **Repository** (`internal/repository`) | Data access only | Business rules |
| **Facade** (`api`) | Thin, stable, cross-module entry point. Delegates to services | Its own logic |

The controller must be boring. If a controller has an `if` that is not a null check, the logic is in the wrong place.

---

## 6. CODING STANDARDS

### 6.1 Immutability and `final`

- **Every field is `final` unless JPA forces otherwise.** Constructor injection only — never field injection, never `@Autowired` on fields.
- All DTOs, value objects, events and configuration properties are `record`s.
- Local variables are not marked `final` (noise); fields and method parameters that are never reassigned are.
- Collections returned from any public method are unmodifiable. Return `List.copyOf(...)`, never the live collection.
- JPA entities cannot be fully immutable. Make them as closed as possible: private no-args constructor required by JPA, a public constructor or static factory for real creation, no public setters — mutate through intention-revealing methods (`changeHeight(...)`, not `setHeight(...)`).

### 6.2 Records and DTOs

- Separate records for request and response. Never accept or return a JPA entity from a controller.
- Naming: `CreateProfileRequest`, `UpdateProfileRequest`, `ProfileResponse`, `WeightEntryResponse`.
- Validate inside **compact constructors** of value objects so an invalid instance cannot exist:

```java
public record Height(int centimetres) {
    public Height {
        if (centimetres < 50 || centimetres > 300) {
            throw new IllegalArgumentException("height out of range: " + centimetres);
        }
    }
}
```

- Mapping: **write mappers by hand** as static factory methods (`ProfileResponse.from(UserProfile)`) or small dedicated mapper classes. Do not add MapStruct — combining it with Lombok's annotation processor causes ordering problems that are not worth it at this size. Revisit only if mapping becomes genuinely repetitive.

### 6.3 Lombok — allowed and forbidden

**Allowed:**

- `@RequiredArgsConstructor` on Spring beans, combined with `private final` dependencies.
- `@Getter` on entities.
- `@Slf4j` for logging.
- `@Builder` on complex value objects and test fixtures.

**Forbidden:**

- `@Data` anywhere. It generates setters and a broken `equals`/`hashCode`.
- `@Setter` on entities. Use intention-revealing methods instead.
- `@EqualsAndHashCode` and `@ToString` on JPA entities — they trigger lazy loading and break with proxies. Write `equals`/`hashCode` by hand based on the identifier, using `instanceof` pattern matching, and a `toString` that touches no association.
- `@SneakyThrows`. Handle or declare.
- `@Value` on anything that could be a `record`.

### 6.4 Java 26 features to use

Use them where they help, not to show off.

- `record` for every DTO, event and value object.
- **Sealed interfaces + records** for closed result sets, e.g. the outcome of a use case that can succeed or fail in known ways.
- **Pattern matching for `switch`** with exhaustiveness over sealed types and enums — no `default` branch on an enum switch, so adding a constant becomes a compile error.
- **Record patterns** for destructuring.
- `instanceof` pattern matching instead of cast-after-check.
- **Text blocks** for SQL in migrations, test fixtures and JSON in tests.
- **Sequenced collections** (`getFirst()`, `getLast()`, `reversed()`) — natural for ordered data such as weight history.
- `Stream.toList()`, `Optional` in repository return types.
- **Virtual threads** enabled via configuration.
- `var` only where the type is obvious from the right-hand side.

### 6.5 Naming

- Interface names carry no `I` prefix and implementations no `Impl` suffix — name the implementation for what it is (`JpaUserRepository`, `BCryptPasswordHasher`, `RsaJwtIssuer`).
- Booleans read as questions: `acceptingClients`, `hasActiveTrainer`.
- Enums are singular and upper snake case.
- No abbreviations except widely understood ones.

---

## 7. VALIDATION

Three levels, each with a clear job. Do not duplicate a rule across levels.

**Level 1 — request format** (`web`): Bean Validation on request records. `@NotBlank`, `@Size`, `@Past`, `@Min`, `@Max`. Triggered by `@Valid`. Answers "is this request well formed".

**Level 2 — domain invariants** (`internal/domain`): enforced in constructors and mutating methods. Throws domain exceptions. Answers "can this object exist in this state". These rules hold even if the service layer is bypassed.

**Level 3 — business rules** (`internal/service`): rules requiring other data or other modules. Answers "is this operation allowed right now".

**Custom constraints:** write real ones where the rule repeats. At minimum implement:

- `@ValidTimezone` — value must be a known IANA zone id.
- `@ValidLanguageTag` — value must be a well-formed BCP 47 tag.
- `@NotFutureDate` for measurement timestamps.
- `@ReasonableBirthDate` — person is between 10 and 120 years old.

Each is an annotation plus a `ConstraintValidator`, with a message key rather than a hard-coded English string. Use **validation groups** where create and update differ, instead of two near-identical record types.

---

## 8. ERROR HANDLING

- One `@RestControllerAdvice` producing RFC 9457 `ProblemDetail`.
- Every error carries a **stable machine-readable code** in an extension field, e.g. `"code": "USER_PROFILE_NOT_FOUND"`. Clients branch on the code, never on the message. This is required by `docs/22-web-to-mobile.md`.
- Define codes in an `ErrorCode` enum in `shared/error`. Never build a code from a string literal at the throw site.
- Validation failures return 400 with a field-level list: field, rejected value, code, message.
- Authorisation failures return 403 with a generic message. Never leak whether the resource exists.
- Log with correlation: include a request id in the response and in every log line for that request.
- Never expose stack traces, SQL, or internal class names in a response.

---

## 9. PERSISTENCE

- **One schema per module.** The `user` module owns schema `user_data` (avoid the reserved word `user`).
- Identifiers: `UUID` primary keys, generated time-ordered (Hibernate's `@UuidGenerator(style = TIME)`) so index locality is not destroyed.
- No bidirectional associations unless a real use case needs both directions.
- Never `FetchType.EAGER`. Fetch what you need with an explicit query or an entity graph.
- No `CascadeType.REMOVE` across aggregate boundaries.
- Every timestamp is `timestamptz`. Store instants, never local times.
- Weights in kilograms, heights in centimetres, always. Conversion happens at presentation time only.
- Flyway migrations are **immutable once committed**. Change means a new migration.
- Every migration is reviewed for whether it needs an index. Add indexes for every column you filter or sort by.
- Optimistic locking with `@Version` on entities that can be edited concurrently.

---

## 10. SECURITY

- **We issue and we verify, and the two halves must not know about each other.** The issuing half lives in `auth/internal`. The verifying half is a standard resource-server configuration pointed at our own JWKS endpoint. No shared object, no in-process shortcut, no "we already have the claims here so let's skip validation".
- Validate signature, expiry, issuer and audience. All four.
- Write a `JwtAuthenticationConverter` that maps `realm_access.roles` into `ROLE_` authorities.
- Signing keys: RSA 2048. In development, generate once and persist to a file outside the repository; never commit a key. In production, read from environment or a secret store. JWKS always publishes an array with `kid`, even with one key.
- Provide a `CurrentUser` abstraction in `shared/security` exposing the authenticated user id. Controllers and services take it as a parameter or read it from a small helper — do not scatter `SecurityContextHolder` calls through the codebase.
- Authorisation lives in the service layer. Use method security (`@PreAuthorize`) for coarse role checks and explicit code for ownership checks.
- **The user id is our own UUID**, created by `auth` on registration. `user` receives it from the token and never generates its own. The `auth_account` table carries a nullable `external_subject` column, unused for now — it is the seam for a future identity provider.
- `user` creates the profile in reaction to the `AccountRegistered` event, not inside the registration transaction. Registration and profile creation are separate concerns; `auth` must not know that profiles exist.
- Reject any attempt to self-assign `ADMIN`, at the server, regardless of request content. The registration endpoint accepts no role parameter at all.
- Never log passwords, tokens, one-time links or password hashes — including in validation-error output and exception messages.
- CORS configured explicitly for the frontend origin. No wildcard with credentials.

---

## 11. API CONVENTIONS

- All paths under `/api/v1`.
- Resource-oriented, not screen-oriented. `GET /api/v1/me/profile`, not `GET /api/v1/profile-page`. The mobile client will need different compositions of the same data.
- Every collection endpoint is paginated. No endpoint returns an unbounded list.
- Timestamps ISO-8601 with offset.
- `PATCH` for partial updates with explicit semantics for null versus absent; `PUT` only for full replacement.
- Return `201 Created` with a `Location` header on creation.
- OpenAPI documentation generated and reachable at `/swagger-ui.html` in the development profile only.

---

## 12. TESTING

Required, not optional. The build fails without them.

1. **Module verification test** — `ApplicationModules.of(FitnessApplication.class).verify()`. This is what keeps the architecture honest.
2. **Domain unit tests** — no Spring context. Value object invariants, entity state transitions.
3. **Service tests** — mocked repositories, focused on business rules.
4. **Web slice tests** — `@WebMvcTest`, validation and error mapping.
5. **Integration tests** — Testcontainers with real PostgreSQL. At minimum: register, verify email, log in, call a protected endpoint, refresh, create a profile, add a weight measurement, read history back.
6. **Migration test** — Flyway applies cleanly to an empty database.
7. **Security tests — mandatory, this is hand-rolled authentication:**
   - a token with a tampered payload is rejected;
   - an expired token is rejected;
   - a token signed with a different key is rejected;
   - a token with the wrong audience is rejected;
   - **replaying a spent refresh token revokes the whole chain**;
   - after a password change, other sessions stop working;
   - unknown email and wrong password produce byte-identical responses, including timing-insensitive wording;
   - brute-force lockout triggers and releases;
   - a one-time link cannot be used twice;
   - an expired one-time link is rejected;
   - `ADMIN` cannot be obtained through the registration endpoint under any payload.

Test naming: `methodName_condition_expectedResult`. AssertJ assertions. No mocking of types you do not own.

---

## 13. PATTERNS — WHEN AND WHEN NOT

Apply a pattern when there is real variation or a real boundary. **Do not apply a pattern speculatively.** Unjustified abstraction is worse than duplication at this stage.

**Use here:**

- **Facade** — one per module, the public entry point. Genuinely needed: it is how boundaries stay stable.
- **Port and adapter** — for the `media` dependency. Define the interface the `user` module needs; provide a temporary adapter now, the real one later.
- **Domain events** — publish `UserProfileCreated`, `UserProfileDeleted` via Spring Modulith. Required by `docs/21-cross-cutting.md`.
- **Static factory methods** over constructors where the name adds meaning.
- **Specification** — only if profile search genuinely needs composable filters. If it needs one query, write one query.

**Do not use here:**

- Strategy — there is no varying algorithm in this module yet. It will be genuinely needed later in `workout`, where each measurement type computes tonnage and estimated one-rep-max differently. Do not pre-build it.
- Generic base services or repositories, abstract `BaseEntity` hierarchies, reflection-driven mapping.
- CQRS, event sourcing, hexagonal ceremony beyond the single port above.
- A `common`/`util` package as a dumping ground.

---

## 14. DEFINITION OF DONE

- [ ] `docker compose up` starts PostgreSQL, MinIO and Mailpit.
- [ ] The application starts and connects to all of them.
- [ ] Registration → email verification → login → protected call → refresh → logout works end to end through Swagger UI.
- [ ] `/.well-known/jwks.json` returns a key array with `kid`, and the application validates its own tokens through it.
- [ ] `GET /api/v1/me` returns the authenticated user's id, email and roles; returns 401 without a token.
- [ ] Full profile, settings, weight history and trainer profile endpoints work end to end.
- [ ] Flyway migrations apply to an empty database with no manual steps.
- [ ] The Spring Modulith verification test passes.
- [ ] All tests from §12 exist and pass.
- [ ] `README.md` explains how to start the project from a clean checkout in under ten minutes.
- [ ] No `TODO`, no commented-out code, no unused dependencies in the build file.

---

## 15. ANTI-GOALS

Do not, under any circumstances:

- introduce Kafka, message brokers, microservices or a separate API gateway;
- add Keycloak or Spring Authorization Server — the decision is to hand-roll, and the migration path is documented;
- sign tokens with HS256 or any shared secret;
- put the profile into the token;
- make the access token long-lived to avoid implementing refresh;
- shortcut token validation because the issuing code is in the same process;
- create packages or classes for modules outside this task's scope;
- put business logic in controllers or in the frontend;
- expose JPA entities through the API;
- store passwords, or handle them in any way;
- use field injection or `@Autowired` on fields;
- add a caching layer, a rate limiter, or metrics dashboards before they are needed;
- generate hundreds of lines of configuration "for later";
- write a class whose only purpose is to be extended by something that does not exist yet.

---

## 16. BEFORE YOU START

If any of the following is unclear after reading `docs/`, **ask instead of assuming**:

- the exact split between what `auth` stores and what `user` stores;
- whether a field belongs to the profile or to settings;
- how the trainer profile relates to the user profile (one table or two);
- anything where two documents appear to contradict each other — report the contradiction rather than picking a side silently.

When you finish, produce a short written summary of: the decisions you made that were not dictated by the documentation, anything in the documentation you found ambiguous, and the conventions later modules should copy.
