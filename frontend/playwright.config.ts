import { defineConfig, devices } from '@playwright/test';

// Browser tests (pnpm run e2e), two kinds in e2e/:
//  - notes.e2e.ts is end-to-end: the real frontend (Vite, which proxies /api) in the browser, the
//    real Spring application and a real PostgreSQL in Docker (`./gradlew bootTestRun`, login
//    dev / dev). Nothing is stubbed.
//  - accessibility.e2e.ts checks the rendering of states (error, overdue, ...) that are hard to
//    provoke in a real backend, so it answers the API inside the test (page.route).
// The browser is installed by .devcontainer/install-chromium.sh locally and by `playwright install`
// in CI; Docker must run for the database.
export default defineConfig({
  testDir: 'e2e',
  testMatch: '*.e2e.ts',
  // One database for all tests: they run one after the other.
  workers: 1,
  use: {
    baseURL: 'http://localhost:5173',
    httpCredentials: { username: 'dev', password: 'dev', send: 'always' },
  },
  // The same tests in the three engines: Blink, Gecko and WebKit. Locally only Chromium runs, which
  // is the one the devcontainer has; CROSS_BROWSER=1 adds the others once they are installed
  // (`pnpm exec playwright install --with-deps firefox webkit`). CI always runs all three.
  projects: [
    { name: 'chromium', use: devices['Desktop Chrome'] },
    ...(process.env['CI'] || process.env['CROSS_BROWSER']
      ? [
          { name: 'firefox', use: devices['Desktop Firefox'] },
          { name: 'webkit', use: devices['Desktop Safari'] },
        ]
      : []),
  ],
  webServer: [
    {
      command: './gradlew bootTestRun',
      cwd: '..',
      url: 'http://localhost:8080/actuator/health',
      timeout: 300_000,
      reuseExistingServer: !process.env['CI'],
    },
    {
      command: 'pnpm exec vite --port 5173 --strictPort',
      url: 'http://localhost:5173',
      reuseExistingServer: !process.env['CI'],
    },
  ],
});
