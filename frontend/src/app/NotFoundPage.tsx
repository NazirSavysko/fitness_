import { Link } from 'react-router-dom';
import { useTranslate } from '@/shared/i18n';

export function NotFoundPage(): React.JSX.Element {
  const t = useTranslate();
  return (
    <section className="space-y-3">
      <h1 className="text-2xl font-semibold">{t('error.notFound.title')}</h1>
      <p className="text-sm text-muted">{t('error.notFound.body')}</p>
      <Link className="text-sm font-medium text-accent hover:underline" to="/">
        {t('nav.home')}
      </Link>
    </section>
  );
}
