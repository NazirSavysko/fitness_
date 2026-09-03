import { request, setAccessToken, clearAccessToken } from '@/shared/api';
import type { components } from '@/shared/api';

/**
 * The auth endpoints, typed from the generated schema rather than by hand.
 *
 * Every response shape here is `components['schemas'][...]`, so a field renamed on the server
 * becomes a compile error rather than an `undefined` on a screen.
 */

export type CurrentUser = components['schemas']['MeResponse'];
type AccessTokenResponse = components['schemas']['AccessTokenResponse'];
export type SessionListResponse = components['schemas']['SessionListResponse'];

export async function signIn(email: string, password: string): Promise<void> {
  const tokens = await request<AccessTokenResponse>('/auth/login', {
    method: 'POST',
    body: { email, password },
    anonymous: true,
  });
  keep(tokens);
}

export async function signUp(email: string, password: string): Promise<void> {
  await request('/auth/register', {
    method: 'POST',
    body: { email, password },
    anonymous: true,
  });
}

export async function signOut(): Promise<void> {
  try {
    await request('/auth/logout', { method: 'POST' });
  } finally {
    // The local session ends whatever the server said. A logout that fails on the network and
    // leaves the person apparently signed in is worse than one that ends optimistically: the
    // refresh cookie is cleared by the same call, and if it was not, the next refresh fails and
    // the session ends anyway.
    clearAccessToken();
  }
}

export function currentUser(signal?: AbortSignal): Promise<CurrentUser> {
  return request<CurrentUser>('/me', signal === undefined ? {} : { signal });
}

export function requestPasswordReset(email: string): Promise<void> {
  return request('/auth/password/forgot', { method: 'POST', body: { email }, anonymous: true });
}

export function resetPassword(token: string, newPassword: string): Promise<void> {
  return request('/auth/password/reset', {
    method: 'POST',
    body: { token, newPassword },
    anonymous: true,
  });
}

export function verifyEmail(token: string): Promise<void> {
  return request('/auth/verify-email', { method: 'POST', body: { token }, anonymous: true });
}

export function resendVerification(email: string): Promise<void> {
  return request('/auth/verify-email/resend', {
    method: 'POST',
    body: { email },
    anonymous: true,
  });
}

function keep(tokens: AccessTokenResponse): void {
  if (typeof tokens.accessToken !== 'string' || typeof tokens.expiresInSeconds !== 'number') {
    throw new Error('The server did not return an access token');
  }
  setAccessToken(tokens.accessToken, tokens.expiresInSeconds);
}
