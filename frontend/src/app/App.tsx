import { useMemo, useState } from 'react';
import { QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter } from 'react-router-dom';
import { AuthProvider } from '@/shared/auth';
import { I18nProvider, browserDefaults, type Localisation } from '@/shared/i18n';
import { ErrorBoundary } from '@/shared/ui';
import { createQueryClient } from './queryClient';
import { AppRoutes } from './routes';
import { UpdatePrompt } from './UpdatePrompt';

/**
 * The provider stack, in the order the pieces depend on each other.
 *
 * The error boundary is outermost so it catches a provider that throws. Language sits above the
 * router because a route can render a translated string before anything has loaded. Auth sits
 * inside the query client because signing out clears the cache.
 */
export function App(): React.JSX.Element {
  const [queryClient] = useState(createQueryClient);

  // Until the settings endpoint is wired to a screen (step 1), the browser decides. Replacing
  // this with the person's saved settings is one prop, which is the point of it being a prop.
  const localisation = useMemo<Localisation>(() => browserDefaults(), []);

  return (
    <ErrorBoundary language={localisation.language}>
      <I18nProvider value={localisation}>
        <QueryClientProvider client={queryClient}>
          <BrowserRouter>
            <AuthProvider>
              <AppRoutes />
              <UpdatePrompt />
            </AuthProvider>
          </BrowserRouter>
        </QueryClientProvider>
      </I18nProvider>
    </ErrorBoundary>
  );
}
