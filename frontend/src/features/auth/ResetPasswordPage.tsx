import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useSearchParams } from 'react-router-dom';
import { resetPassword } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Alert, Button, Field } from '@/shared/ui';
import { AuthLayout } from './AuthLayout';
import { PASSWORD_MINIMUM_LENGTH, resetPasswordSchema, type ResetPasswordValues } from './schemas';
import { useFormError } from './useFormError';

/** The token arrives in the link from the email: `/reset-password?token=…`. */
export function ResetPasswordPage(): React.JSX.Element {
  const t = useTranslate();
  const [parameters] = useSearchParams();
  const token = parameters.get('token') ?? '';
  const [done, setDone] = useState(false);
  const { message, capture, clear } = useFormError();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ResetPasswordValues>({ resolver: zodResolver(resetPasswordSchema) });

  const submit = handleSubmit(async (values) => {
    clear();
    try {
      await resetPassword(token, values.newPassword);
      setDone(true);
    } catch (error) {
      capture(error);
    }
  });

  const signInLink = (
    <Link className="font-medium text-accent hover:underline" to="/sign-in">
      {t('auth.link.signIn')}
    </Link>
  );

  if (token.length === 0) {
    return (
      <AuthLayout title={t('auth.reset.title')} footer={signInLink}>
        <Alert tone="error">{t('auth.verify.failed')}</Alert>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title={t('auth.reset.title')} footer={signInLink}>
      {done ? (
        <Alert tone="success">{t('auth.reset.done')}</Alert>
      ) : (
        <form className="space-y-4" onSubmit={(event) => void submit(event)} noValidate>
          {message === null ? null : <Alert tone="error">{message}</Alert>}
          <Field
            label={t('auth.field.newPassword')}
            type="password"
            autoComplete="new-password"
            autoFocus
            hint={t('validation.passwordTooShort', { min: PASSWORD_MINIMUM_LENGTH })}
            error={
              errors.newPassword === undefined
                ? undefined
                : t('validation.passwordTooShort', { min: PASSWORD_MINIMUM_LENGTH })
            }
            {...register('newPassword')}
          />
          <Field
            label={t('auth.field.confirmPassword')}
            type="password"
            autoComplete="new-password"
            error={
              errors.confirmPassword === undefined ? undefined : t('validation.passwordsDiffer')
            }
            {...register('confirmPassword')}
          />
          <Button type="submit" loading={isSubmitting} className="w-full">
            {t('auth.reset.submit')}
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
