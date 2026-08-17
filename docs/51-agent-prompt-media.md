# Agent Prompt — `media` module (video and files, full version)

**Version 1.0**

> Give this to the agent together with `docs/` and the existing codebase.
> Prerequisite: `chat`, `coaching`, `workout` are complete. A minimal `media` already exists from step 1 for profile photos.

---

## ROLE

You are a senior Java backend engineer continuing work on a modular monolith fitness application. You are completing the **`media` module**: video of exercise execution, storage limits, retention, and direct upload to object storage.

`media` has existed in a minimal form since the first module — enough for a profile photo. This task makes it real.

**This is the only part of the product that costs actual money.** Every megabyte stored and served is billed. The limits are not a nicety; they are the feature.

---

## 1. READ FIRST

- `docs/11-media.md` — the specification. Primary source.
- `docs/28-configuration.md` §28.6 — every limit is a configuration value, none are hardcoded.
- `docs/14-object-states.md` §14.5 — the file lifecycle.
- `docs/21-cross-cutting.md` §21.1, §21.3, §21.6 — deletion, relationship end, scheduled jobs.
- `docs/31-decisions.md` — items 25, 35.

Position:

```
media  (level 1)  →  depends on: nothing but the object store
```

---

## 2. THE RULE THAT SHAPES THIS MODULE

> **`media` does not know what a trainer is.**

It checks one thing: is the caller the **owner** of this file. Everything contextual — "may this trainer see this client's video" — is decided by the module that owns the context, before it ever calls `media`.

From `docs/11` §11.5: if `media` asked `coaching` about access, the dependency graph would close into a cycle — `coaching → user → media → coaching`.

So the flow for a video is:

1. the client asks **`workout`** for an upload link, naming the set;
2. `workout` asks `coaching` whether an active relationship exists — no relationship, no video;
3. `workout` checks the per-session and per-month counts;
4. `workout` asks `media` for a link; `media` checks type, size and duration;
5. the client uploads **straight to the object store**;
6. the client tells `workout` it is done; `workout` asks `media` to confirm and binds the file to the set.

`media` sees a caller, a file and an owner. Nothing else.

---

## 3. SCOPE

### In scope

1. Direct upload to S3-compatible storage via a pre-signed link — the file never passes through the application.
2. Type, size and duration validation.
3. Per-session and per-month video counts (enforced by `workout`, counted here).
4. Retention and automatic deletion.
5. Time-limited view links.
6. The full file lifecycle from `docs/14` §14.5.
7. Cleanup of abandoned uploads.
8. Reaction to account deletion.
9. Replacing the temporary port introduced in step 1, if one is still in place.

### Out of scope

Video transcoding, thumbnails, compression, format conversion, content moderation, a CDN. `chat`, `notification`, `admin`, frontend.

Transcoding in particular: it is the obvious next thought and it is a different project. Accept what the phone produces; reject what is too big.

---

## 4. UPLOAD AND DOWNLOAD

### Upload

```
POST /api/v1/media/upload-link
{ "purpose": "WORKOUT_VIDEO", "contentType": "video/mp4",
  "sizeBytes": 12345678, "durationSec": 42 }
```

- Called by `workout`, `user` or `chat` — never by the browser directly, because those modules hold the context that authorises it.
- `media` validates against configured limits and creates a record in `PENDING_UPLOAD`.
- Returns a pre-signed PUT link valid for 15 minutes and the file id.
- The client uploads to the store directly. **The application never proxies the bytes** — 100 MB through a Spring controller is memory you do not have and latency you do not need.

Then:

```
POST /api/v1/media/{fileId}/confirm
```

Verifies the object actually exists in the store and matches the declared size, then moves the record to `UPLOADED`. **Do not trust the declared size** — a client can claim 5 MB and upload 500. Check against the store's own metadata and reject a mismatch, deleting the object.

### Download

```
GET /api/v1/media/{fileId}/link
```

- Only the owner, or a caller whose module already authorised the context.
- Returns a pre-signed GET link valid for 15 minutes.
- **Never a permanent public URL.** A leaked permanent link is a leaked video forever.
- Links are not cached anywhere shared.

---

## 5. LIMITS

All from configuration per `docs/28` §28.6. Defaults in `docs/11` §11.3.

| Limit | Default | Enforced by |
|---|---|---|
| Video duration | 60 s | `media` |
| Video size | 100 MB | `media` |
| Videos per session | 3 | `workout` |
| Videos per month | 30 | `workout`, counting through `media` |
| Retention | 90 days | `media` |
| Image size | 10 MB | `media` |

Rules:

- **the server enforces every limit**; the client checks first only so the user is not made to push 100 MB over mobile data before being told no;
- exceeding a limit returns a specific machine-readable code per limit, so the client can say which one;
- **duration is verified after upload, not only from the declared value.** Read it from the stored object's metadata; a lying client must not get 10-minute videos stored;
- changing a limit is a configuration change, never a code change. Test this by setting one to 1 and observing the second upload fail.

> Set the limits before the first real upload. Storage that grew without them is expensive to clean up and impossible to explain to yourself later.

---

## 6. RETENTION

- Every video gets `expires_at` at confirmation time, from the configured retention.
- A daily job deletes expired files: object first, then record — in that order, so a failure leaves an orphaned object rather than a dangling record pointing at nothing.
- The record moves to `DELETED` and is kept: the session must still be able to show "video deleted" in place of the player (`docs/11` §11.3).
- The seven-day warning is published as an event for `notification`; `media` sends nothing itself.
- **Deleting a video never touches the set it belonged to.** The training record is untouched.
- Profile photos and exercise images have no expiry.

---

## 7. LIFECYCLE AND CLEANUP

From `docs/14` §14.5:

```
PENDING_UPLOAD ──confirmed────────────> UPLOADED
PENDING_UPLOAD ──24 hours passed──────> DELETED
UPLOADED       ──owner deleted────────> DELETED
UPLOADED       ──retention expired────> DELETED
```

A daily job removes records stuck in `PENDING_UPLOAD` for more than 24 hours, **and the objects behind them if any exist**. An upload that started and never confirmed still consumed storage — that is exactly the leak nobody notices for a year.

Both jobs are idempotent and log what they removed.

---

## 8. RELATIONSHIP AND ACCOUNT EVENTS

| Event | Reaction |
|---|---|
| `CoachingRelationEnded` | **Nothing.** Videos stay with the client until retention expires (`docs/21` §21.3). The trainer loses access because `workout` stops authorising, not because anything is deleted |
| `AccountDeleted` | Delete every file owned by that account, objects included |

The first row is worth stating because deleting on relationship end is the intuitive wrong answer.

---

## 9. WHAT `media` MUST NOT DO

- must not know about trainers, clients or relationships;
- must not call `coaching`, `workout` or `chat`;
- must not store file bytes in the database;
- must not proxy uploads or downloads through the application;
- must not issue permanent links;
- must not be reachable by the browser without a module having authorised the context first.

---

## 10. CODE STYLE

As established. Specific here:

- **exhaustive `switch` with no `default`** over `MediaPurpose` and file status;
- storage access behind one interface with one S3 implementation — so MinIO and Cloudflare R2 differ by configuration only;
- records for DTOs; manual mapping;
- Lombok as before, nothing on records;
- every limit read from typed configuration properties, never a constant in code;
- no bytes held in memory anywhere; that is the point of pre-signed links.

---

## 11. TESTING

Use a MinIO container in tests. Do not mock the store — pre-signed links are exactly the part that breaks when mocked.

**Upload**

1. A pre-signed link is issued and the file uploads to the store through it.
2. Confirmation checks real size against declared size and rejects a mismatch, deleting the object.
3. Duration is read from the stored object, not trusted from the request.
4. Over-size, over-duration and wrong content type are each rejected with their own error code.
5. A limit changed in configuration takes effect without touching code.

**Access**

6. A non-owner cannot get a link directly from `media`.
7. Links expire.
8. There is no endpoint returning a permanent URL.

**Video and the workout flow**

9. Without an active trainer, an upload link is refused — verified through `workout`.
10. The per-session limit triggers.
11. The per-month limit triggers.
12. When the relationship ends, the client still sees the video and the trainer does not.

**Retention and cleanup**

13. An expired video is deleted from the store and the record marked deleted.
14. The session still renders with "video deleted" and the set data is untouched.
15. A `PENDING_UPLOAD` older than 24 hours is removed, object included.
16. Both jobs are idempotent.

**Account deletion**

17. Deleting an account removes all its files from the store.

---

## 12. DEFINITION OF DONE

- [ ] Migrations complete the `media` schema per `docs/23` §23.7, with the index for the expiry job.
- [ ] Upload goes directly to the store; no bytes pass through the application.
- [ ] Confirmation verifies real size and duration against the store.
- [ ] Every limit comes from configuration and every one is enforced server-side.
- [ ] View links are time-limited; no permanent URL exists.
- [ ] Retention and cleanup jobs work and are idempotent.
- [ ] Video is refused without an active trainer, checked in `workout`.
- [ ] Ending a relationship deletes nothing.
- [ ] `media` has no dependency on any other module.
- [ ] All tests from §11 pass against a real MinIO container.
- [ ] Modulith verification passes.

---

## 13. ANTI-GOALS

- No dependency from `media` on `coaching`, `workout` or `chat`.
- No file bytes through the application.
- No permanent links.
- No trusting client-declared size or duration.
- No hardcoded limit.
- No transcoding, thumbnails, compression or CDN.
- No deletion of videos when a relationship ends.
- No deletion of the set when its video expires.
- No mocked object store in the tests.

---

## 14. ON FINISHING

Report:

1. Decisions not dictated by `docs/11`.
2. How duration is actually determined after upload, and what happens when it cannot be read.
3. What happens if the store is unreachable during confirmation, during download and during the deletion job.
4. Whether any orphaned objects are possible in your implementation, and how you would find them.
5. A rough estimate of storage cost per active user per month at the default limits — I want the number before real videos exist, not after.
