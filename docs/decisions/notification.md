# `notification` implementation decisions

Step 10 of docs/30, built from the prompt in docs/52. The product documents are
preserved unchanged; this file records where implementation had to decide
something the documents left open, and where it deviated.

## Shape

- The module has **no `api` package**. Nothing calls it and nothing may — every
  message starts as an event somebody else published (docs/20 §20.3 rule 6). It
  exposes one HTTP endpoint, for the settings screen of docs/12 §12.2, and
  nothing else.
- Every listener is `@ApplicationModuleListener`, which is `@TransactionalEventListener`
  at `AFTER_COMMIT` plus a persisted publication. A failing SMTP server can never
  roll back a registration, a workout save or a coaching acceptance.
- Restart durability uses **Spring Modulith's JDBC event publication registry**,
  which this project already had (`spring-modulith-starter-jdbc`) rather than the
  `-jpa` artifact docs/52 §4 names. Same registry, same table, same guarantee.
  `spring.modulith.events.republish-outstanding-events-on-restart` was switched
  from `false` to `true`; without it the table is bookkeeping nobody reads.

## Deviations from docs/23 §23.8

- `notification_settings` was split in two. The document has
  `(user_id, type, enabled, digest_mode)`, but docs/12 §12.2 describes the master
  switch and the digest as choices about a **person**, not about a type. Keeping
  them on the per-type rows would repeat one value on fourteen rows and leave the
  answer depending on which row you happened to read. Per-type opinions live in
  `notification_settings (user_id, type, enabled)`; the two personal switches live
  in `notification_preferences (user_id, optional_enabled, digest_mode)`.
- `notification_delivery` gained `not_before` and `sent_batch_id`. The first
  carries all three of the waits docs/12 describes — the daily digest (§12.2), the
  quarter-hour chat window and the growing gap between retries (§12.4, §12.5) — in
  one column. The second records which email a delivery left in, so the hourly cap
  of §12.5 counts **emails** rather than events: a digest covering thirty things is
  one email against the limit.

## Events

- Two events were extended rather than queried around, which docs/52 §3 permits
  when an event cannot render its own message:
  - `CoachingRelationSuspended` gained `suspendedUserId`. docs/12 §12.1 has a
    notification for "the trainer is temporarily unavailable" and none for the
    reverse, and the pair of identifiers alone does not say which half was
    blocked. `coaching` knows — `suspendAllOf` is called with exactly that
    account — so it now says.
  - `AccountDeletionRequested` gained `erasesAt`. The email states the date the
    data goes; recomputing "thirty days" in a second module is a second copy that
    will be wrong the first time it changes.
- **Display names are looked up, not carried.** docs/12 §12.4 says a notification
  should render from its event alone, and strictly this stretches that: six events
  in five modules would otherwise each need a name field, and a name copied into an
  event is stale by the time anybody reads it. `user` is the directory the whole
  application already uses for this and is this module's declared dependency, so
  the lookup happens in one place (`People`). A profile with no name renders as a
  dash rather than a word, because a word in Java is a word no translation reaches.
- `UserFacade` gained `preferredLanguage`. docs/20 §20.2 puts settings in `user`
  and docs/12 §12.4 takes the language from the recipient's settings, so the
  question has to be askable.

## Recipients and rendering

- The skip list of docs/52 §10 is implemented literally, including **no password
  reset to an unverified address**. That is deliberate rather than an oversight:
  nobody has proved the address belongs to whoever typed it, and a reset link is
  the fastest way to hand them somebody else's account. The cost is that a person
  who registered, never confirmed and forgot their password recovers by asking for
  the verification email again rather than by resetting. Worth revisiting only with
  a deliberate decision.
- Templates live at `notification/templates/{language}/{TYPE}.tmpl`, in three
  sections. English is complete; Russian covers the security types and the digest
  wrapper, which is enough to exercise both translation and fallback. The catalogue
  verifies at **startup** that every type has a default-language text and that no
  template interpolates a value its type never supplies — a broken template is a
  failure to start rather than a blank in somebody's inbox.
- Everything interpolated into an HTML body is escaped. Triple braces interpolate
  raw and exist for one caller: the digest wrapper, assembling parts this code has
  already escaped.

## Not built

- No push, SMS or in-app feed (out of scope, docs/12 §12.3).
- **No bounce recording.** Nothing reads SMTP bounces, so a permanently invalid
  address is retried five times, marked undelivered with the error kept, and then
  left alone — the account keeps receiving new notifications, each of which fails
  the same way. It is visible in the delivery history and costs five SMTP attempts
  per notification. A bounce list is the obvious next step if a real provider ever
  starts complaining.
- No "seven days before deletion" job. docs/12 §12.1 lists a notification for a
  deletion approaching and docs/21 §21.6 has no job that would publish one, so the
  message is sent when deletion is **requested** and states the date. A real
  seven-day warning needs a job in `auth`, which is that module's to add.
