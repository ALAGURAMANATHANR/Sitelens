/// <reference types="vitest" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Keep the dev server same-origin with the API: `/api/*` is proxied to the
// Spring backend, so browsers never need a cross-origin request in development.
const API_PROXY = {
  '/api': {
    target: 'http://127.0.0.1:8081',
    changeOrigin: true,
    secure: false,
    timeout: 120_000,
    proxyTimeout: 120_000,
  },
} as const;

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: false,
    proxy: API_PROXY,
  },
  preview: {
    port: 4173,
    proxy: API_PROXY,
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    css: false,
    restoreMocks: true,
    include: ['src/**/*.{test,spec}.{ts,tsx}'],
  },
});
