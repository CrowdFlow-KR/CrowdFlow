import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    // JUnit report for the CI job summary, next to the coverage report.
    reporters: ['default', 'junit'],
    outputFile: { junit: 'coverage/junit.xml' },
    environment: 'node',
    coverage: {
      provider: 'v8',
      include: ['src/**'],
      exclude: ['src/index.ts', 'src/model/types.ts'],
      thresholds: { lines: 80, functions: 80, branches: 75 },
    },
  },
});
