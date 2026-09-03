import { Route, Routes } from 'react-router-dom';
import { RequireAnonymous, RequireAuth } from '@/shared/auth';
import {
  ForgotPasswordPage,
  ResetPasswordPage,
  SignInPage,
  SignUpPage,
  VerifyEmailPage,
} from '@/features/auth';
import { AppLayout } from './AppLayout';
import { HomePage } from './HomePage';
import { NotFoundPage } from './NotFoundPage';

/**
 * Every route in the application.
 *
 * Three groups: reachable only signed out, reachable only signed in, and reachable either way.
 * Email verification and password reset are in the third group on purpose — the link arrives by
 * mail and may well be opened in a browser that is already signed in as somebody else.
 */
export function AppRoutes(): React.JSX.Element {
  return (
    <Routes>
      <Route element={<RequireAnonymous />}>
        <Route path="/sign-in" element={<SignInPage />} />
        <Route path="/sign-up" element={<SignUpPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      </Route>

      <Route path="/verify-email" element={<VerifyEmailPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />

      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route index element={<HomePage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  );
}
