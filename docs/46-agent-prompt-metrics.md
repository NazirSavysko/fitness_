# Agent Prompt — metrics, records and history (`workout`, second pass)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: prompt 45 is complete — sessions record correctly and tonnage and repetitions are already computed.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. This task completes the **`workout`** module: fatigue percentage, estimated one-rep-max, personal records, history with filters, progress series and weekly summaries.

**This is not a new module.** It extends `workout`, in the same package, following the conventions already established there. Do not create a `stats` or `analytics` module.

`docs/08-metrics.md` is the specification. It contains the formulas and a worked example with concrete numbers. Reproduce them exactly — the numbers in that document are the acceptance criteria.

---

## 1. READ FIRST

- `docs/08-metrics.md` — formulas, edge cases, worked example. Primary source.
- `docs/06-set-techniques.md` §6.6 — how techniques affect counting.
- `docs/07-workout-execution.md` §7.7, §7.9 — when metrics are computed and what the user sees.
- `docs/09-coaching.md` §9.4 — the weekly breakdown the trainer will need in a later task.
- `docs/23-data-model.md` §23.4 — the metric columns and the records table.
- `docs/31-decisions.md` — items 30–34.

---

## 2. SCOPE

### In scope

1. **Estimated set strength** and **fatigue percentage** — per set, per exercise, per session.
2. **Personal records** — five types, computed on save, reported immediately.
3. **History list** with filters and pagination.
4. **Aggregate totals** for a period.
5. **Progress series** for one exercise over time.
6. **Weekly summary** — the data the trainer's client card will use.
7. **Current streak** — consecutive weeks trained.
8. **Backfill** of sessions recorded before this task.
9. **Shared test vectors** so the frontend computes identical numbers. See §7.

### Out of scope

Trainer-facing endpoints and the client card — that is prompt 48. Expose the weekly summary through the facade so it can be reused there, but do not build a trainer view now.

No `chat`, `notification`, `admin` or frontend work.

---

## 3. THE FORMULAS — reproduce exactly

### Estimated set strength

```
estimatedStrength = weight × (1 + reps / 30)
```

**For a multi-step set, computed from the FIRST step only.**

This is the single most likely thing to get wrong. From `docs/08` §8.4: later steps of a dropset are performed past failure with artificially reduced weight. Counting them would report a 40–50% collapse where nothing collapsed — the person simply used an intensification technique. **Tonnage sums all steps; strength uses only the first.**

### Fatigue

```
baseSet  = the set with the highest estimated strength among those already
           performed in this exercise
fatigue% = (1 − strength(current) / strength(base)) × 100
```

- Never negative. A set stronger than the base becomes the new base and has fatigue 0.
- Rounded to a whole percent.
- Computed **within one exercise only**. Never across exercises, never across a superset's members.
- Warm-up sets take no part at all — not as base, not as measured.
- Fewer than two working sets → null, not zero. The client shows a dash.
- `REPS_ONLY` → use reps in place of strength.
- `TIME` and `DISTANCE_TIME` → null.

### Derived

| Value | Definition |
|---|---|
| Exercise fatigue | fatigue of the **last** working set |
| Exercise average fatigue | mean over all working sets **except the base** |
| Session fatigue index | mean of exercise fatigue over exercises where it is defined |
| Weekly fatigue index | mean of session indices in that week |

Where the input set is empty, the result is null. Never substitute zero — zero and "not applicable" are different values and the charts will show the difference.

### Acceptance

Reproduce the table in `docs/08` §8.4 exactly:

| Set | Weight × reps | Strength | Fatigue |
|---|---|---|---|
| 1 | 100 × 5 | 116.7 | 0 % |
| 2 | 80 × 5 | 93.3 | 20 % |
| 3 | 80 × 4 | 90.7 | 22 % |
| 4 | 70 × 4 | 79.3 | 32 % |

And the dropset example: `100×8 → 80×6 → 60×5` gives strength **126.7** (first step), tonnage **1580**, reps **19**, in **one** set.

---

## 4. PERSONAL RECORDS

Five types per `docs/08` §8.5: max weight, max reps, max set tonnage, max estimated one-rep-max, max exercise tonnage in a session.

Rules:

- computed automatically on save; there is no endpoint to enter one;
- working sets only;
- for a multi-step set the **first step** contributes, consistent with strength;
- one row per (user, exercise, type) — unique constraint, replaced when beaten;
- store when it happened and which set produced it;
- **the response to finishing a session lists the records set during it**, so the client can celebrate them immediately (`docs/07` §7.7, §7.9);
- abandoned sessions count — they keep their sets and participate in metrics.

Note for later: if session deletion is ever added, records will need recomputation for the affected exercises. Leave a comment where that would go; do not build it.

---

## 5. READ ENDPOINTS

```
GET /api/v1/workouts                       history, paginated
    ?from&to&exerciseId&status
GET /api/v1/me/stats/summary?from&to       totals for a period
GET /api/v1/me/stats/weeks?from&to         weekly breakdown
GET /api/v1/me/stats/exercises/{id}        progress series for one exercise
    ?from&to&metric=WEIGHT|TONNAGE|ESTIMATED_1RM
GET /api/v1/me/records                     all personal records
GET /api/v1/me/records/{exerciseId}
GET /api/v1/me/stats/streak
```

Rules:

- every list is paginated; the series endpoints take a mandatory bounded range, maximum two years;
- a missing `from`/`to` defaults to the last 12 weeks, it does not mean "everything";
- responses carry the same shape the trainer view will need later — build it once.

### Weeks — the subtle part

Weekly grouping is computed **in the user's timezone**, with weeks starting **Monday** (ISO-8601).

A session started Sunday 23:50 in Kyiv belongs to that week, not the next one. Grouping by UTC will silently move sessions across week boundaries for anyone not on UTC, and the trainer's weekly summary will disagree with what the client remembers doing. Take the timezone from the user's settings, not from the request.

Per week, per `docs/09` §9.4: dates, session count, total tonnage, total reps, mean fatigue index.

---

## 6. STORED, NOT RECOMPUTED

Per `docs/31` item 34: metrics are computed **once, when the session is saved**, and stored next to it.

- Not recomputed on read.
- Not changed retroactively when the formula changes — a saved session keeps its numbers. The trainer must see what the client saw.
- The session-level and exercise-level values are stored so history lists and weekly summaries do not aggregate over step rows.

Aggregations over stored session-level values are fine. Aggregations that walk every step row to build a list of sessions are not.

### Backfill

Sessions recorded during prompt 45 have null fatigue and no records. Write a **one-off, idempotent backfill** command:

- processes sessions in batches, ordered by date;
- computes fatigue and strength;
- rebuilds personal records from scratch for affected users, in chronological order, so `achieved_at` is truthful;
- is safe to re-run;
- reports how many sessions and records it touched;
- is a command or profile-guarded runner, not something that fires on startup in production.

---

## 7. SHARED TEST VECTORS — do this properly

Per `docs/24` §24.7, the client computes tonnage and fatigue locally for immediate display while the server remains authoritative. **The formulas therefore exist in two codebases**, and they must not drift.

Produce a single JSON file of test vectors — inputs and expected outputs — covering:

- the worked example from `docs/08` §8.4;
- a dropset;
- a rest-pause;
- a superset;
- warm-up sets mixed with working sets;
- a single working set (fatigue null);
- `REPS_ONLY`, `TIME` and `DISTANCE_TIME` exercises;
- a set stronger than the base, mid-exercise;
- rounding edge cases.

Put it at `docs/testdata/metric-vectors.json`. The backend test suite runs against it. The frontend will run against the same file later. If the two implementations disagree, one file changes and both find out.

Keep the calculation itself in **one class** with no Spring dependencies, so it is trivially testable and trivially portable.

---

## 8. PERFORMANCE

History grows without bound: two years of training is tens of thousands of step rows.

- Every index from `docs/23-data-model.md` §23.10 must exist; add any the query plans demand and say which and why.
- The history list must **not** touch set or step rows — it reads stored session-level values only. Assert the query count.
- The weekly summary is **one query**, grouped in the database, not in Java over a full session list.
- The progress series is one query over sets of one exercise, bounded by the requested range.
- Records are a direct lookup on the unique key.
- Check the query plans on a seeded dataset of at least 200 sessions and report anything doing a sequential scan.

---

## 9. CODE STYLE

Unchanged. The points that matter here:

- the metric calculation is a **pure class**: no Spring, no repositories, no entities in, records in and out. This is what makes the test vectors possible;
- records for every response;
- **exhaustive `switch` with no `default`** over `MeasurementType` when deciding which metrics apply — adding a measurement type must break the build;
- `Optional` and nullable values handled explicitly; no `orElse(0)` hiding a missing value;
- `BigDecimal` or a documented rounding strategy for weights and tonnage — pick one, state it, apply it everywhere. Do not mix `double` arithmetic with stored decimals;
- Lombok rules as before; nothing on records.

No new patterns. A strategy per measurement type is not warranted — the exhaustive switch is the mechanism.

---

## 10. TESTING

1. The `docs/08` §8.4 table reproduces exactly, to the digit.
2. The dropset example: strength 126.7, tonnage 1580, reps 19, one set.
3. Fatigue over a rest-pause uses the first step.
4. Warm-ups are excluded as base and as measured value.
5. One working set → fatigue null, not zero.
6. A later set stronger than the base resets the base; no negative value appears.
7. `REPS_ONLY` uses reps; `TIME` and `DISTANCE_TIME` produce null.
8. Fatigue inside a superset is computed per exercise, never across.
9. All five record types are detected and reported in the finish response.
10. Beating a record replaces the row and updates the timestamp.
11. An abandoned session still produces metrics and records.
12. Weekly grouping puts a Sunday-23:50 Kyiv session in the correct week.
13. Weekly grouping matches the user's timezone, not UTC or the server's zone.
14. Backfill run twice produces identical results.
15. Backfill rebuilds records in chronological order.
16. The history list executes a bounded number of queries and touches no step rows.
17. The weekly summary is one query.
18. Every vector in `metric-vectors.json` passes.

---

## 11. DEFINITION OF DONE

- [ ] Fatigue, estimated strength and records are computed on save and stored.
- [ ] The worked example from `docs/08` reproduces exactly.
- [ ] Records are returned in the finish response.
- [ ] History, totals, weekly summary, progress series, records and streak endpoints all work and are paginated or range-bounded.
- [ ] Weekly grouping respects the user's timezone and starts on Monday.
- [ ] Backfill exists, is idempotent, and has been run against the development database.
- [ ] `docs/testdata/metric-vectors.json` exists and the test suite runs against it.
- [ ] The calculation lives in one Spring-free class.
- [ ] Query plans checked on 200+ sessions, no sequential scans on the hot paths.
- [ ] Modulith verification passes.

---

## 12. ANTI-GOALS

- **No fatigue computed over all steps of a dropset.**
- No zero written where null is meant.
- No recomputation of stored metrics on read.
- No retroactive change to already-saved sessions.
- No new module for statistics.
- No trainer-facing endpoints — prompt 48.
- No unbounded series or unpaginated list.
- No aggregation in Java over data the database can group.
- No `default` branch on `MeasurementType`.
- No charting library, no reporting framework, no materialised views. Plain queries until something is measurably slow.

---

## 13. ON FINISHING

Report:

1. Decisions not dictated by `docs/08`.
2. Any place where the document was ambiguous — especially around null versus zero, and rounding.
3. The rounding strategy you chose, exactly, so the frontend mirrors it.
4. Query counts and plans for history, weekly summary and progress series.
5. What the backfill touched.
6. Conventions this task adds, for `coaching` to follow next.
