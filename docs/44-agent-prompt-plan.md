# Agent Prompt — `plan` module (programme builder)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: `auth`, `user` and `exercise` are complete and merged.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. You are implementing the **`plan` module** — the training programme builder.

**This is the most structurally complex module in the project.** Five levels of nesting, block types that transform into one another, two modes of specifying sets, and a deep-copy operation. Do not start writing code until you have read `docs/05-program-builder.md` and `docs/06-set-techniques.md` **in full**. They are not background reading; they are the specification.

The `exercise` module is the most recent reference implementation. Follow its conventions exactly.

---

## 1. READ FIRST

- `docs/05-program-builder.md` — the builder. Primary source.
- `docs/06-set-techniques.md` — block types, set techniques, and **what counts as one set**. Non-negotiable.
- `docs/23-data-model.md` §23.3 — the target schema.
- `docs/14-object-states.md` §14.3 — plan lifecycle.
- `docs/02-roles-and-access.md` §2.2 — who may edit what.
- `docs/31-decisions.md` — items 17, 19, 20, 26, 27, 28, 30 apply directly.

Position in the architecture:

```
plan  (level 5)  →  depends on: exercise, coaching
```

`coaching` does not exist yet. See §4.

---

## 2. THE ONE DECISION THAT DOMINATES THIS MODULE

Read `docs/06` §6.2 before anything else. The structure is:

```
PLAN → DAY → BLOCK → EXERCISE → PLANNED SET → STEP
```

**The BLOCK level exists always.** A plain single exercise is a block of type `SINGLE` containing one exercise. It is not a special case, not an optional wrapper, not something added later.

> If you build "a day contains a list of exercises" and plan to add supersets afterwards, you will rewrite this module and the entire workout screen. Do not do it. The block level goes in from the first migration.

Equally binding: **weight and reps live only on the STEP**, never on the set. An ordinary set is a set with one step. There is exactly one storage location and one calculation path.

Block types `SINGLE`, `SUPERSET`, `TRISET`, `GIANT_SET`, `CIRCUIT` are **one type in code** distinguished by the number of exercises. Do not create separate entities or class hierarchies for them.

---

## 3. SCOPE

### In scope

1. **Plan** — create, rename, copy, activate, archive, delete-if-unused. Only one active plan per user.
2. **Days** — add, rename, reorder, duplicate whole, delete, copy from another of your plans.
3. **Blocks** — add, configure rounds and rest, reorder, **merge into a superset**, **split back into singles**, duplicate, delete.
4. **Exercises in a block** — add from the catalogue, set planned parameters, replace, reorder within the block, remove.
5. **Two modes of specifying sets** — simple and detailed, with conversion between them. See §6.
6. **Planned sets and steps** — techniques, purposes and flags per `docs/06`.
7. **Templates** — a trainer saves a plan as a template and applies it to a client. **Deep independent copy.** See §7.
8. **Ownership rules** — who may edit, per `docs/05` §5.2.
9. **Full-tree read** for the builder, in bounded queries. See §9.
10. **Facade for `workout`** — the day snapshot. See §5. This is the most important contract in the module.

### Out of scope

Do not touch or scaffold `workout`, `chat`, `notification`, `admin`, the frontend. Do not implement `coaching` — use the port in §4.

---

## 4. PORTS TO MODULES THAT DO NOT EXIST YET

Two dependencies are not implemented. Define the interfaces this module needs, provide temporary implementations, and mark them clearly so they are easy to find later.

```java
public interface CoachingPort {
    /** Does this user currently have an active trainer? Determines whether
     *  they may edit their own plans at all (docs/05 §5.2). */
    boolean hasActiveTrainer(UUID userId);

    /** Is this trainer actively coaching this client right now? */
    boolean isActiveTrainerOf(UUID trainerId, UUID clientId);
}

public interface WorkoutStatusPort {
    /** Is a workout for this day currently in progress?
     *  A day being executed cannot be edited (docs/05 §5.9). */
    boolean isDayInProgress(UUID planDayId);

    /** Has any workout ever been performed against this plan?
     *  If so it may be archived but not deleted (docs/14 §14.3). */
    boolean hasAnyWorkout(UUID planId);
}
```

Temporary implementations return `false` from every method, are annotated as temporary, live in one clearly named package, and are covered by a test asserting they are the only implementations present. When `coaching` and `workout` arrive, the real ones replace them and **nothing in `plan` changes**.

Do not inline these checks as `// TODO` or `if (false)`. The port is the seam.

---

## 5. PUBLIC API — the day snapshot is the critical contract

```java
public interface PlanFacade {

    Optional<UUID> findActivePlanId(UUID userId);

    List<PlanDaySummary> listDaysOfActivePlan(UUID userId);

    /** The complete frozen structure of one training day, with simple mode
     *  already expanded into concrete planned sets. This is what `workout`
     *  copies into a session at start. */
    Optional<PlanDaySnapshot> getDaySnapshot(UUID planDayId, UUID userId);
}
```

**`PlanDaySnapshot` is the single most important design decision in this module.**

`workout` will copy it wholesale into a session at start (`docs/07` §7.2, `docs/31` item 18). Therefore:

- it is a tree of plain records — blocks, exercises, planned sets, steps — with no JPA entities and no lazy references anywhere;
- **simple mode is already expanded**: if an exercise says "3 sets of 8–10 at 80 kg", the snapshot contains three concrete planned sets. `workout` must never need to know that simple mode exists. Expansion belongs here, once.
- it carries everything `workout` needs to render and to freeze: exercise id, exercise name, measurement type, order, block type, rounds, rest, planned weight and reps, technique, purpose, flags, notes;
- it is produced by one method and is fully materialised — no lazy loading behind it.

Get this shape right before writing the builder. Everything downstream depends on it.

---

## 6. SIMPLE AND DETAILED MODE

Per `docs/05` §5.6. This is where implementations usually go wrong.

**Simple mode** — the default. One set of parameters for all sets. **No `plan_set` rows exist at all.** The number of sets comes from `plan_block.rounds`; the parameters from `plan_block_exercise`.

**Detailed mode** — every set specified separately. `plan_set` rows exist, one per set, each with its own steps.

Conversion:

- **simple → detailed**: generate `rounds` identical `plan_set` rows from the block-exercise parameters. Lossless.
- **detailed → simple**: allowed **only if every set is identical**. Otherwise reject with a specific error code the client can turn into a warning. Never silently discard the differences.

Reading always goes through one path: a method that returns the effective list of planned sets, expanding simple mode on the fly. Do not let two code paths exist — one for each mode — anywhere above the repository.

---

## 7. TEMPLATES AND COPYING — deep copy, no exceptions

Three operations copy a tree: duplicate a plan, duplicate a day, apply a template to a client.

**All of them produce a fully independent copy.** New identifiers at every level, down to steps.

> `docs/05` §5.3: if applying a template linked instead of copied, a trainer editing the template would silently change the programmes of every client it was ever applied to. That is a data-loss bug that surfaces weeks later.

Implement copying as a **domain operation**, not as service-layer field shuffling: `TrainingPlan.copyFor(newOwnerId, newAuthorId)` returning a new aggregate. The same for a day inside a plan.

Rules:

- a copy always starts in `DRAFT`, never active;
- copying a template to a client sets owner = client, author = trainer;
- copying your own plan sets owner = author = you;
- exercise references are copied as ids — exercises themselves are never duplicated;
- a copy of a template must not carry the template's identifier anywhere.

Test it directly: apply a template, edit the template, assert the applied plan is unchanged.

---

## 8. STRUCTURAL OPERATIONS

These are the operations that make it a builder rather than a form.

### Merge into a superset

Input: two or more block ids in the same day. Result: one block containing all their exercises in the given order, type derived from the count (2 → `SUPERSET`, 3 → `TRISET`, 4+ → `GIANT_SET`), the source blocks gone.

Rules: all blocks must belong to the same day; all must be `SINGLE`; the resulting exercise count must be within the limits in `docs/06` §6.8; no duplicate exercise may result; rounds and rest are taken from the first block unless supplied.

### Split

The reverse: one superset becomes N `SINGLE` blocks in place, preserving order.

### Automatic type transitions

Per `docs/06` §6.3: adding a second exercise to a `SINGLE` makes it a `SUPERSET`; removing exercises from a superset until one remains makes it `SINGLE` again. **These happen in the domain**, not in the service, and not in the client.

### Reordering

Reorder endpoints take **the complete ordered array of ids**, not "move item X to position N". Simpler, idempotent, and it cannot leave gaps.

The server rejects an array that is not exactly the current set of children. After every structural change, `order_index` values are **contiguous from zero, no gaps, no duplicates** — enforce this in the domain and assert it in tests. Order integrity is the single most common source of subtle bugs in nested builders.

---

## 9. API SHAPE

Keep URLs at most two levels deep. Address blocks and block-exercises by their own identifiers rather than nesting them under plan and day.

```
POST   /api/v1/plans
GET    /api/v1/plans                          paginated
GET    /api/v1/plans/{planId}                 full tree
PATCH  /api/v1/plans/{planId}
POST   /api/v1/plans/{planId}/activate
POST   /api/v1/plans/{planId}/archive
POST   /api/v1/plans/{planId}/copy
DELETE /api/v1/plans/{planId}
POST   /api/v1/plans/{planId}/days
PUT    /api/v1/plans/{planId}/days/order

PATCH  /api/v1/plan-days/{dayId}
POST   /api/v1/plan-days/{dayId}/copy
DELETE /api/v1/plan-days/{dayId}
POST   /api/v1/plan-days/{dayId}/blocks        add exercise → creates a SINGLE block
PUT    /api/v1/plan-days/{dayId}/blocks/order
POST   /api/v1/plan-days/{dayId}/blocks/merge  { blockIds: [...] }

PATCH  /api/v1/plan-blocks/{blockId}           rounds, rest, note
POST   /api/v1/plan-blocks/{blockId}/split
DELETE /api/v1/plan-blocks/{blockId}
POST   /api/v1/plan-blocks/{blockId}/exercises
PUT    /api/v1/plan-blocks/{blockId}/exercises/order

PATCH  /api/v1/plan-exercises/{id}             planned parameters
DELETE /api/v1/plan-exercises/{id}
POST   /api/v1/plan-exercises/{id}/mode        { mode: SIMPLE | DETAILED }
PUT    /api/v1/plan-exercises/{id}/sets        replace the whole set list

-- trainer only
POST   /api/v1/plans/{planId}/save-as-template
POST   /api/v1/plan-templates/{templateId}/apply   { clientId }
GET    /api/v1/plan-templates                      paginated
```

Planned sets are **replaced wholesale**, not edited one by one. The list is short and the client holds it in local state; per-set endpoints would be fiddly for no benefit.

`GET /api/v1/plans/{planId}` returns the whole tree in one response. It must not produce N+1 queries — use explicit fetch joins or a small number of queries assembled in memory, and **assert the query count in a test**. A builder screen that fires 200 queries is the classic failure of this module.

---

## 10. AUTHORISATION

Per `docs/05` §5.2 — enforce in the service layer, never in the controller.

| Situation | May edit |
|---|---|
| User has no active trainer | the user, their own plans |
| User has an active trainer | only that trainer |
| Trainer's own templates | that trainer |
| Anyone else | nobody |

Additional rules:

- A day whose workout is currently in progress cannot be edited — `WorkoutStatusPort.isDayInProgress`. Reject with a distinct error code; the client shows a specific message.
- A plan with any recorded workout cannot be deleted, only archived — `WorkoutStatusPort.hasAnyWorkout`.
- Activating a plan deactivates the previously active one, in one transaction.
- Exercises are validated through `ExerciseFacade.isUsableBy` before being added. Do not query the exercise tables.

---

## 11. VALIDATION

Same three-level structure as `exercise`. Limits are in `docs/06` §6.8 — implement all of them.

Custom constraints to add:

| Annotation | Level | Rule |
|---|---|---|
| `@ValidRepRange` | class | `repsMin ≤ repsMax`, both within 1–200 |
| `@DescendingStepWeights` | class | on a `DROPSET` set: each step's weight is strictly lower than the previous |
| `@EqualStepWeights` | class | on a `REST_PAUSE` set: all steps have the same weight |
| `@ValidTempo` | field | format `d-d-d-d`, each digit 0–9 |
| `@ConsistentBlockConfiguration` | class | rest inside a round is 0 for supersets and must be set for `CIRCUIT`; rounds within 1–20 |
| `@MeasurementCompatibleTargets` | class | weight targets only for `WEIGHT_REPS`; duration only for `TIME`; distance only for `DISTANCE_TIME` |

All of them report the violation **on the specific offending property path**, not on the object.

Domain invariants, enforced regardless of the request path:

- a block always contains at least one exercise;
- no exercise appears twice in one block;
- a `DROPSET` or `REST_PAUSE` set has 2–5 steps; reducing it to one converts it to `NORMAL`;
- an ordinary set always has exactly one step;
- a plan cannot become `ACTIVE` while any day is empty;
- `order_index` is contiguous from zero after every mutation.

---

## 12. CODE STYLE

Unchanged from `exercise`; repeated because this is where drift starts on a big module.

- Every field `final` unless JPA forbids it. Constructor injection only.
- Records for all DTOs, events and value objects. No entity crosses the controller boundary.
- Lombok: `@RequiredArgsConstructor`, `@Getter`, `@Slf4j`, `@Builder` on test fixtures. **Never** `@Data`, `@Setter` on entities, `@EqualsAndHashCode` or `@ToString` on entities, anything on a record.
- Entities mutate through intention-revealing methods: `mergeInto(...)`, `split()`, `reorderTo(...)`, `switchToDetailedMode()`. Never `setType(...)`.
- Manual mapping, no MapStruct.
- **Exhaustive `switch` over `BlockType`, `SetTechnique`, `SetPurpose` and `MeasurementType` with no `default` branch** — adding a constant must break the build.
- `sealed interface` for the outcome of merge and mode-switch operations, so failure reasons are typed rather than stringly.
- Sequenced collections for ordered children.
- Java 26 records and pattern matching where they help; not for decoration.

**No patterns beyond this.** There is no varying algorithm in this module. Do not build a strategy for block types — that is what the exhaustive switch is for. Do not build a generic tree framework.

---

## 13. TESTING

Beyond the standard set (Modulith verification, domain units, web slices, Testcontainers integration, migrations):

**Structure**

1. Adding a second exercise to a `SINGLE` block turns it into a `SUPERSET`.
2. Removing down to one exercise turns a superset back into `SINGLE`.
3. Merging three single blocks produces a `TRISET` with the exercises in the requested order.
4. Splitting restores the original single blocks in place, in order.
5. Merging blocks from different days is rejected.
6. Merging that would duplicate an exercise is rejected.

**Ordering**

7. After every structural operation, `order_index` is contiguous from zero — assert on days, blocks, exercises and sets.
8. A reorder request that is not exactly the current set of children is rejected.

**Modes**

9. Simple → detailed produces exactly `rounds` identical sets.
10. Detailed → simple with differing sets is rejected with the specific error code.
11. Detailed → simple with identical sets succeeds and removes the set rows.
12. The snapshot expands simple mode into concrete sets.

**Copying**

13. Applying a template then editing the template leaves the applied plan unchanged.
14. Every identifier in a copy differs from the source, down to steps.
15. A copy starts in `DRAFT`.

**Authorisation**

16. A user with an active trainer cannot edit their own plan.
17. A trainer cannot edit a plan of somebody who is not their active client.
18. A day in progress cannot be edited.
19. A plan with workouts cannot be deleted but can be archived.

**Performance**

20. `GET /api/v1/plans/{planId}` on a plan with 4 days, 6 blocks each and 4 sets each executes **fewer than 15 queries**. Count them; do not eyeball it.

---

## 14. DEFINITION OF DONE

- [ ] Migrations create the `plan` schema exactly as `docs/23-data-model.md` §23.3, including the block level.
- [ ] A programme with a superset, a dropset and a warm-up set can be built end to end through Swagger UI.
- [ ] Merge and split work and keep ordering intact.
- [ ] Both set modes work and convert correctly.
- [ ] A template applies to a client as an independent copy.
- [ ] `PlanFacade.getDaySnapshot` returns a complete, fully materialised tree with simple mode expanded.
- [ ] Both ports exist with clearly marked temporary implementations.
- [ ] All tests from §13 pass, including the query-count test.
- [ ] Modulith verification passes; `plan` depends on `exercise` and its own ports only.

---

## 15. ANTI-GOALS

- **No "list of exercises in a day" without the block level.**
- No separate entities or class hierarchy per block type.
- No weight or reps stored on the set instead of the step.
- No linking a template instead of copying it.
- No reference from `plan` to `workout` — the dependency runs the other way.
- No `default` branch on our own enums.
- No generic tree/composite framework, no strategy for block types.
- No per-set endpoints.
- No lazy JPA references inside the snapshot.
- No direct queries against the `exercise` tables — go through the facade.
- Do not "improve" conventions from `exercise`. If something there is wrong, say so and wait.

---

## 16. ON FINISHING

Report:

1. Decisions not dictated by the documentation.
2. Anything ambiguous or contradictory in `docs/05` and `docs/06` — these are the densest documents in the project and the most likely to contain a gap.
3. The exact shape of `PlanDaySnapshot` you settled on, since `workout` will be built against it.
4. Query counts for the full-tree read.
5. Conventions this module adds, for `workout` to follow next.
