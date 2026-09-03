import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';
import { fileURLToPath, URL } from 'node:url';

/**
 * The dev server proxies `/api` to the backend rather than talking to it cross-origin.
 *
 * Not a convenience. The refresh token lives in a `SameSite=Strict` cookie scoped to
 * `/api/v1/auth` (see `RefreshTokenCookies`), and a browser will not attach a Strict cookie to a
 * request from a different origin — so a direct call to `http://localhost:8080` from a page served
 * on `:5173` can log in and can never refresh. Proxying makes the browser see one origin, which is
 * also how this is deployed: the built assets sit behind the same host as the API.
 */
export default defineConfig({
  plugins: [
    react(),
    VitePWA({
      registerType: 'prompt',
      includeAssets: ['favicon.svg', 'apple-touch-icon.png'],
      manifest: {
        name: 'Fitness',
        short_name: 'Fitness',
        description: 'Training programmes, workouts and progress',
        theme_color: '#0f172a',
        background_color: '#0f172a',
        display: 'standalone',
        start_url: '/',
        icons: [
          { src: 'icon-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'icon-512.png', sizes: '512x512', type: 'image/png' },
          {
            src: 'icon-512-maskable.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable',
          },
        ],
      },
      workbox: {
        // The API is never served from the cache. A stale answer here is a person reading last
        // week's programme and not knowing it.
        navigateFallbackDenylist: [/^\/api/],
        globPatterns: ['**/*.{js,css,html,svg,png,woff2}'],
      },
    }),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_TARGET ?? 'http://localhost:8080',
        changeOrigin: false,
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    // Unit tests only. The e2e specs are Playwright's and need a browser and a live backend;
    // picking them up here fails with a confusing "test is not a function".
    include: ['src/**/*.test.{ts,tsx}'],
  },
});
