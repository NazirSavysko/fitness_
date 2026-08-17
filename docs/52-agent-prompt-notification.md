# Agent Prompt — `notification` module (email)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: all other modules except `admin` are complete.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. You are implementing the **`notification` module** — email delivery for events that already happen throughout the system.

Every event this module reacts to is **already being published**. Nothing else changes. That is the point of the rule "side effects go through events": this module plugs in at the end, and not one existing module is touched.

If you find yourself editing another module to make notifications work, stop — the design is being broken.

---

## 1. READ FIRST

- `docs/12-notifications.md` — the specification. Primary source.
- `docs/21-cross-cutting.md` — every event published in the system.
- `docs/27-auth.md` §27.6, §27.10 — verification and reset links; this task makes them real.
- `docs/28-configuration.md` §28.6 — SMTP settings come from configuration.
- `docs/31-decisions.md` — item 5.

Position:

```
notification  (level 4)  →  depends on: user
```

**Nobody depends on it.** No module calls it. It subscribes.

---

## 2. SCOPE

### In scope

1. Subscribers for every event in `docs/12` §12.1.
2. Building a notification: recipient, type, data, language.
3. Templates, stored outside the code, with translations.
4. A delivery queue with retries.
5. Idempotency — the same notification is never sent twice.
6. Per-type user settings, with a single master switch.
7. Digest mode.
8. Rate limits.
9. Spring Mail with SMTP from configuration.
10. **Switching off the development shortcuts in `auth`** — see §7.

### Out of scope

Push notifications, SMS, in-app notification feed, a template editor UI. `admin`, frontend.

---

## 3. NO BUSINESS LOGIC HERE

`docs/12` §12.4, stated as an absolute:

> **This module does not decide when to send.** Other modules decide, by publishing events. `notification` decides only *how* and *whether the user wants it*.

So there is no code here that reads a coaching relationship to work out whether a message is due, no query into workout history, no rules. An event arrives carrying everything needed; the module renders and sends.

If an event lacks a field you need for the text, **fix the event**, in agreement with me — do not query the owning module for it. An event that cannot be rendered on its own is an incomplete event.

The one exception is `user`: recipient language, email address and notification settings are looked up. That is the module's single dependency.

---

## 4. RECEIVING EVENTS — after commit, and durably

Two requirements that decide whether this module is safe.

**After commit.** Subscribe with `@TransactionalEventListener(phase = AFTER_COMMIT)`. A failing SMTP server must never roll back a registration, a workout save or a coaching acceptance. Business work is done and stays done; the email is a consequence, not a participant.

**Durably.** An in-memory listener loses the event if the application restarts between commit and send. Use **Spring Modulith's JPA event publication registry** (`spring-modulith-events-jpa`) — the project already uses Modulith, so this is a dependency and a table, not an architecture. Incomplete publications are retried on restart.

Then the module's own queue takes over: event → `notification` row → `notification_delivery` row per channel → sender.

Two levels of durability sounds like belt and braces. It is: the registry guarantees the event reaches the module, the queue guarantees the message reaches the person.

---

## 5. IDEMPOTENCY

Per `docs/12` §12.4, every notification carries an idempotency key, unique in the database.

Build it from the meaning, not from a timestamp: `{type}:{recipientId}:{subjectId}` — for example `WORKOUT_COMMENTED:{userId}:{commentId}`. A retried event produces the same key and a second insert is rejected.

This is what stops a restart from mailing everybody twice about things that happened yesterday.

---

## 6. CHANNELS

Email only in version 1. Design so that adding push later is **a new sender and a new row in a list**, never a change to the logic (`docs/12` §12.3).

```
Event → build notification (recipient, type, payload, language)
      → select channels from the recipient's settings
      → enqueue one delivery per channel
      → the channel's sender picks it up
```

`Channel` is an enum; `NotificationSender` is an interface with one implementation today. **Do not build a plugin registry.** One interface and one implementation is the whole abstraction that is warranted.

Retries: increasing intervals, at most 5 attempts, then marked undelivered with the error retained. Delivery history is a journal and is **not** removed when an account is deleted (`docs/21` §21.1).

---

## 7. TURNING OFF THE DEVELOPMENT SHORTCUTS

Until now, email verification and password reset worked by writing the link into the log, with `app.auth.dev-auto-verify-email` as a shortcut (`docs/27` §27.10).

This task makes them real:

- `AccountRegistered` → a verification email with a working link;
- `PasswordResetRequested` → a reset email;
- `EmailChangeRequested` → confirmation to the new address.

Then:

- **set `app.auth.dev-auto-verify-email` to false everywhere**, including local configuration;
- keep the link-logging listener, but only under the `dev` profile — it is genuinely useful when Mailpit is not running;
- verify the whole path end to end against Mailpit: register, receive, click, verified.

Links are built from `APP_BASE_URL` (`docs/28` §28.6). Never from a request header — a forged `Host` header turns a password-reset link into an attack.

---

## 8. TEMPLATES

- Stored as resources, not string literals in code.
- One per type and language; fall back to the default language when a translation is missing.
- Recipient language comes from `user` settings.
- Plain text and HTML, both from the same data.
- No attachments (`docs/12` §12.5).
- Templates render from the event payload alone.

Sanitise every interpolated value. A person can put anything in their name, and it will end up in an email that someone else reads.

---

## 9. SETTINGS AND LIMITS

Per `docs/12` §12.1–12.2, §12.5:

- each optional type can be switched off individually;
- one master switch for all optional types;
- **security notifications cannot be switched off** — registration, password reset, new device, account block, deletion approaching. Attempting to disable them is rejected, not silently ignored;
- digest mode: at most one email a day covering accumulated events;
- at most 20 emails per person per hour;
- new-message notifications at most one per 15 minutes, batched.

A user with no settings row gets the defaults. Do not require a settings row to exist.

---

## 10. RECIPIENTS TO SKIP

Do not send to:

- a deleted account;
- an account in `DELETION_REQUESTED`, except the deletion-related notifications themselves;
- an unverified address, except the verification email;
- an address that has hard-bounced, if you record bounces at all — if not, say so in the report.

A blocked account **does** receive the block notification. That is the one it most needs.

---

## 11. CODE STYLE

As established. Specific here:

- **exhaustive `switch` with no `default`** over `NotificationType` and `Channel` — adding a type must break the build until a template exists;
- records for events and payloads;
- Lombok as before, nothing on records;
- SMTP settings from typed configuration properties;
- no `System.getenv()`;
- the sender is behind an interface; the rest of the module does not know about `JavaMailSender`.

---

## 12. TESTING

Use a Mailpit or GreenMail container. Do not mock the mail sender for the integration path.

1. Every event listed in `docs/12` §12.1 produces a notification.
2. Listeners run **after commit**: a failing sender does not roll back the business transaction.
3. A rolled-back business transaction produces **no** notification.
4. The same event twice produces one notification — idempotency key holds.
5. An application restart between commit and send still delivers, via the publication registry.
6. Switching off an optional type stops it.
7. Attempting to switch off a security type is rejected.
8. Digest mode batches and sends once.
9. The hourly rate limit triggers.
10. Templates render in the recipient's language and fall back when missing.
11. Registration → email in Mailpit → link works → address verified, end to end.
12. Links use `APP_BASE_URL`, not the `Host` header — test with a forged header.
13. Nothing is sent to a deleted account.
14. A blocked account receives the block notification.
15. Failed delivery retries with increasing intervals and stops after five.
16. Delivery history survives account deletion.
17. Interpolated values are escaped — test with a name containing markup.

---

## 13. DEFINITION OF DONE

- [ ] Migrations create the `notification` schema per `docs/23` §23.8, plus the Modulith publication table.
- [ ] Every event from `docs/12` §12.1 has a subscriber.
- [ ] Delivery is durable across restart and idempotent.
- [ ] Templates live in resources, in at least the default language.
- [ ] Settings work; security types cannot be disabled.
- [ ] Rate limits and digest mode work.
- [ ] SMTP comes entirely from configuration; Mailpit and a real provider both work by variables alone.
- [ ] **`dev-auto-verify-email` is false everywhere**; verification and reset run on real email.
- [ ] **No other module was modified.** If one was, say which and why.
- [ ] All tests from §12 pass.
- [ ] Modulith verification passes; nobody depends on `notification`.

---

## 14. ANTI-GOALS

- No decision logic about when to send.
- No queries into `workout`, `plan`, `coaching` or `chat`.
- No direct calls from other modules into this one.
- No listener running inside the business transaction.
- No template strings in Java code.
- No plugin registry for channels.
- No push, SMS or in-app feed.
- No unescaped interpolation.
- No link built from a request header.
- No `default` branch on our own enums.

---

## 15. ON FINISHING

Report:

1. Every event you subscribed to, and any event in `docs/21` that has **no** subscriber — I want to know what happens silently.
2. Any event that did not carry enough data to render its message.
3. Whether you modified any other module, and why.
4. How restart-durability was verified.
5. Whether bounces are recorded, and if not, what happens to a permanently invalid address.
