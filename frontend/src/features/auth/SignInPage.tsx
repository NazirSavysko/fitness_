import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '@/shared/auth';
import { useTranslate } from '@/shared/i18n';
import { Alert, Button, Field } from '@/shared/ui';
import { AuthLayout } from './AuthLayout';
import { signInSchema, type SignInValues } from './schemas';
import { useFormError } from './useFormError';

export function SignInPage(): React.JSX.Element {
  const t = useTranslate();
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { message, capture, clear } = useFormError();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<SignInValues>({ resolver: zodResolver(signInSchema) });

  const from = (location.state as { from?: string } | null)?.from ?? '/';

  const submit = handleSubmit(async (values) => {
    clear();
    try {
      await signIn(values.email, values.password);
      void navigate(from, { replace: true });
    } catch (error) {
      capture(error);
    }
  });

  return (
    <AuthLayout
      title={t('auth.signIn.title')}
      footer={
        <>
          {t('auth.signIn.noAccount')}{' '}
          <Link className="font-medium text-accent hover:underline" to="/sign-up">
            {t('auth.link.signUp')}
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
          autoComplete="current-password"
          error={errors.password === undefined ? undefined : t('validation.required')}
          {...register('password')}
        />
        <Button type="submit" loading={isSubmitting} className="w-full">
          {t('auth.signIn.submit')}
        </Button>
        <p className="text-center text-sm">
          <Link className="text-muted hover:underline" to="/forgot-password">
            {t('auth.link.forgot')}
          </Link>
        </p>
      </form>
    </AuthLayout>
  );
}
