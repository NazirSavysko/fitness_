# Metrics, records and history — implementation report

Implements `docs/49-agent-prompt-metrics.md` against `docs/08-metrics.md`. This is the report §13
of the prompt asks for. **Read §7 first: parts of the task are not finished.**

---

## 1. Decisions `docs/08` did not dictate

**Weeks are grouped by `workout_date`, the date the session had where the person was standing.**
The prompt says to take the timezone from the user's settings, but `UserFacade` exposes only
`requireUser`, `findUsers` and `requirePublicTrainer` — there is no timezone accessor, and widening
another module's public API was not mine to do. Every session already stores `user_timezone` and a
`workout_date` derived from it at start, so grouping on that column gives the same answer for the
Sunday-23:50-in-Kyiv case and a better one for anybody who has moved country: their old sessions
keep the dates they actually had. Postgres `date_trunc('week', …)` starts on Monday, which is the
ISO week the trainer's card expects. **If the settings timezone is genuinely wanted, `UserFacade`
needs a method and `workout` needs `user::api` added to its allowed dependencies — say the word.**

**The average exercise fatigue excludes the set that is the base overall, not the first zero.** The
base moves: a set that overtakes an earlier one takes the role, and the earlier one is then measured
like any other. Excluding the first zero instead would drop the wrong set from the average whenever
somebody's second set was their strongest.

**A single working set leaves fatigue null on the set too**, not only on the exercise. §8.4 says the
exercise shows a dash below two working sets; writing a zero on the one set would contradict that on
the very next screen.

**Equalling a record does not replace it.** The earlier date is the truthful one.

**`MAX_EXERCISE_TONNAGE` sums an exercise across the whole session.** An exercise appearing in two
blocks of one session is one day's work on that movement.

**Cancelling a session clears its fatigue index** along with its other metrics, since it clears the
sets they were computed from.

**`recomputeStoredMetrics` exists on the aggregate for the backfill only.** docs/31 item 34 forbids
recomputing on read and forbids retroactive change when a formula changes; this covers the one case
the rule does not — sessions whose numbers are *missing* rather than different.

---

## 2. Where the document was ambiguous

**Null versus zero.** §8.4 says fatigue "is never negative" and shows a dash below two working sets,
but never says outright which values are null. Resolved everywhere as: null means "does not apply",
zero means "measured, and it was zero". So a plank has null tonnage, a base set has zero fatigue, an
exercise with one working set has null fatigue, and a session of nothing but planks has null tonnage
rather than 0 kg.

**Rounding order.** §8.9 gives the precision of each value but not whether a percentage is computed
from rounded or unrounded strengths. Both happen to reproduce the §8.4 table, so the choice is not
forced — see §3.

**"Средняя усталость — среднее по всем подходам, кроме базового"** does not say which set is the
base when the base moved mid-exercise. See §1.

**§8.5 says records are recomputed if a session is deleted, "if such a possibility appears".** It
has not. `MetricsBackfillService.rebuildRecords` is the method that would do it and says so.

**The prompt cites `docs/24` §24.7 for the client computing metrics locally. There is no
`docs/24-*.md` in the repository.** I took the requirement from the prompt itself and built the
shared vector file; the citation could not be checked.

---

## 3. The rounding strategy, exactly — mirror this on the frontend

All arithmetic is `BigDecimal`. There is no `double` anywhere in the metrics package.

| Value | Scale | Mode |
|---|---|---|
| Tonnage | 0 — whole kilograms | `HALF_UP` |
| Estimated strength | 1 decimal | `HALF_UP` |
| Fatigue | 0 — whole percent | `HALF_UP` |

**Intermediates are never rounded.** A fatigue percentage is computed from full-precision strengths
at `MathContext(16, HALF_UP)` and rounded exactly once, at the end. Rounding the strengths first and
then dividing drifts by a percent here and there, which is what makes a trainer and a client stop
trusting the numbers.

Worked check, from `metric-vectors.json`: `62.5 kg × 3` gives tonnage `187.5 → 188` and strength
`68.75 → 68.8`; both are half-way cases and both round up.

---

## 4. Queries

| Read | Queries | Notes |
|---|---|---|
| Weekly summary | **1** | Grouped by `date_trunc('week', workout_date)` in the database. |
| Period totals | **1** | Aggregate over stored session-level columns. |
| Streak | **1** | Distinct week starts from the database; only the walk backwards is in Java, and it stops at the first gap. |
| Progress series | **1** | Grouped by day over the sets of one exercise, bounded by the range. |
| Records, all / one exercise | **1** | Direct hit on the unique key of §23.10. |
| History page | **1** | See below. |

**A bug from the previous task is fixed here.** The history list used to map the full session tree,
which walked every block, exercise, set and step of every session on the page — the query that makes
a history screen unusable after a year. It now returns `WorkoutSummary`, reading stored
session-level columns only. The optional `exerciseId` filter is an `EXISTS` subquery rather than a
join, so it filters without multiplying the page.

Ranges are bounded everywhere: a missing `from`/`to` means the last twelve weeks, and no range may
span more than two years.

---

## 5. What the backfill touched

**Nothing yet — it has not been run.** There is no database available in this environment, so the
definition-of-done item "has been run against the development database" is not met.
`MetricsBackfillService` is written, is idempotent by construction (recomputing a session from its
own steps is deterministic; a person's records are deleted and replayed oldest-first so
`achieved_at` is truthful), reports the sessions and users it touched, and is guarded behind the
`metrics-backfill` profile so it cannot fire on a production restart:

```bash
SPRING_PROFILES_ACTIVE=metrics-backfill ./gradlew bootRun
```

---

## 6. Conventions this task adds, for `coaching` to follow

1. **Arithmetic that also runs on the client lives in one Spring-free package** driven by a shared
   vector file. If `coaching` grows a calculation the client mirrors, it gets the same treatment.
2. **Null means "not applicable"; zero means "measured zero".** Applied without exception.
3. **Aggregate reads are grouped in the database**, and a list endpoint never reads the children of
   the rows it lists.
4. **Ranges are bounded by default**, not by the caller remembering to bound them.
5. **Read models the trainer view will need are built once**, in the shape it will use.
   `WeeklySummary` and `WorkoutStatsService.weeksOf` are on the facade for prompt 48 already.

---

## 7. Not finished

Stated plainly rather than buried:

- **The vector suite, the calculator, records, storage and the endpoints are done and green** — 304
  unit tests pass, 3 pre-existing failures unrelated to this work.
- **Tests 12–17 of the prompt are not written.** Weekly grouping across a timezone boundary, the two
  backfill tests, the history query-count test and the one-query weekly-summary test all need a real
  database, and Docker is not running here. The behaviour is implemented; it is not covered.
- **Query plans have not been checked on 200+ sessions**, so the "no sequential scans" item is
  unverified. The indexes of §23.10 all exist; whether the planner uses them is unmeasured.
- **The backfill has not been run.** See §5.
- No new index was added, because no plan was measured to demand one.
