import { useAuth } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';

/**
 * Deliberately empty.
 *
 * docs/24 §24.6 gives step 0 a login screen and an empty home; the screens land one step at a
 * time, and inventing a dashboard now would mean building it twice.
 */
export function HomePage(): React.JSX.Element {
  const t = useTranslate();
  const { user } = useAuth();

  return (
    <section className="space-y-3">
      <h1 className="text-2xl font-semibold">{t('home.title')}</h1>
      {user === null ? null : (
        <p className="text-sm text-muted">{t('home.signedInAs', { email: user.email ?? '' })}</p>
      )}
      <p className="text-sm text-muted">{t('home.empty')}</p>
    </section>
  );
}
