# Phase 2 — repair report

**17 August 2026. Branch `claude/project-docs-review-00ebbe`, seven commits on top of `6f0e75b`.**

---

## 1. The premise had to be corrected first

Phase 1 was run against a backend where all thirteen tasks were done. **This repository is at stage
eight of thirteen.** Built: skeleton, `auth`, `user`, `exercise`, `plan`, `workout` + metrics,
configuration, `coaching`. There is no `chat`, `media`, `notification` or `admin` package, and
prompts 49–53 were never run. All three worktrees sit on the same commit.

That splits the authorised list in two, and it is why the counts below differ from Phase 1's. The
good news is that everything in priority order 1–3 applies here; everything that does not apply sits
in priorities 4–6.

---

## 2. The headline finding: the application did not start

Getting Docker working — which you asked for — mattered far more than the six UNCLEAR items. The
first test that boots the Spring context found that **the application could not start at all**, for
five independent reasons. Each one hid the next.

| # | Fault | Effect |
|---|---|---|
| 1 | `plan` and `workout` both declare a `CoachingAdapter`; scanning derives the same bean name | `ConflictingBeanDefinitionException` before anything else |
| 2 | `JpaSeedExerciseWriter` is `final` but carries `@Transactional` | no proxy can be created |
| 3 | Only `flyway-core` was declared, not Boot 4's `spring-boot-flyway` | **Flyway never ran**; no schema was ever created |
| 4 | Modulith 2.1's own `FlywayMigrationStrategy` replaced Boot's | module migrations still unapplied |
| 5 | `citext` was created in `platform_data`, so the type reports schema-qualified | Hibernate schema validation refuses to start |

Fault 3 explains the rest of the project's history: **`spring.flyway.*` was inert,
`ModuleMigrationCallback` never received `AFTER_MIGRATE`, and no module table was ever created.**
With `ddl-auto: validate`, the application cannot come up against an empty database. It is also why
the integration suites named in docs/34 "have never run" — they could not.

Nothing caught any of it because not one test started the full context.

Fixed in `98f982e` and `db6ce2b`. The application now starts, migrates and validates.

---

## 3. Docker

**Docker works.** It is installed but its service starts manually and needs elevation; launching
Docker Desktop itself brings it up in about two minutes. It stopped once mid-session and the
integration tests skipped cleanly rather than failing, then passed on restart.

The six Docker-gated items are therefore no longer guesses. **386 tests, 13 of them integration
tests against a real PostgreSQL 17 container, 2 failures — both pre-existing** (section 7).

---

## 4. What landed

| Commit | Item |
|---|---|
| `ba42f4b` | #18 — docs/ reconciled with the amended set |
| `98f982e` | (not on the list) the application context starts again |
| `db6ce2b` | #2 → #1 → #3 → #4 — the deletion chain, with the integration test as the deliverable |
| `b2acc80` | #17 — one `PageResponse`, in `shared` |
| `f022070` | #5 — trainer directory search |
| `2b0b0c4` | #8 — three events plus the relocated inactivity job |
| `91fe344` | #9 (the part that exists here) — personal records paginated |

### The deletion chain

All four parts were missing. Both event records existed in `auth/api/event` and **neither was ever
published**; there was no endpoint; there was no job; only `user` had a handler.

`DELETE /api/v1/auth/account` returns 202 with the date the data goes, revokes every session and
publishes `AccountDeletionRequested`. A daily job publishes `AccountDeleted` after thirty days,
idempotently. Handlers added to `plan`, `workout` and `exercise` — **three, not four**; the fourth in
the Phase 1 report was presumably `chat` or `media`.

The deliverable is `AccountDeletionIntegrationTest`: it deletes a real account, then goes looking for
leftovers in every schema. Five cases, including that the *request* destroys nothing.

### The exercise half is the subtle one

docs/21 §21.1 says unused personal exercises are deleted and used ones kept with an author-deleted
mark. Which applies is only partly answerable from `exercise`: `ExerciseUsagePort` covers recorded
sessions only, and use in a *programme* is invisible from below `plan` — it arrives as a refused
delete from the foreign key. Both outcomes are handled, each exercise in its own transaction.

Two traps worth recording. Catching the constraint violation *inside* the `REQUIRES_NEW` method
still leaves it rollback-only, so the commit throws `UnexpectedRollbackException` and takes the whole
cleanup with it — the exception has to escape and be caught outside. And favourites deleted in the
outer transaction are invisible to the inner one, so they must be committed first or every delete is
refused.

---

## 5. Decisions the documentation did not make

1. **`auth` keeps the account row on final deletion**, status `DELETED`, email intact. docs/14 §14.1
   makes `DELETED` a state rather than a removal, so the row stays — but that means **the address is
   reserved forever and the person can never register again**. Scrubbing it is a product decision and
   I did not take it.
2. **Only an `ACTIVE` account may request deletion.** docs/14 §14.1 lists no other transition, so a
   `PENDING_VERIFICATION` account cannot delete itself. Faithful to the document; arguably wrong.
3. **Cancelling a deletion is not implemented.** docs/03 §3.2 routes it through an administrator and
   prompt 53 puts the endpoint in `admin`, which does not exist.
4. **`RequestedBy` moved to `coaching/api`** so the request event can carry it, matching
   `RelationStatus` which was already there.
5. **`CoachingFacade.activeRelations()` added** — a sweep cannot start from a trainer it does not
   know about, and every existing method takes an identifier the caller must already have.
6. **`ClientInactive` carries `detectedOn`** so a daily job yields one notification per client per
   day rather than one every morning for the same silence.
7. **Modulith's Flyway strategy switched off** rather than adopting it and deleting
   `ModuleMigrationCallback`. One mechanism or the other; the callback is this project's.

---

## 6. Found along the way, not on the list

- **`@ApplicationModuleListener` is asynchronous here.** Listeners run on `task-N` threads. Anything
  asserting on their effects must wait; a test that does not will be flaky rather than wrong.
- **Two clocks write the same row.** `coaching_relation.created_at` comes from the database default
  while `ended_at` is written from the application `Clock`, and a check constraint orders them. An
  8-second container clock skew was enough to make the write fail — a real, if rare, production
  failure mode.
- **The user profile is provisioned lazily on first access, not by an `AccountRegistered` listener.**
  docs/27 §27.10 and the docs/34 checklist both say the event. That checklist item is PARTIAL.
- **`ExerciseUsagePort` answers only for sessions**, so `exercise` cannot distinguish "unused" from
  "used in a programme" except by attempting the delete. Making it a composite that both modules
  contribute to belongs to `exercise` and is still undone.

---

## 7. The two pre-existing test failures

Both fail on clean `master` at `6f0e75b` with none of these changes. Diagnosed, not fixed — neither
is on the authorised list.

- **`AccessTokenValidationTest`** — the fixture pins issuance at `2026-08-15T10:00:00Z` while the
  decoder validates against the real system clock. It passed only in the days around that date and
  **will now fail every day**. It needs the decoder on the same fixed clock.
- **`KeyboardLayoutVariantsTest`** — the fixture is wrong, not the code. Ukrainian «лежачи» typed on
  an English layout is `kt;fxb`, not `ktkfxb`; the implementation faithfully produces «лелачи» from
  the input it is given.

---

## 8. Not done, and why

| # | Status |
|---|---|
| 6, 7 | Network calls in transactions — **cannot reproduce here.** No mail or storage client exists in `src/main`; the only HTTP client is the one-off catalogue seed reader |
| 9 | Half done. `GET /conversations` belongs to `chat`. The instance that does exist here, `GET /me/records`, is now paginated |
| 11 | Specialisation *management* is an administrator function (docs/13 §13.1, prompt 53). Reading them already worked |
| 13 | Video duration — `media` |
| 14 | Class-level `@PreAuthorize` — names `media` and `notification`; only `user` exists |
| 15 | Digest N+1 — `notification` |
| 16 | **Cannot reproduce.** A scan for packages holding only a `package-info.java` found none |

---

## 9. Worth deciding before Phase 3

1. Does `auth` scrub the email on final deletion, or is an address burned forever?
2. Should an unverified account be able to delete itself?
3. Are the two pre-existing test failures mine to fix?
4. When prompt 52 runs, `notification` will need idempotency keys from these events.
   `ClientInactive` already carries `detectedOn` for that; the others may need the same.
