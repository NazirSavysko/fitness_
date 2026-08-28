# `admin` implementation decisions

Step 11 of docs/30, built from the prompt in docs/53. The last backend task.

## Where the administrative endpoints live

Not all of them are in this module, and that is deliberate. docs/20 §20.3 rule 1
says a module owns its own tables, and `admin` sits at level 8 where nothing may
call it. So:

- accounts, the audit log and the metrics page are here;
- the common catalogue, the exercise submissions and the muscle-group and
  equipment reference data are administered by `exercise`, which already had those
  endpoints under `/api/v1/admin/…`;
- trainer specialisations are administered by `user`, added in this task to match.

## How "every action is logged" is actually guaranteed

Two mechanisms, because one of them cannot cover everything:

1. This module's own services call `AdminAuditLog.record` **inside the transaction
   that makes the change** (`Propagation.MANDATORY`). If the action succeeds the
   entry exists; if the entry cannot be written the action does not happen. That is
   what docs/53 §7 asks for, and it covers blocking — the action where the reason
   matters most.
2. `AdminAuditInterceptor` sits in front of every mutating request under
   `/api/*/admin/**`, whichever module serves it, and writes an entry unless one
   was already written during that request. This is what covers the catalogue and
   the specialisations, which cannot call upwards into this module.

`AdminAuditCoverageTest` is the architecture test docs/53 §7 requires: it scans
every `@RestController` in the application for mutating handlers mapped under
`/admin` and asserts each one falls inside the interceptor's path pattern.

The honest weakness: an entry written by the interceptor lands **after** the
action's transaction has committed, so a database failure in between would lose
the entry rather than the action. Entries written by this module's own services do
not have that gap.

For interceptor-written entries the `action` column holds the request signature —
`POST /api/{version}/admin/exercises/{exerciseId}/hide` — rather than a name from
a mapping table. A table would have to be extended whenever an endpoint is added,
and the whole point of the interceptor is that nothing has to be remembered.

## Anonymising the log without updating it

docs/13 §13.3 makes the log append-only and docs/21 §21.1 says entries survive the
deletion of the account they refer to, "anonymised". Those two would contradict
each other if anonymising meant an `UPDATE`.

It does not, because the log stores **only identifiers** — no name, no address, no
content. When `auth` erases the account, the identifier stops resolving to a
person, and what remains is already the anonymised reference the document asks to
keep. Nothing has to be rewritten, and nothing can be.

Append-only is enforced in the database by a trigger as well as a `REVOKE`. The
`REVOKE` alone would not hold: the application connects as the owner of its own
schema, and an owner keeps its privileges. `AdminActionLogAppendOnlyIntegrationTest`
asserts `UPDATE`, `DELETE` and `TRUNCATE` all fail.

## Filters are specifications, not `:param IS NULL`

Both the account list and the audit log were first written as one query per screen with a
`(:param IS NULL OR column = :param)` guard per filter. Against a real PostgreSQL that does not
work: a filter nobody supplied binds a null with no inferable type, and the statement dies with
`could not determine data type of parameter $7` — or, for the address, with
`operator does not exist: citext ~~ bytea`. The whole list fails unless every filter is supplied at
once, which is the opposite of optional.

Both now build a `Specification`, like `ExerciseSpecifications` already did. A filter nobody asked
for contributes no predicate and never reaches the SQL. The same reasoning removed the nullable
date from `WorkoutSessionRepository.countAll`, which is now two methods.

Wildcards a person types are escaped on both halves of the account search — the address in
`AccountSpecifications` and the name in `JpaUserFacade`. Escaping one and not the other still let a
search for `%` return every account, by way of the name half.

## Deviation from docs/23 §23.9

`ip_address` is `VARCHAR(45)` rather than `inet`. Hibernate has no mapping for the
PostgreSQL network types, and a column the ORM cannot read is a column the log
screen cannot show. `auth_session.ip_address` was already stored this way.

## Facades extended, and why

Every number on the metrics page is an aggregate over another module's tables, and
docs/53 §8 says an aggregate is answered by the module that owns the rows. So:

| Facade | Added | Why |
|---|---|---|
| `AuthFacade` | `findAccount`, `searchAccounts`, `statistics`, `cancelDeletion` | the account list, the card, the account counts, and the transition docs/03 §3.2 gives to an administrator |
| `WorkoutFacade` | `countWorkoutsOf`, `countWorkouts` | the session count on the card and on the metrics page — a **number**, because a list would be the leak docs/13 §13.2 forbids |
| `CoachingFacade` | `countActiveRelations` | live collaborations on the metrics page |
| `ExerciseFacade` | `countCommonExercises`, `countPendingSubmissions` | catalogue size and the review queue |
| `UserFacade` | `findIdsByNameContaining` | the name half of the account search, resolved to identifiers in `user` and filtered in `auth`, so neither module reads the other's tables |

`MediaFacade.storageTotals` already existed for this page.

## Not built

Impersonation, in any form. No endpoint, no flag, no debug path — and
`AdminExposureTest` asserts that no handler in this module is named like one or
returns anything named like a token. It is the single most requested
administrative feature and it destroys every guarantee the rest of the system
makes; if support ever needs it, that is a product decision with consent.

Also absent, per docs/53 §3: data export, bulk operations across accounts, and
analytics dashboards.

## Verified against a real PostgreSQL

The Testcontainers suites cannot run where this was built — the container registries are unreachable
— so the following was exercised by hand against PostgreSQL 16 with the application booted from its
jar. It is what the integration tests would have covered, and it found five real defects that the
unit suite could not:

1. `AccountErasureListener` carried both `@ApplicationModuleListener` and `@Transactional`, which
   Spring refuses outright: **the application would not start**. Now pinned by
   `EventListenerContractTest`.
2. The account list failed on `citext ~~ bytea` (above).
3. The audit log failed on `could not determine data type` (above).
4. `MediaStore.storageTotals` cast the result row to `Number` — a multi-value select returns a list
   of rows, so this threw `ClassCastException` the first time anything called it. It is reached from
   the metrics page, and nothing had called it before. Now an interface projection.
5. `application-exercise-seed.yaml` shadowed the starter-catalogue defaults in `application.yaml`,
   because a profile-specific *file* outranks a profile document. The README's three-command start
   refused with "exercise-seed requires FITNESS_EXERCISE_SEED_SOURCE" and left the catalogue empty.
   The duplicate file is gone; `ExerciseSeedDefaultsTest` loads the real configuration and pins it.

What was then confirmed working end to end: migrations apply from empty; Hibernate schema validation
passes for every entity including the `jsonb` payload; registration sends a real verification email
whose link verifies the address and cannot be reused; blocking requires a reason, ends every session,
mails the reason to the blocked person and is refused on your own account; the audit log records
administrative actions from other modules too and rejects `UPDATE`, `DELETE` and `TRUNCATE` at the
database; metrics return; and the documented start seeds forty exercises.
