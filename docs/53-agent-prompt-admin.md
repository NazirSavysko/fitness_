# Agent Prompt — `admin` module (administration)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: every other module is complete. This is the last backend task.

---

## ROLE

You are a senior Java backend engineer completing the backend of a modular monolith fitness application. You are implementing the **`admin` module**: account management, blocking, catalogue moderation and an audit log.

Until now these tasks were done with SQL by hand, which was the right trade-off. This task replaces that.

**`admin` is the only module allowed to read across several modules at once** — and precisely because of that, what it may *not* see matters more than what it may.

---

## 1. READ FIRST

- `docs/13-admin.md` — the specification. Primary source.
- `docs/02-roles-and-access.md` §2.3 — the last column of the matrix is this module's boundary.
- `docs/21-cross-cutting.md` §21.2 — blocking.
- `docs/23-data-model.md` §23.9 — the log.
- `docs/31-decisions.md` — items 11, 14.

Position:

```
admin  (level 8)  →  depends on: auth, user
```

Only through their public facades. Never their tables.

---

## 2. WHAT ADMIN MAY NOT SEE

Start here, because it is the part that gets violated by accident while building something else.

Per `docs/13` §13.2 and `docs/02` §2.3, an administrator **must not**:

- read messages;
- watch videos;
- see users' personal exercises;
- see fitness data, programmes or workout history;
- act on behalf of a user — no impersonation, no "log in as", no token minting;
- modify or delete audit log entries.

Two of these deserve emphasis:

**No impersonation.** It is the single most requested administrative feature and the one that destroys every guarantee the rest of the system makes. There is no endpoint, no flag, no debug path. If support ever needs it, it is a product decision with consent, not a convenience.

**The audit log is append-only.** Enforce it at the database level — revoke UPDATE and DELETE on that table for the application role. A log an administrator can edit is not a log.

Write a test asserting that no admin endpoint returns message content, video links, personal exercises or workout data. Check the **actual serialised responses**, not intent.

---

## 3. SCOPE

### In scope

1. Account list with search and filters.
2. Account card.
3. Block and unblock, with a mandatory reason.
4. Grant and revoke the trainer role.
5. Cancel a requested account deletion.
6. Common catalogue management — through `exercise`'s facade.
7. Reviewing exercises proposed by users.
8. Reference data management: muscle groups, equipment, specialisations.
9. The audit log: writing, reading, filtering.
10. System metrics.

### Out of scope

Impersonation. Reading user content of any kind. Data export. Bulk operations on many accounts. Analytics dashboards. Frontend.

---

## 4. ROLE AND ACCESS

- Every endpoint requires `ROLE_ADMIN`, enforced by method security, not by a URL pattern alone.
- `ADMIN` is granted **only manually, outside the application** — a SQL statement or a management command, per `docs/31` item 11. There is no endpoint that grants it, not even for another administrator.
- An administrator cannot block their own account.
- Administrators see each other's actions in the log; there is no private administration.

---

## 5. THE ENDPOINTS

```
GET    /api/v1/admin/accounts            list, search, filters, paginated
GET    /api/v1/admin/accounts/{id}       card
POST   /api/v1/admin/accounts/{id}/block      { reason }
POST   /api/v1/admin/accounts/{id}/unblock
POST   /api/v1/admin/accounts/{id}/roles/trainer
DELETE /api/v1/admin/accounts/{id}/roles/trainer
POST   /api/v1/admin/accounts/{id}/cancel-deletion

GET    /api/v1/admin/exercises           common catalogue, including hidden
POST   /api/v1/admin/exercises
PATCH  /api/v1/admin/exercises/{id}
POST   /api/v1/admin/exercises/{id}/hide
GET    /api/v1/admin/exercise-submissions
POST   /api/v1/admin/exercise-submissions/{id}/accept
POST   /api/v1/admin/exercise-submissions/{id}/reject   { reason }

GET/POST/PATCH  /api/v1/admin/muscle-groups
GET/POST/PATCH  /api/v1/admin/equipment
GET/POST/PATCH  /api/v1/admin/specializations

GET    /api/v1/admin/audit-log           filters, paginated
GET    /api/v1/admin/metrics
```

**The account card** shows: name, email, roles, status, registration date, last login, workout count, and either the number of clients or whether a trainer is present. Counts only — **no content**. The workout count comes from a `WorkoutFacade` method returning a number, not a list.

**Search and filters:** by email or name substring, by role, by status, by registration date range, by activity. Paginated, always.

---

## 6. BLOCKING

Per `docs/13` §13.4 and `docs/21` §21.2:

1. **The reason is mandatory.** An empty or whitespace-only reason is rejected. It ends up in the log and in what the blocked person sees.
2. `admin` calls `auth`, which blocks login and terminates every session immediately.
3. `auth` publishes `AccountBlocked`; `coaching` **suspends** relationships rather than ending them.
4. On unblock, everything returns.
5. Data is never deleted by a block.
6. The blocked person sees the reason at login.

`admin` does none of this itself. It calls `auth` and lets the events do the rest — it does not touch coaching relationships, and it does not know they exist.

---

## 7. THE AUDIT LOG

Every administrative action, without exception: who, what, when, on what, why, from which address.

- Append-only. UPDATE and DELETE revoked at the database level for the application role — **write the migration that does this**.
- Written in the same transaction as the action. If the action succeeds, the entry exists; if the entry cannot be written, the action does not happen.
- **Not removed when an account is deleted** (`docs/21` §21.1) — the subject reference is anonymised, the entry stays.
- Readable and filterable by administrator, by action type, by date, by subject.
- Never contains user content: no message text, no video link. The identifier of the object acted upon, and nothing more.

Implement the write as a single point — an aspect, or one method every administrative service calls. Twelve endpoints each remembering to log is eleven opportunities to forget. **Write an architecture test** asserting every mutating admin endpoint produces an entry.

---

## 8. SYSTEM METRICS

Per `docs/13` §13.1, aggregate numbers only:

- accounts total, by role, by status;
- accounts active over 7 and 30 days;
- workouts total and over 7 days;
- active coaching relationships;
- storage volume and file count;
- exercises in the catalogue, submissions pending.

Each comes from the owning module's facade as **a number**. `admin` does not run aggregate queries against other modules' tables. If a facade lacks a counting method, add it there — that is the only reason to touch another module in this task.

Cache these for a few minutes. Nobody needs a live count, and an uncached metrics page over full tables is a self-inflicted outage.

---

## 9. CODE STYLE

As established. Specific here:

- **exhaustive `switch` with no `default`** over the account status and the admin action type;
- records for every response; **narrow records built for administration**, never another module's response reused — the reuse is exactly how content leaks in;
- everything through facades; no cross-module queries;
- method security on every endpoint;
- Lombok as before, nothing on records;
- everything paginated.

The interface may be plain. The access rules may not.

---

## 10. TESTING

**Access**

1. Every endpoint rejects a non-administrator.
2. A user cannot grant themselves `ADMIN` by any route.
3. No endpoint grants `ADMIN`.
4. An administrator cannot block themselves.

**Data exposure**

5. No admin response contains message text.
6. No admin response contains a video link.
7. No admin response contains personal exercises.
8. No admin response contains fitness data, programmes or workout details.
9. The account card contains counts only.

**Blocking**

10. Blocking without a reason is rejected.
11. Blocking terminates all sessions.
12. Blocking suspends coaching relationships without ending them.
13. Unblocking restores them.
14. The blocked person sees the reason at login.

**The log**

15. Every mutating endpoint writes an entry — the architecture test.
16. UPDATE and DELETE on the log fail at the database level.
17. A failed action writes no entry.
18. An entry survives deletion of the account it refers to, anonymised.
19. The log contains no user content.

**Catalogue and metrics**

20. Accepting a submission creates a common exercise and notifies the author.
21. Rejecting requires a reason.
22. Metrics are cached and no query scans a full table on every request.

---

## 11. DEFINITION OF DONE

- [ ] Migrations create the `admin` schema and **revoke UPDATE and DELETE on the log**.
- [ ] Account list, card, block, unblock, role management and deletion cancellation all work.
- [ ] Catalogue and reference data management work through `exercise`.
- [ ] Submissions can be accepted and rejected.
- [ ] The audit log records every administrative action and cannot be modified.
- [ ] The architecture test for logging passes.
- [ ] Metrics work and are cached.
- [ ] No admin endpoint exposes user content — verified against real serialised responses.
- [ ] No impersonation exists anywhere.
- [ ] All tests from §10 pass.
- [ ] Modulith verification passes; `admin` depends on `auth` and `user` only, plus counting methods on other facades.

---

## 12. ANTI-GOALS

- No impersonation, in any form.
- No reading of messages, videos, personal exercises, fitness data or workout content.
- No editable audit log.
- No endpoint granting `ADMIN`.
- No cross-module queries — facades only.
- No reuse of another module's response record.
- No blocking without a reason.
- No bulk operations across many accounts.
- No unpaginated list.
- No `default` branch on our own enums.

---

## 13. ON FINISHING — this is the last backend task

Report the usual, plus a closing summary:

1. Decisions not dictated by `docs/13`.
2. Which facades you had to extend with counting methods, and why.
3. **The complete list of fields every admin endpoint returns**, so I can check it against `docs/02` §2.3 myself.
4. How the log's immutability is enforced and how you verified it.
5. **A backend closing statement:** which items in `docs/34-implementation-checklist.md` you believe are now DONE, which are PARTIAL, and which were never built. Be honest — this list decides what gets fixed before the frontend starts, and an over-optimistic answer only costs me time later.
