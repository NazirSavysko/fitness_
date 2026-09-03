import { forwardRef, useId, type InputHTMLAttributes, type ReactNode } from 'react';

interface FieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> {
  readonly label: string;
  readonly error?: string | undefined;
  readonly hint?: ReactNode;
}

/**
 * A labelled input that reports its own error.
 *
 * The error is tied to the input with `aria-describedby` rather than merely printed underneath, so
 * a screen reader announces why the form refused. Forms are the one place this application is
 * likely to be used by somebody who cannot see the red text.
 *
 * **`forwardRef` is not decoration.** React Hook Form registers a field by handing it a `ref`, and
 * React 18 does not pass a `ref` through a plain function component — it swallows it. A `Field`
 * without this looks perfectly normal, accepts typing, and submits an empty object, because the
 * form was never connected to the input at all. It cost an afternoon; hence this paragraph.
 */
export const Field = forwardRef<HTMLInputElement, FieldProps>(function Field(
  { label, error, hint, className = '', ...rest },
  ref,
) {
  const id = useId();
  const errorId = `${id}-error`;
  const hintId = `${id}-hint`;
  const describedBy = [error === undefined ? null : errorId, hint === undefined ? null : hintId]
    .filter((value): value is string => value !== null)
    .join(' ');

  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium text-ink">
        {label}
      </label>
      <input
        {...rest}
        ref={ref}
        id={id}
        aria-invalid={error !== undefined}
        aria-describedby={describedBy.length === 0 ? undefined : describedBy}
        className={`min-h-tap rounded-lg border bg-raised px-3 py-2 text-ink placeholder:text-muted focus:outline focus:outline-2 focus:outline-offset-1 focus:outline-accent ${
          error === undefined ? 'border-line' : 'border-danger'
        } ${className}`}
      />
      {hint === undefined ? null : (
        <p id={hintId} className="text-xs text-muted">
          {hint}
        </p>
      )}
      {error === undefined ? null : (
        <p id={errorId} role="alert" className="text-xs text-danger">
          {error}
        </p>
      )}
    </div>
  );
});
