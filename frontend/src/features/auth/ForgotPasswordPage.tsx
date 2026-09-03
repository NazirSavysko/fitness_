import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { requestPasswordReset } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Alert, Button, Field } from '@/shared/ui';
import { AuthLayout } from './AuthLayout';
import { forgotPasswordSchema, type ForgotPasswordValues } from './schemas';
import { useFormError } from './useFormError';

/**
 * The confirmation says the same thing whether or not the address has an account.
 *
 * docs/27 §27.6, and the server already answers identically; the screen must not undo that by
 * saying "no such user". A password-reset form is the cheapest way to find out whether somebody
 * you know uses a service.
 */
export function ForgotPasswordPage(): React.JSX.Element {
  const t = useTranslate();
  const [sent, setSent] = useState(false);
  const { message, capture, clear } = useFormError();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ForgotPasswordValues>({ resolver: zodResolver(forgotPasswordSchema) });

  const submit = handleSubmit(async (values) => {
    clear();
    try {
      await requestPasswordReset(values.email);
      setSent(true);
    } catch (error) {
      capture(error);
    }
  });

  return (
    <AuthLayout
      title={t('auth.forgot.title')}
      footer={
        <Link className="font-medium text-accent hover:underline" to="/sign-in">
          {t('auth.link.signIn')}
        </Link>
      }
    >
      {sent ? (
        <Alert tone="success">{t('auth.forgot.done')}</Alert>
      ) : (
        <form className="space-y-4" onSubmit={(event) => void submit(event)} noValidate>
          {message === null ? null : <Alert tone="error">{message}</Alert>}
          <Field
            label={t('auth.field.email')}
            type="email"
            autoComplete="email"
            autoFocus
            error={errors.email === undefined ? undefined : t('validation.email')}
            {...register('email')}
          />
          <Button type="submit" loading={isSubmitting} className="w-full">
            {t('auth.forgot.submit')}
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
