import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { signUp } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Alert, Button, Field } from '@/shared/ui';
import { AuthLayout } from './AuthLayout';
import { PASSWORD_MINIMUM_LENGTH, signUpSchema, type SignUpValues } from './schemas';
import { useFormError } from './useFormError';

/**
 * Registration does not sign anybody in.
 *
 * The server issues no tokens here (docs/27 §27.9): it creates the account and sends a
 * confirmation link. Signing in automatically would put the person inside an application that is
 * almost entirely closed until the address is confirmed (docs/02 §2.5), which reads as a broken
 * product rather than as a pending email.
 */
export function SignUpPage(): React.JSX.Element {
  const t = useTranslate();
  const [registered, setRegistered] = useState<string | null>(null);
  const { message, capture, clear } = useFormError();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<SignUpValues>({ resolver: zodResolver(signUpSchema) });

  const submit = handleSubmit(async (values) => {
    clear();
    try {
      await signUp(values.email, values.password);
      setRegistered(values.email);
    } catch (error) {
      capture(error);
    }
  });

  if (registered !== null) {
    return (
      <AuthLayout
        title={t('auth.signUp.done.title')}
        footer={
          <Link className="font-medium text-accent hover:underline" to="/sign-in">
            {t('auth.link.signIn')}
          </Link>
        }
      >
        <Alert tone="success">{t('auth.signUp.done.body', { email: registered })}</Alert>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout
      title={t('auth.signUp.title')}
      footer={
        <>
          {t('auth.signUp.haveAccount')}{' '}
          <Link className="font-medium text-accent hover:underline" to="/sign-in">
            {t('auth.link.signIn')}
          </Link>
        </>
      }
    >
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
        <Field
          label={t('auth.field.password')}
          type="password"
          autoComplete="new-password"
          hint={t('validation.passwordTooShort', { min: PASSWORD_MINIMUM_LENGTH })}
          error={
            errors.password === undefined
              ? undefined
              : t('validation.passwordTooShort', { min: PASSWORD_MINIMUM_LENGTH })
          }
          {...register('password')}
        />
        <Button type="submit" loading={isSubmitting} className="w-full">
          {t('auth.signUp.submit')}
        </Button>
      </form>
    </AuthLayout>
  );
}
