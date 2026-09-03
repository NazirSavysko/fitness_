import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { urlOf } from '@/test/fetchUrl';
import { App } from '@/app/App';
import { clearAccessToken } from '@/shared/api';

/**
 * The signed-out entry point, through the whole application rather than the component alone.
 *
 * Rendering `App` is the point: what is being checked is that a person with no session lands on
 * the login form, that a rejected sign-in shows the server's reason, and that a successful one
 * puts them inside. Testing `SignInPage` on its own would pass with the router wired wrongly.
 */

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const NO_SESSION = json({ code: 'REFRESH_TOKEN_REQUIRED', detail: 'no cookie' }, 401);

describe('signing in', () => {
  beforeEach(() => {
    clearAccessToken();
    window.history.pushState({}, '', '/');
    vi.stubGlobal('fetch', vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the login form to somebody with no session', async () => {
    vi.mocked(fetch).mockResolvedValue(NO_SESSION);

    render(<App />);

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });

  /** docs/24 §24.8: the message shown is the server's, chosen by its code, never parsed from text. */
  it('shows why the server refused', async () => {
    vi.mocked(fetch).mockImplementation((input) =>
      Promise.resolve(
        urlOf(input).endsWith('/auth/login')
          ? json({ code: 'INVALID_CREDENTIALS', detail: 'Email or password is incorrect' }, 401)
          : NO_SESSION,
      ),
    );

    render(<App />);
    await screen.findByRole('heading', { name: 'Sign in' });

    await userEvent.type(screen.getByLabelText('Email'), 'someone@fitness.test');
    await userEvent.type(screen.getByLabelText('Password'), 'a-very-long-password-1');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect');
  });

  it('lets a person in and lands them on the home screen', async () => {
    vi.mocked(fetch).mockImplementation((input) => {
      const url = urlOf(input);
      if (url.endsWith('/auth/login')) {
        return Promise.resolve(
          json({ accessToken: 't', tokenType: 'Bearer', expiresInSeconds: 900 }),
        );
      }
      if (url.endsWith('/me')) {
        return Promise.resolve(
          json({ id: 'u1', email: 'someone@fitness.test', emailVerified: true, roles: ['USER'] }),
        );
      }
      return Promise.resolve(NO_SESSION);
    });

    render(<App />);
    await screen.findByRole('heading', { name: 'Sign in' });

    await userEvent.type(screen.getByLabelText('Email'), 'someone@fitness.test');
    await userEvent.type(screen.getByLabelText('Password'), 'a-very-long-password-1');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Home' })).toBeInTheDocument();
    expect(screen.getByText('Signed in as someone@fitness.test')).toBeInTheDocument();
  });

  /**
   * A session survives a reload with nothing in storage: the access token is gone, the `HttpOnly`
   * cookie is not, and the first thing the provider does is spend it. This is the behaviour that
   * makes docs/24 §24.8's ban on `localStorage` cost nothing.
   */
  it('restores a session from the refresh cookie alone', async () => {
    vi.mocked(fetch).mockImplementation((input) => {
      const url = urlOf(input);
      if (url.endsWith('/auth/refresh')) {
        return Promise.resolve(
          json({ accessToken: 't', tokenType: 'Bearer', expiresInSeconds: 900 }),
        );
      }
      if (url.endsWith('/me')) {
        return Promise.resolve(
          json({ id: 'u1', email: 'back@fitness.test', emailVerified: true, roles: ['USER'] }),
        );
      }
      return Promise.resolve(json({}, 404));
    });

    render(<App />);

    expect(await screen.findByRole('heading', { name: 'Home' })).toBeInTheDocument();
  });

  /** Unconfirmed address: inside the application, and told why most of it is closed (docs/02 §2.5). */
  it('explains an unconfirmed address instead of refusing on every screen', async () => {
    vi.mocked(fetch).mockImplementation((input) => {
      const url = urlOf(input);
      if (url.endsWith('/auth/refresh')) {
        return Promise.resolve(
          json({ accessToken: 't', tokenType: 'Bearer', expiresInSeconds: 900 }),
        );
      }
      if (url.endsWith('/me')) {
        return Promise.resolve(
          json({ id: 'u1', email: 'new@fitness.test', emailVerified: false, roles: ['USER'] }),
        );
      }
      return Promise.resolve(json({}, 404));
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('Confirm your email address')).toBeInTheDocument();
    });
  });
});
