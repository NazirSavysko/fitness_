# Agent Prompt — `coaching` module (trainer ↔ client relationships)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: `auth`, `user`, `exercise`, `plan`, `workout` and the metrics task are complete.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. You are implementing the **`coaching` module** — the relationship between a trainer and a client.

This is a small module by line count and a large one by consequence. **Almost every authorisation decision above level 3 asks it one question**, and if that question is answered wrongly or too late, a trainer keeps reading a client's data after the relationship ended.

Treat it as a security module, not a CRUD module.

---

## 1. READ FIRST

- `docs/09-coaching.md` §9.1–9.3, §9.5 — the specification.
- `docs/02-roles-and-access.md` §2.2, §2.3, §2.4 — the access model.
- `docs/14-object-states.md` §14.2 — the relationship lifecycle. **All eight states, all transitions.**
- `docs/21-cross-cutting.md` §21.2, §21.3, §21.4 — the events.
- `docs/23-data-model.md` §23.5 — the schema.
- `docs/31-decisions.md` — items 12, 13, 15.

Position:

```
coaching  (level 3)  →  depends on: user
```

Nothing else. If you want to call `plan`, `workout` or `chat`, you have inverted the hierarchy — stop and report it.

---

## 2. SCOPE

### In scope

1. Requests from a client, invitations from a trainer.
2. Accept, decline, cancel, expire.
3. The active relationship, with the **one-active-trainer-per-client** rule enforced in the database.
4. Suspension and resumption on account block and unblock.
5. Termination by either side.
6. History of past relationships.
7. **The access-check method and its cache.** See §4 — this is the heart of the task.
8. Events for the cross-cutting operations.
9. Replacing the temporary `CoachingPort` implementations in `plan` and `workout`.
10. The scheduled job that expires unanswered requests.

### Out of scope

- **The trainer directory** — searching and listing trainers. Trainer profiles belong to `user`, and so does searching them. If that endpoint does not exist yet, add it to `user`, not here. `coaching` does not own profile data.
- The trainer's client card with weekly summaries — that is prompt 49.
- `chat`, `media`, `notification`, `admin`, frontend.

---

## 3. STATES — implement all of them

From `docs/14` §14.2. Eight states, and the transitions between them are the whole module:

```
(нет связи) ──клиент отправил запрос──────> PENDING_TRAINER
(нет связи) ──тренер отправил приглашение─> PENDING_CLIENT

PENDING_*   ──принято────────────────────> ACTIVE
PENDING_*   ──отклонено──────────────────> DECLINED
PENDING_*   ──отменено отправителем──────> CANCELLED
PENDING_*   ──30 дней без ответа─────────> EXPIRED

ACTIVE      ──любая сторона завершила────> ENDED
ACTIVE      ──сторону заблокировали──────> SUSPENDED
SUSPENDED   ──разблокировали─────────────> ACTIVE
SUSPENDED   ──любая сторона завершила────> ENDED
```

Rules:

- `DECLINED`, `CANCELLED`, `EXPIRED` and `ENDED` are terminal. A new collaboration is a **new row**, never a resurrection.
- Only the **recipient** may accept or decline; only the **sender** may cancel.
- **The access check returns true only for `ACTIVE`.** `SUSPENDED` is not access.
- Model the transitions as domain methods (`accept()`, `decline()`, `terminate(by)`, `suspend()`, `resume()`) that reject invalid transitions. Not a settable status field.
- Use an exhaustive `switch` over the state with **no `default`**.

---

## 4. THE ACCESS CHECK — the core of this module

Four modules ask the same question on nearly every request: `plan`, `workout`, `chat`, and later the trainer views.

```java
public interface CoachingFacade {
    boolean hasActiveRelation(UUID trainerId, UUID clientId);
    Optional<UUID> findActiveTrainerOf(UUID clientId);
    boolean hasActiveTrainer(UUID clientId);
    List<UUID> activeClientsOf(UUID trainerId);
}
```

### One implementation, no copies

`docs/02` §2.4: the answer is produced by **one method**. If you find the same query written in two places, one of them is a future bug — the two will drift, and only one will be fixed.

### Caching, and why it is dangerous here

The question is asked constantly, so it is cached. That cache is the single most dangerous object in the codebase: **a stale entry means a trainer reading a client's data after the relationship ended.**

Requirements:

- cache on `(trainerId, clientId)` and on `clientId`;
- **evict on every status transition** — accept, decline, cancel, expire, terminate, suspend, resume;
- **evict after the transaction commits, not inside it.** Evicting inside the transaction lets a concurrent read repopulate the cache with the old value before the commit lands, and the stale entry survives;
- also set a **short time-to-live, 60 seconds**, as a safety net. If an eviction is ever missed, the damage window is a minute rather than forever;
- cache negative answers too — "no relation" is the common case and it is what protects the data;
- an in-memory cache is correct here. Do not add Redis.

Write a test that terminates a relationship and asserts the very next access check returns false, with no sleep and no cache warm-up trick.

---

## 5. THE ONE-ACTIVE-TRAINER RULE — enforce it in the database

`docs/31` item 12. A client has at most one relationship in `ACTIVE` or `SUSPENDED`.

Application-level checking is not sufficient. Two requests accepted at the same moment both read "no active relation" and both insert. **Use a partial unique index:**

```sql
CREATE UNIQUE INDEX uq_coaching_active_client
    ON coaching_relation (client_user_id)
    WHERE status IN ('ACTIVE', 'SUSPENDED');
```

Catch the constraint violation and turn it into a specific error code. Do not let a raw database exception reach the client, and do not rely on the application check alone.

Test it with two concurrent accepts: exactly one succeeds, the other gets the specific error.

---

## 6. EVENTS

Published by this module, consumed elsewhere. `coaching` knows nothing about what happens next.

| Event | Consumers per `docs/21` |
|---|---|
| `CoachingRelationEstablished` | `plan` removes the client's edit rights; `chat` creates the dialogue; `notification` |
| `CoachingRelationEnded` | `plan` hands the programme back to the client; `chat` closes the trainer's access; `notification` |
| `CoachingRelationSuspended` | `plan` temporarily restores the client's edit rights; `notification` |
| `CoachingRelationResumed` | the reverse |

Consumed by this module:

| Event | Reaction |
|---|---|
| `AccountBlocked` | suspend the account's active relationships |
| `AccountUnblocked` | resume them |
| `AccountDeletionRequested` | terminate all active relationships |

> `coaching` must not call `plan`, `chat` or `notification`. It publishes and forgets. This is what keeps a level-3 module from depending on level 4 and above.

---

## 7. REPLACE THE TEMPORARY PORTS

`plan` and `workout` shipped stubs returning `false`. Wire the real implementation and **delete the stubs**. Assert in a test that no temporary implementation remains on the classpath.

Check the consequences, because until now every one of these paths was dead code:

- a client with an active trainer can no longer edit their own programmes;
- a trainer can create and edit programmes for their active clients;
- a trainer can read their active clients' sessions;
- a client with a trainer can attach video to a set;
- when a relationship ends, all four of those flip immediately.

**Each of these needs an integration test.** They were unverifiable before; now they are the point.

---

## 8. RULES FROM THE SPECIFICATION

Per `docs/09` §9.3, enforce all of them in the service layer:

- a request cannot be sent while the client already has an active trainer;
- a second request to the same trainer cannot be sent while one is pending;
- a request cannot be sent to a trainer who has switched off `acceptingClients` — ask `user`;
- either side may terminate, without the other's consent;
- terminated relationships are kept, never deleted;
- a request unanswered for 30 days expires, via a daily job;
- both sides are informed of any status change — by event.

Authorisation: only the two parties to a relationship may see or act on it. A request for somebody else's relationship returns 404, not 403.

---

## 9. CODE STYLE

As established. What matters here:

- transitions are domain methods, never a public status setter;
- **exhaustive `switch` over the status with no `default`** — a new state must break the build;
- `sealed interface` for the outcome of a transition attempt (`Accepted` / `Rejected(reason)` / `Conflict`), so the controller maps a type rather than parsing a message;
- records for DTOs and events; no entity crosses the controller boundary;
- Lombok as before: `@RequiredArgsConstructor`, `@Getter`, `@Slf4j`; never `@Data`, `@Setter` on entities, or anything on a record;
- every field `final` unless JPA forbids it; constructor injection only.

No new patterns. There is no varying algorithm here.

---

## 10. TESTING

**Lifecycle**

1. Every transition in `docs/14` §14.2 works.
2. Every transition **not** in that list is rejected.
3. Only the recipient can accept; only the sender can cancel.
4. Terminal states accept no further transitions.

**The one-trainer rule**

5. A second active relationship for the same client is rejected.
6. Two concurrent accepts: exactly one succeeds, the other gets the specific error code.
7. A `SUSPENDED` relationship still blocks a new one.

**The access check and its cache**

8. `hasActiveRelation` is true only for `ACTIVE`.
9. **Terminating makes the next check false immediately** — no sleep, no cache manipulation.
10. Suspending makes it false; resuming makes it true.
11. Negative answers are cached and still correct after a relationship is created.
12. Eviction happens after commit: a rolled-back transaction leaves the cache correct.

**Effects on other modules**

13. A client with a trainer cannot edit their own programme.
14. A trainer can edit an active client's programme.
15. A trainer cannot edit a former client's programme.
16. A trainer can read an active client's sessions and cannot read a former client's.
17. Video upload becomes possible on establishment and impossible on termination.

**Blocking**

18. Blocking a trainer suspends all their relationships.
19. Suspended clients regain the right to edit their own programmes.
20. Unblocking restores everything.

**Jobs and authorisation**

21. A request older than 30 days expires; the job is idempotent.
22. A third party gets 404 for somebody else's relationship.
23. A request to a trainer not accepting clients is rejected.

---

## 11. DEFINITION OF DONE

- [ ] Migrations create the `coaching` schema per `docs/23` §23.5, **including the partial unique index**.
- [ ] All eight states and every listed transition work; nothing else does.
- [ ] The access check is one method, cached, evicted after commit, with a 60-second time-to-live.
- [ ] Temporary ports in `plan` and `workout` are replaced and deleted.
- [ ] All four events are published; the three consumed ones are handled.
- [ ] The expiry job runs and is idempotent.
- [ ] All tests from §10 pass.
- [ ] Modulith verification passes; `coaching` depends on `user` only.

---

## 12. ANTI-GOALS

- **No second copy of the access check.**
- No cache without eviction on every transition.
- No eviction inside the transaction.
- No Redis or external cache.
- No reliance on an application-level check for the one-trainer rule — the index is the guarantee.
- No call from `coaching` to `plan`, `workout`, `chat` or `notification`.
- No trainer directory here — it belongs to `user`.
- No weekly summaries or client cards — that is prompt 49.
- No resurrection of a terminated relationship; a new collaboration is a new row.
- No public status setter.
- No `default` branch on the status enum.

---

## 13. ON FINISHING

Report:

1. Decisions not dictated by the documentation.
2. Anything ambiguous in `docs/09` or `docs/14`.
3. **Exactly where the cache is evicted and how you verified it happens after commit.** This is the thing I will check first.
4. What broke in `plan` and `workout` when the real port replaced the stub — those paths were dead until now, and I expect something to have been wrong.
5. Conventions this module adds, for the trainer views next.
