import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { clearAccessToken, onSessionEnded, refreshAccessToken } from '@/shared/api';
import * as auth from './api';
import type { CurrentUser } from './api';

/**
 * Who is signed in, and the three verbs that change it.
 *
 * **Restoring a session on reload** is the part worth reading. The access token lives only in
 * memory, so a refresh of the page has none — but the browser still holds the `HttpOnly` refresh
 * cookie. So the provider's first act is to try a refresh: if the cookie is good the person never
 * saw a login form, and if it is not, they are simply signed out. Nothing is read from storage,
 * which is exactly what docs/24 §24.8 asks for.
 */

export type AuthStatus = 'restoring' | 'authenticated' | 'anonymous';

interface AuthValue {
  readonly status: AuthStatus;
  readonly user: CurrentUser | null;
  readonly signIn: (email: string, password: string) => Promise<void>;
  readonly signOut: () => Promise<void>;
  readonly reload: () => Promise<void>;
}

const AuthContext = createContext<AuthValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }): React.JSX.Element {
  const [status, setStatus] = useState<AuthStatus>('restoring');
  const [user, setUser] = useState<CurrentUser | null>(null);
  const queryClient = useQueryClient();

  const forget = useCallback(() => {
    clearAccessToken();
    setUser(null);
    setStatus('anonymous');
    // Somebody else's answers must not survive a sign-out into the next person's session.
    void queryClient.clear();
  }, [queryClient]);

  const load = useCallback(async (signal?: AbortSignal) => {
    const me = await auth.currentUser(signal);
    setUser(me);
    setStatus('authenticated');
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    void (async () => {
      try {
        await refreshAccessToken();
        await load(controller.signal);
      } catch {
        // No usable cookie. Not an error — it is what "not signed in" looks like on a cold load.
        if (!controller.signal.aborted) {
          setStatus('anonymous');
        }
      }
    })();
    return () => {
      controller.abort();
    };
  }, [load]);

  // The API client ends the session when a refresh is refused mid-flight; this is how the
  // interface finds out about a sign-out it did not start.
  useEffect(() => onSessionEnded(forget), [forget]);

  const value = useMemo<AuthValue>(
    () => ({
      status,
      user,
      signIn: async (email, password) => {
        await auth.signIn(email, password);
        await load();
      },
      signOut: async () => {
        try {
          await auth.signOut();
        } finally {
          forget();
        }
      },
      reload: () => load(),
    }),
    [status, user, load, forget],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthValue {
  const value = useContext(AuthContext);
  if (value === null) {
    throw new Error('useAuth must be used inside an AuthProvider');
  }
  return value;
}
