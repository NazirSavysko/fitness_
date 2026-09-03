/**
 * The access token, held in a module variable and nowhere else.
 *
 * docs/24 §24.8 and docs/27: **never `localStorage`.** A token in local storage is readable by any
 * script that ends up on the page, and it survives the tab, so one successful injection is a
 * session stolen for fifteen minutes and refreshable for thirty days. In memory it dies with the
 * tab, which is why the reload path goes through `/auth/refresh` and the `HttpOnly` cookie the
 * browser will not show to script either.
 *
 * A module variable rather than React state because the API client is not a component and must not
 * need one to know whether it has a token.
 */

let accessToken: string | null = null;
let expiresAt = 0;

/** A token is treated as expired slightly early, so a request never leaves with a dead one. */
const EXPIRY_MARGIN_MS = 10_000;

export function setAccessToken(token: string, expiresInSeconds: number): void {
  accessToken = token;
  expiresAt = Date.now() + expiresInSeconds * 1000;
}

export function clearAccessToken(): void {
  accessToken = null;
  expiresAt = 0;
}

export function getAccessToken(): string | null {
  return accessToken;
}

export function hasFreshAccessToken(): boolean {
  return accessToken !== null && Date.now() < expiresAt - EXPIRY_MARGIN_MS;
}
