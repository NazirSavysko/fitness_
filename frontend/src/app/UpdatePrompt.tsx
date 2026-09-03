import { useRegisterSW } from 'virtual:pwa-register/react';
import { useTranslate } from '@/shared/i18n';
import { Button } from '@/shared/ui';

/**
 * A new version is offered, never forced.
 *
 * `registerType: 'prompt'` in the Vite config, and this is the other half of it. Reloading under
 * somebody without asking is unacceptable on the one screen that matters most: docs/24 §24.7 keeps
 * an in-progress workout in IndexedDB, and a surprise reload mid-set is how a person loses the
 * thing they came to the gym to record.
 */
export function UpdatePrompt(): React.JSX.Element | null {
  const t = useTranslate();
  const {
    needRefresh: [needRefresh],
    updateServiceWorker,
  } = useRegisterSW();

  if (!needRefresh) {
    return null;
  }

  return (
    <div
      role="status"
      className="fixed inset-x-4 bottom-4 mx-auto flex max-w-sm items-center justify-between gap-3 rounded-xl border border-line bg-raised p-3 shadow-lg"
    >
      <span className="text-sm">{t('pwa.updateReady')}</span>
      <Button onClick={() => void updateServiceWorker(true)}>{t('pwa.reload')}</Button>
    </div>
  );
}
