import { defineConfig, devices } from '@playwright/test';

// End-to-end tests run against the REAL stack (docker compose: nginx + backend + PostgreSQL +
// Redis), so cookies, CSRF and the refresh flow are exercised for real. In CI the stack is started
// by the workflow; locally:  docker compose up -d --build  (with SEED_DEMO_USERS=true) and then
//   E2E_USER_PASSWORD=... npm run e2e
export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:3000',
    locale: 'pt-BR',
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
