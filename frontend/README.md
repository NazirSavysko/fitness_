# Frontend

React and TypeScript, built with Vite. The stack and the rules it follows are documents 22 and 24;
this file is how to run it and where things live.

## Running it

The frontend needs the backend. From the repository root:

```bash
docker compose up -d postgres          # or any PostgreSQL on 5432
./gradlew bootRun                      # http://localhost:8080
npm --prefix frontend install
npm --prefix frontend run dev          # http://localhost:5173
```

**The dev server proxies `/api` to `localhost:8080`, and that is not a convenience.** The refresh
token lives in a `SameSite=Strict` cookie scoped to `/api/v1/auth`, and a browser will not attach a
Strict cookie to a request from a different origin. A frontend talking to `:8080` directly can sign
in and can never refresh — which looks like a session that dies after fifteen minutes for no
reason. Point `VITE_API_TARGET` elsewhere if the backend is not on 8080.

## Commands

| Command             | What it does                                                        |
| ------------------- | ------------------------------------------------------------------- |
| `npm run dev`       | Dev server on 5173, proxying the API                                |
| `npm run check`     | Format, lint, typecheck and unit tests — run this before committing |
| `npm run test`      | Unit tests (Vitest, jsdom)                                          |
| `npm run e2e`       | End-to-end tests in a real browser. **Needs the backend running**   |
| `npm run build`     | Regenerates API types, typechecks, builds into `dist/`              |
| `npm run api:types` | Regenerates the API types and error codes from the contract         |

## The API contract is generated, never typed out

`openapi.json` at the repository root is the schema the backend serves, checked in so the frontend
builds without a database. After changing an endpoint or a response shape:

```bash
./scripts/capture-openapi.sh        # with the application running
npm --prefix frontend run api:types
```

That writes `src/shared/api/schema.ts` (request and response types) and
`src/shared/api/error-codes.ts` (the 110 machine codes, read out of `ErrorCode.java`). Both are
generated files: a contract change becomes a compile error here rather than an `undefined` on a
screen.

## Layout

```
src/
├── app/                routes, layout, providers
├── shared/
│   ├── api/            the client, generated types, error codes
│   ├── auth/           session, protected routes
│   ├── ui/             general-purpose components
│   ├── units/          kg ↔ lb, cm ↔ in
│   ├── datetime/       formatting in the profile's timezone
│   ├── i18n/           strings
│   └── paging/         the one page envelope
└── features/
    └── auth/           sign in, sign up, password reset, verification
```

Features do not import each other's internals — only through an `index.ts`, for the same reasons
the backend modules do not (document 20).

## Three rules that are easy to break and expensive to fix

**Units are converted in one file.** `shared/units` and nowhere else. Eslint fails the build on a
deep import, because a second `* 2.20462` somewhere means two rounding rules and a bodyweight that
reads differently on two screens.

**Dates are formatted in one file, in the profile's timezone.** Not the browser's. A trainer in
Lisbon reading their client's Monday must see the client's Monday.

**Branch on the error code, never on the message.** The message is written for a person, is
translated, and will be rewritten. `ApiError.code` is the contract.

## Why there is a request that fails on every anonymous page load

Opening the application signed out sends one `POST /auth/refresh` that answers 400. That is the
application asking "do I have a session?", and the cookie is the only thing that can answer:
nothing is kept in storage, so a cold load genuinely does not know. It could be avoided with a
flag in `localStorage`, and it is not, because a stale flag has two failure modes and one of them
shows a login form to somebody who is signed in. One rejected request is the cheaper mistake.
