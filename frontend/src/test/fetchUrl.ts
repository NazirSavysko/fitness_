/**
 * The URL a mocked `fetch` was called with.
 *
 * `fetch` takes a string, a `URL` or a `Request`, and `String(input)` on the last of those is
 * `[object Object]` — a comparison that silently never matches. One helper so no test has to
 * remember.
 */
export function urlOf(input: RequestInfo | URL): string {
  if (typeof input === 'string') {
    return input;
  }
  return input instanceof URL ? input.toString() : input.url;
}
