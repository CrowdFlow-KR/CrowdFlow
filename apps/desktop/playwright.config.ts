import { defineConfig } from '@playwright/test';

// Launches the built Electron app (not a browser): run with `pnpm --filter @crowdflow/desktop e2e`.
export default defineConfig({
  testDir: 'e2e',
  timeout: 60_000,
  reporter: [['list']],
  outputDir: 'e2e-results',
});
