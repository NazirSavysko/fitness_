# `plan` module — implementation report

Implements `docs/45-agent-prompt-plan.md` against `docs/05-program-builder.md` and
`docs/06-set-techniques.md`. This document is the report §16 of the prompt asks for.

---

## 1. Decisions the documentation did not dictate

**Ordering columns are called `order_index` at all five levels.** §23.3 names them `set_number`
and `step_number` on the two lowest levels. §23.3 states that field names are working names, and
the prompt makes ordering one invariant across the whole tree ("contiguous from zero", asserted on
days, blocks, exercises *and* sets), so one name and one zero-based convention serve all five.

**Ordering uniqueness constraints are `DEFERRABLE INITIALLY DEFERRED`.** A reorder rewrites the
whole sibling list; Postgres checks a unique index per statement and would reject the intermediate
states of a perfectly legal permutation. The one active-plan index cannot be deferred (a partial
unique index is not a constraint), so activation writes the deactivation of the previous plan and
flushes before activating the new one.

**`target_reps_min` / `target_reps_max` are nullable.** §5.10 gives repetitions only to
`WEIGHT_REPS` and `REPS_ONLY` exercises. A time or distance exercise has none, and a mandatory
column would have forced a meaningless default into every such row.

**Duration is allowed for `DISTANCE_TIME` as well as `TIME`.** The prompt's table says "duration
only for `TIME`", but §5.10 gives a distance exercise both a distance and a time. The document won.

**A circuit is a block with a rest between its stations.** §6.3 says that is the only thing
separating a circuit from a superset, so the type follows the data rather than a separate field:
`PATCH /plan-blocks/{id}` with a positive `restInsideRoundSec` makes a multi-exercise block a
`CIRCUIT`, and zero turns it back into the size-derived type. The request carries a `circuit`
boolean purely so the class-level constraint has something to check the rest against.

**`plan_block.rounds` is the number of sets for every exercise in the block.** §5.5 forbids
different set counts inside a superset. Consequences: replacing the set list of an exercise in a
multi-exercise block must match the current round count (rejected with `PLAN_SET_COUNT_MISMATCH`),
a single block's round count follows its list, and changing a block's rounds resizes the stored
sets of its detailed-mode exercises.

**Foreign keys from `plan_block_exercise` and `plan_exercise_alternative` into
`exercise_data.exercise`.** §23.3 draws the arrow (`exercise_id uuid → exercise.exercise`), unlike
§23.4, which spells out "only by id" for `workout`. The key costs nothing at read time and makes
"an exercise used in a programme can never be physically deleted" (docs/14 §14.6, docs/31 item 21)
true at the storage level. No query in this module touches an `exercise` table; everything goes
through `ExerciseFacade`.

**Usability is judged for the owner of the programme, not the editor.** A trainer adding a
movement to a client's plan adds something the client has to be able to see on the workout screen,
so `ExerciseFacade.isUsableBy` is asked about `plan.ownerUserId`.

**Copying preserves the kind, and only your own things can be copied.** §5.3 offers a copy "of your
own programme or of your own template", so `POST /plans/{id}/copy` refuses a client's programme even
to their active trainer — the trainer's route to keeping it is `save-as-template`. Copying a personal
programme gives a personal programme; copying a template gives a template. Applying a template gives
a personal programme owned by the client and authored by the trainer.

**Restoring from the archive checks ownership but not the read-only guard.** It is the one operation
that has to reach an archived programme, so it runs the ownership half of the editing rule on its
own rather than skipping the check entirely.

**The default rest is 90 seconds for everything.** §5.8 wants 120 for compound movements, but
`ExerciseSummary` does not carry the compound/isolation classification and widening the catalogue's
three-method contract was not ours to do. Flagged below.

**Alternative exercises are not resolved during a tree read.** They travel as identifiers; the
catalogue screen resolves a name when somebody actually reaches for a substitute. Resolving them
eagerly would widen every read of every programme for a rarely used field.

---

## 2. Gaps and contradictions found in `docs/05` and `docs/06`

**Steps on a planned set: 2–5, one, or none?** §6.5 says a dropset or rest-pause has two to five
steps and that a single-step set becomes an ordinary set. §5.7 says planned steps are optional —
the trainer may plan "last set as a dropset" and let the weights be decided in the gym. Both hold
under this rule, which is what was implemented:

- a stored planned set has **0 to 5** steps;
- **0** is the §5.7 case: the technique is planned, the weights are not;
- **1** step means an ordinary set — supplying exactly one step to a dropset converts it, per §6.5;
- **2 to 5** steps are a fully planned technique, descending for a dropset, level for a rest-pause.

The rule applies to *stored* sets. The sets a snapshot derives from simple mode are a projection,
not an aggregate, so the last one carries the planned technique with its single opening step: that
is precisely "3 × 8–10 at 80 kg, last one as a dropset" and it must not be normalised away.

**Detailed → simple is not always possible even when every set is identical.** The documents only
require the sets to be identical. But simple mode puts the planned technique on the *last* set only
and has no warm-up and no per-set flags, so three identical warm-up sets, or three identical
dropsets, cannot be reproduced. Collapsing them would discard exactly what the prompt says must
never be discarded silently, so a second typed outcome exists —
`ModeSwitchOutcome.NotExpressibleInSimpleMode`, code `PLAN_MODE_NOT_EXPRESSIBLE` — alongside
`SetsDiffer` / `PLAN_MODE_SETS_DIFFER`.

**Detailed → simple has to write something back.** "Never silently discard the differences" cuts
both ways: if all sets agree on 100 kg but the block-exercise row still says 80 kg, dropping the
rows would revert the user's work. The common set's values are therefore adopted into the
parameters. A repetition target that already covers the planned number is left alone, so
`8–10 → detailed → simple` comes back as `8–10` rather than collapsing to `10`.

**§6.3 and §6.8 disagree on the minimum size of a circuit** (2–10 versus 1–10). Resolved in favour
of the transition rule both documents share: any block reduced to one exercise becomes `SINGLE`,
and a circuit therefore never holds fewer than two.

**Nothing says how a circuit is created.** §5.5 lists only "add exercise", "merge" and "split", none
of which can produce one. Hence the rest-inside-the-round rule above.

**"The first block" in a merge is ambiguous** when the selection order differs from the position
order. Rounds and rest are taken from the first block *in the request*; the merged block takes the
*earliest position* of its sources, because that is where the user sees it appear.

**§14.3 has no transition out of `DRAFT` other than activation or deletion.** Archiving a draft is
allowed here — otherwise an abandoned draft could only be deleted.

---

## 3. `PlanDaySnapshot` — the contract `workout` will be built against

```
PlanDaySnapshot(planId, planDayId, ownerUserId, planName, dayName, orderIndex, note,
                List<PlanBlockSnapshot> blocks)

PlanBlockSnapshot(planBlockId, type, orderIndex, rounds,
                  restAfterRoundSec, restInsideRoundSec, note,
                  List<PlanExerciseSnapshot> exercises)

PlanExerciseSnapshot(planExerciseId, exerciseId, exerciseName, measurementType, orderIndex,
                     targetRepsMin, targetRepsMax, targetWeightKg, targetPercentOfOneRepMax,
                     targetDurationSec, targetDistanceM, tempo, restSec, lastSetToFailure, note,
                     List<UUID> alternativeExerciseIds, List<PlanSetSnapshot> sets)

PlanSetSnapshot(orderIndex, purpose, technique, toFailure, forcedReps, cheating,
                List<PlanStepSnapshot> steps)

PlanStepSnapshot(orderIndex, weightKg, repsMin, repsMax, durationSec, distanceM)
```

Properties `workout` may rely on:

- **plain records all the way down.** No entity, no proxy, no lazy reference. Reading the whole
  tree after the persistence context is gone issues zero queries, and an integration test asserts
  exactly that.
- **simple mode is already expanded.** An exercise planned as "3 × 8–10 at 80 kg" arrives as three
  concrete sets. `workout` never has to know that two modes exist.
- **the catalogue is already resolved.** `exerciseName` and `measurementType` are copied in, which
  is what `workout_exercise` needs to freeze (§23.4).
- **`restSec` is already effective** — the exercise's own rest, or the block's when it has none.
- **repetitions are a range.** A step from detailed mode reports the same number as both bounds; a
  step from simple mode reports the planned range. `workout_set.planned_reps` is a single number, so
  the choice of bound belongs to `workout`.
- **`orderIndex` is contiguous from zero** at every level.

Deliberately absent: the plan's `detailed_mode` flag (an implementation detail of the builder), and
plan status — the caller asks `findActivePlanId` for that.

---

## 4. Query counts for the full-tree read

`PlanStore.loadTree` issues **six** queries regardless of the size of the programme — one per
level: plan and days, days and blocks, blocks and exercises, exercises and sets, exercises and
alternatives, sets and steps. Each fetches a single collection, so there is no cartesian product
and no `MultipleBagFetchException`. An integration test asserts the exact number on a plan of four
days, six blocks each and four sets each — 96 planned sets in six queries.

The rest of `GET /api/v1/plans/{planId}` is the catalogue lookup, one batched
`ExerciseFacade.findAllById` plus what that facade costs internally. Measured on the same fixture
with six distinct movements: **six for the tree, one for the batch, six for the lazy translation
collection of each distinct exercise, one for the shared muscle group — fourteen**, inside the
budget of fifteen.

> **For the `exercise` owner, not fixed here.** That middle term grows with the number of *distinct*
> movements, because `ExerciseMapper.toSummary` walks `exercise.translations()`, a lazy collection,
> once per exercise. A programme built from twenty-four different movements would spend about thirty
> queries on a screen that spends six on its own data. A batch size or a fetch join on
> `ExerciseRepository` would flatten it. Left alone deliberately: §15 of the prompt says to report a
> problem in `exercise` rather than reach into it.

---

## 5. Conventions this module adds, for `workout` to follow

1. **One aggregate, one mutation path.** Blocks and block exercises are addressed by their own
   identifiers to keep URLs two levels deep, but every mutation resolves back to the whole
   `TrainingPlan` and runs there. Only the root can keep ordering contiguous across a merge, a
   split or a delete.
2. **`OrderedChildren` is the only place ordering is maintained.** Every structural operation ends
   in `reindex`. Reorder endpoints take the complete ordered array, reject anything that is not
   exactly the current children, and are idempotent.
3. **Typed outcomes for operations that can fail for several reasons.** `MergeOutcome`,
   `SplitOutcome` and `ModeSwitchOutcome` are sealed; `PlanErrors` matches them exhaustively, so a
   new failure reason cannot be added without deciding what code the client receives.
4. **Exhaustive switches over our own enums, no `default`.** `BlockTypes`, `MeasurementTargets`,
   `PlanStatus` and `PlannedSet` all break the build when a constant is added.
5. **One read path over sets.** `PlanBlockExercise.effectiveSets(rounds)` serves the builder, the
   snapshot and the mode switch. Nothing above the repository branches on `detailed_mode`.
6. **Ports for modules that do not exist yet.** `CoachingPort` and `WorkoutStatusPort` under
   `plan.spi`, stand-ins under `plan.spi.temporary` marked `@TemporaryPortImplementation`, and a
   test that fails if a second implementation ever appears beside a stand-in instead of replacing
   it. `workout` will want the same shape for `chat` and `media`.
7. **Bounded tree reads, asserted.** A nested read model gets a query-count test, not a code review.
8. **Boxed booleans in request records.** Jackson 3 rejects an absent JSON property bound to a
   primitive `boolean`, so every optional flag in a request DTO is a `Boolean` and the web mapper
   reads an omitted flag as unset.

---

## 6. Not verified in this environment

- **Every integration test is written but unexecuted**: Docker is not running here, and every such
  class is annotated `@Testcontainers(disabledWithoutDocker = true)`, so all eleven integration
  tests report as skipped. That covers the migration test and the three tests in
  `PlanTreeQueryCountIntegrationTest`. The query figures in §4 are derived, not measured.
- **One build fix was needed to get that far.** `:processIntegrationTestResources` failed on every
  file under `src/integrationTest/resources` — on clean `master` as well — because the source set
  named its `java` and `resources` directories again on top of the convention that already owns
  them, so each file was offered to the copy task twice. The two redundant `srcDir` lines are gone.
  Without this the whole integration suite could not assemble, let alone run.
- **The Swagger walkthrough** of the definition of done needs a running Postgres.
- Three unit tests fail for reasons unrelated to this module: `AccessTokenValidationTest` and
  `KeyboardLayoutVariantsTest` fail identically on a clean `master`, and
  `Step2DocumentationIntegrityTest` fails only inside this worktree because its checkout converted
  `docs/41-agent-prompt-step-2.md` to CRLF, changing the bytes the test hashes.
