import type { ReactNode } from 'react';
import { useTranslate } from '@/shared/i18n';

/** The frame every signed-out screen sits in. One card, centred, nothing else on the page. */
export function AuthLayout({
  title,
  children,
  footer,
}: {
  title: string;
  children: ReactNode;
  footer?: ReactNode;
}): React.JSX.Element {
  const t = useTranslate();
  return (
    <main className="flex min-h-screen items-center justify-center bg-surface p-4">
      <div className="w-full max-w-sm space-y-6">
        <p className="text-center text-sm font-semibold uppercase tracking-widest text-muted">
          {t('app.name')}
        </p>
        <div className="space-y-5 rounded-xl border border-line bg-raised p-6 shadow-sm">
          <h1 className="text-xl font-semibold text-ink">{title}</h1>
          {children}
        </div>
        {footer === undefined ? null : (
          <div className="text-center text-sm text-muted">{footer}</div>
        )}
      </div>
    </main>
  );
}
