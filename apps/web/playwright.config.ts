import { defineConfig, devices } from '@playwright/test';

// Browser tests of the whole flow against the real stack (docker compose up) and the built web app.
// CI serves the build with `vite preview` on 4173; WEB_URL points elsewhere (e.g. the QA domain).
export default defineConfig({
  testDir: './e2e',
  timeout: 90_000,
  expect: { timeout: 15_000 },
  retries: process.env.CI ? 1 : 0,
  workers: 1,
  reporter: [['list'], ['html', { open: 'never', outputFolder: 'e2e-report' }], ['junit', { outputFile: 'e2e-report/junit.xml' }]],
  use: {
    baseURL: process.env.WEB_URL ?? 'http://localhost:4173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: process.env.WEB_URL
    ? undefined
    : { command: 'npx vite preview', url: 'http://localhost:4173', reuseExistingServer: true, timeout: 60_000 },
});
