import { useTranslate } from '@/shared/i18n';

export function FullPageSpinner(): React.JSX.Element {
  const t = useTranslate();
  return (
    <div className="flex min-h-screen items-center justify-center bg-surface">
      <span
        role="status"
        aria-label={t('app.loading')}
        className="h-8 w-8 animate-spin rounded-full border-2 border-accent border-t-transparent"
      />
    </div>
  );
}
