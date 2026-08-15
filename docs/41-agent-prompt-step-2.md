# Agent Prompt — Step 2 (`exercise` module)

> Give this to the agent together with the `docs/` folder and the existing codebase.
> Prerequisite: Step 0 and Step 1 are complete and merged.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. Step 0 (skeleton) and Step 1 (`user` module) are done. You are now implementing the **`exercise` module** — the exercise catalogue.

The `user` module is the reference implementation. **Follow its conventions exactly.** Where this prompt is silent, look at how `user` did it and do the same. Consistency across modules matters more than any local improvement.

---

## 1. READ FIRST

- `docs/04-exercise-catalog.md` — the full specification of this module. This is your primary source.
- `docs/20-architecture.md` §20.2 (the `exercise` card) and §20.3 (boundary rules).
- `docs/23-data-model.md` §23.2 — the target schema.
- `docs/14-object-states.md` §14.6 and §14.7 — exercise and submission lifecycles.
- `docs/31-decisions.md` — items 21, 22 apply directly.

The module's place in the architecture:

```
exercise  (level 2)  →  depends only on: media
```

It depends on almost nothing and almost everything will depend on it. Keep it clean.

**It must never** know who performed an exercise, how many times, or in which programme. If you find yourself wanting a reference to `plan` or `workout`, stop — the dependency goes the other way.

---

## 2. SCOPE

### In scope

1. **Exercise entity and catalogue** — common exercises (admin-owned) and personal exercises (user-owned).
2. **Classification**:
   - Reference tables, admin-managed, extendable without code changes: muscle groups, equipment.
   - Fixed enums, code-owned because they drive behaviour: measurement type, character, movement type, difficulty, laterality.
3. **Exercise card content**: technique description, common mistakes, image reference, secondary muscles, equipment, alternatives.
4. **External instructional video links** — YouTube and Vimeo only, with provider detection and video key extraction. See §5, this is the most interesting part of the module.
5. **Search and filtering** with pagination: by name substring, muscle group, equipment (multi-select), character, difficulty, own-only, favourites-only.
6. **Favourites** — a private per-user marker.
7. **Create / edit / hide personal exercises.**
8. **Submissions**: a user proposes their personal exercise for the common catalogue; an admin accepts or rejects.
9. **Logical deletion**: hiding, never physical deletion when the exercise is referenced. Since `plan` and `workout` do not exist yet, expose a port (`ExerciseUsagePort`) that answers "is this exercise used anywhere"; provide a temporary implementation returning `false` and wire it properly later.
10. **Translations** — see §6.
11. **Seed loader** — import the open dataset, idempotent.
12. **Public API for other modules** — the facade.

### Out of scope

Do not touch or scaffold: `plan`, `workout`, `coaching`, `chat`, `notification`, `admin`, the frontend. Do not implement real media storage — keep using the port introduced in Step 1.

---

## 3. PUBLIC API — what other modules will need

This is the contract every later module depends on. Design it before writing anything else, and keep it minimal — everything you expose here becomes permanent.

```java
public interface ExerciseFacade {

    Optional<ExerciseSummary> findById(UUID exerciseId);

    /** Bulk lookup — plan and workout will render dozens of exercises at once.
     *  Never let callers loop over findById. */
    Map<UUID, ExerciseSummary> findAllById(Collection<UUID> exerciseIds);

    /** Validates that an exercise exists, is visible to this user,
     *  and is not hidden. Used by `plan` when adding to a programme. */
    boolean isUsableBy(UUID exerciseId, UUID userId);
}
```

`ExerciseSummary` is a record carrying only what other modules render: id, name, primary muscle group name, measurement type, image media id, hidden flag. **Not** the description, mistakes, videos or alternatives — those belong to the card, which callers fetch explicitly.

Rationale for `findAllById`: `workout` will render a whole session at once. Without a bulk method the caller writes a loop and you get the N+1 problem across a module boundary, which is much harder to spot than inside one repository.

---

## 4. VALIDATION — this is the heart of this task

The `user` module had simple field validation. This module needs the full three-level approach from `docs/04`, plus real cross-field rules. Do it properly here, because `plan` and `workout` will copy it.

### 4.1 Custom constraint annotations to implement

All of these live in `shared/validation` if reusable, or `exercise/web/validation` if specific to this module. Each is an annotation plus a `ConstraintValidator`, with a **message key**, never a hard-coded English string.

| Annotation | Level | Rule |
|---|---|---|
| `@InstructionalVideoUrl` | field | URL host is on the whitelist (`youtube.com`, `youtu.be`, `vimeo.com`), the URL is well formed, and a video key can be extracted from it |
| `@ValidExerciseName` | field | Trimmed length 2–120, not blank, no control characters, collapses repeated whitespace |
| `@SafeRichText` | field | Length within limit, no HTML tags, no script content. Reusable — put it in `shared` |
| `@KnownMuscleGroup` | field | The referenced id exists in the reference table and is active. Validator queries the repository |
| `@KnownEquipment` | field | Same for equipment ids, applied to the whole collection |
| `@ConsistentMeasurement` | **class-level** | Cross-field: the measurement type must be compatible with the rest of the definition. See below |
| `@NoDuplicateIds` | field | A collection of ids contains no repeats. Reusable — put it in `shared` |
| `@StartOffsetWithinVideo` | **class-level** | On the video link record: `startSeconds` may only be present if a URL is present, and must be ≥ 0 |

### 4.2 The class-level constraint — the one that matters

`@ConsistentMeasurement` is applied to `CreateExerciseRequest` and `UpdateExerciseRequest` and checks combinations that no single field can validate alone:

- `measurementType = REPS_ONLY` and equipment includes `BARBELL` or `DUMBBELL` → reject: a weighted movement cannot be reps-only.
- `measurementType = DISTANCE_TIME` and `character = ISOLATION` → reject.
- `laterality = UNILATERAL` and `movementType = CARDIO` → reject.

Implement it as a real `ConstraintValidator<ConsistentMeasurement, Object>` that reports the violation **against the specific offending field**, not against the whole object — use `ConstraintValidatorContext` to build the property node. A class-level constraint that reports "the object is invalid" is useless to a client.

### 4.3 Validation groups

Create and update differ: on create the measurement type is required, on update it is immutable and must be absent or unchanged. Use **validation groups** (`OnCreate`, `OnUpdate`) rather than two near-identical record types.

### 4.4 Domain invariants

Independent of any request, enforced in the domain layer so they hold even if the service is bypassed:

- A common exercise has no owner; a personal exercise always has one. Both states are enforced in the constructor.
- Measurement type cannot change once the exercise has been used (`ExerciseUsagePort`).
- An exercise cannot be its own alternative, and the alternatives list has no duplicates.
- Hiding an unused personal exercise is allowed; deleting a used one is not — the domain method throws, the service does not silently branch.

---

## 5. VIDEO LINKS — where a pattern is genuinely justified

In Step 1 I told you not to invent patterns. Here one is warranted, and it is worth being explicit about why: **there is real variation with a stable, closed set of cases.**

YouTube and Vimeo express video identity in different URL shapes:

```
https://www.youtube.com/watch?v=KEY
https://youtu.be/KEY
https://www.youtube.com/embed/KEY
https://vimeo.com/123456789
https://player.vimeo.com/video/123456789
```

Implement:

```java
public sealed interface VideoUrlParser permits YouTubeUrlParser, VimeoUrlParser {
    boolean supports(URI uri);
    VideoReference parse(URI uri);   // provider + key + optional start offset
}
```

- A `sealed` interface, because the set of providers is closed and adding one should be a deliberate act.
- Each parser is a Spring bean; a small resolver picks the first that supports the URI.
- The resolver is used by both the `@InstructionalVideoUrl` validator and the service that persists the link — **the same code path**, so validation and persistence can never disagree.
- **Store the extracted provider and key**, not just the raw URL. The client builds the player from provider + key. Parsing a URL string at render time on every request is wrong.
- Keep the original URL too, for traceability.

Do **not** call the YouTube or Vimeo API to check that the video exists. `docs/04` §4.4 explicitly says the system is not obliged to verify availability; a dead link degrades the card, it does not break it.

---

## 6. TRANSLATIONS — decide now, not later

`docs/04` §4.8 anticipates that the seeded dataset is in English and will be translated gradually. The `user` module already stores a language preference.

Implement a translation table now:

```
exercise_translation (exercise_id, language_tag, name, description, common_mistakes)
```

Read model: look up the requested language, **fall back to the base fields** on the exercise row when no translation exists. Never return an empty name.

Reason for doing this now rather than later: it is a data-structure decision, not speculative abstraction. Adding it after `plan` and `workout` reference exercises means a migration plus changes to every read path. The cost now is one table and one fallback in the mapper.

Search must work against both the base name and the translation for the requested language.

---

## 7. SEARCH — where `Specification` is justified

Filters are genuinely composable: any subset of muscle group, equipment set, character, difficulty, owner scope and favourites may be present. This is the case JPA `Specification` exists for.

- Build small, named, single-purpose specifications (`hasMuscleGroup`, `hasAnyEquipment`, `visibleTo`, `notHidden`, `nameContains`) and compose them.
- `notHidden` and `visibleTo` are applied **always**, in the repository layer, not by the caller. A caller must not be able to forget them and leak another user's personal exercises.
- Sorting per `docs/04` §4.5: exercises the user has performed first, then common by popularity, then the rest. Popularity data does not exist yet — leave a clearly marked single sort expression to extend later, do not build a scoring framework.
- Every list endpoint is paginated. No exceptions.

---

## 8. LOMBOK — same rules, applied consistently

Repeating the Step 1 rules because this is where drift starts.

**Use:**

- `@RequiredArgsConstructor` on every Spring bean, with `private final` dependencies. No `@Autowired`, ever, on fields or constructors.
- `@Getter` on entities.
- `@Slf4j` for logging.
- `@Builder` on the seed-loader intermediate types and on test fixtures, where objects have many optional fields.

**Do not use:**

- `@Data` — generates setters and a broken `equals`/`hashCode`.
- `@Setter` on entities. Mutate through intention-revealing methods: `rename(...)`, `hide()`, `attachVideo(...)`, `replaceEquipment(...)`. Never `setName(...)`.
- `@EqualsAndHashCode` / `@ToString` on JPA entities — they trigger lazy loading and break with Hibernate proxies. Hand-write `equals`/`hashCode` on the identifier using `instanceof` pattern matching, and a `toString` that touches no association.
- `@SneakyThrows`, `@Value`, `@AllArgsConstructor` on entities.

**Never on records.** Records need no Lombok. If you reach for Lombok on a record, the type is wrong.

---

## 9. DTOs

- Every request and response is a `record`. No entity ever crosses the controller boundary.
- Two response shapes, deliberately different:
  - `ExerciseListItem` — for search results. Small: id, name, muscle group, equipment, image id, favourite flag.
  - `ExerciseCard` — for the detail view. Everything, including description, mistakes, videos, alternatives.
  Do not serve the heavy shape from the list endpoint "because it is simpler". A search returning 50 full cards with descriptions is the kind of thing that is fine on your laptop and terrible on mobile data.
- Nested records for nested data: `VideoLinkResponse`, `MuscleGroupResponse`, `EquipmentResponse`.
- Mapping by hand, as in Step 1 — static factory methods or a small dedicated mapper class. Still no MapStruct.
- Value objects with compact-constructor validation for anything with rules of its own (`VideoReference`, `ExerciseName`).

---

## 10. JAVA 26 FEATURES — use where they earn their place

- `record` for all DTOs, events and value objects.
- `sealed interface` + records for the video parser (§5) and for the outcome of a submission review (`Accepted` / `Rejected(reason)`).
- **Pattern matching for `switch`** over `MeasurementType` with **no `default` branch**, so adding a measurement type becomes a compile error rather than a silent fallthrough. This matters: `plan` and `workout` will switch on the same enum.
- Record patterns for destructuring parse results.
- Text blocks for the seed-mapping table and for JSON in tests.
- Sequenced collections for ordered video links and alternatives (`getFirst()`, `reversed()`).
- `Optional` returns from repositories; `Stream.toList()`.

---

## 11. SEED LOADER

- Source: [free-exercise-db](https://github.com/yuhonas/free-exercise-db) — roughly 800 exercises, public domain, JSON plus images.
- Run once on an empty catalogue. **Idempotent**: re-running must not duplicate rows. Key on a stable external identifier stored on the exercise row.
- Mapping table from the dataset's muscle and equipment names to our reference tables. Keep it in a resource file, not in code.
- Measurement type derivation per `docs/04` §4.8: bodyweight movements → `REPS_ONLY`; planks and hangs → `TIME`; everything else → `WEIGHT_REPS`.
- Unmapped values must **fail loudly with a report**, not silently default. A silent default here means 80 exercises with the wrong measurement type discovered six months later.
- Images uploaded through the media port.
- Runs as an explicit command or profile-guarded runner, never automatically in production.

---

## 12. TESTING

Everything from Step 1, plus what is specific here:

1. **Module verification** — the Modulith test still passes; `exercise` depends on `media` only.
2. **Video parser tests** — a table-driven test over every URL shape listed in §5, plus malformed input, plus hosts that must be rejected.
3. **Custom validator tests** — each annotation tested directly against valid and invalid inputs, including the class-level ones. Assert the violation is reported **on the right property path**.
4. **Specification tests** — against a real database via Testcontainers, verifying that `visibleTo` and `notHidden` are never bypassed. Include a test that another user's personal exercise cannot be found by any filter combination.
5. **Domain tests** — hiding, alternatives, the immutability of measurement type.
6. **Seed loader test** — running twice produces the same row count.
7. **Translation fallback test** — requesting a language with no translation returns the base name, never null or empty.

---

## 13. DEFINITION OF DONE

- [ ] Migrations create the `exercise` schema with all tables from `docs/23-data-model.md` §23.2, plus the translation table.
- [ ] Search works with every filter combination, paginated, never leaking another user's personal exercises.
- [ ] Exercise card returns description, mistakes, image, videos and alternatives.
- [ ] A user can create, edit and hide a personal exercise, and submit it to the common catalogue.
- [ ] Video links are parsed, stored as provider + key, and rejected for any host outside the whitelist.
- [ ] Translations resolve with fallback.
- [ ] Seed loader imports the dataset and is idempotent.
- [ ] `ExerciseFacade` exposes exactly the three methods in §3 and nothing more.
- [ ] All tests from §12 pass. Modulith verification passes.
- [ ] No new dependency added to the build file without stating why.

---

## 14. ANTI-GOALS

- No reference to `plan`, `workout` or any module above level 2.
- No caching layer. The catalogue is read-heavy and will want caching eventually, but not before there is a measurement. Note where it would go; do not add it.
- No full-text search engine. PostgreSQL's built-in text search is more than enough for 800 rows.
- No generic `BaseEntity`, no abstract catalogue framework, no plugin system for categories.
- No calls to external video APIs.
- No `default` branch on switches over our own enums.
- Do not "improve" conventions established in Step 1. If something there is genuinely wrong, say so and wait — do not diverge silently.

---

## 15. ON FINISHING

Report:

1. Decisions you made that the documentation did not dictate.
2. Anything in `docs/` that was ambiguous or contradictory.
3. Any place where you were tempted to depend on a module above level 2 — that is a signal the boundary is wrong and I need to know.
4. The list of conventions this module adds to the reference set, for `plan` to follow next.
