import { Link, Outlet } from 'react-router-dom';
import { useAuth } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Button } from '@/shared/ui';
import { EmailVerificationBanner } from './EmailVerificationBanner';

/** The frame every signed-in screen sits in. Navigation grows as the screens arrive. */
export function AppLayout(): React.JSX.Element {
  const t = useTranslate();
  const { user, signOut } = useAuth();

  return (
    <div className="min-h-screen bg-surface text-ink">
      <header className="sticky top-0 z-10 border-b border-line bg-surface/90 backdrop-blur">
        <nav className="mx-auto flex max-w-4xl items-center justify-between gap-4 px-4 py-3">
          <Link to="/" className="text-sm font-semibold uppercase tracking-widest">
            {t('app.name')}
          </Link>
          <div className="flex items-center gap-3">
            {user === null ? null : (
              <span className="hidden text-sm text-muted sm:inline">{user.email}</span>
            )}
            <Button variant="ghost" onClick={() => void signOut()}>
              {t('nav.signOut')}
            </Button>
          </div>
        </nav>
      </header>
      <EmailVerificationBanner />
      <main className="mx-auto max-w-4xl px-4 py-6">
        <Outlet />
      </main>
    </div>
  );
}
