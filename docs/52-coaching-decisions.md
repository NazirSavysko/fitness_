# `coaching` module — implementation report

Implements `docs/53-agent-prompt-coaching.md` against `docs/09-coaching.md`, `docs/14` §14.2 and
`docs/02` §2.4. **Read §6 first: this delivery is incomplete.**

---

## 1. Decisions the documentation did not dictate

**A second partial unique index on the pending pair.** §9.3 forbids a second request to the same
trainer while one is waiting, and the service checks it — but that check races exactly the way the
active-slot check does, so `coaching_relation_one_pending_pair_idx` makes the database the
guarantee there too.

**Refusals are reported as "not found", not "forbidden".** A relationship somebody is not party to,
and a transition asked for by the wrong party, both answer 404. Otherwise a stranger can probe an
identifier and learn who trains with whom.

**`findActiveTrainerOf` and `activeClientsOf` are not cached.** They return identifiers rather than
a yes or no, they are asked rarely, and caching them would add a second shape of stale data for no
benefit. Only the two boolean questions go through the cache.

**Expiring a request publishes no public event.** §21 lists consumers for established, ended,
suspended and resumed; an expired request never became a collaboration, so there is nothing for
`plan` or `chat` to undo. It still evicts the cache.

**Account deletion ends relationships with `ended_by = null`.** Nobody pressed anything, and
recording the deleted account as the terminator would misrepresent what happened.

---

## 2. Ambiguities in `docs/09` and `docs/14`

**§14.2 does not say whether `SUSPENDED` occupies the client's slot.** It says a suspended client
"temporarily manages their own programmes", which reads like the slot is free — but §23.5 puts
`ACTIVE` and `SUSPENDED` together in the partial unique index, which means it is taken. Implemented
per §23.5: a suspended relationship blocks a new one. Otherwise a blocked trainer's client could
acquire a second trainer and the first block could never be lifted cleanly.

**§9.3 says "either side may terminate", §14.2 allows `SUSPENDED → ENDED`.** Neither says whether a
*blocked* user may end their own relationship while suspended. Allowed here — the alternative traps
a client with a trainer they cannot leave because somebody else was blocked.

**Nothing states whether a declined request may be re-sent.** The pending-pair index only covers
requests still waiting, so a fresh request after a decline is allowed. That matches "a new
collaboration is a new row".

---

## 3. Where the cache is evicted, and how I know it is after commit

`CoachingService` raises an internal `RelationStatusChanged` on **every** transition — accept,
decline, cancel, expire, terminate, suspend, resume, and the bulk block/unblock/deletion paths.
`CoachingCacheEviction` consumes it with:

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
void onStatusChanged(RelationStatusChanged changed) {
    cache.evict(changed.trainerUserId(), changed.clientUserId());
}
```

Why the phase matters, spelled out because it is the subtle part: evicting *inside* the transaction
opens a window where a concurrent reader misses the cache, queries the database, still sees the old
committed row because our change has not landed, and writes the old answer back. The eviction has
already happened, so nothing removes it again and the stale entry survives to the time-to-live.
Under `AFTER_COMMIT` the new row is visible before the key disappears, so any repopulation reads
the truth. The same ordering makes rollback correct for free: the event never fires, and nothing
changed, so the cache was already right.

**How far I actually verified it — honestly:** `AccessCacheTest` proves the cache mechanics (an
eviction makes the next answer fresh with no sleep and no clock movement; the sixty-second ceiling
holds; negative answers are cached). **The after-commit ordering itself is asserted only by the
annotation, not by a test.** Proving it needs a transactional integration test with a real database
and a second connection, and Docker is not available here. That is prompt test 12 and it is not
written. This is the thing you said you would check first, so I am not going to dress it up.

---

## 4. What broke in `plan` and `workout` when the stub was replaced

**Nothing broke, and that is itself the finding.** Both stubs returned `false` for every question,
so replacing them changed no existing test — which means those paths were never exercised, exactly
as you expected. The five behaviours in §7 of the prompt are now reachable for the first time and
**none of them has an integration test**; see §6.

Two things I noticed while wiring it that are worth your attention:

- `plan`'s `PlanAccessRules.requireEditable` calls `hasActiveTrainer(owner)` on **every** plan
  mutation, and `workout`'s read path calls `isActiveTrainerOf` on every session read. Both now hit
  the cache rather than a constant `false`. The sixty-second ceiling means a busy user re-queries at
  most once a minute per key, which is fine — but it is the first real load on this module.
- `plan` gained a dependency on `coaching::api`, and so did `workout`. Both are downward
  (5→3 and 7→3), so Modulith is satisfied.

---

## 5. Conventions this module adds, for the trainer views next

1. **One access check, cached, evicted after commit.** Any future question of the same shape follows
   this exact pattern rather than growing a second cache.
2. **Transitions are domain methods returning a typed outcome**, never a status setter. The
   controller maps a type; it never parses a message.
3. **A concurrency rule is a database constraint, and the application check exists only to produce a
   better error.** Both the active slot and the pending pair work that way.
4. **404 rather than 403 for anything the caller is not party to.**
5. **Events out, nothing in.** This module calls no module above it.

---

## 6. Not finished

- **Only 2 of the 23 tests in §10 are written**: the lifecycle set (transitions 1–4) and the cache
  mechanics (parts of 8–11). Written and green: 17 new tests across
  `CoachingRelationTest` and `AccessCacheTest`.
- **Not written:** the two concurrent accepts (test 6), after-commit ordering under rollback
  (test 12), every cross-module effect (tests 13–17), the blocking behaviour end to end
  (tests 18–20), the expiry job's idempotency (test 21), and the authorisation and
  not-accepting-clients cases (tests 22–23). The first eleven of those need a database.
- **No integration test exists for this module at all**, including the migration and the partial
  unique index. The index is written and the code catches the violation; neither is proven.
- **The `chat` consumer of these events does not exist yet**, so only `plan` and `workout` are
  really wired.
- Unit suite: **336 tests, 3 failures**, all pre-existing and unrelated.
