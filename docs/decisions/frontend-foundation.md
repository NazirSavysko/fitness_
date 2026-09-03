# Frontend foundation — implementation decisions

Step 12 of docs/30, built from docs/24 §24.4. The twelve items that are laid down once, before the
first real screen, because every one of them is unaffordable to retrofit.

Delivered: the project skeleton, the API client, authentication end to end, the routing shell, the
units / dates / strings / paging layers, the PWA wrapper, a login screen and an empty home.

## The contract is generated, in two halves

`openapi.json` sits at the repository root, captured from a running application by
`scripts/capture-openapi.sh` and checked in so the frontend builds without a database.
`openapi-typescript` turns it into request and response types.

The error codes are the other half and they are **not** in that schema: the server sets `code` as a
`ProblemDetail` property, which springdoc cannot see. So `scripts/generate-error-codes.sh` reads
`ErrorCode.java` and writes the union of all 110. A code deleted on the server becomes a TypeScript
error on the client rather than a branch that can never be taken again.

### One thing the capture script rewrites, and why

springdoc renders the API version as the string the controller declares, so the schema says
`/api/1/...`. That URL works — Spring's version parser ignores a leading `v` — but the refresh
cookie is issued with `Path=/api/v1/auth`, and a browser attaches a cookie only to paths under its
own. A frontend built on `/api/1/...` would sign in perfectly and never be able to refresh, which
presents as a session that expires after fifteen minutes for no reason. The script normalises the
paths to the canonical form every document and every test already uses.

## Where the tokens live

Access token: a module variable. Not `localStorage`, not `sessionStorage`, not React state.

- Storage is readable by any script that ends up on the page, and it outlives the tab — one
  successful injection is a stolen session that can be refreshed for thirty days.
- React state would mean the API client needs a component to know whether it has a token, and the
  client is not a component.

Refresh token: the `HttpOnly` cookie the backend already sets. Script cannot read it, and the e2e
test asserts that `document.cookie` does not contain it.

**Reloading the page** therefore starts with nothing, and the first thing `AuthProvider` does is
spend the cookie on a refresh. If it works the person never saw a login form; if it does not, they
are signed out. Nothing is read from storage at any point, which is what makes docs/24 §24.8's ban
cost nothing.

## The dev proxy is load-bearing

Vite proxies `/api` to the backend rather than the app calling `localhost:8080` cross-origin. The
refresh cookie is `SameSite=Strict`, so a browser will not attach it to a cross-origin request at
all. A direct-to-8080 frontend can log in and can never refresh. Production is the same shape: the
built assets are served from the origin that serves the API.

## The single-flight refresh

`refreshAccessToken` shares one in-flight promise between concurrent callers, and that is not an
optimisation.

A screen firing five queries at once on a cold load would otherwise send five refreshes. The server
rotates the refresh token on each one and treats a reused token as stolen — by revoking the whole
session (docs/27 §27.4). Without the single-flight, an ordinary page load signs the person out.
`client.test.ts` pins it.

## Two bugs this work found

**`Field` swallowed its ref.** React Hook Form registers an input by handing it a `ref`, and React
18 does not pass a `ref` through a plain function component. The form looked normal, accepted
typing, and submitted an empty object; sign-in silently did nothing. It is `forwardRef` now, and
the comment above it says why.

**Weight drifted through a unit conversion.** A stored 100 kg shows as 220.5 lb, and saving that
back stores 100.017 kg — a tenth of a pound is coarser than a tenth of a kilogram, and the
difference has nowhere to go. What matters is that it settles: the test walks 1240 weights and
asserts the *displayed* value never changes on a re-save. It does not, because the second
conversion lands on the same displayed value as the first.

## Deliberate omissions

- **No `shadcn/ui` yet.** docs/24 lists it and docs/24 §24.8 also says not to build a component
  system before there are components. Four primitives are hand-written; the moment the catalogue
  and the builder need real composites is the moment to bring shadcn in.
- **No global store.** docs/24 §24.8. TanStack Query holds the server state and there is no other
  kind yet; the active workout will need local state and will own it locally.
- **No IndexedDB or offline queue.** That is step 16's problem and belongs with the workout screen
  that needs it. The service worker precaches the shell and explicitly refuses to cache `/api`: a
  stale answer there is somebody reading last week's programme without knowing.
- **Localisation is a dictionary, not a library.** Two languages and no plural rules yet. When
  plurals and dates inside sentences arrive, that is the moment to reconsider — not before.
- **Settings are not wired to the localisation yet.** Language, timezone and units come from the
  browser, which is the right default for a login form and the wrong one for a training week.
  Replacing that with the person's saved settings is one prop, which is why it is a prop; it
  happens on step 13, where the settings screen is built.

## One accepted cost

Opening the application signed out sends a `POST /auth/refresh` that answers 400, and the browser
logs it. That request is the application asking "do I have a session?", and the cookie is the only
thing that can answer.

It could be avoided with a flag in `localStorage` saying a session probably exists. It is not,
because a stale flag has two failure modes and one of them shows a login form to somebody who is
signed in. One rejected request on an anonymous page load is the cheaper mistake.
