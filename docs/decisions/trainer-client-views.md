# Trainer client views — implementation decisions

Step 10 of docs/30, built from the prompt in docs/49. The four screens of
docs/09 §9.4: the client list, the client card, the weekly history and the
sessions inside a week.

`coaching` itself — the relationships, the access check and its cache — was
finished in step 9. What was missing was every reading endpoint above it, which
is why the docs/34 audit of 31 August could mark the module complete and the
stage incomplete at the same time.

## The six endpoints and who owns them

| Route | Module | Level |
|---|---|---|
| `GET /api/v1/trainer/clients` | `coaching` | 3 |
| `GET /api/v1/clients/{clientId}/profile` | `user` | 2 |
| `GET /api/v1/clients/{clientId}/plan` | `plan` | 5 |
| `GET /api/v1/clients/{clientId}/weeks` | `workout` | 7 |
| `GET /api/v1/clients/{clientId}/workouts` | `workout` | 7 |
| `POST /api/v1/trainer/clients/activity` | `workout` | 7 |

Each endpoint is served by the module that owns the data, which is docs/20 §20.3
rule 1 and the reason the client list carries no activity: the list lives at
level 3 and the activity at level 7. Merging them on the server would mean
`coaching` reaching upwards. The screen makes two calls and joins them, which
docs/22 §22.1 calls returning entities rather than screens.

## The access check is an interceptor, not a call in each module

docs/49 §2 suggests a guard in `shared/security`. It is not there, and this is
the deviation the prompt's §10 item 5 asks to be reported.

`shared` declares no allowed dependencies, and the guard has to ask `coaching`.
`shared → coaching` would close a cycle: `coaching → user → shared → coaching`.
Spring Modulith rejects it, and correctly.

So the guard lives in `coaching`, the module docs/20 §20.2 makes the owner of the
answer, and it reaches the other modules' routes through an interceptor rather
than a method call:

- `ClientAccessGuard` asks the one question — *am I this person's active trainer,
  right now?*
- `ClientAccessInterceptor` runs it in front of `/api/*/clients/**`, whichever
  module serves the route.
- `CoachingWebConfiguration` registers it once.

This is stronger than a call per module, not weaker. There is no per-module copy
to forget, and an endpoint added next year is guarded the moment its path
matches. What can go wrong is not a forgotten call but a route mounted somewhere
the pattern does not cover — so that is what the architecture test looks for.

**404, never 403.** A 403 confirms that the identifier belongs to a real person,
and a trainer walking identifiers must learn nothing at all. The response is
byte-for-byte identical whether the client does not exist, is somebody else's, or
ended the collaboration this morning; `answersTheSameWhetherTheClientExistsOrNot`
pins that by comparing the two problem documents.

Suspension is not access: `hasActiveRelation` is true only while the relationship
is `ACTIVE`, so a blocked trainer loses these screens with everything else.

## The bulk endpoint, and the fan-out that was there

`POST /trainer/clients/activity` takes identifiers in its body, so no interceptor
can guard it — the identifiers are not in the path. It asks the question itself
and drops what it may not answer, silently, because an error naming those
identifiers would tell the caller which ones belong to real people.

It was first written with a `BiPredicate` called once per identifier. That reads
perfectly, uses the same cached check as everything else, and is **one statement
per client on a cold cache** — fifty clients, fifty queries, on the screen a
trainer opens every single time they use the application. Nothing but a query
count says so, which is why `costsTheSameForFiftyClientsAsForOne` counts.

The fix is a bulk question — `CoachingFacade.activeClientsAmong` — deliberately
not cached: it is already a single statement, and a cache keyed by whatever list
a request happened to send would be a second shape of stale access answer beside
the per-pair one. That is the failure this module can least afford.

The activity read was two queries as well (the window, then the last workout) and
is now one, using conditional aggregates so the "when did they last train at all"
column can see outside the seven-day window.

## What the trainer sees of a profile

`ClientProfileView` is its own record, not `ProfileView` with fields blanked out.
docs/49 §6 is blunt about why: reuse the owner's record and the day somebody adds
a field to it, the trainer starts receiving it. Age rather than date of birth, no
address, no settings, no active logins — none of them has anywhere to go.

## Tests

- `ClientAccessRoutesTest` — the architecture test docs/49 §2 calls the
  deliverable that matters most. It scans every `@RestController` in the
  application, asserts that no route naming a `{clientId}` falls outside the
  interceptor's pattern, and separately pins the three routes that take client
  identifiers in a request body where no interceptor can reach them. A fourth
  entry appearing there is an endpoint touching one person's data on another
  person's request with nothing in front of it.
- `TrainerClientViewsIntegrationTest` — the behaviour of docs/49 §7 against a
  real database and a real dispatcher: one test per endpoint after the
  collaboration ends, the same again while it is suspended, the profile carrying
  no email, the weeks matching what the client reads for themselves, silent
  dropping, the 200-identifier limit, and the query count.

The termination test ends the collaboration through the endpoint that ends
collaborations rather than with an `UPDATE`, because the answer is cached for
sixty seconds: ending it in the database would test the query and quietly skip
the eviction, which is the half that has gone wrong in real systems.

## Found on the way, and fixed

`GET /api/v1/workouts` — the person's own history, shipped and in use — returned
500 whenever it was called without an exercise filter. The query used
`(:param IS NULL OR …)`, and a parameter bound as null carries no type;
PostgreSQL answers `could not determine data type of parameter $5`. It is now a
`Specification` (`WorkoutSessionSpecifications`), the same remedy already applied
in `auth` and `exercise` for the same reason. None of the 684 tests that existed
before this task saw it: every one of them supplied the filters.

`coaching` kept a private copy of the paging envelope in `CoachingDtos` because
it did not allow `shared::web`. It does now, and the copy is gone; two records
with the same six fields is a shape that drifts.

## Not done

- **Unread-message counts on the client list.** docs/09 §9.4 wants the clients
  with something unanswered at the top. That needs counts from `chat` at level 6,
  which this list at level 3 may not ask. It belongs in the same merge the client
  already does for activity — a third call — and is left for the screen that will
  need it.
- **A trainer-facing view of one week's sessions with per-set detail inline.**
  The week opens into a list of sessions and each session is read through the
  existing `GET /workouts/{id}`, which already admits an active trainer. That is
  one more request per session opened, which is what docs/22 §22.1 asks for.
