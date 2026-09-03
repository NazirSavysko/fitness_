import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { urlOf } from '@/test/fetchUrl';
import { clearAccessToken, getAccessToken, setAccessToken } from './accessToken';
import { request, refreshAccessToken } from './client';
import { ApiError, NetworkError } from './problem';

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const tokens = { accessToken: 'fresh-token', tokenType: 'Bearer', expiresInSeconds: 900 };

describe('the API client', () => {
  beforeEach(() => {
    clearAccessToken();
    vi.stubGlobal('fetch', vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('refreshes before the first call rather than after a rejection', async () => {
    const fetchMock = vi.mocked(fetch);
    fetchMock.mockResolvedValueOnce(json(tokens)).mockResolvedValueOnce(json({ id: '1' }));

    await request('/me');

    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/v1/auth/refresh');
    expect(fetchMock.mock.calls[1]?.[0]).toBe('/api/v1/me');
    expect(getAccessToken()).toBe('fresh-token');
  });

  it('attaches the access token it holds', async () => {
    setAccessToken('held-token', 900);
    vi.mocked(fetch).mockResolvedValueOnce(json({ id: '1' }));

    await request('/me');

    const init = vi.mocked(fetch).mock.calls[0]?.[1];
    const headers = init?.headers as Record<string, string>;
    expect(headers['Authorization']).toBe('Bearer held-token');
    expect(init?.credentials).toBe('same-origin');
  });

  /**
   * The single most important behaviour in this file.
   *
   * A screen firing several queries at once on a cold load would otherwise send several refreshes.
   * The server rotates the refresh token on every one (docs/27 §27.4) and treats a reused token as
   * stolen — by revoking the entire session. Without the single-flight, an ordinary page load
   * signs the person out.
   */
  it('sends one refresh for several concurrent requests', async () => {
    const fetchMock = vi.mocked(fetch);
    fetchMock.mockImplementation((input) =>
      Promise.resolve(urlOf(input).endsWith('/auth/refresh') ? json(tokens) : json({ ok: true })),
    );

    await Promise.all([request('/me'), request('/me/settings'), request('/me/profile')]);

    const refreshes = fetchMock.mock.calls.filter((call) =>
      urlOf(call[0]).endsWith('/auth/refresh'),
    );
    expect(refreshes).toHaveLength(1);
  });

  it('retries once when a token that looked fresh is rejected', async () => {
    setAccessToken('stale-but-unexpired', 900);
    const fetchMock = vi.mocked(fetch);
    fetchMock
      .mockResolvedValueOnce(json({ code: 'AUTHENTICATION_REQUIRED' }, 401))
      .mockResolvedValueOnce(json(tokens))
      .mockResolvedValueOnce(json({ id: '1' }));

    await expect(request('/me')).resolves.toEqual({ id: '1' });
    expect(fetchMock).toHaveBeenCalledTimes(3);
  });

  it('gives up and ends the session when the refresh is refused too', async () => {
    setAccessToken('stale', 900);
    vi.mocked(fetch)
      .mockResolvedValueOnce(json({ code: 'AUTHENTICATION_REQUIRED' }, 401))
      .mockResolvedValueOnce(json({ code: 'REFRESH_TOKEN_REJECTED' }, 401));

    await expect(request('/me')).rejects.toBeInstanceOf(ApiError);
    expect(getAccessToken()).toBeNull();
  });

  it('never refreshes for an anonymous call', async () => {
    const fetchMock = vi.mocked(fetch);
    fetchMock.mockResolvedValueOnce(json(tokens));

    await request('/auth/login', { method: 'POST', body: {}, anonymous: true });

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/v1/auth/login');
  });

  it('turns a failed fetch into a NetworkError, not a raw TypeError', async () => {
    vi.mocked(fetch).mockRejectedValueOnce(new TypeError('Failed to fetch'));

    await expect(refreshAccessToken()).rejects.toBeInstanceOf(NetworkError);
  });

  it('builds a query string and drops absent parameters', async () => {
    setAccessToken('t', 900);
    vi.mocked(fetch).mockResolvedValueOnce(json({ items: [] }));

    await request('/workouts', { query: { page: 0, size: 20, exerciseId: undefined } });

    expect(vi.mocked(fetch).mock.calls[0]?.[0]).toBe('/api/v1/workouts?page=0&size=20');
  });

  it('reads an empty 204 body as undefined', async () => {
    setAccessToken('t', 900);
    vi.mocked(fetch).mockResolvedValueOnce(new Response(null, { status: 204 }));

    await expect(request('/auth/logout', { method: 'POST' })).resolves.toBeUndefined();
  });
});
