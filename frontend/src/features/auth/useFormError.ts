import { useCallback, useState } from 'react';
import { ApiError, NetworkError } from '@/shared/api';
import { useTranslate } from '@/shared/i18n';

/**
 * Turns whatever a submit threw into one line a person can read.
 *
 * The mapping is by machine code (docs/24 §24.8). Where the server's own sentence is already the
 * right thing to show — a rejected password explaining the length rule, say — it is shown; where
 * the code means something the interface should phrase itself, the interface phrases it.
 */
export function useFormError(): {
  message: string | null;
  capture: (error: unknown) => void;
  clear: () => void;
} {
  const t = useTranslate();
  const [message, setMessage] = useState<string | null>(null);

  const capture = useCallback(
    (error: unknown) => {
      if (error instanceof NetworkError) {
        setMessage(t('error.offline'));
        return;
      }
      if (error instanceof ApiError) {
        setMessage(error.code === 'UNKNOWN' ? t('error.unexpected') : error.message);
        return;
      }
      setMessage(t('error.unexpected'));
    },
    [t],
  );

  return { message, capture, clear: useCallback(() => setMessage(null), []) };
}
