import { z } from 'zod';

/**
 * Form validation, for the person's convenience only.
 *
 * docs/24 §24.2: the client checks a form so nobody wastes a round trip on an obviously empty
 * field. It is **not** the rule. The server validates the same things and its answer decides —
 * which is why the minimum below matching `StrongPasswordValidator.MINIMUM_LENGTH` is a courtesy,
 * not a contract. If the two ever disagree, the server wins and the form shows what it said.
 */

/** docs/27 §27.5: twelve characters and no composition rules. Length buys more than symbols do. */
export const PASSWORD_MINIMUM_LENGTH = 12;

export const emailSchema = z.string().trim().min(1).email();

export const signInSchema = z.object({
  email: emailSchema,
  password: z.string().min(1),
});

export const signUpSchema = z.object({
  email: emailSchema,
  password: z.string().min(PASSWORD_MINIMUM_LENGTH),
});

export const forgotPasswordSchema = z.object({ email: emailSchema });

export const resetPasswordSchema = z
  .object({
    newPassword: z.string().min(PASSWORD_MINIMUM_LENGTH),
    confirmPassword: z.string(),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'passwordsDiffer',
  });

export type SignInValues = z.infer<typeof signInSchema>;
export type SignUpValues = z.infer<typeof signUpSchema>;
export type ForgotPasswordValues = z.infer<typeof forgotPasswordSchema>;
export type ResetPasswordValues = z.infer<typeof resetPasswordSchema>;
