# Step 2 review and fixes

Review of the `exercise` module against `docs/41-agent-prompt-step-2.md`, plus the
changes applied on top of it.

## Verdict

Prompt 41 is implemented in full. Every Definition of Done item is covered by code
and tests, and the anti-goals hold: no reference to `plan`/`workout`, no caching
layer, no `@Data`/`@Setter`/`@Autowired`, no `default` branch on switches over our
own enums, no calls to external video APIs.

One defect prevented the application from starting. It is fixed here.

## Fixed: colliding migration versions

`spring.flyway.locations` was `classpath:db/migration`, and Flyway scans that
location recursively. `__root`, `user` and `exercise` each restart their numbering
at `V1`, so Flyway aborted with *Found more than one migration with version 1*
before the context could start. It went unnoticed because every test that boots the
context requires Docker and is skipped without it.

The fix keeps the module-per-history-table convention already asserted by
`PostgreSqlMigrationIntegrationTest`:

- `spring.flyway.locations: classpath:db/migration/__root`;
- `com.fitness.configuration.ModuleMigrationCallback` — an `AFTER_MIGRATE` Flyway
  callback that applies `user` and `exercise` from their own folders into
  `flyway_schema_history_user` and `flyway_schema_history_exercise`
  (`baselineOnMigrate`, baseline version `0`). It runs inside the Flyway
  initializer, therefore before the `ddl-auto: validate` EntityManagerFactory;
- `ModuleMigrationLayoutTest` — a Docker-free regression test: the root instance is
  limited to `__root`, every module folder is declared in the callback, and
  versions are unique inside each folder.

## Fixed: mutation responses ignored the request locale

`GET` endpoints resolve the catalogue language from `Accept-Language`, but
`PUT /exercises/{id}`, hide, restore and the administrator equivalents built the
response card with a hard-coded `"en"`. A client sending `Accept-Language: uk` got
Ukrainian names on read and English names on write. The language tag is now
threaded from the controller into `ExerciseCatalogService` and
`ExerciseAdminService`; `upsertTranslation` keeps using the translated language,
as before.

## Fixed: minor cleanups

- `@RequiredArgsConstructor` removed from `YouTubeUrlParser`, `VimeoUrlParser` and
  `TemporaryExerciseUsageAdapter` — none of them has fields.
- `Exercise.copyAsCommon` derived the video order with `videoLinks.indexOf(video)`
  inside a stream; it now uses an explicit index.

## Verification

The migrations were applied to a real PostgreSQL instance and create the expected
schema: ten active muscle groups, twelve equipment rows, all indexes including the
two `pg_trgm` ones, and no problem with the `character` column name. Compilation
and the test suite must be run locally (`gradlew check`); the review environment
had no access to Maven Central or a JDK 26 toolchain.
