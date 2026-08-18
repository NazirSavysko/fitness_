# Agent Prompt — backend remediation and completion

**Version 1.0**

> Give this to the agent together with `docs/` and the complete codebase.
> Prerequisite: prompt 54 phases 1 and 2 are done. This finishes the backend so a frontend can be
> built against it.

---

## ROLE

You are a senior Java backend engineer finishing a modular monolith you did not start. An audit has
already run: it found that the application could not start at all, repaired that, and repaired the
account-deletion chain. What is left is the work that audit could not reach — five modules that were
never built, and a short list of API contracts that are wrong in ways only a real screen would expose.

**Your job is to make the backend true**, not to make it look finished. The checklist in
`docs/34-implementation-checklist.md` is the standard; an over-optimistic tick there costs weeks when
ten screens have been written against a contract that turns out to be wrong.

---

## 0. WHAT IS ALREADY TRUE — do not redo it

The backend is at **stage 8 of 13**. Built and verified: skeleton, `auth`, `user`, `exercise`,
`plan`, `workout` with metrics, configuration, `coaching`.

Recently repaired, with tests. Read the commits before touching these areas:

- The application **could not start**, for five stacked reasons: two beans colliding on name, a
  `final` class carrying `@Transactional`, Boot 4's `spring-boot-flyway` module missing so Flyway
  never ran, Modulith's own migration strategy overriding this project's, and the `citext` extension
  in a schema that made Hibernate validation fail. All fixed.
- **`ApplicationStartsTest`** now boots the whole context against a real PostgreSQL container and
  fails rather than skips without Docker. Leave that behaviour alone.
- The **account-deletion chain** exists end to end: endpoint, both events, the thirty-day job, and
  handlers in `plan`, `workout` and `exercise`. A deleted account is scrubbed per docs/14 §14.1.
- **Trainer directory search** in `user`, the three missing events, `ClientInactive` moved to
  `workout`, one `PageResponse` in `shared/web`, personal records paginated.
- `DEFAULT now()` removed from every column the application writes (docs/31 decision 58).
- The suite is green: **394 tests, no failures.** Keep it that way.

Verified through real HTTP, so do not spend time re-proving it: registration, email verification via
the logged link, login, `/me`, profile GET and PATCH, weight measurements, reference data, creating a
personal exercise, plan → day → block → activate, workout start → idempotent restart → full submit →
finish, history, records, weekly stats, trainer directory. The dropset worked example from
`docs/08` §8.4 reproduces exactly: tonnage 1580, reps 19, one set.

---

## PART 1 — FINISH THE AUDIT'S PHASE 3

### 1.1 Re-verify what depended on the database

Flyway never ran until recently, so **no module table ever existed** when phase 1 formed its
verdicts. Every checklist item whose evidence was a migration file or an integration test was
guesswork.

Go back over those items only, now that migrations actually apply, and re-mark them. Report a
**delta** — the verdicts that changed and why — not the whole checklist again. Expect this to be
quick and to move several items.

### 1.2 The honest clean-clone run

Clone into a fresh directory and run exactly this, typing no secrets:

```bash
git clone …
cd fitness
./scripts/bootstrap.sh
docker compose up -d
./gradlew bootRun
```

Confirm: the application starts, registration works, the verification link works, login and a
protected request and a token refresh work, the catalogue seed loads, a workout can be saved through
Swagger. **Anything that needs a manual step is a defect** — automate it or report why it cannot be.

Note in the README that on Windows Docker Desktop's service starts manually and needs elevation.

---

## PART 2 — CONTRACT DEFECTS, BEFORE ANY SCREEN IS WRITTEN

These were found by driving the real API. Each one will otherwise be discovered by the frontend, and
each is cheaper now.

### 2.1 The builder rejects the request the builder will send — fix first

`POST /api/v1/plan-days/{dayId}/blocks` with the minimal body `{"exerciseId": "…"}` returns **400
`MeasurementCompatibleTargets`**, complaining that `targetRepsMin` is null.

But `docs/05` §5.8 says the opposite: adding an exercise substitutes defaults — 3 sets, 10
repetitions, rest 90 seconds for isolation and 120 for compound movements, purpose `WORKING`,
technique `NORMAL`.

So today the builder screen has to hardcode those numbers, which is a business rule living in React —
exactly what `docs/22` §22.1 and `docs/24` §24.2 forbid, and it would have to be written again for
the mobile client.

**The server applies the defaults.** A bare `{"exerciseId"}` must succeed and come back with the
documented values. Defaults belong next to the rule that defines them, and the rest depends on the
exercise's measurement type: weight and reps only for `WEIGHT_REPS`, duration for `TIME`, distance
and duration for `DISTANCE_TIME`. `@MeasurementCompatibleTargets` still rejects a target that
contradicts the measurement type — it must simply stop rejecting *absence*.

Test: add an exercise of each measurement type with the minimal body, and assert the stored values
against `docs/05` §5.8.

### 2.2 One pagination envelope, not two

`docs/24` §24.4 item 12 asks the client for **one** reusable pagination mechanism. The API offers two
shapes:

- `PageResponse` — `items, page, size, totalElements, totalPages, hasNext` — in `exercise`, `plan`,
  `workout` and the trainer directory;
- `CursorPageResponse` — `items, nextCursor, hasMore, limit` — for trainer specialisations.

Two envelopes mean two client implementations and two sets of bugs. Decide and unify.

The recommendation is **offset `PageResponse` everywhere**: every list in this product is a screen a
person pages through, none is an infinite feed, and the cursor machinery in
`SpecializationCursor` exists for a reference list of five rows. If you keep the cursor for a
specific list, say which and why, and record it in `docs/24`.

Chat message history is the one genuine cursor case (`docs/50` §4) — it is fine for that one to
differ, but then the difference must be deliberate and documented, not accidental.

### 2.3 Decide the `If-Match` policy and write it down

`PATCH /api/v1/me/profile` requires an `If-Match` header carrying the ETag version, and fails without
it. That is correct optimistic concurrency, but it is undocumented, and it forces a GET before every
PATCH.

Either keep it and document it in `docs/03` and `docs/22` — including the machine-readable code a
client gets on a version conflict, so the frontend can retry rather than guess — or drop it where a
lost update cannot hurt. Do not leave it undocumented.

Check every other mutating endpoint for the same requirement and make the answer consistent.

### 2.4 A fresh machine has an empty catalogue

`GET /api/v1/exercises` returns zero rows on a clean install. The 800-exercise dataset is imported by
a profile-guarded runner that needs an external download, so the catalogue screen has nothing to show
and the builder cannot be exercised.

Make the seed part of getting started: either vendor a small starter set into the repository, or have
`bootstrap.sh` fetch the dataset, or add one documented command to the README's getting-started list.
Whichever you choose, `docs/30` §30.4 step 2 says "the catalogue is seeded" is what *done* means.

Keep the loader idempotent and keep it out of production startup.

### 2.5 The profile is provisioned lazily, not by the event

`docs/27` §27.10 and the checklist both say `user` creates the profile in reaction to
`AccountRegistered`. It does not: `UserProvisioningService.ensureProvisioned` runs on first profile
access.

Both designs work. They are not equally documented. Either implement the listener and delete the
lazy path, or amend `docs/27` §27.10 and the checklist to describe what the code does and why.
**Do not leave the document and the code disagreeing** — that is how the next audit wastes a day.

### 2.6 `ExerciseUsagePort` answers only half the question

`exercise` must not delete an exercise that anything uses (`docs/04` §4.7). The port has a single
implementation, in `workout`, so it answers for recorded sessions only. Use in a **programme** is
invisible from `exercise`, which sits below `plan`, and surfaces as a foreign-key violation caught by
`PersonalExerciseDisposal` — a refused delete read as "in use".

That works and it is honest, but it means a real user action ("delete my exercise") reports a generic
conflict rather than "this is used in a programme". Make the port something both `plan` and `workout`
contribute to, so the answer is explicit. The port belongs to `exercise`; changing its contract is
that module's decision.

### 2.7 Cancelling a deletion has no endpoint

`AccountDeletionService.cancelDeletion` and the domain transition exist and are tested. Nothing calls
them: `docs/03` §3.2 routes cancellation through an administrator, so the endpoint belongs to `admin`
(prompt 53, `POST /api/v1/admin/accounts/{id}/cancel-deletion`). Wire it there and test it end to
end, including that an unverified account returns to unverified rather than to active.

### 2.8 Two tests still read the wall clock

`AccessTokenAuthenticationConverterTest` and `ExerciseSeedLoaderTest` use `Instant.now()` and
`Clock.systemUTC()`. Both use time *relatively*, so neither can rot the way the two calendar-pinned
tests did — but `docs/31` decision 59 says no test depends on the real clock. Convert them or record
the exemption in that decision.

---

## PART 3 — THE FIVE MODULES THAT DO NOT EXIST

Run the existing prompts, one at a time, in this order. Do not start two at once: conventions blur
and working out afterwards which came from where costs more than the time saved.

| Order | Module | Prompt | Why this position |
|---|---|---|---|
| 1 | Trainer views and client card | `docs/49` | Needs `coaching`, which exists. Nothing else needs it |
| 2 | `chat` | `docs/50` | Needs the trainer views; supplies the comment-count endpoint they could not build |
| 3 | `media` | `docs/51` | Needs `workout` and `chat` as callers |
| 4 | `notification` | `docs/52` | Subscribes to events from all of the above |
| 5 | `admin` | `docs/53` | Last. Reads across modules through their facades |

### What the audit changed that those prompts do not know

- **Prompt 49** assumes the trainer directory does not exist. It does now — `GET /api/v1/trainers`
  in `user`, paginated, searching by name and specialisation and filtering on `acceptingClients`.
  Do not build a second one.
- **Prompt 52** lists events to subscribe to. Three were added since it was written:
  `CoachingRelationRequested`, `CoachingRelationDeclined` (both `coaching`) and
  `PlanAssignedToClient` (`plan`). `ClientInactive` is published by **`workout`**, not `coaching` —
  `docs/21` §21.7 explains why the original assignment was impossible.
- **Prompt 52** must also build idempotency keys from the events. `ClientInactive` already carries
  `detectedOn` so a daily sweep yields one notification per client per day. Check the other events
  carry enough for a stable key before writing the module, and fix the event if not — an event that
  cannot be rendered or de-duplicated on its own is an incomplete event.
- **Prompt 53** should wire §2.7 above.
- Every new module needs an `AccountDeleted` handler **and a case in
  `AccountDeletionIntegrationTest`**. That test is the deliverable of the deletion chain: it deletes a
  real account and then goes looking for leftovers in every schema. Adding a module that stores
  personal data without adding a case there re-opens the exact defect the audit found.
- Bean names must be unique across modules. Two modules each declaring a `CoachingAdapter` stopped
  the application from starting; four `AccountDeletedListener` classes now name themselves explicitly.
- Timestamps come from the injected `Clock`, never a database default (decision 58).

---

## RULES

Unchanged from prompt 54 phase 2, and they are what keep this reviewable:

- **One commit per defect**, message naming the document it restores.
- **Every fix gets a test that fails before it and passes after.** A fix without one is a hope.
- Do not refactor beyond the defect. Adjacent cleanups go in the report.
- A schema change is a **new migration**. Applied migrations are never edited.
- If a defect exists because the documentation is ambiguous, **fix the documentation too** and say so.
- If a fix needs a decision the documentation does not make, **stop and ask** rather than choosing
  silently.

---

## DEFINITION OF DONE

- [ ] The checklist delta from §1.1 is reported.
- [ ] The clean-clone sequence works exactly as written, verified in a fresh directory.
- [ ] A bare `{"exerciseId"}` adds an exercise with the defaults of `docs/05` §5.8.
- [ ] One pagination envelope, or a documented reason for each exception.
- [ ] The `If-Match` policy is consistent and documented.
- [ ] A fresh machine has a populated catalogue after getting started.
- [ ] Code and documentation agree on how the profile is provisioned.
- [ ] `ExerciseUsagePort` answers for programmes as well as sessions.
- [ ] Deletion can be cancelled through `admin`.
- [ ] All five modules are built, each with an `AccountDeleted` handler and a case in the deletion
      integration test.
- [ ] Every notification type in `docs/12` §12.1 has a publisher and a subscriber.
- [ ] `ApplicationStartsTest` still passes and still is not gated on Docker.
- [ ] Modulith verification passes; the dependency order of `docs/20` §20.3 holds.
- [ ] The suite is green. No test depends on the real clock.

---

## ANTI-GOALS

- No second trainer directory.
- No `coaching → workout` or `workout → chat` dependency, and no module that exists to compose
  screens. The API returns entities; the client assembles the screen.
- No business rule moved into the client to avoid a server change — §2.1 exists precisely because
  that is the tempting shortcut.
- No impersonation in `admin`, in any form.
- No editable audit log.
- No `default` branch on our own enums.
- No unpaginated list endpoint.
- No WebSocket in `chat`.
- No transcoding, thumbnails or CDN in `media`.
- Do not weaken the Modulith test to make something compile. If a boundary is in the way, that is the
  boundary talking — stop and report it.

---

## ON FINISHING

Report:

1. The checklist delta from §1.1 — only what changed, with the evidence that changed it.
2. Every contract in part 2 you changed, and its shape before and after, so the frontend can be
   written against the new one.
3. Decisions you could not make alone.
4. The exact command sequence from clean clone to running, verified.
5. **Whether a frontend can now be built against this API, screen by screen against `docs/30` §30.4.**
   Name every contract you still expect to change once real screens exist. An optimistic answer here
   is the expensive kind of wrong.
