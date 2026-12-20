import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// Same-origin API: the browser always talks to the page's own origin and nginx (production) or
// this dev server's proxy (development) forwards /api to the backend. Never point the app at the
// backend's port directly: that would bypass the proxy that sets the trusted X-Forwarded-For used
// by the rate limiter, and would require CORS.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 3000,
    proxy: {
      '/api': {
        target: process.env.VITE_DEV_API_TARGET || 'http://localhost:8080',
        changeOrigin: false,
      },
    },
  },
  build: {
    outDir: 'dist',
    // No source maps in the shipped bundle. Scripts are never inlined in index.html, so the
    // Content-Security-Policy can keep script-src 'self'.
    sourcemap: false,
    // Vite would otherwise inline small assets as data: URIs; CSP allows that only for images/fonts.
    assetsInlineLimit: 0,
    rollupOptions: {
      output: {
        manualChunks: {
          react: ['react', 'react-dom', 'react-router-dom'],
          mui: ['@mui/material', '@mui/icons-material', '@emotion/react', '@emotion/styled'],
          charts: ['recharts'],
        },
      },
    },
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: ['./src/setupTests.ts'],
    include: ['src/**/*.test.{ts,tsx,js,jsx}'],
    css: false,
    coverage: {
      provider: 'v8',
      reporter: ['text-summary', 'lcov'],
      include: ['src/**/*.{ts,tsx,js,jsx}'],
      // Regression floor (measured: ~65% lines, ~81% branches). Raise it as tests are added.
      thresholds: { lines: 60, statements: 60, functions: 55, branches: 75 },
      exclude: ['src/**/*.test.*', 'src/test/**', 'src/setupTests.ts', 'src/index.jsx', 'src/vite-env.d.ts'],
    },
  },
});
