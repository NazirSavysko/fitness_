import '@testing-library/jest-dom/vitest';

/**
 * The service-worker registration hook is a Vite virtual module; under Vitest there is no plugin
 * to provide it, and the alternative to stubbing it is not testing anything that renders the app.
 */
vi.mock('virtual:pwa-register/react', () => ({
  useRegisterSW: () => ({
    needRefresh: [false, () => undefined],
    offlineReady: [false, () => undefined],
    updateServiceWorker: () => Promise.resolve(),
  }),
}));
