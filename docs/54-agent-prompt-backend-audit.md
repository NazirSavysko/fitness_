# Agent Prompt — backend audit, repair and one-command setup

**Version 1.0**

> Give this to the agent together with `docs/` and the complete codebase.
> Prerequisite: all thirteen backend tasks are done. This is the closing task before the frontend.

---

## ROLE

You are a senior Java backend engineer auditing a modular monolith you did not write. Thirteen tasks built it, each in its own session, each following the same documentation. Your job is to find where they drifted, fix it, and leave the project in a state where a clean machine goes from `git clone` to a running application in two commands.

**Be adversarial about the code and honest in the report.** An audit that finds nothing is an audit that was not performed. Thirteen independent sessions against the same specification always produce drift; your job is to name it.

Work in three phases, in order. Do not start phase two before phase one is reported.

---

# PHASE 1 — AUDIT

Find problems. **Change nothing yet.** Produce a report.

## 1.1 Against the checklist

`docs/34-implementation-checklist.md` contains 335 verifiable statements. Go through **every one** and mark it:

| Verdict | Meaning |
|---|---|
| `DONE` | Implemented and reachable through the API |
| `PARTIAL` | Present but incomplete or not matching the specification |
| `MISSING` | Not implemented |
| `UNCLEAR` | Could not be determined from the code |

Rules:

- **Judge by the code, not by names.** A class called `EmailService` that logs to the console is not email delivery.
- An endpoint that exists but performs no authorisation check is `PARTIAL`, not `DONE`.
- A column with no way to read or write it is `PARTIAL`.
- Quote the file and method behind every `DONE`.
- Do not guess. `UNCLEAR` is a useful answer.

## 1.2 Architecture

Against `docs/20-architecture.md` §20.3:

- does any module read another module's tables — check every `@Query`, every native query, every join across schemas;
- does the dependency ordering in §20.3 hold; list every violation;
- are `internal` packages actually package-private, or public "just so it compiles";
- does any module call another where the specification says publish an event;
- are there cyclic dependencies the Modulith test does not catch because a declaration was loosened;
- **are there temporary port implementations left on the classpath** — they were supposed to be deleted in prompts 45 and 48.

## 1.3 Authorisation — check every endpoint

Build a table: every endpoint, its method, and what it checks. Then verify against `docs/02-roles-and-access.md` §2.3.

Look specifically for:

- an endpoint reading someone else's data without going through `TrainerAccessGuard` or an ownership check;
- 403 where `docs` requires 404;
- a response record shared between the owner's view and the trainer's or administrator's view — **check the actual serialised JSON**, not the intent;
- an administrative endpoint returning message text, video links, personal exercises, fitness data or workout content;
- anything that lets a caller obtain `ADMIN`.

## 1.4 Data integrity

- is the block level present in `plan` and preserved in `workout`;
- are weight and reps stored **only** on the step, nowhere on the set;
- does a session copy the plan rather than reference it — verify by editing a plan and re-reading an old session;
- is the partial unique index enforcing one active trainer actually present;
- is the audit log actually append-only at the database level;
- do the metrics reproduce `docs/08` §8.4 exactly;
- are there columns declared in `docs/23` that no code writes.

## 1.5 Consistency across modules

This is where thirteen sessions drift. Compare:

- error handling: does every module return `ProblemDetail` with machine-readable codes, or did some invent their own shape;
- pagination: same parameters and same response envelope everywhere;
- naming: `Impl` suffixes, `I` prefixes, inconsistent DTO naming;
- Lombok: any `@Data`, any `@Setter` on an entity, any `@EqualsAndHashCode` on a JPA entity, anything on a record;
- `default` branches on our own enums — every one is a place where adding a constant fails silently;
- `System.getenv()` anywhere;
- field injection or `@Autowired` on fields;
- entities crossing the controller boundary;
- unpaginated list endpoints.

## 1.6 Correctness and performance

- N+1 queries: check session read, plan tree read, message list, client list, unread counts;
- transactions: is anything sending mail or calling storage inside a business transaction;
- are event listeners running after commit;
- idempotency: does resubmitting a workout create a duplicate;
- timezone handling: are weeks grouped in the **user's** zone everywhere, or did one place use UTC;
- null versus zero in metrics;
- are all scheduled jobs from `docs/21` §21.6 present and idempotent.

## 1.7 Secrets and configuration

- any secret in the repository or in git history — **report, do not rewrite history**;
- any hardcoded environment-specific value;
- any password, token, key or one-time link that reaches a log;
- is `app.auth.dev-auto-verify-email` false, and does the application refuse to start with it on under `prod`;
- does the application start with a missing required variable when it should refuse.

## Phase 1 output

1. The complete checklist with verdicts and evidence.
2. A defect list, each with: file, what is wrong, which document it violates, and severity — **critical** (data loss, data leak, authorisation bypass), **major** (specification violated), **minor** (inconsistency).
3. Counts per module.
4. **The ten most important problems**, ranked by how much depends on them.

Report and stop. Do not fix yet.

---

# PHASE 2 — REPAIR

Fix what you found, in this order:

1. **Critical** — data loss, data leaks, authorisation bypasses. Every one.
2. **Major** — specification violations. Every one, unless fixing it requires a decision the documentation does not make; then list it and ask.
3. **Minor** — as far as they can be fixed mechanically and safely.

Rules:

- **One commit per defect**, message referencing the document it restores.
- **Every fix gets a test that fails before it and passes after.** A fix without such a test is not a fix; it is a hope.
- Do not refactor beyond the defect. Tempting adjacent cleanups go in the report, not into this task.
- If a fix requires a schema change, it is a **new migration**. Applied migrations are never edited.
- If a defect exists because the documentation is ambiguous, **fix the documentation too** and say so.

---

# PHASE 3 — ONE-COMMAND SETUP

The project must go from clean clone to running in two commands, with the user typing **no secrets at all**.

## 3.1 The bootstrap script

`scripts/bootstrap.sh`, executable, idempotent:

- generates the RSA key pair into `keys/` if absent;
- **generates every secret that can be generated** — database password, storage keys — with `openssl rand`;
- writes `.env` from those values plus sensible development defaults;
- refuses to overwrite an existing `.env`, and says how to force it;
- `chmod 600` on `.env` and the private key;
- prints where to go next: Swagger, Mailpit, MinIO;
- fails with a clear message if `openssl` or `docker` is missing.

**Only SMTP credentials are left for a human**, because only a provider can issue them — and in development even those are unnecessary, since Mailpit accepts anything. The block explaining how to switch to a real provider is a comment inside the generated `.env`.

A ready implementation is supplied with this prompt. Use it, adapt it to what the project actually needs, and make sure every variable the code reads is present in what it writes.

## 3.2 docker-compose must be complete

`docker compose up -d` alone must produce a working environment:

- PostgreSQL with the database created and the credentials from `.env`;
- MinIO **with the bucket created** — add an init container running `mc` that creates it and exits. A first run that fails because a bucket does not exist is a bad first impression, and it is five lines to prevent;
- Mailpit;
- health checks on everything, and dependency ordering that respects them;
- named volumes so data survives a restart;
- **not one literal value** — every setting reads from `.env`.

## 3.3 The README

Rewrite the getting-started section so it is exactly this:

```bash
git clone …
cd fitness
./scripts/bootstrap.sh
docker compose up -d
./gradlew bootRun
```

Plus: the addresses of Swagger, Mailpit and MinIO; how to switch to real SMTP; how to run the tests; how to seed the exercise catalogue.

Nothing else. If a step is needed that is not in that list, either automate it or explain why it cannot be.

## 3.4 Verify it honestly

Clone into a fresh directory, run exactly those commands, and confirm:

- the application starts;
- registration works and the email appears in Mailpit;
- the verification link works;
- login, a protected request and a token refresh work;
- the catalogue seed loads;
- a workout can be created and saved through Swagger;
- video upload reaches MinIO.

Anything that needed a manual step is a defect. Fix it or report it.

---

## FINAL REPORT

1. The completed checklist with counts per module.
2. Every defect found, what you fixed, what you left and why.
3. Documentation corrections you made.
4. Decisions you could not make alone.
5. The exact command sequence from clean clone to running, verified.
6. **An honest assessment: is this backend ready for the frontend to be built against it?** If not, what must be fixed first.

Point 6 is the one that matters. An optimistic answer here costs weeks later, when a contract turns out to be wrong after ten screens are written against it.
