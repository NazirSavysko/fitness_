# Step 2 implementation decisions

This log records implementation choices for the `exercise` module. The product
documents and the agent prompt are preserved unchanged.

## Seed import

- The repository does not contain the full free-exercise-db export or its roughly
  800 images. The importer accepts a path to an external checkout or JSON file;
  only a deliberately small test fixture is checked in.
- Import is an explicit, profile-guarded operation. It never runs during a normal
  local or production startup. The `exercise-seed` profile requires a source path
  and prints a structured completion report.
- `external_id` from free-exercise-db is the idempotency key. Re-running the loader
  upserts the same catalogue rows and reports created, updated and unchanged rows
  separately instead of creating duplicates.
- The mapping table is a classpath properties resource. Source labels are
  normalized only for case and surrounding/repeated whitespace; an unknown muscle,
  equipment, level or mechanic value aborts the complete import with a row-by-row
  report. There is no catch-all mapping.
- All rows are validated in a preflight pass before database writes or image
  imports begin. This avoids a partially imported catalogue when the dataset gains
  a previously unseen category.
- The first listed source image is imported through `ExerciseMediaPort`. Missing
  images are fatal by default and can only be tolerated with an explicit seed
  option. The port treats `stableExternalId` as an idempotency key: repeated imports
  return the same logical media identifier and must not create duplicate blobs. The
  real media implementation remains out of scope.
- Seeded English fields remain the base exercise fields. Translation rows are not
  fabricated during import; normal read fallback therefore returns the source
  English name until a translation exists.
- `SeedSourceReader` owns one JDK `HttpClient` configured with the importer's fixed
  redirect and timeout policy. It is implementation state rather than an injected
  application dependency; the Spring bean still follows the required Lombok
  constructor convention for any constructor-managed fields.

## Catalogue and API

- Lombok is compile-time-only and pinned to 1.18.46. This is an intentional
  exception to Boot-managed dependency versions because the annotation processor
  must explicitly support the Java 26 compiler used by the project.
- Reference data uses stable codes in addition to display names. Seed mappings and
  cross-field validation bind to codes rather than localized display text.
- The documentation describes technique text as having markup while the Step 2
  prompt requires `@SafeRichText` to reject HTML tags. Step 2 treats the field as
  safe plain text/Markdown-like text and rejects raw HTML.
- The current `media` module has not been implemented. `ExerciseMediaPort` is the
  module boundary and local/test uses a deterministic temporary adapter; production
  still requires the future media adapter.
- Performed-first and popularity ordering cannot be calculated without `workout`.
  The repository keeps one explicit ordering location for those future signals and
  otherwise provides deterministic catalogue ordering.
- The product data-model sketch lists `specialization` beside the exercise
  reference tables, but Step 1 already owns trainer specializations in `user_data`.
  Step 2 does not duplicate that table in `exercise_data`; doing so would either
  create two sources of truth or introduce the forbidden `user -> exercise`
  dependency.
- Although the conceptual dependency map says `exercise -> media`, a `media` module
  does not exist yet. Step 2 therefore defines the consumer-owned `exercise::spi`
  boundary and a local/test adapter. HTTP authorization and common RFC 9457 errors
  still require the already established technical `auth::api` and `shared::error`
  interfaces.
- The update HTTP contract does not accept a new measurement type: the value is
  absent/unchanged at that boundary. The domain still models the documented rule
  precisely for trusted internal callers: a change is possible before first use
  and is always rejected after `ExerciseUsagePort` reports use.
- The requested catalogue language comes from the standard request locale
  (`Accept-Language`), not by reading `user_settings`. This preserves the module
  boundary by avoiding an `exercise -> user` dependency; English base fields remain
  the guaranteed fallback when that locale has no translation.
- When both a supported video URL contains a `t`/`start` hint and the request sends
  `startSeconds`, the explicit request value wins. Provider/key parsing still uses
  the single shared resolver.
- A pending submission refers to the author's live personal exercise rather than a
  copied snapshot. Step 2 does not lock the exercise while review is pending; an
  accepted common exercise is copied from its state at review time. Snapshotting
  would require an additional documented data model and lifecycle rule.

## Verification

- Spring Boot 4's focused `spring-boot-starter-webmvc-test` is the only new test
  dependency. It supplies the MVC slice annotations used to verify the Step 2 HTTP
  contract; the general test starter no longer carries that focused module.
- Exercise migrations use their own Flyway history table while sharing the
  `platform_data` migration registry, matching the module-aware Step 1 convention.
- PostgreSQL integration coverage verifies schema objects, constraints and indexes,
  private-exercise visibility, translation fallback and importing the fixture
  twice. Docker-dependent tests remain automatically skipped when no daemon is
  available.
