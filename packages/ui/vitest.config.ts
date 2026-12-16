import { defineConfig } from 'vitest/config';

export default defineConfig({
  esbuild: { jsx: 'automatic' },
  test: {
    // JUnit report for the CI job summary, next to the coverage report.
    reporters: ['default', 'junit'],
    outputFile: { junit: 'coverage/junit.xml' },
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./test/setup.ts'],
    coverage: {
      provider: 'v8',
      include: ['src/**'],
      exclude: ['src/index.ts'],
      thresholds: { lines: 70, functions: 70, branches: 70 },
    },
  },
});
