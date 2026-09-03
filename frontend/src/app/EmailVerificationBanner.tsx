import { useState } from 'react';
import { resendVerification, useAuth } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Button } from '@/shared/ui';

/**
 * Until the address is confirmed, most of the application is closed (docs/02 §2.5).
 *
 * Said once, at the top, rather than as a refusal on each screen the person tries. The server
 * enforces it; this explains it.
 */
export function EmailVerificationBanner(): React.JSX.Element | null {
  const t = useTranslate();
  const { user } = useAuth();
  const [sent, setSent] = useState(false);
  const [sending, setSending] = useState(false);

  if (user === null || user.emailVerified !== false) {
    return null;
  }

  const resend = async (): Promise<void> => {
    setSending(true);
    try {
      await resendVerification(user.email ?? '');
      setSent(true);
    } catch {
      // The server answers the same way whether or not it sent anything (docs/27 §27.6), so there
      // is nothing here worth telling the person apart from what the button already says.
      setSent(true);
    } finally {
      setSending(false);
    }
  };

  return (
    <div className="border-b border-line bg-accent/10">
      <div className="mx-auto flex max-w-4xl flex-col gap-2 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="text-sm font-medium">{t('auth.emailUnverified.title')}</p>
          <p className="text-sm text-muted">
            {sent ? t('auth.emailUnverified.resent') : t('auth.emailUnverified.body')}
          </p>
        </div>
        {sent ? null : (
          <Button variant="secondary" loading={sending} onClick={() => void resend()}>
            {t('auth.emailUnverified.resend')}
          </Button>
        )}
      </div>
    </div>
  );
}
