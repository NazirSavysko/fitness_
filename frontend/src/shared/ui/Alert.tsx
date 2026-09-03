import type { ReactNode } from 'react';

type Tone = 'info' | 'error' | 'success';

const TONES: Record<Tone, string> = {
  info: 'border-line bg-raised text-ink',
  error: 'border-danger/40 bg-danger/10 text-ink',
  success: 'border-accent/40 bg-accent/10 text-ink',
};

export function Alert({
  tone = 'info',
  children,
}: {
  tone?: Tone;
  children: ReactNode;
}): React.JSX.Element {
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={`rounded-lg border px-3 py-2 text-sm ${TONES[tone]}`}
    >
      {children}
    </div>
  );
}
