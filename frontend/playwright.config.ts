import { defineConfig } from '@playwright/test';

/**
 * End-to-end tests, against the real backend.
 *
 * These are not run by `npm run check` and they are not meant to be: they need a database, a
 * running application and a browser. What they buy is the one thing the unit tests cannot say —
 * that this application and that server actually agree. The registration-to-reload path was worth
 * writing because three of its four steps are invisible to jsdom: the proxy, the `HttpOnly`
 * cookie, and the service worker.
 *
 *   ./gradlew bootRun                      # or the jar, with a database behind it
 *   npm --prefix frontend run e2e
 *
 * The browser comes from PLAYWRIGHT_BROWSERS_PATH when the environment sets one; otherwise
 * Playwright's own download is used.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  reporter: process.env['CI'] === undefined ? 'list' : 'github',
  use: {
    baseURL: 'http://127.0.0.1:5173',
    trace: 'retain-on-failure',
    ...(process.env['PLAYWRIGHT_CHROMIUM_PATH'] === undefined
      ? {}
      : { launchOptions: { executablePath: process.env['PLAYWRIGHT_CHROMIUM_PATH'] } }),
  },
  webServer: {
    command: 'npm run dev',
    url: 'http://127.0.0.1:5173',
    reuseExistingServer: true,
    timeout: 60_000,
  },
});
