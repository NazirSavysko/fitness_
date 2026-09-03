import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { verifyEmail } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Alert } from '@/shared/ui';
import { AuthLayout } from './AuthLayout';

/**
 * The landing page of the confirmation link: `/verify-email?token=…`.
 *
 * Verification runs once, guarded by a ref. The token is single-use (docs/27 §27.6), and React's
 * development strict mode mounts every effect twice — without the guard the second call would
 * always fail and every new account would be told their link is invalid.
 */
export function VerifyEmailPage(): React.JSX.Element {
  const t = useTranslate();
  const [parameters] = useSearchParams();
  const token = parameters.get('token') ?? '';
  const [state, setState] = useState<'working' | 'done' | 'failed'>('working');
  const attempted = useRef(false);

  useEffect(() => {
    if (attempted.current) {
      return;
    }
    attempted.current = true;
    if (token.length === 0) {
      setState('failed');
      return;
    }
    verifyEmail(token).then(
      () => setState('done'),
      () => setState('failed'),
    );
  }, [token]);

  return (
    <AuthLayout
      title={t('auth.verify.title')}
      footer={
        <Link className="font-medium text-accent hover:underline" to="/sign-in">
          {t('auth.link.signIn')}
        </Link>
      }
    >
      {state === 'working' ? <p className="text-sm text-muted">{t('app.loading')}</p> : null}
      {state === 'done' ? <Alert tone="success">{t('auth.verify.done')}</Alert> : null}
      {state === 'failed' ? <Alert tone="error">{t('auth.verify.failed')}</Alert> : null}
    </AuthLayout>
  );
}
