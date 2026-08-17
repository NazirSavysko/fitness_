# Agent Prompt — `chat` module (messaging and comments)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: `coaching` and the trainer views are complete.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. You are implementing the **`chat` module**: private messaging between a client and their active trainer, plus comments on sessions and videos.

Small module, two traps: **who is allowed to write to whom**, and **polling that quietly becomes the heaviest endpoint in the system**.

---

## 1. READ FIRST

- `docs/10-chat.md` — the specification. Primary source.
- `docs/09-coaching.md` §9.4 — where comments appear in the trainer's view.
- `docs/23-data-model.md` §23.6 — the schema.
- `docs/21-cross-cutting.md` §21.3, §21.4 — reactions to relationship events.
- `docs/31-decisions.md` — item 37.

Position:

```
chat  (level 6)  →  depends on: coaching, media
```

Not `workout`, not `plan`, not `user` beyond what a facade gives you for display names.

---

## 2. SCOPE

### In scope

1. One conversation per trainer–client pair, created when the relationship begins.
2. Text messages, up to 4000 characters.
3. Image attachments, up to 5 per message, through `media`.
4. References to a session or an exercise inside a message.
5. Read receipts and unread counts.
6. Deleting your own message, leaving a tombstone.
7. **Comments on a session** and **comments on a video** — trainer only.
8. **A bulk endpoint returning which sessions have comments** — prompt 49 needed this flag and could not implement it. See §5.
9. Delivery by polling, with a cheap unread endpoint.
10. Reactions to relationship start and end.

### Out of scope

WebSocket or any persistent connection. Voice messages. Group chats. Message editing. Search across messages. `notification`, `admin`, frontend.

---

## 3. WHO MAY WRITE TO WHOM

`docs/10` §10.2 and `docs/31` item 37:

> **A conversation exists only while the relationship is active. There is no way to find a person and message them.**

Concretely:

- no endpoint accepts a recipient user id. You post to a **conversation**, and a conversation exists only for a real pair;
- there is no user search in this module, no "start a conversation" action;
- every read and write checks `CoachingFacade.hasActiveRelation`;
- a conversation for a **suspended** relationship is read-only for both sides;
- after termination the **client keeps full read access**; the trainer gets 404 on everything in that conversation, immediately;
- messages are never deleted when a relationship ends.

The asymmetry after termination is deliberate: the client keeps the history of advice they paid attention to; the trainer loses access to a person who is no longer their client. `docs/32` item 7 records that this may be revisited.

---

## 4. DELIVERY BY POLLING

No WebSocket in version 1 (`docs/10` §10.3). Two endpoints, and the second one decides whether the system survives.

```
GET /api/v1/conversations/{id}/messages?after={messageId}&limit=50
GET /api/v1/conversations/unread
```

`after` is a cursor, not an offset. Offsets shift when rows are inserted; cursors do not.

### The unread endpoint is the hot path

The client polls it every 60 seconds even when the chat is closed. For a trainer with 30 clients this runs constantly.

Requirements:

- **one query**, no matter how many conversations;
- reads from a read-pointer, not by scanning messages: each participant stores `last_read_message_id` per conversation, and the unread count is derived from it;
- returns only conversations with a non-zero count;
- indexed so the query plan is an index scan — check it, and report the plan.

Assert the query count in a test. This endpoint being O(conversations) is the difference between a working app and a melting database.

### Message list

- newest-first, paginated, 50 per page;
- sender display names via **one bulk call** to `UserFacade`, never per message;
- a deleted message returns as a tombstone: id, timestamp, sender, `deleted: true`, no body, no attachments.

---

## 5. COMMENTS

Two kinds, both trainer-only, both living here — not in `workout`.

```
POST   /api/v1/workouts/{workoutId}/comments
GET    /api/v1/workouts/{workoutId}/comments
DELETE /api/v1/workout-comments/{id}

POST   /api/v1/videos/{videoId}/comments
GET    /api/v1/videos/{videoId}/comments

POST   /api/v1/workouts/comments/counts     { workoutIds: [...] }
```

Rules:

- only a trainer with an active relationship may comment; the client may read;
- commenting requires the session to belong to that client — ask `workout` through its facade, do not query its tables;
- a comment survives the end of the relationship and stays visible to the client;
- the client cannot comment on their own session — they have notes for that (`docs/07` §7.4).

### The bulk counts endpoint — why it exists

Prompt 49 specified a "commented / not commented" marker on the session list and could not implement it: `workout` must not depend on `chat` for a display flag.

So the flag comes from here, and the client makes a second call with the session ids it is showing. Same composition rule as everywhere else: **the API returns entities, the client assembles the screen.**

- at most 200 ids per call;
- one query;
- ids the caller may not see are dropped silently.

> Do not "simplify" this by having `workout` call `chat`. That inverts nothing today and everything tomorrow, when the session view starts pulling in three more modules for badges.

---

## 6. EVENTS

**Consumed:**

| Event | Reaction |
|---|---|
| `CoachingRelationEstablished` | Create the conversation if this pair has none. Reuse the existing one on repeat collaboration (`docs/10` §10.2) |
| `CoachingRelationEnded` | Revoke the trainer's access. **Delete nothing** |
| `AccountDeletionRequested` → later `AccountDeleted` | Delete that person's messages and attachments; leave a "user deleted" marker in the conversation (`docs/21` §21.1) |

**Published:** `MessageSent`, `WorkoutCommented`, `VideoCommented` — for `notification` later. Nobody consumes them yet; publish anyway.

---

## 7. LIMITS

From `docs/10` §10.4, all configurable per `docs/28`:

| What | Limit |
|---|---|
| Message length | 4000 characters |
| Images per message | 5 |
| Send rate | 30 messages per minute |
| Page size | 50 |
| Comment length | 2000 characters |

Rate limiting is per user, in memory, same approach as the brute-force counter in `auth`. Exceeding it returns 429 with a machine-readable code.

---

## 8. ATTACHMENTS

Through `media`, following `docs/11` §11.4: ask for an upload link, upload directly, confirm.

- `chat` checks that the caller participates in the conversation, then asks `media` for the link;
- `media` does not learn what a conversation is;
- an image is bound to a message only after upload is confirmed; a message with unconfirmed attachments is not delivered;
- image size limit from configuration.

---

## 9. CODE STYLE

As established. Specific here:

- entities mutate through methods: `markRead(...)`, `softDelete()`. No status setters;
- **exhaustive `switch` with no `default`** over the reference type (`NONE` / `WORKOUT` / `EXERCISE`);
- records for DTOs and events; manual mapping;
- Lombok as before, nothing on records;
- pagination everywhere; the cursor is opaque to the client;
- **one bulk lookup** for display names, never a loop across a module boundary.

No new patterns.

---

## 10. TESTING

**Access**

1. A message cannot be sent to a user who is not an active partner.
2. There is no endpoint accepting a recipient user id.
3. A third party gets 404 for somebody else's conversation.
4. After termination the trainer gets 404 and the client still reads everything.
5. A suspended relationship is read-only for both.
6. Repeat collaboration continues the same conversation.

**Messages**

7. A deleted message returns as a tombstone with no body.
8. Messages cannot be edited — no endpoint exists.
9. Over-length messages and over-count attachments are rejected.
10. The rate limit triggers and returns 429.
11. A message with unconfirmed attachments is not delivered.

**Delivery**

12. The cursor returns exactly the messages after it, none repeated, none skipped.
13. **The unread endpoint is one query for 30 conversations** — assert the count.
14. Read pointers update correctly and unread counts follow.
15. Display names are fetched in one bulk call for a 50-message page.

**Comments**

16. Only an active trainer may comment.
17. The client may read but not comment on their own session.
18. Comments survive the end of the relationship and stay visible to the client.
19. The bulk counts endpoint is one query for 200 ids and silently drops ids the caller may not see.

**Events**

20. A conversation is created on relationship establishment.
21. Nothing is deleted on termination.
22. Account deletion removes that person's messages and leaves a marker.

---

## 11. DEFINITION OF DONE

- [ ] Migrations create the `chat` schema per `docs/23` §23.6, with the indexes the unread query needs.
- [ ] Messaging works end to end between two accounts with an active relationship.
- [ ] Attachments upload through `media` and appear in the message.
- [ ] References to a session or an exercise render as a reference, not a raw id.
- [ ] Read receipts and unread counts work.
- [ ] Session and video comments work, trainer-only.
- [ ] The bulk comment-counts endpoint exists and prompt 49's session list flag can now be filled.
- [ ] Access disappears for the trainer the moment the relationship ends.
- [ ] All tests from §10 pass, including both query-count tests.
- [ ] Modulith verification passes; `chat` depends on `coaching` and `media` only.

---

## 12. ANTI-GOALS

- No WebSocket, no long polling, no server-sent events.
- No endpoint that takes a recipient user id.
- No user search in this module.
- No message editing.
- No deletion of messages when a relationship ends.
- No `workout → chat` dependency for the comment flag.
- No unread count computed by scanning messages.
- No per-message call for sender names.
- No group conversations.
- No `default` branch on our own enums.

---

## 13. ON FINISHING

Report:

1. Decisions not dictated by `docs/10`.
2. The query plan for the unread endpoint, and its cost with 30 conversations.
3. How the cursor is built and why it cannot skip or repeat a message.
4. Confirmation that prompt 49's session-list comment flag can now be populated, and how.
5. Anything that tempted you toward a persistent connection — I want to know where polling actually hurts before deciding anything.
