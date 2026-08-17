# Agent Prompt — trainer views and client card

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: `plan`, `workout`, metrics and `coaching` are complete.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. This task makes the **trainer side** actually usable: the client list, the client card with a weekly breakdown, and reading a client's session in full.

**This is not a new module.** It is a set of read endpoints added to `user`, `plan` and `workout`, all guarded by the same access check from `coaching`. Do not create a `trainer` module.

Almost every endpoint in this task exposes one person's private data to another person. **The authorisation check is the feature**; the queries are the easy part.

---

## 1. READ FIRST

- `docs/09-coaching.md` §9.4 — the client card, step by step. Primary source.
- `docs/02-roles-and-access.md` §2.3 — the access matrix. Every row applies here.
- `docs/05-program-builder.md` §5.2 — who may edit a programme.
- `docs/08-metrics.md` §8.8 and the weekly summary from prompt 46 — reuse it, do not rewrite it.
- `docs/31-decisions.md` — items 13, 20.

---

## 2. THE GUARD — build this first

Every endpoint below takes a `clientId` and must answer the same question: *is the caller an active trainer of this client, right now?*

There will be roughly a dozen such endpoints across three modules. **A check written a dozen times is a check that will be missing from one of them**, and that one is a data leak.

Build one guard and route everything through it:

```java
// in shared/security
@Component
@RequiredArgsConstructor
public class TrainerAccessGuard {
    private final CoachingFacade coaching;

    /** Throws AccessDeniedException — mapped to 404, never 403 — when the
     *  caller is not an active trainer of this client. */
    public void requireActiveClient(UUID trainerId, UUID clientId) { … }
}
```

Requirements:

- **404, never 403.** A 403 confirms the client exists. A trainer probing identifiers must learn nothing.
- The guard calls `CoachingFacade` and nothing else. It does not query the coaching tables, and it does not cache — the cache lives in `coaching`.
- **Write an architecture test** asserting that every controller method whose path contains `{clientId}` calls the guard. Reflection or ArchUnit, your choice. This test is the deliverable that matters most in this task: it is what stops the thirteenth endpoint, added in six months, from forgetting.
- A caller asking about themselves is not a special case — a trainer is not their own client.

---

## 3. WHERE EACH ENDPOINT LIVES

The client list needs three things: the relationship (`coaching`, level 3), name and photo (`user`, level 2), and recent activity (`workout`, level 7).

**`coaching` cannot reach `workout`** — that would invert the hierarchy. So the screen is composed by the client from two calls, exactly as in `docs/22` §22.1: the API returns entities, not screens.

```
GET  /api/v1/trainer/clients                    → coaching  (+ user for names)
POST /api/v1/trainer/clients/activity           → workout   (bulk, by client ids)

GET  /api/v1/clients/{clientId}/profile         → user      (fitness profile)
GET  /api/v1/clients/{clientId}/plan            → plan      (active programme)
GET  /api/v1/clients/{clientId}/weeks           → workout   (weekly summary)
GET  /api/v1/clients/{clientId}/workouts        → workout   (sessions of a week)
GET  /api/v1/workouts/{workoutId}               → workout   (already exists)
```

> If you feel the urge to add a module that composes these, or to let `coaching` call `workout`, stop and report it. Two calls from the client is the correct cost of keeping the hierarchy intact.

---

## 4. THE ENDPOINTS

### 4.1 Client list — `coaching`

Returns the trainer's active clients: client id, name, photo id, relationship start date, status.

Sorted per `docs/09` §9.4 as far as this module can: most recently started first. Activity-based sorting happens on the client, once it has merged in the activity call.

Names and photos come from `UserFacade` in **one bulk lookup**, not a loop.

### 4.2 Activity summary — `workout`

```
POST /api/v1/trainer/clients/activity
{ "clientIds": ["…", "…"] }
```

Per client: sessions in the last 7 days, date of the last session, total tonnage in the last 7 days.

Rules:

- **the guard runs for every id in the list**; ids the caller has no right to are silently dropped from the response, not reported as errors. Reporting them tells the caller which identifiers exist;
- at most 200 ids per request;
- **one query for the whole list.** A loop here is N+1 dressed as a bulk endpoint — assert the query count in a test.

A POST is used deliberately: the id list can be long, and URL length limits are a bad reason to break a screen.

### 4.3 Client profile — `user`

Age, height, current weight and its recent trend, goal, experience level. Everything the trainer needs and **nothing more**: no email, no settings, no session list.

`docs/02` §2.3 is explicit — the trainer does not see the client's contact email. Check what the existing profile response returns and make sure the trainer's view is a **separate, narrower record**, not the owner's response reused.

### 4.4 Active programme — `plan`

The client's active programme, full tree, read via the same endpoint shape the owner uses but guarded for the trainer.

The trainer may **edit** it — that already works from prompt 44 via `CoachingPort`, which is now backed by the real implementation. Verify end to end: assign a programme to a client, edit it, confirm the client sees the change and cannot edit it themselves.

### 4.5 Weekly summary — `workout`

```
GET /api/v1/clients/{clientId}/weeks?from=&to=
```

Per week: dates, session count, total tonnage, total repetitions, mean fatigue index.

**Reuse the implementation from prompt 46.** The same method serves `/me/stats/weeks` and this endpoint; only the subject differs. Two implementations will disagree within a month, and the trainer will be the one who notices.

**The client's timezone, not the trainer's.** A trainer in another country must see the client's weeks exactly as the client sees them. Take the zone from the client's settings. Write a test with trainer and client in different zones.

Default range if unspecified: the last 12 weeks. Maximum: two years.

### 4.6 Sessions of a week — `workout`

```
GET /api/v1/clients/{clientId}/workouts?weekStart=2026-08-10
```

Per session: date, day name, duration, tonnage, repetitions, fatigue index, whether video is attached.

### 4.7 Full session

The existing endpoint, now reachable by a trainer. Check that the response includes everything `docs/09` §9.4 requires:

- exercises in order, **with the block structure preserved** — a superset must be visibly a superset, not a flat list;
- per set: number, plan, actual, tonnage, fatigue percentage, warm-up and to-failure markers, dropset steps;
- exercise totals and session totals;
- the client's notes;
- video attached to the specific set it belongs to.

**Plan and actual side by side.** Without both, the trainer cannot tell whether the client under-performed or deliberately changed the load.

---

## 5. WHAT THE TRAINER MAY NOT DO

Enforced in the service layer and tested explicitly:

- **not modify a session** — no editing sets, no adding sets, no deleting;
- not delete a client's programme, only edit it;
- not see the client's email, settings or active logins;
- not read the client's personal exercises outside a programme they were used in;
- not see anything at all once the relationship ends — every endpoint in this task returns 404 from that moment.

The last one deserves its own test per endpoint, not one shared test. This is the failure that matters.

---

## 6. CODE STYLE

As established. Specific to this task:

- **A separate response record per audience.** `ClientProfileResponse` is not `MyProfileResponse` with fields blanked out. Reusing the owner's record and hoping to null things out is how the email leaks.
- Records for everything; manual mapping.
- Bulk lookups through facades, never loops across a module boundary.
- Lombok as before; nothing on records.
- Every list paginated or range-bounded.
- No new module, no new schema, no new table.

---

## 7. TESTING

**The guard**

1. Every endpoint with `{clientId}` rejects a caller who is not the active trainer.
2. Rejection is 404, not 403.
3. The architecture test finds no endpoint bypassing the guard.
4. After termination, every endpoint returns 404 — one test per endpoint.
5. A suspended relationship also returns 404.

**Composition and performance**

6. The client list makes one bulk call to `user`, not one per client.
7. The activity endpoint is one query for 50 clients.
8. Ids the caller has no right to are dropped silently, and the response does not reveal them.
9. More than 200 ids is rejected.

**Weeks**

10. The weekly summary matches `/me/stats/weeks` for the same client, value for value.
11. Weeks are computed in the client's timezone: trainer in UTC, client in Kyiv, a Sunday-23:50 session lands in the same week for both.

**Data exposure**

12. The client profile response contains no email and no settings.
13. A trainer cannot modify a session — every mutating endpoint rejected.
14. A trainer can edit the client's programme; the client cannot.

**Session view**

15. A superset is returned as a superset, with block structure intact.
16. Plan and actual are both present per set.
17. Dropset steps are present.

---

## 8. DEFINITION OF DONE

- [ ] `TrainerAccessGuard` exists and every `{clientId}` endpoint uses it.
- [ ] The architecture test enforcing that passes.
- [ ] Client list, activity summary, profile, programme, weeks, sessions of a week and full session all work end to end through Swagger.
- [ ] Weekly summary shares its implementation with `/me/stats/weeks`.
- [ ] Weeks use the client's timezone.
- [ ] Trainer cannot write to any client data except the programme.
- [ ] Every endpoint returns 404 after the relationship ends.
- [ ] No new module, no new table.
- [ ] All tests from §7 pass, including the query-count tests.
- [ ] Modulith verification passes; no new dependency between modules.

---

## 9. ANTI-GOALS

- **No `coaching → workout` dependency**, and no composition module.
- No duplicated weekly-summary implementation.
- No reuse of the owner's profile record for the trainer's view.
- No 403 where 404 is required.
- No per-client loop across a module boundary.
- No trainer write access to sessions.
- No comments on sessions or videos — that is the `chat` task, prompt 50.
- No caching of the access check here; it lives in `coaching`.
- No screen-shaped endpoint that returns the whole client card in one response.

---

## 10. ON FINISHING

Report:

1. The full list of endpoints you added and which module each lives in.
2. How the architecture test enforcing the guard works, and what it would catch.
3. Query counts for the client list and the activity endpoint.
4. Anything the trainer can currently see that `docs/02` §2.3 does not permit — check the actual serialised responses, not the intent.
5. Anything that pushed you toward an upward dependency.
