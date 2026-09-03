import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { FullPageSpinner } from '@/shared/ui';
import { useAuth } from './AuthProvider';

/**
 * A route nobody reaches without a session.
 *
 * docs/24 §24.2: this hides a screen, it does not protect data. Every one of these endpoints
 * refuses an unauthenticated caller on its own, and this exists so that a signed-out person sees a
 * login form instead of a screen full of failed requests.
 *
 * `replace` on the redirect, and the attempted address carried in state: after signing in the
 * person lands where they were going, and the back button does not walk them into the login form
 * they already passed.
 */
export function RequireAuth(): React.JSX.Element {
  const { status } = useAuth();
  const location = useLocation();

  if (status === 'restoring') {
    return <FullPageSpinner />;
  }
  if (status === 'anonymous') {
    return <Navigate to="/sign-in" replace state={{ from: location.pathname + location.search }} />;
  }
  return <Outlet />;
}

/** The mirror image: a signed-in person has no business on the login form. */
export function RequireAnonymous(): React.JSX.Element {
  const { status } = useAuth();

  if (status === 'restoring') {
    return <FullPageSpinner />;
  }
  if (status === 'authenticated') {
    return <Navigate to="/" replace />;
  }
  return <Outlet />;
}
