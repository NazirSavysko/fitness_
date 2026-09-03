import {
  clearAccessToken,
  getAccessToken,
  hasFreshAccessToken,
  setAccessToken,
} from './accessToken';
import { ApiError, NetworkError, toApiError } from './problem';

/**
 * The one way this application talks to its server.
 *
 * Everything goes through here so that four things happen exactly once: the access token is
 * attached, a `ProblemDetail` becomes an {@link ApiError} carrying a machine code, an expired token
 * is refreshed and the request retried, and a body is parsed the same way every time.
 *
 * The base is a relative `/api/v1`, never an absolute host. In development Vite proxies it to the
 * backend; in production the assets are served from the same origin as the API. Both matter for
 * one reason: the refresh cookie is `SameSite=Strict` and scoped to `/api/v1/auth`, so a
 * cross-origin call can log in and can never refresh.
 */

export const API_BASE = '/api/v1';

/** Session listeners, so the auth context learns about a sign-out it did not start. */
type SessionEndedListener = () => void;
const sessionEndedListeners = new Set<SessionEndedListener>();

export function onSessionEnded(listener: SessionEndedListener): () => void {
  sessionEndedListeners.add(listener);
  return () => sessionEndedListeners.delete(listener);
}

function announceSessionEnded(): void {
  clearAccessToken();
  for (const listener of sessionEndedListeners) {
    listener();
  }
}

export interface RequestOptions {
  readonly method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  readonly body?: unknown;
  readonly query?: Readonly<Record<string, string | number | boolean | undefined | null>>;
  readonly signal?: AbortSignal;
  /**
   * Send without a token and never try to refresh. For the endpoints that are reached before there
   * is a session: login, register, the password links.
   */
  readonly anonymous?: boolean;
  readonly headers?: Readonly<Record<string, string>>;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const anonymous = options.anonymous ?? false;

  if (!anonymous && !hasFreshAccessToken()) {
    // Refresh before sending rather than after a 401: one round trip instead of two, and no
    // request is spent carrying a token that is already dead.
    await refreshAccessToken();
  }

  let response = await send(path, options);

  if (response.status === 401 && !anonymous) {
    // The token was fresh by the clock and rejected anyway — a restart of the server rotates its
    // signing key, and in development that happens constantly. One retry, then give up.
    const refreshed = await refreshAccessToken().then(
      () => true,
      () => false,
    );
    if (!refreshed) {
      announceSessionEnded();
      throw await toApiError(response);
    }
    response = await send(path, options);
  }

  if (!response.ok) {
    throw await toApiError(response);
  }
  return (await readBody(response)) as T;
}

async function send(path: string, options: RequestOptions): Promise<Response> {
  const token = options.anonymous === true ? null : getAccessToken();
  const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
  if (token !== null) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  const init: RequestInit = {
    method: options.method ?? 'GET',
    headers,
    // The refresh cookie rides on same-origin requests; without this it is never sent at all.
    credentials: 'same-origin',
    ...(options.body === undefined ? {} : { body: JSON.stringify(options.body) }),
    ...(options.signal === undefined ? {} : { signal: options.signal }),
  };

  try {
    return await fetch(API_BASE + path + queryString(options.query), init);
  } catch (cause) {
    if (cause instanceof DOMException && cause.name === 'AbortError') {
      throw cause;
    }
    throw new NetworkError(cause);
  }
}

/**
 * Exchanges the refresh cookie for a new access token.
 *
 * Concurrent callers share one in-flight request. Without that, a screen firing five queries at
 * once on load sends five refreshes; the server rotates the refresh token on each, and four of
 * them arrive holding a token that has just been replaced — which the server correctly treats as a
 * stolen token and answers by revoking the whole session (docs/27 §27.4). The single-flight is not
 * an optimisation, it is what keeps a normal page load from logging the person out.
 */
let inFlightRefresh: Promise<void> | null = null;

export function refreshAccessToken(): Promise<void> {
  inFlightRefresh ??= performRefresh().finally(() => {
    inFlightRefresh = null;
  });
  return inFlightRefresh;
}

async function performRefresh(): Promise<void> {
  let response: Response;
  try {
    response = await fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      headers: { Accept: 'application/json' },
      credentials: 'same-origin',
    });
  } catch (cause) {
    throw new NetworkError(cause);
  }

  if (!response.ok) {
    announceSessionEnded();
    throw await toApiError(response);
  }

  const tokens = (await response.json()) as { accessToken: string; expiresInSeconds: number };
  setAccessToken(tokens.accessToken, tokens.expiresInSeconds);
}

async function readBody(response: Response): Promise<unknown> {
  if (response.status === 204 || response.headers.get('Content-Length') === '0') {
    return undefined;
  }
  const text = await response.text();
  return text.length === 0 ? undefined : JSON.parse(text);
}

function queryString(query: RequestOptions['query']): string {
  if (query === undefined) {
    return '';
  }
  const parameters = new URLSearchParams();
  for (const [name, value] of Object.entries(query)) {
    if (value !== undefined && value !== null) {
      parameters.append(name, String(value));
    }
  }
  const rendered = parameters.toString();
  return rendered.length === 0 ? '' : `?${rendered}`;
}

export { ApiError, NetworkError };
