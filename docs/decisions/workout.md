# `workout` module — implementation report

Implements `docs/47-agent-prompt-workout.md` against `docs/07-workout-execution.md`,
`docs/06-set-techniques.md` and `docs/08-metrics.md` §8.1–8.3. This document is the report §16 of
the prompt asks for.

---

## 1. Decisions the documentation did not dictate

**`PUT` carries everything needed to create the session from nothing.** The prompt's table says an
unknown session is created by the submission, and a submission that can only update is useless to a
phone that never managed the start call. The body therefore carries `startedAt`, `timezone` and an
optional `planDayId` as well as the tree. `POST /workouts` stays as the online convenience that
copies the plan and hands back the structure.

**A planned set is stored with no steps.** §23.4 puts `planned_weight_kg` and `planned_reps` on
`workout_set` and makes `workout_set_step` the fact. So the copy taken at start creates the sets
with their planned values and no step rows; steps appear only when somebody performs the set. A set
with no steps counts for nothing — not in tonnage, not in the set counter — which is what
`performed` reports in the read model. A plan's multi-step technique collapses to the opening
weight plus the technique flag, which is all §23.4 has room for.

**Exercise identities are frozen at first sight, per session.** The name and measurement type are
resolved from the catalogue the first time a session mentions an exercise and reused on every later
submission of that session. A rename in the catalogue afterwards cannot travel backwards into
history, and an exercise added mid-session still gets a correct name.

**A cancelled session keeps its row.** docs/14 §14.4 says a cancelled session is not kept and is
shown nowhere. Deleting the row would let an offline client resurrect it by submitting again, so the
row survives as `CANCELLED` with its contents cleared, is excluded from every read, and refuses
further writes.

**An abandoned session's end time is the twelve-hour deadline**, not the moment the hourly job
happened to run. The job may fire up to an hour late and the record should not say the person was
still training then.

**A block's set count excludes warm-up rounds.** docs/08 §8.3 defines it as the number of rounds,
and every other metric in §8.1–8.3 excludes warm-ups, so `completed_rounds` counts the distinct
round numbers among *performed working* sets.

**`set_number` and `step_number` are 1-based, `order_index` is 0-based.** §23.4 uses both names, and
§23.10 requires an index literally on `(workout_exercise_id, set_number)`. A set number is shown to
the person as "№ 1" on the workout screen, so it starts at one; block and exercise positions are
internal ordering and match the convention `plan` uses. This is a deliberate difference from `plan`,
where the prompt's own invariant forced one zero-based name across all five levels.

**No foreign keys out of `workout_data`.** §23.4 says the catalogue is referenced "by identifier
only", and the same reasoning covers `plan_id` and `plan_day_id`, which are marked as reference
only. Nothing outside the module can make a recorded session fail to load.

**Start times are accepted from five minutes in the future to seven days in the past.** The prompt
fixes the seven days; the small forward slack is for a phone whose clock runs fast, which would
otherwise have its session rejected outright.

---

## 2. Ambiguities and contradictions in `docs/07`

**§7.8 and the prompt disagree about who wins on divergence.** The document says that if a session
already exists and differs, "the server version wins" and the stored copy is returned. The prompt's
table says a session that is `IN_PROGRESS` is replaced by the submitted state and only a
`COMPLETED` one is left alone. Implemented as the prompt describes, reading §7.8 as being about the
final send after a session is over — which is the case it is actually discussing. The divergence is
logged when a finished session is resubmitted with content, as §7.8 asks.

**§7.7 computes fatigue and personal records at finish; the prompt defers both to the metrics task.**
The columns exist and stay null. Tonnage, repetitions and set counts are computed and stored.

**Nothing says what a "free session" is called.** §7.2 introduces it with no name field. The client
may send one; absent that it is stored as "Free session", because `day_name` is what every history
list shows.

**§7.4 allows reordering exercises and adding ones that were not planned, and §7.2 says the plan is
copied in at start.** These only coexist because a submission replaces the whole tree — which is
also why the block structure has to travel with it rather than being re-derived from the plan.

**§7.5 says a round counts even when an exercise inside it was skipped**, but §8.3 counts rounds
from recorded sets. Resolved by counting distinct round numbers rather than per-exercise sets, so a
round with one exercise skipped still counts once.

---

## 3. The ingestion contract

```
POST /api/v1/workouts
     { workoutId, planDayId?, dayName?, startedAt, timezone }
     201 Created  — session created, plan structure copied in
     200 OK       — this identifier was already started; the stored session is returned
     409          — another session is running; the message carries its identifier
     400          — startedAt in the future or more than 7 days old
     404          — planDayId unknown or not readable

PUT  /api/v1/workouts/{workoutId}
     { planDayId?, dayName?, startedAt, timezone, note?, blocks: [...] }
     201 Created  — the server had never seen this session
     200 OK       — contents replaced
     200 OK + alreadyRecorded: true — the session was over; nothing was written
     404          — the identifier belongs to somebody else

POST /api/v1/workouts/{workoutId}/finish   { finishedAt }
POST /api/v1/workouts/{workoutId}/cancel
GET  /api/v1/workouts/{workoutId}
GET  /api/v1/workouts?page&size
GET  /api/v1/workouts/in-progress
POST /api/v1/workouts/{workoutId}/sets/{setId}/video          { contentType, sizeBytes, durationSec }
POST /api/v1/workouts/{workoutId}/sets/{setId}/video/confirm  { mediaFileId }
```

Every write answers with the same envelope — `{ created, alreadyRecorded, session }` — so a client
retrying blind always learns what the server holds. The tree is submitted whole; there is no delta
form. `workoutId` is always the client's.

A submitted block carries `type`, `plannedRounds`, `restAfterRoundSec` and its exercises; an
exercise carries `exerciseId`, `note`, `skipped` and its sets; a set carries `roundNumber`,
`purpose`, `technique`, the three flags, `rpe`, `completedAt`, `restTakenSec`, the planned values
and its steps; a step carries `weightKg`, `reps`, `durationSec`, `distanceM`. Names and measurement
types are never accepted from the client — the server owns those copies.

Boolean flags are optional everywhere: an absent JSON property means false.

---

## 4. Query counts

**Reading one session: five queries**, one per level — session and blocks, blocks and exercises,
exercises and sets, sets and steps, sets and videos. Flat in the number of sets; asserted on a
session of 200 steps against a budget of ten.

**`lastPerformance` for twenty exercises: one query.** A window function ranks sessions per exercise
and returns the working sets of the most recent one; the rows are assembled in memory. Asserted
exactly, not bounded.

**Ingestion** replaces the tree in one transaction with `hibernate.jdbc.batch_size = 50`.
Identifiers are assigned rather than generated by the database, so inserts batch; a 200-step session
is roughly ten round trips rather than five hundred.

---

## 5. Idempotency and concurrency — what I am least sure about

**What is solid.** The identifier is the client's, so a repeat is recognisable. Every write takes a
pessimistic row lock on the session first, so concurrent submissions queue rather than interleave. A
session that is over is never touched again. A losing insert in a create race is retried once,
outside the failed transaction, and the retry finds the winner's row and updates it — ten concurrent
submissions produce one row and no error.

**What I am less sure about, and would want a review of:**

- **The retry is single.** Two clients creating *and* a third arriving in the same instant could in
  principle lose twice. A second collision is astronomically unlikely with client-generated
  identifiers, but the bound is arbitrary rather than reasoned.
- **`workout_session_in_progress_idx` is a partial unique index and cannot be deferred.** Two
  different sessions started for one person at the same instant will have one of them fail on the
  index rather than receive the tidy "another session is running" refusal. The refusal is checked
  first and wins in every realistic ordering, but the race exists.
- **Replacing contents deletes and reinserts the whole tree**, so identifiers of blocks, exercises,
  sets and steps change on every submission. Nothing depends on them today, but an attached video
  points at a set: a submission after a video was attached would orphan it. Videos can currently
  only be requested with an active trainer, and there are none, so this is unreachable — but it is
  the first thing to fix when `coaching` lands. Making the client own those identifiers too, as it
  owns the session identifier, is the obvious answer.
- **The abandonment job and a client submission can interleave.** Both take the same lock, so one
  wins cleanly; a session abandoned first stays abandoned and the submission is told so. I believe
  this is correct but it is asserted only at unit level, never against a real database with two
  connections.

---

## 6. Ports and what changed elsewhere

`plan`'s `WorkoutStatusPort` and `exercise`'s `ExerciseUsagePort` are now answered for real and both
stand-ins are deleted. Two tests pin it in both directions: a port still waiting for its module must
have exactly one implementation and it must be marked temporary; a port taken over must have exactly
one implementation and it must not be.

`workout` declares two ports of its own — `CoachingPort` and `MediaPort` — with stand-ins under
`workout.spi.temporary`. Because the coaching stand-in reports that nobody has a trainer, video
upload currently refuses every request for exactly the reason docs/11 §11.2 gives, and the media
stand-in is unreachable.

> **For the `exercise` owner.** `ExerciseUsagePort` asks one yes-or-no question and takes one
> implementation, so `workout` answers only for recorded sessions. An exercise used in a *programme*
> is caught by the foreign key in `plan_block_exercise` instead, which refuses the delete but
> reports a generic conflict rather than `EXERCISE_IN_USE`. Making the port a composite that both
> modules contribute to would fix it; it belongs to `exercise`, so it is reported rather than done.

`@EnableScheduling` was added in `com.fitness.configuration` — no module had needed a background job
before.

---

## 7. Not verified in this environment

- **Every integration test is written but unexecuted**: Docker is not running here and each such
  class is annotated `@Testcontainers(disabledWithoutDocker = true)`. That covers the migration test
  and both query-count tests. The counts in §4 are derived, not measured.
- The unit suite is green: 290 tests, 3 failures, all pre-existing and unrelated —
  `AccessTokenValidationTest` and `KeyboardLayoutVariantsTest` fail identically on a clean `master`,
  and `Step2DocumentationIntegrityTest` fails only inside a worktree whose checkout converted
  `docs/41-agent-prompt-step-2.md` to CRLF.
- Concurrency is asserted at unit level only, as §5 says.
